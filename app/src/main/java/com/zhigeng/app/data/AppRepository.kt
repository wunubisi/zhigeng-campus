package com.zhigeng.app.data

import android.content.Context
import com.zhigeng.app.domain.ChangeRules
import com.zhigeng.app.domain.Formats
import com.zhigeng.app.domain.NoticeParser
import com.zhigeng.app.domain.ProposalFactory
import com.zhigeng.app.model.AddNoticeResult
import com.zhigeng.app.model.AppState
import com.zhigeng.app.model.AuditEvent
import com.zhigeng.app.model.ChangeField
import com.zhigeng.app.model.ChangeKind
import com.zhigeng.app.model.ChangeProposal
import com.zhigeng.app.model.EventType
import com.zhigeng.app.model.Notice
import com.zhigeng.app.model.PlatformLink
import com.zhigeng.app.model.ProposalStatus
import com.zhigeng.app.model.Task
import com.zhigeng.app.model.TaskStatus
import com.zhigeng.app.data.platform.ChaoxingClient
import com.zhigeng.app.data.platform.PigaiClient
import com.zhigeng.app.data.platform.PlatformAssignment
import com.zhigeng.app.data.platform.PlatformRules
import com.zhigeng.app.data.platform.PlatformSyncResult
import com.zhigeng.app.data.platform.SourcePlatform
import com.zhigeng.app.data.platform.TronclassClient
import com.zhigeng.app.data.platform.UrlConnectionTransport
import com.zhigeng.app.data.platform.YuketangClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 单一真相入口：所有会改任务/提案的操作都经过这里。
 *
 * 不变量：
 * 1. 收通知只产生 PENDING 提案，绝不直接改 Task；
 * 2. 只有 confirmProposal 才会把提案应用到任务；
 * 3. 确认时同一任务同一字段的其它待确认说法标为已覆盖，原始 Notice 永不删除；
 * 4. 最近一次成功确认可撤回，但若之后又发生其它决策或状态操作，就不允许越过它们撤回。
 *
 * 0.2 仍用带版本号的 JSON 存在 SharedPreferences（应用私有、allowBackup=false）。
 * 平台同步只读写本地任务；外部平台是信息来源，状态始终允许用户自行选择。
 */
class AppRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val parser = NoticeParser()
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()
    private val http = UrlConnectionTransport()
    private val tronclassClient = TronclassClient(http)
    private val yuketangClient = YuketangClient(http)
    private val pigaiClient = PigaiClient(http)
    private val chaoxingClient = ChaoxingClient(http)

    init {
        val loaded = load()
        when {
            loaded != null -> _state.value = loaded.withDemoFlag()
            // 0.2 首次启动是干净的空清单，不再自动塞入虚构作业。
            else -> {
                _state.value = AppState(demoMode = false)
                prefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
            }
        }
    }

    fun resetDemo(now: Long = System.currentTimeMillis()) {
        val demo = DemoSeed.build(parser, now)
        commit(demo.withDemoFlag())
        prefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
    }

    fun clearAll() {
        commit(AppState(demoMode = false))
        prefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
    }

    /**
     * 读取一个平台并把结果合入本地作业清单。网络/平台异常原样抛给调用方，
     * 只有拿到完整响应后才一次性落盘，避免半截同步覆盖旧数据。
     */
    suspend fun syncPlatform(
        platform: SourcePlatform,
        cookie: String,
        now: Long = System.currentTimeMillis(),
    ): PlatformSyncResult {
        val result = when (platform) {
            SourcePlatform.TRONCLASS -> tronclassClient.fetch(cookie, now)
            SourcePlatform.YUKETANG -> yuketangClient.fetch(cookie, now)
            SourcePlatform.PIGAI -> pigaiClient.fetch(cookie, now)
            SourcePlatform.CHAOXING -> chaoxingClient.fetch(cookie, now)
        }
        commit(applyPlatformSync(_state.value, platform, result.assignments, now))
        return result
    }

    fun setPlatformConnected(platform: SourcePlatform, connected: Boolean) {
        val s = _state.value
        val old = s.platforms[platform.code] ?: PlatformLink()
        commit(
            s.copy(
                platforms = s.platforms + (platform.code to old.copy(
                    connected = connected,
                    syncing = false,
                    lastError = null,
                )),
            ),
        )
    }

    fun setPlatformSyncing(platform: SourcePlatform, syncing: Boolean) {
        val s = _state.value
        val old = s.platforms[platform.code] ?: PlatformLink()
        commit(
            s.copy(
                platforms = s.platforms + (platform.code to old.copy(
                    syncing = syncing,
                    lastError = if (syncing) null else old.lastError,
                )),
            ),
        )
    }

    fun markPlatformError(platform: SourcePlatform, message: String) {
        val s = _state.value
        val old = s.platforms[platform.code] ?: PlatformLink()
        commit(
            s.copy(
                platforms = s.platforms + (platform.code to old.copy(
                    syncing = false,
                    lastError = message,
                )),
            ),
        )
    }

    private fun applyPlatformSync(
        state: AppState,
        platform: SourcePlatform,
        incoming: List<PlatformAssignment>,
        now: Long,
    ): AppState {
        val tasks = state.tasks.toMutableList()
        if (platform == SourcePlatform.CHAOXING) {
            // 兼容升级前已经落库的记录：已提交、已过期或超出未来五个月的学习通条目不再留在清单里。
            // 用户自己手动改成其他状态的未提交作业（platformSubmitted=false）不受影响。
            tasks.removeAll { task ->
                task.origin == SourcePlatform.CHAOXING.code && task.sourceKey != null && (
                    task.platformSubmitted == true ||
                        !PlatformRules.isWithinUpcomingMonths(task.dueAt, now)
                    )
            }
        }
        var visibleCount = 0
        for (item in incoming) {
            if (item.dedupKey in state.dismissedSourceKeys) continue
            visibleCount++
            val index = tasks.indexOfFirst { it.sourceKey == item.dedupKey }
            if (index >= 0) {
                val old = tasks[index]
                val status = when {
                    item.submitted == true && old.platformSubmitted != true && old.status == TaskStatus.NOT_STARTED ->
                        TaskStatus.DONE
                    item.submitted == false && old.platformSubmitted == true && old.status == TaskStatus.DONE ->
                        TaskStatus.NOT_STARTED
                    else -> old.status
                }
                tasks[index] = old.copy(
                    title = item.title.trim().ifBlank { old.title },
                    course = item.course.trim().ifBlank { old.course },
                    dueAt = item.dueAt,
                    requirement = item.requirement.trim().ifBlank { old.requirement },
                    status = status,
                    origin = platform.code,
                    updatedAt = now,
                    sourceUrl = item.sourceUrl ?: old.sourceUrl,
                    platformSubmitted = item.submitted,
                )
            } else {
                tasks += Task(
                    id = "P_${UUID.randomUUID()}",
                    title = item.title.trim().ifBlank { "未命名作业" },
                    course = item.course.trim().ifBlank { platform.label },
                    dueAt = item.dueAt,
                    requirement = item.requirement.trim(),
                    status = if (item.submitted == true) TaskStatus.DONE else TaskStatus.NOT_STARTED,
                    origin = platform.code,
                    createdAt = now,
                    updatedAt = now,
                    sourceKey = item.dedupKey,
                    sourceUrl = item.sourceUrl,
                    platformSubmitted = item.submitted,
                )
            }
        }
        val link = state.platforms[platform.code] ?: PlatformLink()
        val platforms = state.platforms + (platform.code to link.copy(
            connected = true,
            syncing = false,
            lastSyncAt = now,
            lastCount = visibleCount,
            lastError = null,
        ))
        return state.copy(tasks = tasks, platforms = platforms)
    }

    /** 从本地清单删除；平台同步来的作业同时记住来源，之后同步不会再把它塞回来。 */
    fun deleteTask(taskId: String, now: Long = System.currentTimeMillis()): Boolean {
        val s = _state.value
        val task = s.tasks.firstOrNull { it.id == taskId } ?: return false
        val event = AuditEvent(
            id = "E_${UUID.randomUUID()}",
            taskId = task.id,
            type = EventType.TASK_DELETED,
            title = "删除 · ${task.title}",
            detail = "已从作业清单移除，不再参与待办提醒。",
            createdAt = now,
        )
        val dismissed = if (task.sourceKey != null) s.dismissedSourceKeys + task.sourceKey else s.dismissedSourceKeys
        val proposals = s.proposals.map { proposal ->
            if (proposal.taskId == task.id && proposal.status == ProposalStatus.PENDING)
                proposal.copy(status = ProposalStatus.SUPERSEDED)
            else proposal
        }
        commit(
            s.copy(
                tasks = s.tasks.filterNot { it.id == task.id },
                proposals = proposals,
                events = s.events + event,
                dismissedSourceKeys = dismissed,
            ),
        )
        return true
    }

    fun createTask(
        title: String,
        course: String,
        dueAt: Long?,
        requirement: String,
        now: Long = System.currentTimeMillis(),
    ): Task {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "任务名称不能为空" }
        val task = Task(
            id = "T_${UUID.randomUUID()}",
            title = cleanTitle,
            course = course.trim().ifBlank { "未分类" },
            dueAt = dueAt,
            requirement = requirement.trim(),
            status = TaskStatus.NOT_STARTED,
            origin = "USER",
            createdAt = now,
            updatedAt = now,
        )
        val event = AuditEvent(
            id = "E_${UUID.randomUUID()}",
            taskId = task.id,
            type = EventType.TASK_CREATED,
            title = "新建任务 · ${task.title}",
            detail = "当前截止：${Formats.dueLabel(dueAt, Formats.local(now).year)}；状态：待开始。",
            createdAt = now,
        )
        commit(_state.value.copy(tasks = _state.value.tasks + task, events = _state.value.events + event))
        return task
    }

    fun addNotice(
        taskId: String,
        sourceLabel: String,
        body: String,
        receivedAt: Long = System.currentTimeMillis(),
        now: Long = System.currentTimeMillis(),
    ): AddNoticeResult {
        val s = _state.value
        val task = s.tasks.firstOrNull { it.id == taskId }
            ?: return AddNoticeResult.Ignored("找不到对应的任务，请返回后重新选择。")
        val cleanBody = body.trim()
        if (cleanBody.isBlank()) return AddNoticeResult.Ignored("请先把通知原文粘贴进来。")
        val parsed = parser.parse(cleanBody, receivedAt)
            ?: return AddNoticeResult.Ignored("没有读到明确的改期、取消或提交要求变化。请贴完整原文；0.1 不会靠猜测补出变化。")
        val matchesCurrent = when (parsed.kind) {
            ChangeKind.DEADLINE_CHANGED -> parsed.newDueAt == task.dueAt
            ChangeKind.DEADLINE_TBD -> task.dueAt == null
            ChangeKind.CANCELLED -> task.status == TaskStatus.CANCELLED
            ChangeKind.REQUIREMENT_CHANGED -> task.requirement.trim() == (parsed.proposedRequirement ?: parsed.newLabel).trim()
        }
        if (matchesCurrent) {
            val current = when (parsed.kind) {
                ChangeKind.CANCELLED -> "任务已取消"
                ChangeKind.REQUIREMENT_CHANGED -> "提交要求与当前记录一致"
                else -> "截止时间与当前记录一致（${Formats.dueLabel(task.dueAt, Formats.local(now).year)}）"
            }
            return AddNoticeResult.Ignored("这条通知与当前记录一致：$current，无需新增待确认变化。")
        }

        val notice = Notice(
            id = "N_${UUID.randomUUID()}",
            taskId = taskId,
            sourceLabel = sourceLabel.trim().ifBlank { "手动粘贴" },
            body = cleanBody,
            receivedAt = receivedAt,
            createdAt = now,
        )
        val proposal = ProposalFactory.build(task, notice, parsed, now)
        commit(
            s.copy(
                notices = s.notices + notice,
                proposals = s.proposals + proposal,
            ),
        )
        return AddNoticeResult.Added(proposal)
    }

    /** 只有用户点击确认才会走到这里。 */
    fun confirmProposal(proposalId: String, now: Long = System.currentTimeMillis()): Boolean {
        val s = _state.value
        val proposal = s.proposals.firstOrNull { it.id == proposalId } ?: return false
        if (proposal.status != ProposalStatus.PENDING) return false
        val task = s.tasks.firstOrNull { it.id == proposal.taskId } ?: return false
        val notice = s.notices.firstOrNull { it.id == proposal.noticeId }

        val updatedTask = applyProposal(task, proposal, now)
        val supersededIds = s.proposals
            .filter {
                it.id != proposal.id &&
                    it.taskId == proposal.taskId &&
                    it.kind.field == proposal.kind.field &&
                    it.status == ProposalStatus.PENDING
            }
            .map { it.id }
        val updatedProposals = s.proposals.map { p ->
            when {
                p.id == proposal.id -> p.copy(status = ProposalStatus.CONFIRMED)
                p.id in supersededIds -> p.copy(status = ProposalStatus.SUPERSEDED)
                else -> p
            }
        }
        val payload = JSONObject()
            .put("dueAt", task.dueAt ?: JSONObject.NULL)
            .put("requirement", task.requirement)
            .put("status", task.status.name)
            .put("siblings", JSONArray(supersededIds))
            .toString()
        val source = notice?.sourceLabel ?: proposal.sourceLabel
        val event = AuditEvent(
            id = "E_${UUID.randomUUID()}",
            taskId = task.id,
            proposalId = proposal.id,
            type = EventType.PROPOSAL_CONFIRMED,
            title = "确认变更 · ${proposal.title}",
            detail = "“${task.title}”：${proposal.oldLabel} → ${proposal.newLabel}。依据：$source「${proposal.evidenceQuote}」",
            createdAt = now,
            payload = payload,
        )
        commit(
            s.copy(
                tasks = s.tasks.map { if (it.id == task.id) updatedTask else it },
                proposals = updatedProposals,
                events = s.events + event,
            ),
        )
        return true
    }

    private fun applyProposal(task: Task, proposal: ChangeProposal, now: Long): Task = when (proposal.kind) {
        ChangeKind.DEADLINE_CHANGED -> task.copy(
            dueAt = proposal.proposedDueAt,
            updatedAt = now,
        )
        ChangeKind.DEADLINE_TBD -> task.copy(dueAt = null, updatedAt = now)
        ChangeKind.CANCELLED -> task.copy(
            status = TaskStatus.CANCELLED,
            updatedAt = now,
        )
        ChangeKind.REQUIREMENT_CHANGED -> task.copy(
            requirement = proposal.proposedRequirement ?: task.requirement,
            updatedAt = now,
        )
    }

    /** 用户不采用某条说法：任务不变，提案标为 REJECTED，通知原文和驳回记录保留。 */
    fun rejectProposal(proposalId: String, now: Long = System.currentTimeMillis()): Boolean {
        val s = _state.value
        val proposal = s.proposals.firstOrNull { it.id == proposalId } ?: return false
        if (proposal.status != ProposalStatus.PENDING) return false
        val task = s.tasks.firstOrNull { it.id == proposal.taskId } ?: return false
        val event = AuditEvent(
            id = "E_${UUID.randomUUID()}",
            taskId = task.id,
            proposalId = proposal.id,
            type = EventType.PROPOSAL_REJECTED,
            title = "不采用 · ${proposal.title}",
            detail = "“${task.title}”：保留「${proposal.oldLabel}」。来源：${proposal.sourceLabel}，原文仍保存在本地通知记录中。",
            createdAt = now,
        )
        commit(
            s.copy(
                proposals = s.proposals.map {
                    if (it.id == proposal.id) it.copy(status = ProposalStatus.REJECTED) else it
                },
                events = s.events + event,
            ),
        )
        return true
    }

    /**
     * 只有该任务最后一条事件是“确认提案”且尚未撤回时才允许撤回；
     * 撤回会恢复确认前的任务字段、把该提案及当时被覆盖的其它待确认提案一并恢复为 PENDING。
     */
    fun undoLastConfirm(taskId: String, now: Long = System.currentTimeMillis()): Boolean {
        val s = _state.value
        val task = s.tasks.firstOrNull { it.id == taskId } ?: return false
        val lastEvent = s.events.lastOrNull { it.taskId == taskId } ?: return false
        if (lastEvent.type != EventType.PROPOSAL_CONFIRMED || lastEvent.undone) return false
        val proposal = s.proposals.firstOrNull { it.id == lastEvent.proposalId } ?: return false
        val payload = lastEvent.payload?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return false
        val restoredStatus = runCatching {
            enumValueOf<TaskStatus>(payload.getString("status"))
        }.getOrNull() ?: return false
        val restoredDue = if (payload.isNull("dueAt")) null else payload.optLong("dueAt")
        val restoredTask = task.copy(
            dueAt = restoredDue,
            requirement = payload.optString("requirement", task.requirement),
            status = restoredStatus,
            updatedAt = now,
        )
        val siblingIds = payload.optJSONArray("siblings").toStringSet()
        val updatedProposals = s.proposals.map { p ->
            when {
                p.id == proposal.id -> p.copy(status = ProposalStatus.PENDING)
                p.id in siblingIds && p.status == ProposalStatus.SUPERSEDED -> p.copy(status = ProposalStatus.PENDING)
                else -> p
            }
        }
        val markedEvents = s.events.map { if (it.id == lastEvent.id) it.copy(undone = true) else it }
        val undoEvent = AuditEvent(
            id = "E_${UUID.randomUUID()}",
            taskId = taskId,
            proposalId = proposal.id,
            type = EventType.UNDO_CONFIRM,
            title = "撤回确认 · ${proposal.title}",
            detail = "“${task.title}”已恢复到确认前：${proposal.oldLabel}。这条变化重新回到待确认收件箱。",
            createdAt = now,
        )
        commit(
            s.copy(
                tasks = s.tasks.map { if (it.id == taskId) restoredTask else it },
                proposals = updatedProposals,
                events = markedEvents + undoEvent,
            ),
        )
        return true
    }

    /** 用户手动推进任务状态；它不引用通知原文，因此记录中明确标为自述/核对。 */
    fun changeStatus(taskId: String, newStatus: TaskStatus, now: Long = System.currentTimeMillis()): Boolean {
        val s = _state.value
        val task = s.tasks.firstOrNull { it.id == taskId } ?: return false
        if (task.status == newStatus) return false
        val old = task.status
        val detail = when (newStatus) {
            TaskStatus.SUBMITTED_PENDING -> "你手动标记为“已交 · 待确认”，这是自述状态；平台或老师的回执仍待核对。"
            TaskStatus.DONE ->
                if (old == TaskStatus.SUBMITTED_PENDING) "你已核对平台或老师的回执，确认任务完成。"
                else "你手动标记为已完成。"
            TaskStatus.IN_PROGRESS ->
                if (old == TaskStatus.DONE) "你重新打开任务，继续进行。" else "你开始处理这项任务。"
            TaskStatus.NOT_STARTED -> "你手动把任务恢复为“待开始”。"
            TaskStatus.CANCELLED -> "你手动将任务标为已取消；这不代表收到了官方取消通知。"
        }
        val event = AuditEvent(
            id = "E_${UUID.randomUUID()}",
            taskId = task.id,
            type = EventType.STATUS_CHANGED,
            title = "状态更新 · ${old.label} → ${newStatus.label}",
            detail = detail,
            createdAt = now,
        )
        commit(
            s.copy(
                tasks = s.tasks.map { if (it.id == task.id) it.copy(status = newStatus, updatedAt = now) else it },
                events = s.events + event,
            ),
        )
        return true
    }

    fun undoTargetEventId(taskId: String): String? {
        val s = _state.value
        val last = s.events.lastOrNull { it.taskId == taskId } ?: return null
        return last.id.takeIf { last.type == EventType.PROPOSAL_CONFIRMED && !last.undone }
    }

    fun conflicts(): Set<String> = ChangeRules.conflictIds(_state.value.proposals)

    private fun AppState.withDemoFlag(): AppState = copy(demoMode = tasks.any { it.origin == "DEMO" })

    private fun commit(newState: AppState) {
        val normalized = newState.withDemoFlag()
        _state.value = normalized
        prefs.edit().putString(KEY_DATA, toJson(normalized).toString()).apply()
    }

    private fun load(): AppState? {
        val raw = prefs.getString(KEY_DATA, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            AppState(
                tasks = root.optJSONArray("tasks").objects().map(::taskFromJson),
                notices = root.optJSONArray("notices").objects().map(::noticeFromJson),
                proposals = root.optJSONArray("proposals").objects().map(::proposalFromJson),
                events = root.optJSONArray("events").objects().map(::eventFromJson),
                demoMode = root.optBoolean("demoMode", false),
                dismissedSourceKeys = root.optJSONArray("dismissedSourceKeys").toStringSet(),
                platforms = root.optJSONObject("platforms")?.let(::platformsFromJson) ?: emptyMap(),
            )
        }.getOrNull()
    }

    private fun toJson(state: AppState): JSONObject = JSONObject()
        .put("version", 2)
        .put("demoMode", state.demoMode)
        .put("tasks", JSONArray().apply { state.tasks.forEach { put(taskToJson(it)) } })
        .put("notices", JSONArray().apply { state.notices.forEach { put(noticeToJson(it)) } })
        .put("proposals", JSONArray().apply { state.proposals.forEach { put(proposalToJson(it)) } })
        .put("events", JSONArray().apply { state.events.forEach { put(eventToJson(it)) } })
        .put("dismissedSourceKeys", JSONArray().apply { state.dismissedSourceKeys.forEach { put(it) } })
        .put("platforms", JSONObject().apply {
            state.platforms.forEach { (code, link) -> put(code, platformLinkToJson(link)) }
        })

    private fun taskToJson(t: Task) = JSONObject()
        .put("id", t.id)
        .put("title", t.title)
        .put("course", t.course)
        .put("dueAt", t.dueAt ?: JSONObject.NULL)
        .put("requirement", t.requirement)
        .put("status", t.status.name)
        .put("origin", t.origin)
        .put("createdAt", t.createdAt)
        .put("updatedAt", t.updatedAt)
        .put("sourceKey", t.sourceKey ?: JSONObject.NULL)
        .put("sourceUrl", t.sourceUrl ?: JSONObject.NULL)
        .put("platformSubmitted", t.platformSubmitted ?: JSONObject.NULL)

    private fun taskFromJson(o: JSONObject) = Task(
        id = o.getString("id"),
        title = o.getString("title"),
        course = o.optString("course", "未分类"),
        dueAt = if (o.isNull("dueAt")) null else o.getLong("dueAt"),
        requirement = o.optString("requirement", ""),
        status = enumValueOf<TaskStatus>(o.getString("status")),
        origin = o.optString("origin", "USER"),
        createdAt = o.getLong("createdAt"),
        updatedAt = o.getLong("updatedAt"),
        sourceKey = if (o.isNull("sourceKey")) null else o.optString("sourceKey"),
        sourceUrl = if (o.isNull("sourceUrl")) null else o.optString("sourceUrl"),
        platformSubmitted = if (!o.has("platformSubmitted") || o.isNull("platformSubmitted")) null else o.optBoolean("platformSubmitted"),
    )

    private fun platformLinkToJson(link: PlatformLink) = JSONObject()
        .put("connected", link.connected)
        .put("syncing", link.syncing)
        .put("lastSyncAt", link.lastSyncAt ?: JSONObject.NULL)
        .put("lastCount", link.lastCount)
        .put("lastError", link.lastError ?: JSONObject.NULL)

    private fun platformsFromJson(root: JSONObject): Map<String, PlatformLink> {
        val out = mutableMapOf<String, PlatformLink>()
        for (key in root.keys()) {
            val link = root.optJSONObject(key) ?: continue
            out[key] = PlatformLink(
                connected = link.optBoolean("connected", false),
                syncing = link.optBoolean("syncing", false),
                lastSyncAt = if (link.isNull("lastSyncAt")) null else link.optLong("lastSyncAt"),
                lastCount = link.optInt("lastCount", 0),
                lastError = if (link.isNull("lastError")) null else link.optString("lastError"),
            )
        }
        return out
    }

    private fun noticeToJson(n: Notice) = JSONObject()
        .put("id", n.id)
        .put("taskId", n.taskId)
        .put("sourceLabel", n.sourceLabel)
        .put("body", n.body)
        .put("receivedAt", n.receivedAt)
        .put("createdAt", n.createdAt)

    private fun noticeFromJson(o: JSONObject) = Notice(
        id = o.getString("id"),
        taskId = o.getString("taskId"),
        sourceLabel = o.optString("sourceLabel", "手动粘贴"),
        body = o.getString("body"),
        receivedAt = o.getLong("receivedAt"),
        createdAt = o.getLong("createdAt"),
    )

    private fun proposalToJson(p: ChangeProposal) = JSONObject()
        .put("id", p.id)
        .put("taskId", p.taskId)
        .put("noticeId", p.noticeId)
        .put("kind", p.kind.name)
        .put("title", p.title)
        .put("oldLabel", p.oldLabel)
        .put("newLabel", p.newLabel)
        .put("proposedDueAt", p.proposedDueAt ?: JSONObject.NULL)
        .put("proposedStatus", p.proposedStatus?.name ?: JSONObject.NULL)
        .put("proposedRequirement", p.proposedRequirement ?: JSONObject.NULL)
        .put("evidenceQuote", p.evidenceQuote)
        .put("sourceLabel", p.sourceLabel)
        .put("receivedAt", p.receivedAt)
        .put("createdAt", p.createdAt)
        .put("status", p.status.name)

    private fun proposalFromJson(o: JSONObject) = ChangeProposal(
        id = o.getString("id"),
        taskId = o.getString("taskId"),
        noticeId = o.getString("noticeId"),
        kind = enumValueOf<ChangeKind>(o.getString("kind")),
        title = o.getString("title"),
        oldLabel = o.getString("oldLabel"),
        newLabel = o.getString("newLabel"),
        proposedDueAt = if (o.isNull("proposedDueAt")) null else o.optLong("proposedDueAt"),
        proposedStatus = if (o.isNull("proposedStatus")) null else runCatching { enumValueOf<TaskStatus>(o.getString("proposedStatus")) }.getOrNull(),
        proposedRequirement = if (o.isNull("proposedRequirement")) null else o.optString("proposedRequirement"),
        evidenceQuote = o.getString("evidenceQuote"),
        sourceLabel = o.optString("sourceLabel", "手动粘贴"),
        receivedAt = o.getLong("receivedAt"),
        createdAt = o.getLong("createdAt"),
        status = enumValueOf<ProposalStatus>(o.getString("status")),
    )

    private fun eventToJson(e: AuditEvent) = JSONObject()
        .put("id", e.id)
        .put("taskId", e.taskId)
        .put("proposalId", e.proposalId ?: JSONObject.NULL)
        .put("type", e.type.name)
        .put("title", e.title)
        .put("detail", e.detail)
        .put("createdAt", e.createdAt)
        .put("undone", e.undone)
        .put("payload", e.payload ?: JSONObject.NULL)

    private fun eventFromJson(o: JSONObject) = AuditEvent(
        id = o.getString("id"),
        taskId = o.getString("taskId"),
        proposalId = if (o.isNull("proposalId")) null else o.optString("proposalId"),
        type = enumValueOf<EventType>(o.getString("type")),
        title = o.getString("title"),
        detail = o.optString("detail", ""),
        createdAt = o.getLong("createdAt"),
        undone = o.optBoolean("undone", false),
        payload = if (o.isNull("payload")) null else o.optString("payload"),
    )

    private fun JSONArray?.objects(): List<JSONObject> {
        if (this == null) return emptyList()
        val out = ArrayList<JSONObject>(length())
        for (i in 0 until length()) out += getJSONObject(i)
        return out
    }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()
        val out = mutableSetOf<String>()
        for (i in 0 until length()) out += optString(i)
        return out
    }

    companion object {
        private const val PREFS_NAME = "zhigeng_store"
        private const val KEY_DATA = "state_json_v1"
        private const val KEY_INITIALIZED = "initialized"
    }
}
