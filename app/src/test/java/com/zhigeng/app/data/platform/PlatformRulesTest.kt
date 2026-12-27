package com.zhigeng.app.data.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

class PlatformRulesTest {
    private fun millis(value: String): Long =
        OffsetDateTime.parse(value).toInstant().toEpochMilli()

    private fun unixSeconds(value: String): String =
        (millis(value) / 1000L).toString()

    private val now = millis("2026-12-27T12:00:00+08:00")

    @Test
    fun `semester follows the September to January academic boundary`() {
        assertEquals("2026秋", PlatformRules.currentSemesterKey(millis("2026-09-01T00:00:00+08:00")))
        assertEquals("2026秋", PlatformRules.currentSemesterKey(millis("2027-01-31T23:59:59+08:00")))
        assertEquals("2027春", PlatformRules.currentSemesterKey(millis("2027-02-01T00:00:00+08:00")))
        assertEquals("2027春", PlatformRules.currentSemesterKey(millis("2027-08-31T23:59:59+08:00")))
    }

    @Test
    fun `time parsers reject ambiguous or malformed platform values`() {
        assertEquals(
            millis("2026-10-01T08:30:00+08:00"),
            PlatformRules.parseOffsetDateTimeMillis("2026-10-01T08:30:00+08:00"),
        )
        assertNull(PlatformRules.parseOffsetDateTimeMillis("2026-10-01 08:30:00"))
        assertNull(PlatformRules.parseOffsetDateTimeMillis(""))

        assertEquals(1_790_000_000_000L, PlatformRules.parseMillisInsideThirteenDigits("1790000000000"))
        assertNull(PlatformRules.parseMillisInsideThirteenDigits("179000000000"))
        assertNull(PlatformRules.parseMillisInsideThirteenDigits("17900000000aa"))

        assertEquals(1_790_000_000_000L, PlatformRules.parseUnixSecondsMillis("1790000000"))
        assertNull(PlatformRules.parseUnixSecondsMillis("0"))
        assertNull(PlatformRules.parseUnixSecondsMillis("-1"))
        assertNull(PlatformRules.parseUnixSecondsMillis("17.9"))
    }

    @Test
    fun `academic year filter starts in September Shanghai time`() {
        assertEquals(
            millis("2026-09-01T00:00:00+08:00"),
            PlatformRules.academicYearStartMillis(now),
        )
        assertEquals(
            millis("2026-09-01T00:00:00+08:00"),
            PlatformRules.academicYearStartMillis(millis("2027-01-15T12:00:00+08:00")),
        )
        assertEquals(
            millis("2027-09-01T00:00:00+08:00"),
            PlatformRules.academicYearStartMillis(millis("2027-09-01T00:00:00+08:00")),
        )
        assertFalse(PlatformRules.isInCurrentAcademicYear(unixSeconds("2026-08-31T23:59:59+08:00"), now))
        assertTrue(PlatformRules.isInCurrentAcademicYear(unixSeconds("2026-10-01T08:00:00+08:00"), now))
        // 无时间戳时宁可保留，不能误删学生可能仍需处理的旧作文。
        assertTrue(PlatformRules.isInCurrentAcademicYear("", now))
    }

    @Test
    fun `upcoming five month filter keeps the boundary and unknown deadlines`() {
        assertEquals(
            millis("2027-05-27T12:00:00+08:00"),
            PlatformRules.upcomingMonthsEndMillis(now),
        )
        assertTrue(PlatformRules.isWithinUpcomingMonths(now, now))
        assertTrue(PlatformRules.isWithinUpcomingMonths(millis("2026-12-31T23:59:00+08:00"), now))
        assertTrue(PlatformRules.isWithinUpcomingMonths(millis("2027-05-27T12:00:00+08:00"), now))
        assertFalse(PlatformRules.isWithinUpcomingMonths(millis("2026-12-27T11:59:59+08:00"), now))
        assertFalse(PlatformRules.isWithinUpcomingMonths(millis("2027-05-27T12:00:01+08:00"), now))
        assertFalse(PlatformRules.isWithinUpcomingMonths(millis("2026-03-01T08:00:00+08:00"), now))
        // 平台没有给截止时间时宁可保留并交给用户处理，不能悄悄漏掉。
        assertTrue(PlatformRules.isWithinUpcomingMonths(null, now))
    }

    @Test
    fun `html stripping keeps readable text and decodes entities once`() {
        assertEquals(
            "写作要求： 不少于 300 字 & 不能抄袭 <草稿>",
            PlatformRules.stripHtml("<p>写作要求：</p><p>不少于&nbsp;300&nbsp;字 &amp; 不能抄袭 &lt;草稿&gt;</p>"),
        )
        assertEquals("", PlatformRules.stripHtml(""))
        // 只解一层实体，不能把用户原文里的字面 &amp; 再当成 HTML 解码一次。
        assertEquals("A &amp; B", PlatformRules.stripHtml("A &amp;amp; B"))
    }

