package com.zhigeng.app.domain

import com.zhigeng.app.model.ChangeKind
import com.zhigeng.app.model.TaskStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class ParsedChange(
    val kind: ChangeKind,
    val newDueAt: Long? = null,
    val proposedStatus: TaskStatus? = null,
    val proposedRequirement: String? = null,
    val newLabel: String,
    val evidenceQuote: String,
)

/**
 * 离线、确定性的“保守提取器”：
 * - 只认带明确信号的改期、待定、取消、要求变化；
 * - 日期取原文最后一个完整日期，避免把“原定 12 月 29 日”误当新值；
 * - 找不到明确变化就返回 null，不猜、不补全、不把自然语言直接写进任务。
 *
 * 它不调用联网模型；之后接入 LLM 时也复用同一个 ParsedChange 出口，
 * 仍然必须经过证据引文与用户确认两道闸。
 */
class NoticeParser {
    fun parse(rawText: String, receivedAt: Long): ParsedChange? {
        val text = rawText.trim()
        if (text.isBlank()) return null

        val cancel = CANCEL.find(text)
        // “取消线下考试，改为线上测验”是在改交付方式，不是整项任务消失。
        if (cancel != null && !REPLACEMENT_CUE.containsMatchIn(text)) {
            return ParsedChange(
                kind = ChangeKind.CANCELLED,
                proposedStatus = TaskStatus.CANCELLED,
                newLabel = "任务取消，不再需要提交",
                evidenceQuote = sentenceAround(text, cancel.range.first, cancel.range.last + 1),
            )
        }

        val tbd = TBD.find(text)
        if (tbd != null) {
            return ParsedChange(
                kind = ChangeKind.DEADLINE_TBD,
                newDueAt = null,
                newLabel = "截止时间待定（以新通知为准）",
                evidenceQuote = sentenceAround(text, tbd.range.first, tbd.range.last + 1),
            )
        }

        val dateMatch = DATE.findAll(text).lastOrNull()
        val requirementCue = REQUIREMENT_CUE.find(text)
        val stableDeadline = STABLE_DEADLINE.containsMatchIn(text)
        val explicitDeadline = dateMatch != null && DEADLINE_CONTEXT.containsMatchIn(text)
        // “提交格式改为 PDF，截止时间仍为某日”说的是要求变化，不能把重申的旧截止日当成改期。
        val deadlineIsOnlyRestated = stableDeadline && requirementCue != null
        if (dateMatch != null && explicitDeadline && !deadlineIsOnlyRestated) {
            val parsedDateTime = parseDateTime(dateMatch, receivedAt) ?: return null
            val year = Formats.local(receivedAt).year
            val readable = Formats.dueLabel(parsedDateTime.first, year)
            val label = if (parsedDateTime.second) {
                "$readable（原文未写时刻，按日末记录）"
            } else {
                readable
            }
            return ParsedChange(
                kind = ChangeKind.DEADLINE_CHANGED,
                newDueAt = parsedDateTime.first,
                newLabel = label,
                evidenceQuote = sentenceAround(text, dateMatch.range.first, dateMatch.range.last + 1),
            )
        }

        if (requirementCue != null) {
            val quote = sentenceAround(text, requirementCue.range.first, requirementCue.range.last + 1)
            return ParsedChange(
                kind = ChangeKind.REQUIREMENT_CHANGED,
                proposedRequirement = quote,
                newLabel = "提交要求以这条通知为准",
                evidenceQuote = quote,
            )
        }
        return null
    }

    /** 返回值：epoch millis 和“是否因原文未写时刻而按 23:59 兜底”。 */
    private fun parseDateTime(match: MatchResult, receivedAt: Long): Pair<Long, Boolean>? {
        val g = match.groups
        val now = Formats.local(receivedAt)
        var year = g["y"]?.value?.takeIf { it.isNotBlank() }?.toInt() ?: now.year
        val month = g["m"]?.value?.toIntOrNull() ?: return null
        val day = g["d"]?.value?.toIntOrNull() ?: return null
        val date = try {
            LocalDate.of(year, month, day)
        } catch (_: Exception) {
            return null
        }
        val hourRaw = g["h"]?.value
        val timeInferred = hourRaw.isNullOrBlank()
        if (timeInferred) {
            val dt = LocalDateTime.of(date, LocalTime.of(23, 59))
            val adjusted = adjustYear(dt, now, g["y"]?.value?.isNotBlank() == true)
            return Formats.millis(adjusted) to true
        }
        var hour = hourRaw.toIntOrNull() ?: return null
        val minute = (g["min1"]?.value ?: g["min2"]?.value)?.toIntOrNull() ?: 0
        if (minute !in 0..59) return null
        val period = g["ap"]?.value.orEmpty()
        if (period in setOf("下午", "晚上") && hour in 1..11) hour += 12
        if (period == "中午" && hour in 1..10) hour += 12
        if (hour !in 0..23) return null
        val dt = LocalDateTime.of(date, LocalTime.of(hour, minute))
        val adjusted = adjustYear(dt, now, g["y"]?.value?.isNotBlank() == true)
        return Formats.millis(adjusted) to timeInferred
    }

