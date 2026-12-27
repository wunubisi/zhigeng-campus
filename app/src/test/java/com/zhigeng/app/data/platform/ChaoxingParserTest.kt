package com.zhigeng.app.data.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChaoxingParserTest {
    private val now = shMillis("2026-12-27T12:00:00+08:00")

    @Test
    fun `work list reads status course remaining time and stable task ids`() {
        val page = ChaoxingParser.parseWorkPage(
            workPageHtml(
                listOf(
                    workItemHtml(
                        title = "期中论文",
                        status = "未提交",
                        course = "软件工程",
                        remaining = "2天6小时",
                        taskRefId = "57948059",
                    ),
                    workItemHtml(
                        title = "已交报告",
                        status = "待批阅",
                        course = "软件工程",
                        remaining = "",
                        taskRefId = "57948060",
                    ),
                ),
            ),
        )

        assertTrue(page.complete)
        assertTrue(page.warnings.isEmpty())
        assertEquals(2, page.items.size)
        val first = page.items[0]
        assertEquals("期中论文", first.title)
        assertEquals("软件工程", first.courseName)
        assertEquals("266525113", first.courseId)
        assertEquals("57948059", first.taskRefId)
        assertFalse(first.submitted!!)
        assertTrue(first.hasRemaining)
        assertEquals(54 * 60 * 60 * 1000L, first.remainingMillis)
        assertEquals(false, first.endedIcon)
        assertEquals("chaoxing:266525113:57948059", first.dedupKey)
        assertTrue(page.items[1].submitted!!)
        assertEquals("chaoxing:266525113:57948060", page.items[1].dedupKey)
    }

    @Test
    fun `empty work list is complete while a next page or missing marker is not`() {
        val empty = ChaoxingParser.parseWorkPage(workPageHtml())
        assertTrue(empty.items.isEmpty())
        assertTrue(empty.complete)
        assertTrue(empty.warnings.isEmpty())

        val more = ChaoxingParser.parseWorkPage(workPageHtml(listOf(workItemHtml("还有作业")), haveMore = "1"))
        assertFalse(more.complete)
        assertTrue(more.warnings.any { it.contains("下一页") })

        val noMarker = ChaoxingParser.parseWorkPage(workPageHtml(listOf(workItemHtml("有作业")), haveMore = null))
        assertFalse(noMarker.complete)
        assertTrue(noMarker.warnings.any { it.contains("缺少分页标记") })
    }

    @Test
    fun `malformed work marker and unknown status are surfaced without inventing a result`() {
        val malformed = ChaoxingParser.parseWorkPage(
            """<html><script>var haveMore = "0"; function goTask(obj){}</script><li onclick="goTask(this);" data="x">未闭合""",
        )
        assertTrue(malformed.items.isEmpty())
        assertFalse(malformed.complete)
        assertTrue(malformed.warnings.any { it.contains("结构可能已变化") })

        val unknown = ChaoxingParser.parseWorkPage(
            workPageHtml(listOf(workItemHtml("待核实作业", status = "审核中"))),
        )
        assertTrue(unknown.complete)
        val item = unknown.items.single()
        assertEquals("审核中", item.statusRaw)
        assertNull(item.submitted)
        assertTrue(unknown.warnings.any { it.contains("审核中") && it.contains("无法识别") })
    }

    @Test
    fun `work titles containing status words and apostrophes stay intact`() {
        val page = ChaoxingParser.parseWorkPage(
            workPageHtml(
                listOf(
                    workItemHtml(
                        title = "Baron's 作业状态说明",
                        status = "待批阅",
                        course = "英语写作",
                        remaining = "55分钟",
                    ),
                ),
            ),
        )
        val item = page.items.single()
        assertEquals("Baron's 作业状态说明", item.title)
        assertEquals("待批阅", item.statusRaw)
        assertTrue(item.submitted!!)
        assertEquals("英语写作", item.courseName)
        assertEquals(55 * 60 * 1000L, item.remainingMillis)
    }

    @Test
    fun `remaining time gives a deadline and a close detail timestamp wins`() {
        val item = ChaoxingParser.parseWorkPage(workPageHtml(listOf(workItemHtml("距离作业", remaining = "3小时")))).items.single()
        val estimate = ChaoxingParser.resolveWorkDeadline(item, null, now)
        assertEquals(shMillis("2026-12-27T15:00:00+08:00"), estimate.dueAt)
        assertNull(estimate.warning)

        val closeDetail = ChaoxingParser.parseDetailDeadline("""<span aria-label="截止时间2026年12月27日15时02分"></span>""")
        val exact = ChaoxingParser.resolveWorkDeadline(item, closeDetail, now)
        assertEquals(shMillis("2026-12-27T15:02:00+08:00"), exact.dueAt)
        assertNull(exact.warning)

        val farDetail = ChaoxingParser.DetailDeadline(2026, 12, 27, 16, 30)
        val keepEstimate = ChaoxingParser.resolveWorkDeadline(item, farDetail, now)
        assertEquals(shMillis("2026-12-27T15:00:00+08:00"), keepEstimate.dueAt)
        assertTrue(keepEstimate.warning.orEmpty().contains("不一致"))
    }

    @Test
    fun `yearless deadline uses previous year when date is still ahead and current year otherwise`() {
        val earlyNovember = shMillis("2026-11-05T12:00:00+08:00")
        val item = ChaoxingParser.parseWorkPage(workPageHtml(listOf(workItemHtml("已过期作业")))).items.single()
        val detail = ChaoxingParser.parseDetailDeadline("""<span aria-label="截止时间12月20日23时55分"></span>""")
        val resolved = ChaoxingParser.resolveWorkDeadline(item, detail, earlyNovember)
        assertEquals(shMillis("2025-12-20T23:55:00+08:00"), resolved.dueAt)
        assertNull(resolved.warning)

        val earlierInDecember = ChaoxingParser.parseDetailDeadline("""<span aria-label="截止时间12月20日23时55分"></span>""")
        assertEquals(
            shMillis("2026-12-20T23:55:00+08:00"),
            ChaoxingParser.resolveWorkDeadline(item, earlierInDecember, now).dueAt,
        )
    }

    @Test
    fun `explicit cross-year detail keeps its year and seconds`() {
        val parsed = ChaoxingParser.parseDetailDeadline(
            """<span aria-label="截止时间2027年01月02日23时55分50秒"></span><h4>截止时间：2027-01-02 23:55</h4>""",
        )
        assertNotNull(parsed)
        assertEquals(2027, parsed!!.year)
        assertEquals(50, parsed.second)
        val item = ChaoxingParser.parseWorkPage(workPageHtml(listOf(workItemHtml("跨年作业")))).items.single()
        assertEquals(
            shMillis("2027-01-02T23:55:50+08:00"),
            ChaoxingParser.resolveWorkDeadline(item, parsed, now).dueAt,
        )

        val h4Only = ChaoxingParser.parseDetailDeadline("<h4>截止时间：09-25 22:55</h4>")
        assertEquals(ChaoxingParser.DetailDeadline(null, 9, 25, 22, 55), h4Only)
    }

    @Test
    fun `exam rows decode hidden exam id and map states scores and times`() {
        val page = ChaoxingParser.parseExamPage(
            examPageHtml(
                listOf(
                    examRowHtml("期末考试", answerStatus = "未交", score = "---"),
                    examRowHtml("补考", link = hiddenExamLink("992", "266525114"), answerStatus = "待批阅", score = "85.0"),
                ),
            ),
        )
        assertTrue(page.recognized)
        assertTrue(page.complete)
        assertEquals(2, page.expectedTotal)
        assertEquals(12, page.pageSize)
        assertTrue(page.warnings.isEmpty())
        val first = page.items[0]
        assertEquals("991", first.examId)
        assertEquals("266525113", first.courseId)
        assertEquals("期末考试", first.title)
        assertEquals("2026-12-07 19:49 至 2026-12-27 23:49", first.timeRaw)
        assertEquals(shMillis("2026-12-07T19:49:00+08:00"), first.startAt)
        assertEquals(shMillis("2026-12-27T23:49:00+08:00"), first.endAt)
        assertEquals(10, first.durationMinutes)
        assertEquals("进行中", first.examStatus)
        assertFalse(first.submitted!!)
        assertEquals("---", first.scoreRaw)
        assertEquals("闭卷", first.mode)
        assertTrue(first.detailUrl.startsWith("https://mooc1-api.chaoxing.com/exam-ans/exam/test/"))

        val assignment = with(ChaoxingParser) { first.toAssignment("软件工程") }
        assertEquals("【考试】期末考试", assignment.title)
        assertEquals("软件工程", assignment.course)
        assertEquals(first.endAt, assignment.dueAt)
        assertEquals(false, assignment.submitted)
        assertTrue(assignment.requirement.contains("考试时长：10 分钟"))
        assertFalse(assignment.requirement.contains("成绩："))
        assertEquals(first.detailUrl, assignment.sourceUrl)

        val second = page.items[1]
        assertEquals("992", second.examId)
        assertEquals("266525114", second.courseId)
        assertTrue(second.submitted!!)
        assertEquals("85.0", second.scoreRaw)
        val secondAssignment = with(ChaoxingParser) { second.toAssignment("") }
        assertEquals("课程 266525114", secondAssignment.course)
        assertTrue(secondAssignment.requirement.contains("成绩：85.0"))
        assertTrue(secondAssignment.requirement.contains("作答状态：待批阅"))
    }

    @Test
    fun `unknown exam time and status only warn and never mark submitted by default`() {
        val page = ChaoxingParser.parseExamPage(
            examPageHtml(
                listOf(
                    examRowHtml("时间待定考试", time = "时间待定", answerStatus = "奇怪的平台状态"),
                ),
            ),
        )
        assertTrue(page.recognized)
        assertTrue(page.complete)
        val item = page.items.single()
        assertNull(item.submitted)
        assertNull(item.startAt)
        assertNull(item.endAt)
        assertTrue(page.warnings.any { it.contains("时间无法解析") })
        assertTrue(page.warnings.any { it.contains("作答状态") && it.contains("无法识别") })
    }

    @Test
    fun `missing pagination and damaged exam rows make the page incomplete`() {
        val noPagination = ChaoxingParser.parseExamPage(
            examPageHtml(listOf(examRowHtml("考试一")), pagination = false),
        )
        assertTrue(noPagination.recognized)
        assertFalse(noPagination.complete)
        assertTrue(noPagination.warnings.any { it.contains("缺少分页信息") })

        val damaged = ChaoxingParser.parseExamPage(
            examPageHtml(listOf(examRowHtml("坏行", cells = 3), examRowHtml("好行")), total = 2),
        )
        assertFalse(damaged.complete)
        assertEquals(1, damaged.items.size)
        assertTrue(damaged.warnings.any { it.contains("缺少必要列") })

        val unrecognized = ChaoxingParser.parseExamPage("<html><body>请登录</body></html>")
        assertFalse(unrecognized.recognized)
        assertFalse(unrecognized.complete)
        assertTrue(unrecognized.items.isEmpty())
    }
}
