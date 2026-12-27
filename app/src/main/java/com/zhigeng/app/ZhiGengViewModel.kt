package com.zhigeng.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.zhigeng.app.data.AppRepository
import com.zhigeng.app.domain.NoticeParser
import com.zhigeng.app.domain.ParsedChange
import com.zhigeng.app.model.AddNoticeResult
import com.zhigeng.app.model.TaskStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface Screen {
    data object Home : Screen
    data object Inbox : Screen
    data object History : Screen
    data class TaskDetail(val taskId: String) : Screen
    data object AddTask : Screen
    data class AddNotice(val taskId: String) : Screen
}

data class UiMessage(
    val text: String,
    val actionLabel: String? = null,
    /** 仅当 actionLabel 为“撤回”时使用：对应可撤回的任务。 */
    val undoTaskId: String? = null,
)

class ZhiGengViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application)
    private val parser = NoticeParser()
    val state = repository.state

    var screen by mutableStateOf<Screen>(Screen.Home)
        private set

    private val backStack = mutableStateListOf<Screen>(Screen.Home)
    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    val canGoBack: Boolean
        get() = backStack.size > 1

    fun navigate(target: Screen) {
        if (screen == target) return
        backStack.add(target)
        screen = target
    }

    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        screen = backStack.last()
        return true
    }

    fun selectTab(target: Screen) {
        if (target !in listOf<Screen>(Screen.Home, Screen.Inbox, Screen.History)) return
        backStack.clear()
        backStack.add(target)
        screen = target
    }

    fun openTask(taskId: String) = navigate(Screen.TaskDetail(taskId))
    fun openInbox() = selectTab(Screen.Inbox)
    fun openAddTask() = navigate(Screen.AddTask)
    fun openAddNotice(taskId: String) = navigate(Screen.AddNotice(taskId))

    fun createTask(title: String, course: String, dueAt: Long?, requirement: String) {
        if (title.isBlank()) {
            _messages.tryEmit(UiMessage("任务名称不能为空。"))
            return
        }
        val task = repository.createTask(title, course, dueAt, requirement)
        // 新建后直接看详情：可以把“截止时间待定/提交要求未填写”当作已知未知，而不是空着假装已完成。
        if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex)
        backStack.add(Screen.TaskDetail(task.id))
        screen = Screen.TaskDetail(task.id)
        _messages.tryEmit(UiMessage("任务已记在当前状态。之后收到变化，再逐条核对。"))
    }

    /**
     * 仅做文本预览，不落 Notice/Proposal，也不改任务；返回 null 表示当前保守规则没有识别出变化。
     */
    fun previewNotice(body: String): ParsedChange? =
        if (body.isBlank()) null else parser.parse(body.trim(), System.currentTimeMillis())

    /** 入收件箱只产生待确认提案。成功后跳到收件箱，让用户先核对再决定。 */
    fun submitNotice(taskId: String, sourceLabel: String, body: String) {
        when (val result = repository.addNotice(taskId, sourceLabel, body)) {
            is AddNoticeResult.Added -> {
                backStack.clear()
                backStack.add(Screen.Home)
                backStack.add(Screen.Inbox)
                screen = Screen.Inbox
                _messages.tryEmit(UiMessage("已放进待确认收件箱；当前任务还没有被改动。"))
            }
            is AddNoticeResult.Ignored -> _messages.tryEmit(UiMessage(result.message))
        }
    }

    fun confirmProposal(proposalId: String) {
        val before = state.value.proposals
        val chosen = before.firstOrNull { it.id == proposalId }
        val willSupersede = chosen != null && before.any {
            it.id != chosen.id &&
                it.taskId == chosen.taskId &&
                it.status == com.zhigeng.app.model.ProposalStatus.PENDING &&
                it.kind.field == chosen.kind.field
        }
        if (!repository.confirmProposal(proposalId)) {
            _messages.tryEmit(UiMessage("这条说法已被处理过，请刷新后再看。"))
            return
        }
        val proposal = state.value.proposals.firstOrNull { it.id == proposalId }
        val taskId = proposal?.taskId ?: return
        _messages.tryEmit(
            UiMessage(
                text = if (willSupersede) "已采用这条说法；同字段的其它待确认说法已标为被覆盖，记录都还在。"
                else "已采用并写入记录。依据与原文已保存，可撤回。",
                actionLabel = "撤回",
                undoTaskId = taskId,
            ),
        )
    }

    fun rejectProposal(proposalId: String) {
        if (!repository.rejectProposal(proposalId)) {
            _messages.tryEmit(UiMessage("这条说法已被处理过，请刷新后再看。"))
            return
        }
        _messages.tryEmit(UiMessage("没有采用这条说法；原任务值不变，通知原文和驳回记录仍保留。"))
    }

    /** 用户点 Snackbar 的“撤回”时调用；只允许撤回该任务最后一次确认。 */
    fun undoLastConfirm(taskId: String) {
        val ok = repository.undoLastConfirm(taskId)
        _messages.tryEmit(
            if (ok) UiMessage("已恢复到确认前，这条说法回到待确认。")
            else UiMessage("现在不能撤回：之后已经有新的决定或状态变化，请以记录为准。"),
        )
    }

    fun changeStatus(taskId: String, newStatus: TaskStatus) {
        if (repository.changeStatus(taskId, newStatus)) {
            _messages.tryEmit(UiMessage("进度已更新为“${newStatus.label}”。这条是你手动标记的。"))
        }
    }

    fun resetDemo() {
        repository.resetDemo()
        selectTab(Screen.Home)
        _messages.tryEmit(UiMessage("已恢复 6 项演示任务和 4 条待确认说法。"))
    }

    fun clearAll() {
        repository.clearAll()
        selectTab(Screen.Home)
        _messages.tryEmit(UiMessage("本地数据已清空。"))
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ZhiGengViewModel(application) as T
                }
            }
    }
}
