package com.zhigeng.app.data.platform

import org.json.JSONArray
import org.json.JSONObject

/**
 * 学在重邮（TronClass）的只读作业同步。
 * 登录会话由应用内官方登录页产生，请求只发送用户自己的 session cookie。
 */
class TronclassClient(private val http: HttpTransport = UrlConnectionTransport()) {
    private val baseUrl = "http://lms.tc.cqupt.edu.cn"

    suspend fun fetch(cookie: String, now: Long = System.currentTimeMillis()): PlatformSyncResult {
        val jar = CookieJar(cookie)
        var session = jar.value("session")?.trim().orEmpty()
        if (session.isEmpty()) throw PlatformAuthException("登录已过期，请重新连接学在重邮")
        val originalSession = session

        suspend fun request(method: String, path: String, body: String? = null): JSONObject {
            val headers = mutableMapOf(
                "Accept" to "application/json",
                "User-Agent" to MOBILE_UA,
                "Cookie" to "session=$session",
            )
            if (body != null) headers["Content-Type"] = "application/json; charset=utf-8"
            val response = try {
                http.execute(method, baseUrl + path, headers, body)
            } catch (e: Exception) {
                throw PlatformException("网络连接失败，请检查网络后重试")
            }
            if (response.code in listOf(301, 302, 303, 307, 308, 401, 403)) {
                throw PlatformAuthException("登录已过期，请重新连接学在重邮")
            }
            if (response.code !in 200..299) {
                throw PlatformDataException("学在重邮暂时无法访问（${response.code}）")
            }
            // 会话可能在响应里轮换；只有本次拿到合法 JSON 才承认新值。
            val rotated = response.setCookies.firstNotNullOfOrNull { line ->
                val head = line.substringBefore(';')
                val name = head.substringBefore('=', "")
                if (name.trim() == "session") head.substringAfter('=', "").trim().takeIf { it.isNotEmpty() } else null
            }
            val json = runCatching { JSONObject(response.body) }.getOrNull()
                ?: throw PlatformAuthException("登录已过期，请重新连接学在重邮")
            if (rotated != null) session = rotated
            return json
        }

        val semesterJson = request("GET", "/api/my-semesters")
        val semesters = semesterJson.optJSONArray("semesters") ?: JSONArray()
        val active = (0 until semesters.length())
            .mapNotNull { semesters.optJSONObject(it) }
            .filter { it.optBoolean("is_active", false) && it.optLong("id", 0) > 0 }
            .map { it.optLong("id") }
            .distinct()
        val semesterId = active.singleOrNull()
            ?: throw PlatformDataException(if (active.isEmpty()) "没有找到当前学期" else "平台返回了多个当前学期，请稍后再试")

        data class Course(val id: Long, val name: String)

        val courses = mutableListOf<Course>()
        var page = 1
        while (page <= 50) {
            val payload = JSONObject()
                .put("page", page)
                .put("page_size", 100)
                .put("fields", COURSE_FIELDS)
                .put("conditions", JSONObject().put("semester_id", semesterId))
                .toString()
            val data = request("POST", "/api/my-courses", payload)
            val items = data.optJSONArray("courses") ?: JSONArray()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val id = item.optLong("id", 0)
                if (id > 0) courses += Course(id, item.optString("name").trim().ifEmpty { "课程 $id" })
            }
            if (page >= data.optInt("pages", page)) break
            page++
        }

        val assignments = mutableListOf<PlatformAssignment>()
        for (course in courses.distinctBy { it.id }) {
            var homeworkPage = 1
            while (homeworkPage <= 100) {
                val data = request(
                    "GET",
                    "/api/courses/${course.id}/homework-activities?page=$homeworkPage&page_size=100",
                )
                val activities = data.optJSONArray("homework_activities") ?: JSONArray()
                for (i in 0 until activities.length()) {
                    val activity = activities.optJSONObject(i) ?: continue
                    val id = activity.optLong("id", 0)
                    if (id <= 0) continue
                    val title = PlatformRules.normalizeTitle(activity.optString("title")).ifEmpty { "作业 $id" }
                    val submitted = when {
                        !activity.has("submitted") || activity.isNull("submitted") -> null
                        else -> activity.optBoolean("submitted")
                    }
                    val deadline = PlatformRules.parseOffsetDateTimeMillis(activity.optString("deadline"))
                    assignments += PlatformAssignment(
                        dedupKey = "tronclass:${course.id}:$id",
                        title = title,
                        course = course.name,
                        dueAt = deadline,
                        submitted = submitted,
                        sourceUrl = null,
                    )
                }
                if (homeworkPage >= data.optInt("pages", homeworkPage)) break
                homeworkPage++
            }
        }

        val refreshed = if (originalSession == session) null else "session=$session"
        return PlatformSyncResult(assignments.distinctBy { it.dedupKey }, refreshedCookie = refreshed)
    }

    private companion object {
        const val MOBILE_UA = "Mozilla/5.0 (Linux; Android 16; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
        const val COURSE_FIELDS = "id,name,course_code,semester,academic_year,instructors,department"
    }
}
