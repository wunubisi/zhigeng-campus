package com.zhigeng.app.data.platform

import com.zhigeng.app.data.platform.ChaoxingParser.toAssignment
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI

/**
 * 学习通只读同步：课程列表先验证登录态，再取作业列表、逐条补齐未交作业的截止时间，
 * 最后取考试列表并合并进同一份清单。登录只发生在官方 WebView，不处理账号密码。
 */
class ChaoxingClient(private val http: HttpTransport = UrlConnectionTransport()) {
    private val baseUrl = BASE_URL

    suspend fun fetch(cookie: String, now: Long = System.currentTimeMillis()): PlatformSyncResult {
        val jar = CookieJar(cookie)
        if (jar.header().isBlank()) throw PlatformAuthException(AUTH_EXPIRED)
        val originalCookie = jar.header()
        val bag = ChaoxingParser.Warnings()

        // 课程列表同时是会话是否有效的唯一硬判据；不要只靠某个固定 Cookie 名字。
        val courseNames = fetchCourses(jar)
        val assignments = mutableListOf<PlatformAssignment>()

        val workResponse = request(
            method = "GET",
            url = "$baseUrl/work/stu-work?ut=s",
            headers = dataHeaders(jar),
        )
        jar.absorb(workResponse.setCookies)
        if (workResponse.code in AUTH_CODES || workResponse.code in REDIRECT_CODES) {
            throw PlatformAuthException(AUTH_EXPIRED)
        }
        if (workResponse.code !in 200..299) {
            throw PlatformDataException("学习通作业列表暂时无法访问（${workResponse.code}）")
        }
        if (looksLikeLoginHtml(workResponse.body)) throw PlatformAuthException(AUTH_EXPIRED)

        val workPage = ChaoxingParser.parseWorkPage(workResponse.body)
        bag.addAll(workPage.warnings)
        for (item in workPage.items) {
            // 学习通只作为“还没交的近期待办”来源：平台已完成/已交的作业不再收录，
            // 需要继续完善的内容由用户手动记成备忘，避免已完成列表越积越长。
            if (item.submitted == true) continue
            var detail: ChaoxingParser.DetailDeadline? = null
            try {
                detail = ChaoxingParser.parseDetailDeadline(fetchDetail(jar, item.detailUrl))
            } catch (e: PlatformAuthException) {
                throw e
            } catch (e: PlatformException) {
                bag.add("作业「${item.title}」详情暂未读取")
            }
            val deadline = ChaoxingParser.resolveWorkDeadline(item, detail, now)
            deadline.warning?.let(bag::add)
            if (!PlatformRules.isWithinUpcomingMonths(deadline.dueAt, now)) continue
            val mappedCourse = courseNames[item.courseId]?.trim().orEmpty()
                .ifBlank { item.courseName.trim() }
                .ifBlank {
                    bag.add("作业「${item.title}」的课程名暂未识别")
                    "课程 ${item.courseId}"
                }
            assignments += PlatformAssignment(
                dedupKey = item.dedupKey,
                title = item.title,
                course = mappedCourse,
                dueAt = deadline.dueAt,
                submitted = item.submitted,
                requirement = "",
                sourceUrl = item.detailUrl,
            )
        }

        val exams = try {
            fetchExams(jar, bag)
        } catch (e: PlatformAuthException) {
            throw e
        } catch (e: PlatformException) {
            bag.add("学习通考试列表暂未读取")
            emptyList()
        }
        for (exam in exams) {
            if (exam.submitted == true) continue
            if (!PlatformRules.isWithinUpcomingMonths(exam.endAt, now)) continue
            val courseName = courseNames[exam.courseId]?.trim().orEmpty()
            assignments += exam.toAssignment(courseName)
        }

        val refreshed = jar.header().takeIf { it != originalCookie }
        return PlatformSyncResult(
            assignments = assignments.distinctBy { it.dedupKey },
            refreshedCookie = refreshed,
            warning = bag.text(),
        )
    }

    private suspend fun fetchCourses(jar: CookieJar): Map<String, String> {
        val response = request(
            method = "GET",
            url = "$baseUrl/mycourse/backclazzdata?view=json&rss=1",
            headers = dataHeaders(jar),
        )
        jar.absorb(response.setCookies)
        if (response.code in AUTH_CODES || response.code in REDIRECT_CODES) {
            throw PlatformAuthException(AUTH_EXPIRED)
        }
        if (response.code !in 200..299) {
            throw PlatformDataException("学习通课程列表暂时无法访问（${response.code}）")
        }
        val trimmed = response.body.trim()
        if (trimmed.startsWith("<")) throw PlatformAuthException(AUTH_EXPIRED)
        val json = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: throw PlatformDataException("学习通课程列表格式无法识别")
        when (val result = json.scalar("result")) {
            "1" -> Unit
            "0" -> {
                val message = json.scalar("msg")
                throw PlatformAuthException(
                    if (message.isNotEmpty()) "学习通登录已失效：$message" else AUTH_EXPIRED,
                )
            }
            else -> throw PlatformDataException("学习通课程列表返回异常（result=${result.ifEmpty { "空" }}）")
        }
        val names = mutableMapOf<String, String>()
        val channels = json.optJSONArray("channelList") ?: JSONArray()
        for (i in 0 until channels.length()) {
            val channel = channels.optJSONObject(i) ?: continue
            val content = channel.optJSONObject("content") ?: continue
            val course = content.optJSONObject("course") ?: continue
            val entries = course.optJSONArray("data") ?: continue
            for (j in 0 until entries.length()) {
                val entry = entries.optJSONObject(j) ?: continue
                val id = entry.scalar("id")
                if (id.isEmpty()) continue
                val name = entry.scalar("name")
                if (name.isNotEmpty()) names.putIfAbsent(id, name)
            }
        }
        return names
    }

