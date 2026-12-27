package com.zhigeng.app.domain

import com.zhigeng.app.model.ChangeKind
import com.zhigeng.app.model.ChangeProposal
import com.zhigeng.app.model.Notice
import com.zhigeng.app.model.Task
import java.util.UUID

/** 把“原文提取出的变化”包装成给用户核对的提案；这里不修改任务。 */
object ProposalFactory {
    fun build(task: Task, notice: Notice, parsed: ParsedChange, createdAt: Long = notice.createdAt): ChangeProposal {
        val title = when (parsed.kind) {
            ChangeKind.DEADLINE_CHANGED -> when {
                task.dueAt == null || parsed.newDueAt == null -> "截止时间确定"
                parsed.newDueAt > task.dueAt -> "截止时间顺延"
                parsed.newDueAt < task.dueAt -> "截止时间提前"
                else -> "截止时间确认"
            }
            ChangeKind.DEADLINE_TBD -> "截止时间待定"
            ChangeKind.CANCELLED -> "任务取消"
            ChangeKind.REQUIREMENT_CHANGED -> "提交要求更新"
        }
        val newLabel = when (parsed.kind) {
            ChangeKind.REQUIREMENT_CHANGED -> parsed.proposedRequirement ?: parsed.newLabel
            else -> parsed.newLabel
        }
        return ChangeProposal(
            id = "P_${UUID.randomUUID()}",
            taskId = task.id,
            noticeId = notice.id,
            kind = parsed.kind,
            title = title,
            oldLabel = oldLabel(task, parsed.kind),
            newLabel = newLabel,
            proposedDueAt = parsed.newDueAt.takeIf { parsed.kind == ChangeKind.DEADLINE_CHANGED },
            proposedStatus = parsed.proposedStatus.takeIf { parsed.kind == ChangeKind.CANCELLED },
            proposedRequirement = parsed.proposedRequirement.takeIf { parsed.kind == ChangeKind.REQUIREMENT_CHANGED },
            evidenceQuote = parsed.evidenceQuote,
            sourceLabel = notice.sourceLabel,
            receivedAt = notice.receivedAt,
            createdAt = createdAt,
        )
    }

    fun oldLabel(task: Task, kind: ChangeKind): String = when (kind) {
        ChangeKind.DEADLINE_CHANGED, ChangeKind.DEADLINE_TBD ->
            Formats.dueLabel(task.dueAt, Formats.local(task.updatedAt).year)
        ChangeKind.CANCELLED -> "当前：${task.status.label}，仍需提交"
        ChangeKind.REQUIREMENT_CHANGED -> task.requirement.ifBlank { "未填写提交要求" }
    }
}
