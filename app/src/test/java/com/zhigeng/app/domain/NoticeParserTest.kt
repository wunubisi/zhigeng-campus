package com.zhigeng.app.domain

import com.zhigeng.app.model.ChangeKind
import com.zhigeng.app.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class NoticeParserTest {
    private val parser = NoticeParser()
    private val zone: ZoneId = ZoneId.systemDefault()

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private val received = at(2026, 12, 27, 10, 0)

    private fun parse(raw: String, receivedAt: Long = received): ParsedChange? =
        parser.parse(raw, receivedAt)

    @Test
    fun `reschedule takes the last date and keeps an exact evidence quote`() {
        val raw = "因机房检修，迭代二报告截止时间由12月28日18:00顺延至12月30日18:00。请按新时间提交。"

        val change = requireNotNull(parse(raw))

        assertEquals(ChangeKind.DEADLINE_CHANGED, change.kind)
        assertEquals(at(2026, 12, 30, 18, 0), change.newDueAt)
        assertEquals("12月30日 18:00", change.newLabel)
        assertEquals("因机房检修，迭代二报告截止时间由12月28日18:00顺延至12月30日18:00。", change.evidenceQuote)
        assertTrue(raw.contains(change.evidenceQuote))
    }

    @Test
    fun `a date without an hour is stored as end of day and labelled as a fallback`() {
        val raw = "实验报告提交截止时间调整为1月3日，请留意。"

        val change = requireNotNull(parse(raw))

        assertEquals(at(2027, 1, 3, 23, 59), change.newDueAt)
        assertEquals("2027年1月3日 23:59（原文未写时刻，按日末记录）", change.newLabel)
        assertTrue(raw.contains(change.evidenceQuote))
    }

    @Test
    fun `explicit year and afternoon clock are parsed precisely`() {
        val change = requireNotNull(parse("截止时间提前至2026年12月29日下午3点30分。"))

        assertEquals(ChangeKind.DEADLINE_CHANGED, change.kind)
        assertEquals(at(2026, 12, 29, 15, 30), change.newDueAt)
        assertEquals("12月29日 15:30", change.newLabel)
    }

    @Test
    fun `evening eight is twenty hours`() {
        val change = requireNotNull(parse("截止时间改为12月30号 晚上8点"))

        assertEquals(at(2026, 12, 30, 20, 0), change.newDueAt)
    }

    @Test
    fun `new year notice without a year rolls forward`() {
        val newYearsEve = at(2026, 12, 31, 9, 0)

        val change = requireNotNull(parse("提交截止时间改为1月2日18:00。", newYearsEve))

        assertEquals(at(2027, 1, 2, 18, 0), change.newDueAt)
        assertEquals("2027年1月2日 18:00", change.newLabel)
    }

    @Test
    fun `deadline to be announced is not turned into a fake date`() {
        val raw = "受天气影响，本次实验提交截止时间待定，请留意后续通知。"

        val change = requireNotNull(parse(raw))

        assertEquals(ChangeKind.DEADLINE_TBD, change.kind)
        assertNull(change.newDueAt)
        assertEquals("截止时间待定（以新通知为准）", change.newLabel)
        assertTrue(raw.contains(change.evidenceQuote))
    }

    @Test
    fun `whole task cancellation becomes a cancellation proposal`() {
        val raw = "本周线上单元测验取消，不计入平时分，无需提交。请相互转告。"

        val change = requireNotNull(parse(raw))

        assertEquals(ChangeKind.CANCELLED, change.kind)
        assertEquals(TaskStatus.CANCELLED, change.proposedStatus)
        assertEquals("任务取消，不再需要提交", change.newLabel)
        assertTrue(raw.contains(change.evidenceQuote))
    }

    @Test
    fun `switching an exam to online is a requirement change not a cancellation`() {
        val change = requireNotNull(parse("取消期末考试，改为线上测验。"))

        assertEquals(ChangeKind.REQUIREMENT_CHANGED, change.kind)
        assertNull(change.proposedStatus)
    }

    @Test
    fun `not counting toward the grade alone does not cancel the task`() {
        assertNull(parse("本次实验不计入总评成绩，但仍需提交实验报告。"))
    }

    @Test
    fun `a stable deadline does not hide an explicit requirement change`() {
        val raw = "提交格式改为PDF，截止时间仍为12月30日18:00。"

        val change = requireNotNull(parse(raw))

        assertEquals(ChangeKind.REQUIREMENT_CHANGED, change.kind)
        assertEquals(ChangeKind.REQUIREMENT_CHANGED, change.kind)
        assertTrue(raw.contains(change.evidenceQuote))
    }

    @Test
    fun `extra deliverables are extracted as a requirement change with the full sentence as evidence`() {
        val raw = "提交要求更新：除PDF外，新增源代码压缩包与演示视频。"

        val change = requireNotNull(parse(raw))

        assertEquals(ChangeKind.REQUIREMENT_CHANGED, change.kind)
        assertEquals(raw, change.proposedRequirement)
        assertEquals(raw, change.evidenceQuote)
    }

    @Test
    fun `plain reminders and attachments are ignored`() {
        assertNull(parse("请同学们相互转告，按时完成。"))
        assertNull(parse("考试安排见附件，请自行查看。"))
        assertNull(parse("   "))
    }

    @Test
    fun `impossible calendar dates are ignored rather than normalized`() {
        assertNull(parse("截止时间改为2月30日。"))
    }

    @Test
    fun `a reminder that restates the original deadline still carries its own quote`() {
        val raw = "接任课教师确认：实验三截止时间仍为12月28日18:00，此前延期通知作废。"

        val change = requireNotNull(parse(raw))

        assertEquals(ChangeKind.DEADLINE_CHANGED, change.kind)
        assertEquals(at(2026, 12, 28, 18, 0), change.newDueAt)
        assertNotNull(change.evidenceQuote)
        assertTrue(raw.contains(change.evidenceQuote))
    }
}