    private suspend fun fetchDetail(jar: CookieJar, rawUrl: String): String {
        var current = ChaoxingParser.absoluteUrl(baseUrl, rawUrl)
        if (current.isBlank()) throw PlatformDataException("学习通作业详情缺少链接")
        for (hops in 0..MAX_DETAIL_REDIRECTS) {
            if (isLoginLocation(current)) throw PlatformAuthException(AUTH_EXPIRED)
            val response = request("GET", current, dataHeaders(jar))
            jar.absorb(response.setCookies)
            if (response.code in AUTH_CODES) throw PlatformAuthException(AUTH_EXPIRED)
            if (response.code in REDIRECT_CODES) {
                if (hops >= MAX_DETAIL_REDIRECTS) {
                    throw PlatformDataException("学习通作业详情跳转次数过多")
                }
                val rawLocation = response.location?.trim().orEmpty()
                if (rawLocation.isEmpty()) throw PlatformDataException("学习通作业详情跳转缺少地址")
                val location = ChaoxingParser.unescapeHtml(rawLocation)
                val next = runCatching { URI(current).resolve(location).toString() }
                    .getOrElse { ChaoxingParser.absoluteUrl(baseUrl, location) }
                if (isLoginLocation(next)) throw PlatformAuthException(AUTH_EXPIRED)
                current = next
                continue
            }
            if (response.code !in 200..299) {
                throw PlatformDataException("学习通作业详情暂时无法访问（${response.code}）")
            }
            if (looksLikeLoginHtml(response.body)) throw PlatformAuthException(AUTH_EXPIRED)
            return response.body
        }
        throw PlatformDataException("学习通作业详情跳转次数过多")
    }

    private suspend fun fetchExams(
        jar: CookieJar,
        bag: ChaoxingParser.Warnings,
    ): List<ChaoxingParser.ExamItem> {
        var start = 0
        var pages = 0
        var expectedTotal: Int? = null
        var pageSize: Int? = null
        val found = LinkedHashMap<String, ChaoxingParser.ExamItem>()

        while (true) {
            if (pages >= MAX_EXAM_PAGES) {
                bag.add("考试列表页数较多，已读取前 $MAX_EXAM_PAGES 页")
                break
            }
            val response = request(
                method = "POST",
                url = "$baseUrl/exam-ans/exam/test/examcode/examlist?edition=0&nohead=0&fid=",
                headers = dataHeaders(jar) + ("Content-Type" to "application/x-www-form-urlencoded"),
                body = "status=-1&clientexam=-1&sw=&start=$start&nohead=0&fid=",
            )
            jar.absorb(response.setCookies)
            if (response.code in AUTH_CODES || response.code in REDIRECT_CODES) {
                throw PlatformAuthException(AUTH_EXPIRED)
            }
            if (response.code !in 200..299) {
                throw PlatformDataException("学习通考试列表暂时无法访问（${response.code}）")
            }
            val page = ChaoxingParser.parseExamPage(response.body, baseUrl)
            if (!page.recognized) {
                if (looksLikeExamLoginPage(response.body)) throw PlatformAuthException(AUTH_EXPIRED)
                bag.add("考试列表暂时无法读取")
                break
            }
            bag.addAll(page.warnings)
            if (expectedTotal == null) {
                expectedTotal = page.expectedTotal
                pageSize = page.pageSize
            }
            for (item in page.items) {
                val key = item.dedupId
                if (key !in found) found[key] = item
            }
            pages++

            val total = expectedTotal
            val size = pageSize
            if (total == null || size == null || (total > 0 && size <= 0)) break
            if (total == 0) break
            start += size
            if (start >= total) break
            if (page.items.isEmpty()) {
                bag.add("考试列表读取不完整")
                break
            }
        }
        val expected = expectedTotal
        if (expected != null && found.size < expected) {
            bag.add("考试列表可能不完整（已读到 ${found.size} / $expected 项）")
        }
        return found.values.toList()
    }

    private suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String? = null,
    ): HttpResult = try {
        http.execute(method, url, headers, body)
    } catch (e: IOException) {
        throw PlatformException("网络连接失败，请检查网络后重试")
    }

    private fun dataHeaders(jar: CookieJar): Map<String, String> = buildMap {
        put("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
        put("User-Agent", PlatformBrowserProfiles.userAgent(SourcePlatform.CHAOXING))
        if (jar.header().isNotBlank()) put("Cookie", jar.header())
    }

    private fun looksLikeLoginHtml(body: String): Boolean =
        body.contains("请重新登录") || body.contains("fanyalogin")

    private fun looksLikeExamLoginPage(body: String): Boolean =
        looksLikeLoginHtml(body) || body.contains("passport2")

    private fun isLoginLocation(raw: String): Boolean {
        val uri = runCatching { URI(raw) }.getOrNull()
        val host = uri?.host.orEmpty()
        val path = uri?.path.orEmpty()
        return host.contains("passport", ignoreCase = true) ||
            path.contains("login", ignoreCase = true)
    }

    private fun JSONObject.scalar(key: String): String {
        if (!has(key) || isNull(key)) return ""
        val value = opt(key)
        if (value is JSONObject || value is JSONArray) return ""
        return value?.toString()?.trim().orEmpty()
    }

    private companion object {
        const val BASE_URL = "https://mooc1-api.chaoxing.com"
        const val AUTH_EXPIRED = "登录已过期，请重新连接学习通"
        const val MAX_DETAIL_REDIRECTS = 5
        const val MAX_EXAM_PAGES = 50
        val AUTH_CODES = setOf(401, 403)
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
