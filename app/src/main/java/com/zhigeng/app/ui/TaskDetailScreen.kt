package com.zhigeng.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhigeng.app.domain.ChangeRules
import com.zhigeng.app.domain.Formats
import com.zhigeng.app.model.AppState
import com.zhigeng.app.model.ChangeProposal
import com.zhigeng.app.model.ProposalStatus
import com.zhigeng.app.model.Task
import com.zhigeng.app.model.TaskStatus

@Composable
fun TaskDetailScreen(
    state: AppState,
    taskId: String,
    onBack: () -> Unit,
    onConfirm: (String) -> Unit,
    onReject: (String) -> Unit,
    onChangeStatus: (TaskStatus) -> Unit,
    onAddNotice: () -> Unit,
) {
    val task = state.tasks.firstOrNull { it.id == taskId }
    var dialogRequest by remember { mutableStateOf<StatusRequest?>(null) }

    Column(Modifier.fillMaxSize()) {
        ZGTopBar("任务详情", onBack)
        if (task == null) {
            EmptyNote(
                title = "这项任务不在了",
                body = "本地数据可能已被清空。返回首页查看当前任务。",
                modifier = Modifier.padding(20.dp),
            )
            return@Column
        }
        val pending = state.proposals
            .filter { it.taskId == task.id && it.status == ProposalStatus.PENDING }
            .sortedByDescending { it.createdAt }
        val conflictIds = ChangeRules.conflictIds(state.proposals)
        val events = state.events.filter { it.taskId == task.id }.sortedByDescending { it.createdAt }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 42.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "headline") {
                TaskHeadline(task)
            }
            if (task.status == TaskStatus.CANCELLED) {
                item(key = "cancelled-note") {
                    InlineNotice(
                        "任务已取消。如果课程又重新开放，请先在“当前进度”恢复为待开始，再贴新通知；旧通知和取消依据仍然保留。",
                        warn = true,
                    )
                }
            }
            item(key = "pending-heading") {
                Column(Modifier.padding(top = 10.dp)) {
                    SectionHeading(
                        title = "待你核对的变化",
                        subtitle = if (pending.isEmpty()) "没有悬着的说法，当前记录就是你的确认结果。"
                        else "通知只放在这里当提议；确认前，上面的当前值不会变。",
                    )
                }
            }
            if (pending.isEmpty()) {
                item(key = "no-pending") {
                    InlineNotice("这个任务目前没有待确认说法。收到新通知时，先贴原文，知更会把它放进待确认收件箱。")
                }
            } else {
                items(pending, key = { it.id }) { proposal ->
                    val sameField = pending.filter { it.kind.field == proposal.kind.field }
                    ProposalCard(
                        proposal = proposal,
                        task = task,
                        isConflicting = sameField.size > 1,
                        conflictCount = sameField.size,
                        onConfirm = { onConfirm(proposal.id) },
                        onReject = { onReject(proposal.id) },
                        emphasizeTask = false,
                    )
                }
            }
            if (task.status != TaskStatus.CANCELLED) {
                item(key = "add-notice") {
                    Column {
                        PrimaryAction(
                            text = "＋ 贴一条新通知",
                            onClick = onAddNotice,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "可以粘贴班级群、学习通、雨课堂或邮件原文。先解析，再由你决定是否采用。",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkFaint,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
            item(key = "status-heading") {
                Column(Modifier.padding(top = 10.dp)) {
                    SectionHeading(
                        title = "当前进度",
                        subtitle = "“已交待确认”只是你的自述；核对回执后再算完成。",
                    )
                }
            }
            item(key = "status-card") {
                ProgressCard(
                    task = task,
                    onRequestStatus = { newStatus ->
                        if (newStatus == TaskStatus.SUBMITTED_PENDING || newStatus == TaskStatus.DONE) {
                            dialogRequest = StatusRequest(task.status, newStatus)
                        } else {
                            onChangeStatus(newStatus)
                        }
                    },
                )
            }
            item(key = "history-heading") {
                Column(Modifier.padding(top = 10.dp)) {
                    SectionHeading(
                        title = "这个任务的来龙去脉",
                        subtitle = "新记录在上；撤回的原记录会标出来，不删除。",
                        trailing = { TonePill("${events.size} 条", InkMuted, PaperDeep) },
                    )
                }
            }
            item(key = "history") {
                Surface(
                    color = SurfaceCream,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, Hairline),
                ) {
                    Column(Modifier.padding(start = 14.dp, end = 16.dp, top = 16.dp, bottom = 2.dp)) {
                        events.forEach { event -> EventCard(event) }
                    }
                }
            }
        }
    }

    val request = dialogRequest
    if (request != null) {
        StatusConfirmDialog(
            request = request,
            onDismiss = { dialogRequest = null },
            onConfirm = {
                dialogRequest = null
                onChangeStatus(request.to)
            },
        )
    }
}

private data class StatusRequest(val from: TaskStatus, val to: TaskStatus)

@Composable
private fun TaskHeadline(task: Task) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCream),
        border = BorderStroke(1.dp, Hairline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 19.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = task.course,
                    style = MaterialTheme.typography.labelMedium,
                    color = Forest,
                    modifier = Modifier.weight(1f),
                )
                StatusBadge(task.status)
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = task.title,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 25.sp),
                color = Ink,
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.DateRange,
                    contentDescription = null,
                    tint = if (task.dueAt == null) Ochre else Forest,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(7.dp))
                Column {
                    Text(
                        if (task.status == TaskStatus.CANCELLED) "原截止时间" else "当前截止时间",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkFaint,
                    )
                    Text(
                        text = Formats.dueLabel(task.dueAt),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (task.dueAt == null) Ochre else Ink,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Surface(color = Paper, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 13.dp, vertical = 11.dp)) {
                    Text("提交要求", style = MaterialTheme.typography.labelSmall, color = InkFaint)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = task.requirement.ifBlank { "还没有记录提交要求。收到相关通知后再核对，不用先猜。" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (task.requirement.isBlank()) InkMuted else Ink,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressCard(task: Task, onRequestStatus: (TaskStatus) -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCream),
        border = BorderStroke(1.dp, Hairline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("你现在推进到哪一步？", style = MaterialTheme.typography.titleSmall, color = Ink)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when (task.status) {
                            TaskStatus.NOT_STARTED -> "尚未开始。决定开始时，再留下一条状态记录。"
                            TaskStatus.IN_PROGRESS -> "正在处理。做完了可以只先记“已交待确认”。"
                            TaskStatus.SUBMITTED_PENDING -> "你已经交代过了，回执/平台记录仍待核对。"
                            TaskStatus.DONE -> "你已核对并确认完成。需要返工时可以重新打开。"
                            TaskStatus.CANCELLED -> "已取消。若重新开放，可恢复为待开始。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                }
                Spacer(Modifier.width(12.dp))
                StatusBadge(task.status)
            }
            Spacer(Modifier.height(14.dp))
            when (task.status) {
                TaskStatus.NOT_STARTED -> {
                    PrimaryAction("开始处理", { onRequestStatus(TaskStatus.IN_PROGRESS) }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(9.dp))
                    SecondaryAction("已交了，先标为待确认", { onRequestStatus(TaskStatus.SUBMITTED_PENDING) }, Modifier.fillMaxWidth())
                }
                TaskStatus.IN_PROGRESS -> {
                    PrimaryAction("标记已交 · 待确认", { onRequestStatus(TaskStatus.SUBMITTED_PENDING) }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(9.dp))
                    SecondaryAction("恢复为待开始", { onRequestStatus(TaskStatus.NOT_STARTED) }, Modifier.fillMaxWidth())
                }
                TaskStatus.SUBMITTED_PENDING -> {
                    PrimaryAction("已核对回执，确认完成", { onRequestStatus(TaskStatus.DONE) }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(9.dp))
                    SecondaryAction("还要继续处理", { onRequestStatus(TaskStatus.IN_PROGRESS) }, Modifier.fillMaxWidth())
                }
                TaskStatus.DONE -> {
                    SecondaryAction("重新打开，继续处理", { onRequestStatus(TaskStatus.IN_PROGRESS) }, Modifier.fillMaxWidth())
                }
                TaskStatus.CANCELLED -> {
                    SecondaryAction("恢复为待开始", { onRequestStatus(TaskStatus.NOT_STARTED) }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun StatusConfirmDialog(
    request: StatusRequest,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val (title, body, confirmText, confirmColor) = when (request.to) {
        TaskStatus.DONE -> StatusCopy(
            title = "回执核对过了吗？",
            body = "“已交 · 待确认”只是你的自述。请先看平台的提交记录或老师的回执，确认无误再标为完成。知更不会替你验证回执。",
            confirm = "已核对，标记完成",
            color = Forest,
        )
        TaskStatus.SUBMITTED_PENDING -> StatusCopy(
            title = "先记成“已交 · 待确认”？",
            body = "这表示你已经提交，但回执还没核对。它会留在“已交 · 待确认”，不算“已完成”；确认后在任务详情里随时可以继续推进。",
            confirm = "标记为待确认",
            color = Ochre,
        )
        else -> StatusCopy(
            title = "更新进度？",
            body = "这条状态是你手动标记的，不会伪装成平台回执。",
            confirm = "确认",
            color = Forest,
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = SurfaceCream,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall, color = Ink) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = InkMuted) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = confirmColor, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("先等等", color = InkMuted)
            }
        },
    )
}

private data class StatusCopy(val title: String, val body: String, val confirm: String, val color: Color)
