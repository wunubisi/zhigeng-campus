package com.zhigeng.app.data.platform

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 平台字段的纯计算规则，不碰 Android API，方便在 JVM 上回归。
 * 时间口径统一为 Asia/Shanghai；平台给不出截止时间就保留 null，不拿创建时间冒充截止时间。
 */
object PlatformRules {
    val shanghai: ZoneId = ZoneId.of("Asia/Shanghai")

    /** 与雨课堂课堂名前缀一致：9 月到次年 1 月是秋，其余是春。 */
    fun currentSemesterKey(nowMillis: Long): String {
        val now = Instant.ofEpochMilli(nowMillis).atZone(shanghai)
        return when {
            now.monthValue >= 9 -> "${now.year}秋"
            now.monthValue == 1 -> "${now.year - 1}秋"
            else -> "${now.year}春"
        }
    }

    fun parseOffsetDateTimeMillis(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
    }

    fun parseMillisInsideThirteenDigits(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.length != 13 || value.any { !it.isDigit() }) return null
        return value.toLongOrNull()
    }

    fun parseUnixSecondsMillis(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.any { !it.isDigit() }) return null
        val seconds = value.toLongOrNull() ?: return null
        if (seconds <= 0L) return null
        return seconds * 1000L
    }

    /** 批改网把已完成作文也留在列表里，只留本学年（9 月 1 日起）的供展示。 */
    fun academicYearStartMillis(nowMillis: Long): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(shanghai)
        val startYear = if (now.monthValue >= 9) now.year else now.year - 1
        return LocalDate.of(startYear, 9, 1).atStartOfDay(shanghai).toInstant().toEpochMilli()
    }

    fun isInCurrentAcademicYear(rawUnixSeconds: String?, nowMillis: Long): Boolean {
        val at = parseUnixSecondsMillis(rawUnixSeconds) ?: return true
        return at >= academicYearStartMillis(nowMillis)
    }

    /** 学习通待办的有效期窗口：从现在起未来五个月内到期（含边界）。 */
    fun upcomingMonthsEndMillis(nowMillis: Long, months: Long = 5): Long =
        Instant.ofEpochMilli(nowMillis).atZone(shanghai).plusMonths(months).toInstant().toEpochMilli()

    fun isWithinUpcomingMonths(atMillis: Long?, nowMillis: Long, months: Long = 5): Boolean {
        if (atMillis == null) return true
        return atMillis >= nowMillis && atMillis <= upcomingMonthsEndMillis(nowMillis, months)
    }

    fun normalizeTitle(raw: String): String = raw.replace(Regex("\\s+"), " ").trim()

    /**
     * 把几个 WebView CookieManager 查询结果合并成同一个请求头。
     * 后出现的同名 Cookie 覆盖先出现的；空值表示浏览器已经清掉它。
     */
    fun mergeCookieHeaders(headers: List<String>): String {
        val merged = LinkedHashMap<String, String>()
        for (header in headers) {
            for (piece in header.split(';', '\n')) {
                val eq = piece.indexOf('=')
                if (eq <= 0) continue
                val name = piece.substring(0, eq).trim()
                val value = piece.substring(eq + 1).trim()
                if (name.isEmpty()) continue
                if (value.isEmpty()) merged.remove(name) else merged[name] = value
            }
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    /**
     * 学习通不使用固定的单 Cookie 名字；是否真的登录仍以课程列表 result=1 为准。
     * 这个判断只帮界面区分“全是匿名会话 Cookie”和“已有平台身份 Cookie”，不替代远端校验。
     */
    fun hasChaoxingIdentityCookie(raw: String): Boolean {
        val names = raw.split(';', '\n').mapNotNull { piece ->
            val eq = piece.indexOf('=')
            if (eq <= 0 || piece.substring(eq + 1).trim().isEmpty()) null
            else piece.substring(0, eq).trim()
        }
        val identityNames = setOf("_uid", "UID", "uf", "vc3", "p_auth_token", "cx_p_token")
        return names.any { it in identityNames }
    }

    fun stripHtml(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw
            .replace(Regex("(?s)<[^>]*>"), " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

data class PigaiPending(
    val requestId: String,
    val title: String,
    val deadlineRaw: String,
    val createRaw: String,
)

data class PigaiCompleted(
    val essayId: String,
    val requestId: String,
    val title: String,
    val submittedAtRaw: String,
    val version: String,
    val className: String,
    val deadlineRaw: String,
    val createRaw: String,
)

data class PigaiMerged(
    val requestId: String,
    val title: String,
    val className: String,
    val submitted: Boolean,
    val dueAt: Long?,
    val sourceUrl: String,
)

/**
 * 批改网第一页的合并规则：未完成列表优先级高；已完成同一个 request 取最新版本。
 * 列表里同时出现两边时仍按未交处理，避免把待完成作文误显示为已交。
 */
fun mergePigai(
    pending: List<PigaiPending>,
    completed: List<PigaiCompleted>,
    nowMillis: Long,
    baseUrl: String = "https://www.pigai.org",
): List<PigaiMerged> {
    val pendingById = pending
        .filter { it.requestId.isNotBlank() }
        .associateBy { it.requestId }
    val latestCompleted = mutableMapOf<String, PigaiCompleted>()
    for (item in completed) {
        if (item.requestId.isBlank()) continue
        val previous = latestCompleted[item.requestId]
        if (previous == null || isNewer(item, previous)) latestCompleted[item.requestId] = item
    }

    val orderedIds = LinkedHashSet<String>()
    pendingById.keys.forEach { orderedIds += it }
    completed.forEach { if (it.requestId.isNotBlank()) orderedIds += it.requestId }

    return orderedIds.mapNotNull { id ->
        val waiting = pendingById[id]
        val done = latestCompleted[id]
        when {
            waiting != null -> PigaiMerged(
                requestId = id,
                title = PlatformRules.normalizeTitle(waiting.title).ifBlank {
                    PlatformRules.normalizeTitle(done?.title.orEmpty())
                }.ifBlank { "第${id}号 作文" },
                className = done?.className?.trim().orEmpty(),
                submitted = false,
                dueAt = PlatformRules.parseUnixSecondsMillis(waiting.deadlineRaw),
                sourceUrl = "$baseUrl/index.php?c=v2&a=write&rid=$id",
            )
            done != null && PlatformRules.isInCurrentAcademicYear(
                done.deadlineRaw.ifBlank { done.createRaw }, nowMillis,
            ) -> PigaiMerged(
                requestId = id,
                title = PlatformRules.normalizeTitle(done.title).ifBlank { "第${id}号 作文" },
                className = done.className.trim(),
                submitted = true,
                dueAt = PlatformRules.parseUnixSecondsMillis(done.deadlineRaw),
                sourceUrl = "$baseUrl/index.php?c=v2&a=view&eid=${done.essayId}&rid=$id",
            )
            else -> null
        }
    }
}

private fun numericOrZero(raw: String): Long =
    raw.trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.toLongOrNull() ?: 0L

private fun isNewer(a: PigaiCompleted, b: PigaiCompleted): Boolean {
    val at = numericOrZero(a.submittedAtRaw)
    val bt = numericOrZero(b.submittedAtRaw)
    return if (at != bt) at > bt else numericOrZero(a.version) > numericOrZero(b.version)
}
