package com.zhigeng.app.data.platform

import org.json.JSONArray
import org.json.JSONObject

/**
 * 批改网只读作文列表。待完成与已完成是两套不同的 JSON 形状，
 * 统一交给 PlatformRules.mergePigai 按 request_id 合并，避免重复。
 */
class PigaiClient(private val http: HttpTransport = UrlConnectionTransport()) {
    private val baseUrl = "https://www.pigai.org"

    suspend fun fetch(cookie: String, now: Long = System.currentTimeMillis()): PlatformSyncResult {
        val jar = CookieJar(cookie)
        if (!jar.has("_JUKU_USER")) throw PlatformAuthException("登录已过期，请重新连接批改网")
        val originalCookie = jar.value("_JUKU_USER")

        suspend fun getJson(path: String): JSONObject {
            val response = try {
                http.execute(
                    "GET",
                    baseUrl + path,
                    mapOf(
                        "Accept" to "application/json",
                        "User-Agent" to DESKTOP_UA,
                        "Referer" to "$baseUrl/index.php?c=write",
                        "Cookie" to jar.header(),
                    ),
                )
            } catch (e: Exception) {
                throw PlatformException("网络连接失败，请检查网络后重试")
            }
            if (response.code in listOf(301, 302, 303, 307, 308, 401, 403)) {
                throw PlatformAuthException("登录已过期，请重新连接批改网")
            }
            if (response.code !in 200..299) {
                throw PlatformDataException("批改网暂时无法访问（${response.code}）")
            }
            val json = runCatching { JSONObject(response.body) }.getOrNull()
                ?: throw PlatformAuthException("登录已过期，请重新连接批改网")
            val error = json.optString("error").trim()
            when {
                error == "302" || error == "401" || error == "403" -> {
                    throw PlatformAuthException("登录已过期，请重新连接批改网")
                }
                error.isNotEmpty() && error != "0" -> {
                    val message = json.optString("msg").ifBlank { json.optString("error_info") }
                    throw PlatformDataException("批改网返回错误：${message.ifBlank { "平台未说明原因" }}")
                }
            }
            jar.absorb(response.setCookies)
            return json
        }

        val pendingJson = getJson("/index.php?_display=json&c=write&a=waitComplete&bf=4")
        val pendingData = pendingJson.opt("data")
        val pendingRows = findArrayDeep(pendingData, "requestInfo") ?: JSONArray()
        val pending = (0 until pendingRows.length()).mapNotNull { index ->
            val row = pendingRows.optJSONObject(index) ?: return@mapNotNull null
            val requestId = row.stringValue("request_id").ifBlank { row.stringValue("rid") }
            if (requestId.isBlank()) return@mapNotNull null
            PigaiPending(
                requestId = requestId,
                title = row.stringValue("title").ifBlank { row.stringValue("request_title") },
                deadlineRaw = row.stringValue("valid_end_time"),
                createRaw = row.stringValue("create_time"),
            )
        }.distinctBy { it.requestId }

        val completedJson = getJson("/index.php?_display=json&c=write")
        val completedData = completedJson.opt("data")
        val completedRows = findArrayDeep(completedData, "essayList") ?: JSONArray()
        val completed = (0 until completedRows.length()).mapNotNull { index ->
            val row = completedRows.optJSONObject(index) ?: return@mapNotNull null
            val requestId = row.stringValue("request_id").ifBlank { row.stringValue("requestId") }
            if (requestId.isBlank()) return@mapNotNull null
            PigaiCompleted(
                essayId = row.stringValue("essay_id").ifBlank { row.stringValue("eid") },
                requestId = requestId,
                title = row.stringValue("title").ifBlank { row.stringValue("request_title") },
                submittedAtRaw = row.stringValue("ctime"),
                version = row.stringValue("version"),
                className = row.stringValue("stu_class").ifBlank { row.stringValue("class_name") },
                deadlineRaw = row.stringValue("valid_end_time"),
                createRaw = row.stringValue("create_time"),
            )
        }

        val merged = mergePigai(pending, completed, now, baseUrl)
        val refreshed = if (jar.value("_JUKU_USER") == originalCookie) null else jar.header()
        return PlatformSyncResult(
            assignments = merged.map { item ->
                PlatformAssignment(
                    dedupKey = "pigai:${item.requestId}",
                    title = PlatformRules.normalizeTitle(item.title),
                    course = item.className.trim().ifBlank { "批改网" },
                    dueAt = item.dueAt,
                    submitted = item.submitted,
                    sourceUrl = item.sourceUrl,
                )
            },
            refreshedCookie = refreshed,
        )
    }

    private fun findArrayDeep(root: Any?, key: String): JSONArray? {
        when (root) {
            is JSONObject -> {
                val direct = root.opt(key)
                if (direct is JSONArray) return direct
                for (name in root.keys()) {
                    findArrayDeep(root.opt(name), key)?.let { return it }
                }
            }
            is JSONArray -> {
                for (index in 0 until root.length()) {
                    findArrayDeep(root.opt(index), key)?.let { return it }
                }
            }
        }
        return null
    }

    private fun JSONObject.stringValue(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return opt(key).toString().trim()
    }

    private companion object {
        const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
    }
}
