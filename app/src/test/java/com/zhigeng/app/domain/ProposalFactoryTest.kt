package com.zhigeng.app.domain

import com.zhigeng.app.model.ChangeKind
import com.zhigeng.app.model.ChangeProposal
import com.zhigeng.app.model.Notice
import com.zhigeng.app.model.ProposalStatus
import com.zhigeng.app.model.Task
import com.zhigeng.app.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ProposalFactoryTest {
    private val zone: ZoneId = ZoneId.systemDefault()
    private val now: Long = LocalDateTime.of(2026, 12, 27, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val later: Long = LocalDateTime.of(2026, 12, 30, 18, 0).atZone(zone).toInstant().toEpochMilli()
    private val earlier: Long = LocalDateTime.of(2026, 12, 28, 18, 0).atZone(zone).toInstant().toEpochMilli()

    private fun task(
        dueAt: Long? = later,
        requirement: String = "提交报告 PDF",
        status: TaskStatus = TaskStatus.NOT_STARTED,
    ) = Task(
        id = "task",
        title = "实验报告",
        course = "软件工程",
        dueAt = dueAt,
        requirement = requirement,
        status = status,
        createdAt = now,
        updatedAt = now,
    )

    private fun notice(body: String) = Notice(
        id = "notice",
        taskId = "task",
        sourceLabel = "课程群",
        body = body,
        receivedAt = now,
        createdAt = now,
    )

    private fun build(
        task: Task = task(),
        parsed: ParsedChange,
        body: String = "通知原文",
    ): ChangeProposal = ProposalFactory.build(task, notice(body), parsed, createdAt = now)

    @Test
    fun `later deadline is titled postponed and never mutates the source task`() {
        val task = task(dueAt = earlier)
        val parsed = ParsedChange(
            kind = ChangeKind.DEADLINE_CHANGED,
            newDueAt = later,
            newLabel = "12月30日 18:00",
            evidenceQuote = "顺延至12月30日18:00",
        )

        val proposal = build(task, parsed)

        assertEquals("截止时间顺延", proposal.title)
        assertEquals(earlier, task.dueAt)
        assertEquals(later, proposal.proposedDueAt)
        assertEquals(ProposalStatus.PENDING, proposal.status)
        assertEquals("课程群", proposal.sourceLabel)
        assertEquals(now, proposal.createdAt)
        assertEquals(parsed.evidenceQuote, proposal.evidenceQuote)
    }

    @Test
    fun `earlier deadline is titled advanced and unknown original deadline is titled confirmed`() {
        val advanced = build(
            task = task(dueAt = later),
            parsed = ParsedChange(
                kind = ChangeKind.DEADLINE_CHANGED,
                newDueAt = earlier,
                newLabel = "12月28日 18:00",
                evidenceQuote = "提前至12月28日18:00",
            ),
        )
        val nowKnown = build(
            task = task(dueAt = null),
            parsed = ParsedChange(
                kind = ChangeKind.DEADLINE_CHANGED,
                newDueAt = later,
                newLabel = "12月30日 18:00",
                evidenceQuote = "改为12月30日18:00",
            ),
        )

        assertEquals("截止时间提前", advanced.title)
        assertEquals("截止时间确定", nowKnown.title)
    }

    @Test
    fun `deadline to be announced clears due date only through the proposal field`() {
        val parsed = ParsedChange(
            kind = ChangeKind.DEADLINE_TBD,
            newDueAt = null,
            newLabel = "截止时间待定（以新通知为准）",
            evidenceQuote = "截止时间待定",
        )

        val proposal = build(parsed = parsed)

        assertEquals("截止时间待定", proposal.title)
        assertNull(proposal.proposedDueAt)
        assertNull(proposal.proposedStatus)
        assertNull(proposal.proposedRequirement)
    }

    @Test
    fun `cancellation carries cancelled as proposed status`() {
        val parsed = ParsedChange(
            kind = ChangeKind.CANCELLED,
            proposedStatus = TaskStatus.CANCELLED,
            newLabel = "任务取消，不再需要提交",
            evidenceQuote = "本周作业取消",
        )

        val proposal = build(parsed = parsed)

        assertEquals("任务取消", proposal.title)
        assertEquals(TaskStatus.CANCELLED, proposal.proposedStatus)
        assertTrue(proposal.oldLabel.contains("仍需提交"))
    }

    @Test
    fun `requirement proposal carries its own target and preserves the old requirement snapshot`() {
        val task = task(requirement = "只需 PDF")
        val parsed = ParsedChange(
            kind = ChangeKind.REQUIREMENT_CHANGED,
            proposedRequirement = "新增源代码压缩包",
            newLabel = "提交要求以这条通知为准",
            evidenceQuote = "新增源代码压缩包",
        )

        val proposal = build(task, parsed)

        assertEquals("提交要求更新", proposal.title)
        assertEquals("只需 PDF", proposal.oldLabel)
        assertEquals("新增源代码压缩包", proposal.newLabel)
        assertEquals("新增源代码压缩包", proposal.proposedRequirement)
        assertNull(proposal.proposedDueAt)
        assertNull(proposal.proposedStatus)
    }

    @Test
    fun `every demo-like change serializes independent proposals`() {
        val first = build(parsed = ParsedChange(ChangeKind.DEADLINE_TBD, newLabel = "待定", evidenceQuote = "待定"))
        val second = build(parsed = ParsedChange(ChangeKind.DEADLINE_TBD, newLabel = "待定", evidenceQuote = "待定"))

        assertNotNull(first.id)
        assertNotNull(second.id)
        assertTrue(first.id != second.id)
    }
}
