package com.zhigeng.app.data.platform

import java.time.OffsetDateTime

internal fun shMillis(text: String): Long =
    OffsetDateTime.parse(text).toInstant().toEpochMilli()

internal fun workItemHtml(
    title: String,
    status: String = "未提交",
    course: String = "软件工程",
    remaining: String = "",
    taskRefId: String = "57948059",
    courseId: String = "266525113",
    iconClass: String = "task-work",
): String {
    val url = "https://mooc1-api.chaoxing.com/mooc-ans/android/mtaskmsgspecial?taskrefId=$taskRefId&amp;courseId=$courseId&amp;enc_task=abc"
    val label = buildString {
        append("作业名称").append(title)
        append("作业状态").append(status)
        if (course.isNotEmpty()) append("所属课程").append(course)
        if (remaining.isNotEmpty()) append("剩余时间").append(remaining)
    }
    return """<li onclick="goTask(this);" data="$url"><i class="$iconClass"></i><span aria-label="$label"></span></li>"""
}

internal fun workPageHtml(
    items: List<String> = emptyList(),
    haveMore: String? = "0",
    emptyHint: Boolean = items.isEmpty(),
): String = buildString {
    append("<html><head><script>")
    if (haveMore != null) append("var haveMore = \"").append(haveMore).append("\";")
    append("function goTask(obj){}</script></head><body><ul>")
    items.forEach(::append)
    append("</ul>")
    if (emptyHint) append("<p>暂无作业</p>")
    append("</body></html>")
}

internal fun hiddenExamLink(examId: String, courseId: String): String {
    val refer = "%2Fexam-ans%2Fexam%2Ftest%2FreVersionTestStartNew%3FexamId%3D" +
        examId + "%26moocId%3D" + courseId
    return "/exam-ans/exam/test/reVersionTestStartNew?moocId=$courseId&amp;refer=$refer"
}

internal fun examRowHtml(
    title: String,
    link: String = hiddenExamLink("991", "266525113"),
    time: String = "2026-12-07 19:49 至 2026-12-27 23:49",
    duration: String = "10",
    examStatus: String = "进行中",
    answerStatus: String = "未交",
    score: String = "---",
    mode: String = "闭卷",
    cells: Int? = null,
): String {
    val allCells = listOf(
        "1", title, time, duration, "倒计时", examStatus, answerStatus, score, mode,
        """<a onclick="go('$link')">进入</a>""",
    )
    val rendered = allCells.take(cells ?: allCells.size).joinToString("") { "<td>$it</td>" }
    return """<tr class="tr_bg dataTr">$rendered</tr>"""
}

internal fun examPageHtml(
    rows: List<String> = emptyList(),
    total: Int = rows.size,
    pageSize: Int = 12,
    pagination: Boolean = true,
): String = buildString {
    append("<html><body><table class=\"dataTable\"><thead><tr><th>考试名称</th></tr></thead><tbody>")
    rows.forEach(::append)
    append("</tbody></table>")
    if (pagination) {
        append("<script>page.showPage(Math.ceil(").append(total).append("/").append(pageSize).append("));</script>")
    }
    append("</body></html>")
}

internal fun coursesJson(): String =
    """{"result":"1","channelList":[{"content":{"course":{"data":[{"id":266525113,"name":"软件工程"},{"id":"266525114","name":"大学英语"}]}}}]}"""
