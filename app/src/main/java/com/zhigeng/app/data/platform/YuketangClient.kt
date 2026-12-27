package com.zhigeng.app.data.platform

import org.json.JSONArray
import org.json.JSONObject

/**
 * 雨课堂（长江雨课堂 / 荷塘雨课堂共享的 changjiang 域）只读作业同步。
 * activities 是按日期分组的两层数组；19/20 是作业、习题，其余内容不进入知更。
 */
class YuketangClient(private val http: HttpTransport = UrlConnectionTransport()) {
    private val baseUrl = "https://changjiang.yuketang.cn"

    suspend fun fetch(cookie: String, now: Long = System.currentTimeMillis()): PlatformSyncResult {
        val jar = CookieJar(cookie)
        val sessionId = jar.value("sessionid")?.trim().orEmpty()
        if (sessionId.isEmpty()) throw PlatformAuthException("登录已过期，请重新连接雨课堂")

        suspend fun getJson(path: String, what: String): JSONObject {
            val response = try {
                http.execute(
                    "GET",
                    baseUrl + path,
                    mapOf(
                        "Accept" to "application/json",
                        "User-Agent" to BROWSER_UA,
                        "Cookie" to "sessionid=$sessionId",
                        "Referer" to "$baseUrl/",
                    ),
                )
            } catch (e: Exception) {
                throw PlatformException("网络连接失败，请检查网络后重试")
            }
            if (response.code in listOf(301, 302, 303, 307, 308, 401, 403)) {
                throw PlatformAuthException("登录已过期，请重新连接雨课堂")
            }
            if (response.code !in 200..299) {
                throw PlatformDataException("雨课堂暂时无法访问（${response.code}）")
            }
            val json = runCatching { JSONObject(response.body) }.getOrNull()
                ?: throw PlatformAuthException("登录已过期，请重新连接雨课堂")
            if (json.optString("op") == "web_redirect") {
                throw PlatformAuthException("登录已过期，请重新连接雨课堂")
            }
            if (json.has("success") && !json.isNull("success") && !json.optBoolean("success", true)) {
                throw PlatformDataException("${what}读取失败：${json.optString("msg").ifBlank { "平台未说明原因" }}")
            }
            return json
        }

        data class SessionCourse(
            val courseId: String,
            val classroomId: String,
            val courseName: String,
            val classroomName: String,
        ) {
            val displayName: String get() = courseName.ifBlank { classroomName }.ifBlank { "雨课堂课程" }
            val semesterKey: String
                get() {
                    val match = Regex("""^(\d{4})(春|夏|秋)-""").find(classroomName) ?: return ""
                    return match.groupValues[1] + match.groupValues[2]
                }
        }

        val listJson = getJson("/v/course_meta/learning_list/", "课程列表")
        val data = listJson.optJSONArray("data") ?: JSONArray()
        val courses = mutableListOf<SessionCourse>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val courseId = item.optString("course_id").trim()
            val classroomId = item.optString("classroom_id").trim()
            if (courseId.isEmpty() || classroomId.isEmpty()) continue
            courses += SessionCourse(
                courseId = courseId,
                classroomId = classroomId,
                courseName = item.optString("course_name").trim(),
                classroomName = item.optString("classroom_name").trim(),
            )
        }

        val currentKey = PlatformRules.currentSemesterKey(now)
        val current = courses.filter { it.semesterKey == currentKey }
        val chosen = current.ifEmpty { courses }

        val assignments = mutableListOf<PlatformAssignment>()
        for (course in chosen.distinctBy { it.courseId to it.classroomId }) {
            val logs = getJson(
                "/v/course_meta/classroom_logs?course_id=${course.courseId}&classroom_id=${course.classroomId}&activity_type=-1",
                "作业列表",
            )
            val activities = logs.optJSONObject("data")?.optJSONArray("activities") ?: JSONArray()
            for (g in 0 until activities.length()) {
                val group = activities.optJSONArray(g) ?: continue
                for (i in 0 until group.length()) {
                    val activity = group.optJSONObject(i) ?: continue
                    val type = activity.optInt("type", 0)
                    if (type != 19 && type != 20) continue
                    val id = activity.optString("id").trim()
                    if (id.isEmpty()) continue
                    val content = activity.optJSONObject("content") ?: continue
                    val title = PlatformRules.normalizeTitle(activity.optString("title")).ifEmpty { "作业 $id" }
                    // 平台没有给提交状态时保持未知；不把“列表里出现”误写成已交。
                    val dueAt = PlatformRules.parseMillisInsideThirteenDigits(content.optString("score_d"))
                    assignments += PlatformAssignment(
                        dedupKey = "yuketang:${course.courseId}:${course.classroomId}:$id",
                        title = title,
                        course = course.displayName,
                        dueAt = dueAt,
                        submitted = null,
                        sourceUrl = null,
                    )
                }
            }
        }

        return PlatformSyncResult(
            assignments = assignments.distinctBy { it.dedupKey },
            warning = if (current.isEmpty() && courses.isNotEmpty()) "未识别到当前学期的课堂，已合并全部课程" else null,
        )
    }

    private companion object {
        const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 16; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
    }
}
