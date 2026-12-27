package com.zhigeng.app.domain

import com.zhigeng.app.model.ChangeProposal
import com.zhigeng.app.model.ProposalStatus

/**
 * 纯函数的一致性规则：只比较“仍待确认”的提案。
 * 相同任务、相同字段、不同目标值 -> 全部标成冲突；完全相同的重复说法不算冲突。
 */
object ChangeRules {
    fun targetKey(proposal: ChangeProposal): String = when (proposal.kind.field) {
        com.zhigeng.app.model.ChangeField.DEADLINE ->
            "due:${proposal.proposedDueAt?.toString() ?: "TBD"}"
        com.zhigeng.app.model.ChangeField.STATUS ->
            "status:${proposal.proposedStatus?.name ?: "UNCHANGED"}"
        com.zhigeng.app.model.ChangeField.REQUIREMENT ->
            "req:${proposal.proposedRequirement.orEmpty().trim()}"
    }

    fun conflictIds(proposals: List<ChangeProposal>): Set<String> {
        val pending = proposals.filter { it.status == ProposalStatus.PENDING }
        val result = mutableSetOf<String>()
        pending.groupBy { it.taskId to it.kind.field }.values.forEach { group ->
            if (group.map(::targetKey).distinct().size > 1) {
                result += group.map { it.id }
            }
        }
        return result
    }

    fun conflictingKinds(proposals: List<ChangeProposal>, taskId: String): Set<com.zhigeng.app.model.ChangeField> {
        val conflicts = conflictIds(proposals)
        return proposals.filter { it.id in conflicts && it.taskId == taskId }.map { it.kind.field }.toSet()
    }
}
