package com.zhigeng.app.model

/** 任务当前状态。提交与完成分开，因为“我交了”和“平台已确认”不是同一件事。 */
enum class TaskStatus(val label: String) {
    NOT_STARTED("待开始"),
    IN_PROGRESS("进行中"),
    SUBMITTED_PENDING("已交 · 待确认"),
    DONE("已完成"),
    CANCELLED("已取消"),
}

/** 一条通知可以提出的变化类型。0.1 每条通知只提取一个主要变化。 */
enum class ChangeKind(val label: String, val field: ChangeField) {
    DEADLINE_CHANGED("截止时间变化", ChangeField.DEADLINE),
    DEADLINE_TBD("截止时间待定", ChangeField.DEADLINE),
    CANCELLED("任务取消", ChangeField.STATUS),
    REQUIREMENT_CHANGED("提交要求变化", ChangeField.REQUIREMENT),
}

enum class ChangeField { DEADLINE, STATUS, REQUIREMENT }

enum class ProposalStatus { PENDING, CONFIRMED, REJECTED, SUPERSEDED }

enum class EventType { TASK_CREATED, PROPOSAL_CONFIRMED, PROPOSAL_REJECTED, STATUS_CHANGED, UNDO_CONFIRM }

data class Task(
    val id: String,
    val title: String,
    val course: String,
    val dueAt: Long?,
    val requirement: String,
    val status: TaskStatus,
    val origin: String = "USER",
    val createdAt: Long,
    val updatedAt: Long,
)

/** 用户提供的通知原文。证据引文必须能在原文中找到。 */
data class Notice(
    val id: String,
    val taskId: String,
    val sourceLabel: String,
    val body: String,
    val receivedAt: Long,
    val createdAt: Long,
)

/**
 * 变更提案是“待核对的说法”，不是已经生效的任务状态。
 * oldLabel/newLabel 是给用户看的可读快照，原始依据永远留在 Notice 里。
 */
data class ChangeProposal(
    val id: String,
    val taskId: String,
    val noticeId: String,
    val kind: ChangeKind,
    val title: String,
    val oldLabel: String,
    val newLabel: String,
    val proposedDueAt: Long? = null,
    val proposedStatus: TaskStatus? = null,
    val proposedRequirement: String? = null,
    val evidenceQuote: String,
    val sourceLabel: String,
    val receivedAt: Long,
    val createdAt: Long,
    val status: ProposalStatus = ProposalStatus.PENDING,
)

/** 决策与状态变化留痕；payload 只用于撤回最近一次非冲突确认。 */
data class AuditEvent(
    val id: String,
    val taskId: String,
    val proposalId: String? = null,
    val type: EventType,
    val title: String,
    val detail: String,
    val createdAt: Long,
    val undone: Boolean = false,
    val payload: String? = null,
)

data class AppState(
    val tasks: List<Task> = emptyList(),
    val notices: List<Notice> = emptyList(),
    val proposals: List<ChangeProposal> = emptyList(),
    val events: List<AuditEvent> = emptyList(),
    val demoMode: Boolean = false,
)

sealed interface AddNoticeResult {
    data class Added(val proposal: ChangeProposal) : AddNoticeResult
    data class Ignored(val message: String) : AddNoticeResult
}
