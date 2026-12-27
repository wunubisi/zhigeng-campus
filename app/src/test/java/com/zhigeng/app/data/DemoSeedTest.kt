package com.zhigeng.app.data

import com.zhigeng.app.domain.ChangeRules
import com.zhigeng.app.domain.NoticeParser
import com.zhigeng.app.model.ChangeKind
import com.zhigeng.app.model.ProposalStatus
import com.zhigeng.app.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DemoSeedTest {
    private val now = LocalDateTime.of(2026, 12, 27, 10, 0)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val state = DemoSeed.build(NoticeParser(), now)

    @Test
    fun `demo provides six dated tasks four pending claims and a real same-field conflict`() {
        assertEquals(6, state.tasks.size)
        assertEquals(4, state.proposals.size)
        assertTrue(state.proposals.all { it.status == ProposalStatus.PENDING })
        assertEquals(setOf("demo_net"), state.tasks.filter { task ->
            ChangeRules.conflictIds(state.proposals).any { id ->
                state.proposals.first { it.id == id }.taskId == task.id
            }
        }.map { it.id }.toSet())
        assertEquals(2, state.proposals.count { it.taskId == "demo_net" })
        assertTrue(state.tasks.all { it.dueAt != null })
    }

    @Test
    fun `demo demonstrates deadline and cancellation proposals, while keeping grading-only changes out`() {
        assertEquals(
            setOf(
                ChangeKind.DEADLINE_CHANGED,
                ChangeKind.CANCELLED,
            ),
            state.proposals.map { it.kind }.toSet(),
        )
        assertTrue(state.tasks.any { it.status == TaskStatus.SUBMITTED_PENDING })
        assertTrue(state.proposals.none { it.kind == ChangeKind.REQUIREMENT_CHANGED })
    }

    @Test
    fun `demo has a submitted-but-not-verified task as a separate state`() {
        val submitted = state.tasks.first { it.id == "demo_ds" }
        assertEquals(TaskStatus.SUBMITTED_PENDING, submitted.status)
        assertTrue(state.tasks.any { it.status == TaskStatus.DONE })
        assertFalse(state.proposals.any { it.taskId == submitted.id })
    }

    @Test
    fun `every demo evidence quote is verbatim in its saved notice`() {
        val notices = state.notices.associateBy { it.id }
        state.proposals.forEach { proposal ->
            val body = notices.getValue(proposal.noticeId).body
            assertTrue(
                "引文应是原文的子串：${proposal.evidenceQuote}",
                body.contains(proposal.evidenceQuote),
            )
        }
        assertTrue(state.notices.all { it.body.contains("演示") })
    }
}
