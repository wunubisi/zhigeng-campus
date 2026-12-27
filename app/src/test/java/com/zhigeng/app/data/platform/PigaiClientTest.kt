package com.zhigeng.app.data.platform

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private data class PigaiRecordedRequest(
    val url: String,
    val cookie: String,
)

private class PigaiFakeTransport(
    private val respond: (url: String, cookie: String) -> HttpResult,
) : HttpTransport {
    val requests = mutableListOf<PigaiRecordedRequest>()

    override suspend fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): HttpResult {
        val cookie = headers["Cookie"].orEmpty()
        requests += PigaiRecordedRequest(url, cookie)
        return respond(url, cookie)
    }
}

class PigaiClientTest {
    private val now = shMillis("2026-12-27T12:00:00+08:00")
    private val pendingJson =
        """{"error":"0","data":{"requestInfo":[{"request_id":"501","title":"期中作文","valid_end_time":"2026-12-31 23:59:00"}]}}"""
    private val completedJson = """{"error":"0","data":{"essayList":[]}}"""

    @Test
    fun `fetch saves all rotated session cookies and sends them on the next request`() = runBlocking {
        val transport = PigaiFakeTransport { url, _ ->
            if (url.contains("waitComplete")) {
                HttpResult(200, pendingJson, listOf("_JUKU_USER=refreshed; Path=/; HttpOnly"))
            } else {
                HttpResult(200, completedJson, listOf("SERVERID=s2; Path=/"))
            }
        }

        val result = PigaiClient(transport).fetch(
            "_JUKU_USER=old; PHPSESSID=p1; SERVERID=s1",
            now,
        )

        assertEquals(1, result.assignments.size)
        assertEquals("期中作文", result.assignments.single().title)
        assertEquals(
            "_JUKU_USER=refreshed; PHPSESSID=p1; SERVERID=s2",
            result.refreshedCookie,
        )
        assertEquals(2, transport.requests.size)
        val secondRequestCookie = transport.requests[1].cookie
        assertTrue(secondRequestCookie.contains("_JUKU_USER=refreshed"))
        assertTrue(secondRequestCookie.contains("PHPSESSID=p1"))
        assertTrue(secondRequestCookie.contains("SERVERID=s1"))
    }

    @Test
    fun `fetch does not report a rotation when the session header is unchanged`() = runBlocking {
        val transport = PigaiFakeTransport { url, _ ->
            if (url.contains("waitComplete")) {
                HttpResult(200, pendingJson, listOf("_JUKU_USER=session; Path=/"))
            } else {
                HttpResult(200, completedJson, listOf("SERVERID=s1; Path=/"))
            }
        }

        val result = PigaiClient(transport).fetch("_JUKU_USER=session; SERVERID=s1", now)

        assertEquals(1, result.assignments.size)
        assertNull(result.refreshedCookie)
    }
}