    @Test
    fun `pending pigai request wins over a completed record with same id`() {
        val merged = mergePigai(
            pending = listOf(
                PigaiPending(
                    requestId = "101",
                    title = "  My   Essay ",
                    deadlineRaw = unixSeconds("2026-12-31T23:59:00+08:00"),
                    createRaw = unixSeconds("2026-12-01T08:00:00+08:00"),
                ),
            ),
            completed = listOf(
                PigaiCompleted(
                    essayId = "9001",
                    requestId = "101",
                    title = "旧标题",
                    submittedAtRaw = unixSeconds("2026-12-02T08:00:00+08:00"),
                    version = "1",
                    className = "大学英语",
                    deadlineRaw = unixSeconds("2026-12-31T23:59:00+08:00"),
                    createRaw = unixSeconds("2026-12-01T08:00:00+08:00"),
                ),
            ),
            nowMillis = now,
        )

        assertEquals(1, merged.size)
        assertFalse(merged.single().submitted)
        assertEquals("My Essay", merged.single().title)
        assertEquals("大学英语", merged.single().className)
        assertEquals(millis("2026-12-31T23:59:00+08:00"), merged.single().dueAt)
        assertEquals("https://www.pigai.org/index.php?c=v2&a=write&rid=101", merged.single().sourceUrl)
    }

    @Test
    fun `completed pigai uses newest submission then version and hides old years`() {
        fun done(id: String, request: String, essay: String, submitted: String, version: String, create: String) =
            PigaiCompleted(
                essayId = essay,
                requestId = request,
                title = "作文 $request",
                submittedAtRaw = submitted,
                version = version,
                className = "英语",
                deadlineRaw = "",
                createRaw = create,
            )

        val merged = mergePigai(
            pending = emptyList(),
            completed = listOf(
                done("old", "1", "e1", "1", "9", unixSeconds("2025-10-01T08:00:00+08:00")),
                done("older-current", "2", "e2", unixSeconds("2026-10-01T08:00:00+08:00"), "1", unixSeconds("2026-10-01T08:00:00+08:00")),
                done("newer-current-version-1", "3", "e3", unixSeconds("2026-11-01T08:00:00+08:00"), "1", unixSeconds("2026-10-01T08:00:00+08:00")),
                done("newer-current-version-2", "3", "e4", unixSeconds("2026-11-01T08:00:00+08:00"), "2", unixSeconds("2026-10-01T08:00:00+08:00")),
                done("newest", "4", "e5", unixSeconds("2026-12-01T08:00:00+08:00"), "1", unixSeconds("2026-10-01T08:00:00+08:00")),
                done("untimed", "5", "e6", "", "1", ""),
            ),
            nowMillis = now,
        )

        assertEquals(listOf("2", "3", "4", "5"), merged.map { it.requestId })
        assertTrue(merged.all { it.submitted })
        assertTrue(merged.single { it.requestId == "3" }.sourceUrl.endsWith("c=v2&a=view&eid=e4&rid=3"))
        assertNull(merged.single { it.requestId == "2" }.dueAt)
        assertNull(merged.first { it.requestId == "5" }.dueAt)
    }

    @Test
    fun `pending pigai uses fallback title and keeps missing deadline unknown`() {
        val merged = mergePigai(
            pending = listOf(PigaiPending("77", " ", "", "")),
            completed = emptyList(),
            nowMillis = now,
        )
        assertEquals("第77号 作文", merged.single().title)
        assertNull(merged.single().dueAt)
        assertFalse(merged.single().submitted)
    }

    @Test
    fun `cookie jar merges raw cookies absorbs rotations and removes cleared values`() {
        val jar = CookieJar("foo=1; _JUKU_USER=abc; empty=; invalid")
        assertEquals("1", jar.value("foo"))
        assertEquals("abc", jar.value("_JUKU_USER"))
        assertFalse(jar.has("empty"))

        jar.absorb(listOf("_JUKU_USER=def; Path=/; HttpOnly", "foo=; Max-Age=0", "new=3"))
        assertEquals("def", jar.value("_JUKU_USER"))
        assertFalse(jar.has("foo"))
        assertEquals("_JUKU_USER=def; new=3", jar.header())
        jar.absorb(listOf("invalid", "=x"))
        assertEquals("_JUKU_USER=def; new=3", jar.header())
    }
}
