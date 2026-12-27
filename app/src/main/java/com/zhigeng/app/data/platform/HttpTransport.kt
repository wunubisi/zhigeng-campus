package com.zhigeng.app.data.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class HttpResult(
    val code: Int,
    val body: String,
    val setCookies: List<String>,
    /** 不自动跟随重定向时保留服务端给的下一跳；没有 Location 时为 null。 */
    val location: String? = null,
)

interface HttpTransport {
    suspend fun execute(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
    ): HttpResult
}

/** 只依赖系统 HttpURLConnection，省掉额外网络依赖，包体也不变重。 */
class UrlConnectionTransport : HttpTransport {
    override suspend fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): HttpResult = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method.uppercase()
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 25_000
            useCaches = false
            setRequestProperty("Accept-Encoding", "identity")
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { stream -> stream.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val cookies = mutableListOf<String>()
            connection.headerFields.forEach { (name, values) ->
                if (name.equals("Set-Cookie", ignoreCase = true)) {
                    values?.forEach { cookies += it }
                }
            }
            HttpResult(
                code = code,
                body = text,
                setCookies = cookies,
                location = connection.getHeaderField("Location"),
            )
        } finally {
            connection.disconnect()
        }
    }
}

/** 轻量 Cookie 汇总：处理批改网这种需要多个 cookie 一起回放的平台。 */
class CookieJar(raw: String? = null) {
    private val values = LinkedHashMap<String, String>()

    init {
        raw.orEmpty().split(';', '\n').forEach { piece ->
            val eq = piece.indexOf('=')
            if (eq > 0) {
                val name = piece.substring(0, eq).trim()
                val value = piece.substring(eq + 1).trim()
                if (name.isNotEmpty() && value.isNotEmpty()) values[name] = value
            }
        }
    }

    fun header(): String = values.entries.joinToString("; ") { "${it.key}=${it.value}" }
    fun value(name: String): String? = values[name]
    fun has(name: String): Boolean = !value(name).isNullOrBlank()

    fun absorb(setCookies: List<String>) {
        for (line in setCookies) {
            val first = line.substringBefore(';')
            val eq = first.indexOf('=')
            if (eq <= 0) continue
            val name = first.substring(0, eq).trim()
            val value = first.substring(eq + 1).trim()
            if (name.isEmpty()) continue
            if (value.isEmpty()) values.remove(name) else values[name] = value
        }
    }
}
