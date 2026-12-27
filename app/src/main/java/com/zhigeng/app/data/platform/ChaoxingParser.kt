package com.zhigeng.app.data.platform

import java.net.URI
import java.net.URLDecoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * 学习通的作业列表、作业详情和考试表都是服务端 HTML。这里用纯 Kotlin 规则解析，
 * 方便在 JVM 上覆盖空态、改版、跨年截止时间和未知状态；联网与登录态处理在 ChaoxingClient。
 */
object ChaoxingParser {
    private val haveMorePattern = Regex("""var\s+haveMore\s*=\s*["']?(\d+)""")
    private val workItemPattern = Regex("""(?is)<li\b([^>]*)>(.*?)</li>""")
    private val workMarkerPattern = Regex("""(?is)<li\b[^>]*\bonclick\s*=\s*["'][^"']*goTask""")
    private val ariaLabelPattern = Regex("""(?i)\baria-label\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val attrPatterns = mutableMapOf<String, Regex>()
    private val remainingPattern = Regex("""(\d+)\s*(天|小时|分钟)""")
    private val detailAriaPattern = Regex(
        """截止时间(?:(\d{4})年)?(\d{1,2})月(\d{1,2})日(\d{1,2})时(\d{2})分(?:(\d{2})秒)?""",
    )
    private val detailH4Pattern = Regex(
        """截止时间[：:]\s*(?:(\d{4})-)?(\d{1,2})-(\d{1,2})\s+(\d{1,2}):(\d{2})""",
    )
    private val examRowPattern = Regex(
        """(?is)<tr\b[^>]*\bclass\s*=\s*["'][^"']*\bdataTr\b[^"']*["'][^>]*>(.*?)</tr>""",
    )
    private val examCellPattern = Regex("""(?is)<td\b[^>]*>(.*?)</td>""")
    private val examPagePattern = Regex("""Math\.ceil\(\s*(\d+)\s*/\s*(\d+)\s*\)""")
    private val examTimePattern = Regex(
        """(\d{4})-(\d{1,2})-(\d{1,2})\s+(\d{1,2}):(\d{2})\s*至\s*(\d{4})-(\d{1,2})-(\d{1,2})\s+(\d{1,2}):(\d{2})""",
    )
    private val goLinkPattern = Regex("""go\s*\(\s*'([^']+)'""")
    private val examIdPattern = Regex("""[?&]examId=(\d+)""")
    private val moocIdPattern = Regex("""[?&]moocId=(\d+)""")
    private val examTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-M-d H:mm", Locale.ROOT)
    private val numericEntityPattern = Regex("""&#(?:[xX]([0-9a-fA-F]+)|(\d+));""")
    private val exactIdPattern = Regex("""(\d+)""")
    private const val TEN_MINUTES_MILLIS = 10 * 60 * 1000L
    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

    data class WorkItem(
        val courseId: String,
        val taskRefId: String,
        val title: String,
        val courseName: String,
        val detailUrl: String,
        val submitted: Boolean?,
        val statusRaw: String,
        val hasRemaining: Boolean,
        val remainingMillis: Long?,
        val endedIcon: Boolean?,
    ) {
        val dedupKey: String get() = workDedupKey(courseId, taskRefId, title)
    }

    data class WorkPage(
        val items: List<WorkItem>,
        val complete: Boolean,
        val warnings: List<String>,
    )

    data class DetailDeadline(
        val year: Int?,
        val month: Int,
        val day: Int,
        val hour: Int,
        val minute: Int,
        val second: Int = 0,
    )

    data class WorkDeadline(
        val dueAt: Long?,
        val warning: String? = null,
    )

    data class ExamItem(
        val examId: String,
        val courseId: String,
        val title: String,
        val timeRaw: String,
        val startAt: Long?,
        val endAt: Long?,
        val durationMinutes: Int?,
        val examStatus: String,
        val answerStatusRaw: String,
        val submitted: Boolean?,
        val scoreRaw: String,
        val mode: String,
        val detailUrl: String,
    ) {
        val dedupId: String
            get() = examId.ifBlank { detailUrl }.ifBlank { PlatformRules.normalizeTitle(title) }
        val dedupKey: String get() = "chaoxing-exam:$dedupId"
    }

    data class ExamPage(
        val items: List<ExamItem>,
        val expectedTotal: Int?,
        val pageSize: Int?,
        val recognized: Boolean,
        val complete: Boolean,
        val warnings: List<String>,
    )

    /** 学习通抓取里的提示很多，统一去重并限长，避免同步完成的提示淹没界面。 */
    class Warnings(private val limit: Int = 8) {
        private val messages = LinkedHashSet<String>()

        fun add(message: String) {
            val clean = PlatformRules.normalizeTitle(message)
            if (clean.isNotEmpty() && messages.size < limit) messages += clean
        }

        fun addAll(messages: Iterable<String>) {
            messages.forEach(::add)
        }

        fun text(): String? =
            if (messages.isEmpty()) null else messages.joinToString("；")
    }

    fun workDedupKey(courseId: String, taskRefId: String, title: String): String =
        "chaoxing:$courseId:${taskRefId.ifEmpty { PlatformRules.normalizeTitle(title) }}"

    fun parseWorkPage(body: String): WorkPage {
        val bag = Warnings()
        val haveMore = haveMorePattern.find(body)?.groupValues?.get(1)?.toIntOrNull()
        if (haveMore == null) {
            bag.add("作业列表缺少分页标记，可能不完整")
        } else if (haveMore != 0) {
            bag.add("作业列表可能还有下一页")
        }

        val items = mutableListOf<WorkItem>()
        var invalidItems = 0
        for (match in workItemPattern.findAll(body)) {
            val attrs = match.groupValues[1]
            if (!attrs.contains("goTask", ignoreCase = true)) continue
            val data = attrValue(attrs, "data")
            val item = parseWorkItem(data.orEmpty(), match.groupValues[2], bag)
            if (item != null) items += item else invalidItems++
        }
        val markerCount = workMarkerPattern.findAll(body).count()
        val emptyHint = body.contains("暂无作业")
        if (items.isEmpty() && markerCount > 0 && !emptyHint) {
            bag.add("作业列表页面结构可能已变化")
            invalidItems++
        } else if (markerCount > items.size) {
            bag.add("有作业条目未能识别，列表可能不完整")
            invalidItems++
        }
        return WorkPage(
            items = items,
            complete = haveMore == 0 && invalidItems == 0,
            warnings = bag.messagesForPage(),
        )
    }

    private fun parseWorkItem(dataEncoded: String, inner: String, bag: Warnings): WorkItem? {
        val detailUrl = unescapeHtml(dataEncoded).trim()
        val titleLabel = ariaLabelPattern.findAll(inner)
            .map { match ->
                val quoted = match.groupValues[1].ifEmpty { match.groupValues[2] }
                unescapeHtml(quoted)
            }
            .firstOrNull { it.startsWith("作业名称") }
        if (detailUrl.isEmpty() || titleLabel == null) {
            bag.add("有作业条目缺少详情链接或标题")
            return null
        }

        val remainingIndex = titleLabel.lastIndexOf("剩余时间")
        val beforeRemaining = if (remainingIndex >= 0) titleLabel.substring(0, remainingIndex) else titleLabel
        val remainingRaw = if (remainingIndex >= 0) {
            titleLabel.substring(remainingIndex + "剩余时间".length).trim()
        } else {
            ""
        }
        val courseIndex = beforeRemaining.lastIndexOf("所属课程")
        val beforeCourse = if (courseIndex >= 0) beforeRemaining.substring(0, courseIndex) else beforeRemaining
        val courseName = if (courseIndex >= 0) {
            beforeRemaining.substring(courseIndex + "所属课程".length).trim()
        } else {
            ""
        }
        val statusIndex = beforeCourse.lastIndexOf("作业状态")
        if (statusIndex < 0) {
            bag.add("有作业条目的状态字段无法识别")
            return null
        }
        val titleStart = beforeCourse.indexOf("作业名称")
        if (titleStart < 0) {
            bag.add("有作业条目的标题字段无法识别")
            return null
        }
        val title = PlatformRules.normalizeTitle(
            beforeCourse.substring(titleStart + "作业名称".length, statusIndex),
        )
        val statusRaw = beforeCourse.substring(statusIndex + "作业状态".length).trim()
        val courseId = queryParam(detailUrl, "courseId")
        val taskRefId = queryParam(detailUrl, "taskrefId")
        if (title.isEmpty() || courseId.isEmpty()) {
            bag.add("有作业条目缺少标题或课程 ID")
            return null
        }

        val submitted = when (statusRaw) {
            "未提交" -> false
            "已完成", "待批阅" -> true
            else -> {
                val label = if (statusRaw.isEmpty()) "未知" else statusRaw
                bag.add("作业「$title」状态“$label”无法识别")
                null
            }
        }
        val (hasRemaining, remainingMillis) = parseRemaining(remainingRaw, title, bag)
        val endedIcon = when {
            inner.contains(Regex("""class\s*=\s*["'][^"']*\btask-work-gray\b""")) -> true
            inner.contains(Regex("""class\s*=\s*["'][^"']*\btask-work\b""")) -> false
            else -> null
        }
        if (endedIcon == true && hasRemaining) {
            bag.add("作业「$title」图标显示已结束，但仍有剩余时间")
        }
        return WorkItem(
            courseId = courseId,
            taskRefId = taskRefId,
            title = title,
            courseName = PlatformRules.normalizeTitle(courseName),
            detailUrl = detailUrl,
            submitted = submitted,
            statusRaw = statusRaw,
            hasRemaining = hasRemaining,
            remainingMillis = remainingMillis,
            endedIcon = endedIcon,
        )
    }

    private fun parseRemaining(raw: String, title: String, bag: Warnings): Pair<Boolean, Long?> {
        if (raw.isBlank()) return false to null
        val matches = remainingPattern.findAll(raw).toList()
        if (matches.isEmpty()) {
            bag.add("作业「$title」的剩余时间无法识别")
            return false to null
        }
        var millis = 0L
        for (match in matches) {
            val amount = match.groupValues[1].toLongOrNull() ?: continue
            millis += when (match.groupValues[2]) {
                "天" -> amount * DAY_MILLIS
                "小时" -> amount * 60 * 60 * 1000L
                else -> amount * 60 * 1000L
            }
        }
        return if (millis > 0L) true to millis else {
            bag.add("作业「$title」的剩余时间无法识别")
            false to null
        }
    }

    fun parseDetailDeadline(body: String): DetailDeadline? {
        detailAriaPattern.find(body)?.let { match ->
            val g = match.groupValues
            val parsed = DetailDeadline(
                year = g[1].takeIf { it.isNotEmpty() }?.toIntOrNull(),
                month = g[2].toIntOrNull() ?: return@let,
                day = g[3].toIntOrNull() ?: return@let,
                hour = g[4].toIntOrNull() ?: return@let,
                minute = g[5].toIntOrNull() ?: return@let,
                second = g[6].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0,
            )
            if (isValidDateTime(parsed.year ?: 2024, parsed.month, parsed.day, parsed.hour, parsed.minute, parsed.second)) {
                return parsed
            }
        }
        detailH4Pattern.find(body)?.let { match ->
            val g = match.groupValues
            val parsed = DetailDeadline(
                year = g[1].takeIf { it.isNotEmpty() }?.toIntOrNull(),
                month = g[2].toIntOrNull() ?: return@let,
                day = g[3].toIntOrNull() ?: return@let,
                hour = g[4].toIntOrNull() ?: return@let,
                minute = g[5].toIntOrNull() ?: return@let,
            )
            if (isValidDateTime(parsed.year ?: 2024, parsed.month, parsed.day, parsed.hour, parsed.minute, 0)) {
                return parsed
            }
        }
        return null
    }

    fun resolveWorkDeadline(item: WorkItem, detail: DetailDeadline?, now: Long): WorkDeadline {
        if (item.hasRemaining) {
            val derived = now + (item.remainingMillis ?: 0L)
            if (detail != null) {
                val year = detail.year ?: java.time.Instant.ofEpochMilli(derived)
                    .atZone(PlatformRules.shanghai).year
                val exact = deadlineMillis(year, detail)
                if (exact != null) {
                    return if (abs(exact - derived) <= TEN_MINUTES_MILLIS) {
                        WorkDeadline(exact)
                    } else {
                        WorkDeadline(derived, "作业「${item.title}」详情时间与剩余时间不一致，先按剩余时间估算")
                    }
                }
            }
            return WorkDeadline(derived)
        }
        if (detail == null) {
            return if (item.submitted != true) {
                WorkDeadline(null, "作业「${item.title}」截止时间未获取")
            } else {
                WorkDeadline(null)
            }
        }
        val today = java.time.Instant.ofEpochMilli(now).atZone(PlatformRules.shanghai).toLocalDate()
        val year = detail.year ?: if (
            detail.month > today.monthValue ||
            (detail.month == today.monthValue && detail.day > today.dayOfMonth)
        ) {
            today.year - 1
        } else {
            today.year
        }
        val millis = deadlineMillis(year, detail)
        return if (millis != null) {
            WorkDeadline(millis)
        } else {
            WorkDeadline(null, "作业「${item.title}」截止时间无法识别")
        }
    }

    private fun deadlineMillis(year: Int, detail: DetailDeadline): Long? =
        runCatching {
            LocalDateTime.of(year, detail.month, detail.day, detail.hour, detail.minute, detail.second)
                .atZone(PlatformRules.shanghai).toInstant().toEpochMilli()
        }.getOrNull()

    private fun isValidDateTime(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Boolean =
        runCatching { LocalDateTime.of(year, month, day, hour, minute, second) }.isSuccess

    fun parseExamPage(body: String, baseUrl: String = BASE_URL): ExamPage {
        val bag = Warnings()
        val recognized = body.contains("dataTable") && body.contains("考试名称")
        if (!recognized) {
            bag.add("考试列表页面无法识别")
            return ExamPage(emptyList(), null, null, recognized = false, complete = false, warnings = bag.messagesForPage())
        }
        val pageMatch = examPagePattern.find(body)
        val expectedTotal = pageMatch?.groupValues?.get(1)?.toIntOrNull()
        val pageSize = pageMatch?.groupValues?.get(2)?.toIntOrNull()
        if (expectedTotal == null || pageSize == null) {
            bag.add("考试列表缺少分页信息，可能不完整")
        } else if (pageSize <= 0 && expectedTotal > 0) {
            bag.add("考试列表分页大小异常，可能不完整")
        }

        val rows = examRowPattern.findAll(body).toList()
        val items = mutableListOf<ExamItem>()
        var rowIssue = false
        for (row in rows) {
            // 操作列里只有 go('...') 的原始 onclick 才带着考试编号；先把整行 HTML 留一份，
            // 再把各列转成展示文本。若直接对展示文本找链接，编号会全部丢失。
            val rawCells = examCellPattern.findAll(row.groupValues[1]).toList()
            val cells = rawCells.map { plainText(it.groupValues[1]) }
            if (cells.size < 9) {
                bag.add("有考试行缺少必要列，无法完整读取")
                rowIssue = true
                continue
            }
            val title = cells[1].trim()
            if (title.isEmpty()) {
                bag.add("有考试缺少名称，无法完整读取")
                rowIssue = true
                continue
            }
            val timeRaw = normalizeSpaces(cells[2])
            val startAt: Long?
            val endAt: Long?
            val timeMatch = examTimePattern.find(timeRaw)
            if (timeMatch == null) {
                startAt = null
                endAt = null
                bag.add("考试「$title」的时间无法解析")
            } else {
                val g = timeMatch.groupValues
                startAt = localExamMillis(g[1].toInt(), g[2].toInt(), g[3].toInt(), g[4].toInt(), g[5].toInt())
                endAt = localExamMillis(g[6].toInt(), g[7].toInt(), g[8].toInt(), g[9].toInt(), g[10].toInt())
                if (startAt == null || endAt == null) bag.add("考试「$title」的时间无法解析")
            }
            val durationMinutes = cells[3].trim().takeIf { it.matches(Regex("""\d+""")) }?.toIntOrNull()
            val examStatus = cells[5].trim()
            val answerStatusRaw = cells[6].trim()
            val submitted = when (answerStatusRaw) {
                "未交", "未提交", "缺考" -> false
                "待批阅", "已完成", "已交", "已提交", "已批阅", "已批改" -> true
                else -> {
                    bag.add("考试「$title」的作答状态“${answerStatusRaw.ifEmpty { "未知" }}”无法识别")
                    null
                }
            }
            val scoreRaw = cells[7].trim()
            val mode = cells[8].trim()
            val operationCell = rawCells.getOrNull(9)?.groupValues?.get(1).orEmpty()
            val goArg = goLinkPattern.find(operationCell)?.groupValues?.get(1)
            val decodedLink = goArg?.let { urlDecode(unescapeHtml(it)) }.orEmpty()
            // 考试链接里的 examId 经常藏在 URL 编码的 refer 参数中，解一层后按模式提取。
            val examId = exactId(examIdPattern.find(decodedLink)?.groupValues?.get(1).orEmpty())
            val courseId = exactId(moocIdPattern.find(decodedLink)?.groupValues?.get(1).orEmpty())
            val detailUrl = if (goArg.isNullOrBlank()) "" else absoluteUrl(baseUrl, unescapeHtml(goArg))
            if (examId.isEmpty() || courseId.isEmpty()) {
                bag.add("有考试的编号或课程编号未识别，可能影响去重")
                rowIssue = true
            }
            items += ExamItem(
                examId = examId,
                courseId = courseId,
                title = PlatformRules.normalizeTitle(title),
                timeRaw = timeRaw,
                startAt = startAt,
                endAt = endAt,
                durationMinutes = durationMinutes,
                examStatus = examStatus,
                answerStatusRaw = answerStatusRaw,
                submitted = submitted,
                scoreRaw = scoreRaw,
                mode = mode,
                detailUrl = detailUrl,
            )
        }
        if (expectedTotal != null && expectedTotal > 0 && rows.isEmpty()) {
            bag.add("考试列表标称有 $expectedTotal 项，但本页没有读到数据")
            rowIssue = true
        }
        if (rows.size != items.size) rowIssue = true
        val pageParamsOk = expectedTotal != null && pageSize != null && (expectedTotal == 0 || pageSize > 0)
        return ExamPage(
            items = items,
            expectedTotal = expectedTotal,
            pageSize = pageSize,
            recognized = true,
            complete = pageParamsOk && !rowIssue,
            warnings = bag.messagesForPage(),
        )
    }

    fun ExamItem.toAssignment(courseName: String): PlatformAssignment {
        val requirementLines = listOfNotNull(
            "考试时间：$timeRaw".takeIf { timeRaw.isNotBlank() },
            durationMinutes?.let { "考试时长：$it 分钟" },
            examStatus.takeIf { it.isNotBlank() }?.let { "考试状态：$it" },
            answerStatusRaw.takeIf { it.isNotBlank() }?.let { "作答状态：$it" },
            mode.takeIf { it.isNotBlank() }?.let { "考试方式：$it" },
            scoreRaw.takeIf { it.isNotBlank() && it != "---" }?.let { "成绩：$it" },
        )
        val displayCourse = PlatformRules.normalizeTitle(courseName).ifBlank {
            if (courseId.isBlank()) "学习通考试" else "课程 $courseId"
        }
        return PlatformAssignment(
            dedupKey = dedupKey,
            title = "【考试】${PlatformRules.normalizeTitle(title).ifBlank { "未命名考试" }}",
            course = displayCourse,
            dueAt = endAt,
            submitted = submitted,
            requirement = requirementLines.joinToString("\n"),
            sourceUrl = detailUrl.takeIf { it.isNotBlank() },
        )
    }

    fun absoluteUrl(baseUrl: String, raw: String): String {
        val value = unescapeHtml(raw).trim()
        if (value.startsWith("http://", true) || value.startsWith("https://", true)) return value
        if (value.startsWith("//")) return "https:$value"
        if (value.isEmpty()) return ""
        return runCatching { URI("$baseUrl/").resolve(value).toString() }
            .getOrElse { "$baseUrl/${value.trimStart('/')}" }
    }

    fun queryParam(url: String, name: String): String {
        if (url.isBlank()) return ""
        val decoded = unescapeHtml(url)
        val query = runCatching { URI(decoded).rawQuery }.getOrNull()
            ?: decoded.substringAfter('?', "").substringBefore('#').takeIf { it.isNotBlank() }
            ?: return ""
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = urlDecode(pair.substring(0, eq)).trim()
            if (key == name) return urlDecode(pair.substring(eq + 1)).trim()
        }
        return ""
    }

    private fun exactId(raw: String): String = exactIdPattern.find(raw)?.value.orEmpty()

    private fun urlDecode(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)

    private fun attrValue(attrs: String, name: String): String? {
        val pattern = attrPatterns.getOrPut(name) {
            Regex("""(?i)\b${Regex.escape(name)}\s*=\s*(?:"([^"]*)"|'([^']*)')""")
        }
        val match = pattern.find(attrs) ?: return null
        return match.groupValues[1].ifEmpty { match.groupValues[2] }
    }

    fun unescapeHtml(raw: String): String {
        if (raw.isEmpty()) return raw
        val numeric = numericEntityPattern.replace(raw) { match ->
            val hex = match.groupValues[1]
            val code = if (hex.isNotEmpty()) hex.toIntOrNull(16) else match.groupValues[2].toIntOrNull()
            if (code == null || code <= 0 || code > Character.MAX_CODE_POINT) {
                match.value
            } else {
                runCatching { String(Character.toChars(code)) }.getOrDefault(match.value)
            }
        }
        return numeric
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
    }

    private fun plainText(html: String): String =
        normalizeSpaces(unescapeHtml(html.replace(Regex("""(?is)<[^>]*>"""), " ")))

    private fun normalizeSpaces(raw: String): String = raw.replace(Regex("""\s+"""), " ").trim()

    private fun localExamMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long? =
        runCatching {
            LocalDateTime.of(year, month, day, hour, minute).atZone(PlatformRules.shanghai).toInstant().toEpochMilli()
        }.getOrNull()

    private fun Warnings.messagesForPage(): List<String> =
        text()?.split("；")?.filter { it.isNotBlank() } ?: emptyList()

    private const val BASE_URL = "https://mooc1-api.chaoxing.com"
}