    /** 没写年份的“1月3日”若已经看似过去，则理解为下一年。 */
    private fun adjustYear(dt: LocalDateTime, now: LocalDateTime, explicitYear: Boolean): LocalDateTime {
        if (explicitYear || !dt.isBefore(now.minusDays(180))) return dt
        return try {
            dt.plusYears(1)
        } catch (_: Exception) {
            dt
        }
    }

    /** 返回包围 [start, end) 的完整句子，且不越过换行；结果必是原文的连续子串。 */
    private fun sentenceAround(text: String, start: Int, end: Int): String {
        var left = start.coerceIn(0, text.length)
        while (left > 0 && text[left - 1] !in SENTENCE_END && text[left - 1] != '\n') left--
        var right = end.coerceIn(0, text.length)
        while (right < text.length && text[right] !in SENTENCE_END && text[right] != '\n') right++
        if (right < text.length && text[right] in SENTENCE_END) right++
        return text.substring(left, right).trim()
    }

    companion object {
        private const val SENTENCE_END = "。！？；!?;"

        private val REPLACEMENT_CUE = Regex("""改为|改成|调整为|变为|替换为""")

        /** 明确指向“整项任务取消”。不会把“取消线下答辩，改为线上”当整项取消。 */
        private val CANCEL = Regex(
            """(?:取消|撤销|作废)(?:本次|该次|原定|此项|本周|这次|该|本)?(?:的)?(?:作业|测验|测试|任务|实验|报告|提交|考核|考试|单元测验)""" +
                """|(?:本次|该次|原定|此项|本周|这次|该|本)(?:的)?(?:作业|测验|测试|任务|实验|报告|提交|考核|考试|单元测验)?(?:已|被)?(?:取消|撤销|作废)""" +
                """|(?:作业|测验|测试|任务|实验|报告|考核|考试|单元测验)(?:已|被)?(?:取消|作废)""" +
                """|无需(?:再)?提交|不再需要提交|不用(?:再)?提交|原要求作废|此前的?提交要求作废""",
        )

        /** 截止时间不再是一个确定时刻。 */
        private val TBD = Regex(
            """(?:截止时间|提交时间|提交截止时间|截止日期|DDL|ddl)\s*(?:暂定|待定|待通知|另行通知|未定|暂未确定|尚未确定)""" +
                """|(?:暂不设|不设|取消)\s*(?:截止时间|提交截止时间|截止日期)""",
        )

        /**
         * 识别日期：允许“12月31日18:00”“12月31号 18点30分”“2027年1月3日”。
         * 时刻可选；没写时刻时按日末记录，并在 newLabel 中明示是兜底。
         */
        private val DATE = Regex(
            """(?:(?<y>\d{4})年)?(?<m>\d{1,2})月(?<d>\d{1,2})[日号]?""" +
                """(?:\s*(?<ap>上午|下午|晚上|中午|凌晨))?""" +
                """(?:\s*(?<h>\d{1,2})(?:[：:](?<min1>\d{1,2})|[点时](?<min2>\d{1,2})?\s*分?))?""",
        )

        private val DEADLINE_CONTEXT = Regex(
            """截止|提交时间|提交截止|提交|顺延|延期|推迟|提前|改期|截止日期|DDL|ddl|前交|前完成|前上传""",
        )

        /** 只在截止字段自己说“没变”时成立，不能拿句尾的“其余要求不变”来误判。 */
        private val STABLE_DEADLINE = Regex(
            """(?:截止时间|提交时间|截止日期|DDL|ddl)\s*(?:仍为|仍按|保持|暂按|不变|不变动|不作调整)""",
        )

        private val REQUIREMENT_CUE = Regex(
            """改为|改成|调整为|更正为|更新为|新增|补充|增加|还需|须(?:额外)?(?:提交|提供|附上)""" +
                """|需要(?:额外)?(?:提交|提供|附上)|必须(?:提交|提供|附上)|提交格式|格式要求""" +
                """|字数(?:要求)?(?:改为|调整为|不少于|不超过)|要求(?:有)?(?:变更|变化|更新|调整)""",
        )
    }
}
