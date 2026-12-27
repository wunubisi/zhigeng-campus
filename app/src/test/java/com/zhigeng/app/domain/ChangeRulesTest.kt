package com.zhigeng.app.domain

import com.zhigeng.app.model.ChangeField
import com.zhigeng.app.model.ChangeKind
import com.zhigeng.app.model.ChangeProposal
import com.zhigeng.app.model.ProposalStatus
import com.zhigeng.app.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangeRulesTest {
    private fun proposal(
        id: String,
        taskId: String = "task-1",
        kind: ChangeKind,
        dueAt: Long? = null,
        status: TaskStatus? = null,
        requirement: String? = null,
        state: ProposalStatus = ProposalStatus.PENDING,
    ) = ChangeProposal(
        id = id,
        taskId = taskId,
        noticeId = "notice-$id",
        kind = kind,
        title = kind.label,
        oldLabel = "old",
        newLabel = "new",
        proposedDueAt = dueAt,
        proposedStatus = status,
        proposedRequirement = requirement,
        evidenceQuote = "原句",
        sourceLabel = "测试群",
        receivedAt = 0L,
        createdAt = 0L,
        status = state,
    )

    @Test
    fun `same task same field different targets are all conflicting`() {
        val proposals = listOf(
            proposal("a", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 100L),
            proposal("b", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 200L),
            proposal("c", taskId = "task-2", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 300L),
        )

        assertEquals(setOf("a", "b"), ChangeRules.conflictIds(proposals))
        assertEquals(setOf(ChangeField.DEADLINE), ChangeRules.conflictingKinds(proposals, "task-1"))
        assertTrue(ChangeRules.conflictingKinds(proposals, "task-2").isEmpty())
    }

    @Test
    fun `identical pending duplicates are not a conflict`() {
        val proposals = listOf(
            proposal("a", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 100L),
            proposal("b", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 100L),
        )

        assertTrue(ChangeRules.conflictIds(proposals).isEmpty())
    }

    @Test
    fun `confirmed and rejected history does not conflict with a new pending target`() {
        val proposals = listOf(
            proposal("old", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 100L, state = ProposalStatus.CONFIRMED),
            proposal("rejected", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 200L, state = ProposalStatus.REJECTED),
            proposal("new", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 300L),
        )

        assertTrue(ChangeRules.conflictIds(proposals).isEmpty())
    }

    @Test
    fun `different fields on one task do not conflict`() {
        val proposals = listOf(
            proposal("due", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 100L),
            proposal("cancel", kind = ChangeKind.CANCELLED, status = TaskStatus.CANCELLED),
            proposal("req", kind = ChangeKind.REQUIREMENT_CHANGED, requirement = "加附件"),
        )

        assertTrue(ChangeRules.conflictIds(proposals).isEmpty())
    }

    @Test
    fun `concrete deadline conflicts with still-to-be-announced deadline`() {
        val proposals = listOf(
            proposal("date", kind = ChangeKind.DEADLINE_CHANGED, dueAt = 100L),
            proposal("tbd", kind = ChangeKind.DEADLINE_TBD),
        )

        assertEquals(setOf("date", "tbd"), ChangeRules.conflictIds(proposals))
        assertFalse("date" in ChangeRules.conflictIds(proposals.take(1)))
    }

    @Test
    fun `different requirement targets conflict and whitespace is ignored`() {
        val conflicting = listOf(
            proposal("pdf", kind = ChangeKind.REQUIREMENT_CHANGED, requirement = "提交 PDF"),
            proposal("docx", kind = ChangeKind.REQUIREMENT_CHANGED, requirement = "提交 DOCX"),
        )
        val duplicates = listOf(
            proposal("a", kind = ChangeKind.REQUIREMENT_CHANGED, requirement = " 提交 PDF "),
            proposal("b", kind = ChangeKind.REQUIREMENT_CHANGED, requirement = "提交 PDF"),
        )

        assertEquals(setOf("pdf", "docx"), ChangeRules.conflictIds(conflicting))
        assertTrue(ChangeRules.conflictIds(duplicates).isEmpty())
    }
}
