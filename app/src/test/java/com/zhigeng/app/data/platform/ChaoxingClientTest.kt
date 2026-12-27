package com.zhigeng.app.data.platform

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

private data class RecordedRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String>,
    val body: String?,
)

private class FakeTransport(
    private val respond: (RecordedRequest) -> HttpResult,
) : HttpTransport {
    val requests = mutableListOf<RecordedRequest>()

    override suspend fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): HttpResult {
        val request = RecordedRequest(method, url, headers, body)
        requests += request
        return respond(request)
    }
}

class ChaoxingClientTest {
    private val now = shMillis("2026-12-27T12:00:00+08:00")
    private val detailUrl =
        "https://mooc1-api.chaoxing.com/mooc-ans/android/mtaskmsgspecial?taskrefId=57948059&courseId=266525113&enc_task=abc"

    @Test
    fun `fetch follows details rotates cookies and merges homework and exams`() = runBlocking {
        val transport = FakeTransport { request ->
            when {
                request.url.contains("/mycourse/backclazzdata") ->
                    HttpResult(200, coursesJson(), listOf("route=course-route; Path=/"))
                request.url.contains("/work/stu-work") ->
                    HttpResult(
                        200,
                        workPageHtml(listOf(workItemHtml("期中论文"))),
                        listOf("wc=1; Path=/"),
                    )
                request.url == detailUrl ->
                    HttpResult(
                        302,
                        "",
                        listOf("route=detail-route; Path=/"),
                        location = "/mooc-ans/final-page",
                    )
                request.url.endsWith("/mooc-ans/final-page") -> HttpResult(
                    200,
                    """<span aria-label="截止时间2026年12月30日23时55分"></span>""",
                    listOf("cx_new=rotated; Path=/"),
                )
                request.url.contains("/exam-ans/") && request.method == "POST" -> HttpResult(
                    200,
                    examPageHtml(
                        listOf(examRowHtml("期末考试", answerStatus = "未交")),
                        total = 1,
                    ),
                    listOf("exam_cookie=1; Path=/"),
                )
                else -> error("unexpected request ${request.method} ${request.url}")
            }
        }

        val result = ChaoxingClient(transport).fetch("route=initial; uf=abc", now)

        assertEquals(2, result.assignments.size)
        val homework = result.assignments.single { it.title == "期中论文" }
        assertEquals("软件工程", homework.course)
        assertEquals(shMillis("2026-12-30T23:55:00+08:00"), homework.dueAt)
        assertFalse(homework.submitted!!)
        assertEquals("", homework.requirement)
        assertEquals(detailUrl, homework.sourceUrl)
        assertEquals("chaoxing:266525113:57948059", homework.dedupKey)

        val exam = result.assignments.single { it.title == "【考试】期末考试" }
        assertEquals("软件工程", exam.course)
        assertEquals(shMillis("2026-12-27T23:49:00+08:00"), exam.dueAt)
        assertFalse(exam.submitted!!)
        assertTrue(exam.requirement.contains("考试时间：2026-12-07 19:49 至 2026-12-27 23:49"))
        assertTrue(exam.requirement.contains("考试时长：10 分钟"))
        assertTrue(exam.requirement.contains("考试方式：闭卷"))
        assertFalse(exam.requirement.contains("作答状态"))
        assertFalse(exam.requirement.contains("成绩"))
        assertNull(result.warning)

        val workRequest = transport.requests.single { it.url.contains("/work/stu-work") }
        assertTrue(workRequest.headers.getValue("Cookie").contains("route=course-route"))
        // wc=1 是作业列表这次响应才下发的，下一次详情请求才应携带。
        val finalDetailRequest = transport.requests.single { it.url.endsWith("/mooc-ans/final-page") }
        assertTrue(finalDetailRequest.headers.getValue("Cookie").contains("route=detail-route"))
        assertTrue(finalDetailRequest.headers.getValue("Cookie").contains("wc=1"))

        val examRequest = transport.requests.single { it.url.contains("/exam-ans/") }
        assertEquals("POST", examRequest.method)
        assertEquals("application/x-www-form-urlencoded", examRequest.headers["Content-Type"])
        assertTrue(examRequest.body.orEmpty().contains("status=-1"))
        assertTrue(examRequest.body.orEmpty().contains("start=0"))
        assertTrue(examRequest.headers.getValue("Cookie").contains("route=detail-route"))
        assertTrue(examRequest.headers.getValue("Cookie").contains("cx_new=rotated"))

        val refreshed = result.refreshedCookie.orEmpty()
        assertTrue(refreshed.contains("cx_new=rotated"))
        assertTrue(refreshed.contains("route=detail-route"))
        assertTrue(refreshed.contains("exam_cookie=1"))
        assertTrue(transport.requests.all { it.headers["User-Agent"].orEmpty().contains("Chrome/141.0.0.0") })
    }

    @Test
    fun `fetch keeps only unfinished upcoming chaoxing items and pending exams`() = runBlocking {
        val detailPrefix = "https://mooc1-api.chaoxing.com/mooc-ans/android/mtaskmsgspecial"
        val transport = FakeTransport { request ->
            when {
                request.url.contains("/mycourse/backclazzdata") -> HttpResult(200, coursesJson(), emptyList())
                request.url.contains("/work/stu-work") -> HttpResult(
                    200,
                    workPageHtml(
                        listOf(
                            workItemHtml("已批阅旧作业", status = "待批阅", taskRefId = "111"),
                            workItemHtml("五个月以前的作业", taskRefId = "222"),
                            workItemHtml("近期待交作业", taskRefId = "333"),
                            workItemHtml("已过期作业", taskRefId = "444"),
                            workItemHtml("五个月以后的作业", taskRefId = "555"),
                        ),
                    ),
                    emptyList(),
                )
                request.url.startsWith(detailPrefix) && request.url.contains("taskrefId=222") ->
                    HttpResult(200, """<span aria-label="截止时间2026年07月01日23时55分"></span>""", emptyList())
                request.url.startsWith(detailPrefix) && request.url.contains("taskrefId=333") ->
                    HttpResult(200, """<span aria-label="截止时间2026年12月30日23时55分"></span>""", emptyList())
                request.url.startsWith(detailPrefix) && request.url.contains("taskrefId=444") ->
                    HttpResult(200, """<span aria-label="截止时间2026年12月20日23时55分"></span>""", emptyList())
                request.url.startsWith(detailPrefix) && request.url.contains("taskrefId=555") ->
                    HttpResult(200, """<span aria-label="截止时间2027年06月15日23时55分"></span>""", emptyList())
                request.url.startsWith(detailPrefix) ->
                    error("已完成作业不应再请求详情 ${request.url}")
                request.url.contains("/exam-ans/") && request.method == "POST" -> HttpResult(
                    200,
                    examPageHtml(
                        listOf(
                            examRowHtml(
                                "仍可参加的考试",
                                link = hiddenExamLink("801", "266525113"),
                                time = "2026-12-01 09:00 至 2026-12-31 23:59",
                            ),
                            examRowHtml(
                                "已结束的旧考试",
                                link = hiddenExamLink("802", "266525113"),
                                time = "2026-06-01 09:00 至 2026-06-02 23:59",
                            ),
                            examRowHtml(
                                "已交的待批阅考试",
                                link = hiddenExamLink("803", "266525113"),
                                answerStatus = "待批阅",
                            ),
                        ),
                        total = 3,
                    ),
                    emptyList(),
                )
                else -> error("unexpected request ${request.method} ${request.url}")
            }
        }

        val result = ChaoxingClient(transport).fetch("route=initial; uf=abc", now)

        assertEquals(listOf("近期待交作业", "【考试】仍可参加的考试"), result.assignments.map { it.title })
        assertTrue(
            result.assignments.none {
                it.title.contains("已批阅") || it.title.contains("旧") ||
                    it.title.contains("已过期") || it.title.contains("以后")
            },
        )
        assertTrue(transport.requests.none { it.url.contains("taskrefId=111") })
        assertFalse(result.assignments.single { it.title.startsWith("【考试】") }.submitted!!)
    }

    @Test
    fun `course list result zero is an authentication failure not an empty sync`() {
        val transport = FakeTransport {
            HttpResult(200, """{"result":0,"msg":"会话已过期"}""", emptyList())
        }
        try {
            runBlocking { ChaoxingClient(transport).fetch("route=stale", now) }
            fail("expected PlatformAuthException")
        } catch (e: PlatformAuthException) {
            assertTrue(e.message.orEmpty().contains("会话已过期"))
        }
    }

    @Test
    fun `login redirect during detail fetch stops the sync as expired`() {
        val transport = FakeTransport { request ->
            when {
                request.url.contains("/mycourse/backclazzdata") -> HttpResult(200, coursesJson(), emptyList())
                request.url.contains("/work/stu-work") ->
                    HttpResult(200, workPageHtml(listOf(workItemHtml("需要登录的作业"))), emptyList())
                request.url == detailUrl -> HttpResult(
                    302,
                    "",
                    emptyList(),
                    location = "https://passport2.chaoxing.com/login?fid=",
                )
                else -> error("unexpected request ${request.url}")
            }
        }
        try {
            runBlocking { ChaoxingClient(transport).fetch("route=initial", now) }
            fail("expected PlatformAuthException")
        } catch (e: PlatformAuthException) {
            assertTrue(e.message.orEmpty().contains("重新连接"))
        }
    }

    @Test
    fun `exam failure keeps homework and reports a limited warning`() = runBlocking {
        val transport = FakeTransport { request ->
            when {
                request.url.contains("/mycourse/backclazzdata") -> HttpResult(200, coursesJson(), emptyList())
                request.url.contains("/work/stu-work") -> HttpResult(
                    200,
                    workPageHtml(listOf(workItemHtml("待交报告"))),
                    emptyList(),
                )
                request.url.startsWith("https://mooc1-api.chaoxing.com/mooc-ans/android/mtaskmsgspecial") ->
                    HttpResult(200, """<span aria-label="截止时间2026年12月30日23时55分"></span>""", emptyList())
                request.url.contains("/exam-ans/") -> HttpResult(500, "server error", emptyList())
                else -> error("unexpected request ${request.url}")
            }
        }

        val result = ChaoxingClient(transport).fetch("route=initial", now)
        assertEquals(1, result.assignments.size)
        assertEquals("待交报告", result.assignments.single().title)
        assertFalse(result.assignments.single().submitted!!)
        assertTrue(result.warning.orEmpty().contains("考试列表暂未读取"))
    }

    @Test
    fun `network failure is wrapped as a readable platform error`() {
        val transport = FakeTransport { throw IOException("no route to host") }
        try {
            runBlocking { ChaoxingClient(transport).fetch("route=initial", now) }
            fail("expected PlatformException")
        } catch (e: PlatformException) {
            assertFalse(e is PlatformAuthException)
            assertTrue(e.message.orEmpty().contains("网络连接失败"))
        }
    }

    @Test
    fun `cookie merge uses later values removes cleared names and ignores garbage`() {
        val merged = PlatformRules.mergeCookieHeaders(
            listOf(
                "route=a; uf=1; ignored",
                "route=b; empty=; JSESSIONID=xyz",
                "",
            ),
        )
        assertEquals("route=b; uf=1; JSESSIONID=xyz", merged)
        assertNotNull(merged)
    }
}
