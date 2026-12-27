package com.zhigeng.app.data.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformBrowserProfilesTest {
    @Test
    fun `学习通客户端使用桌面 Chrome 141 而登录页用移动版`() {
        val ua = PlatformBrowserProfiles.userAgent(SourcePlatform.CHAOXING)
        assertEquals(PlatformBrowserProfiles.DESKTOP_WINDOWS_CHAOXING, ua)
        assertTrue(ua.contains("Chrome/141.0.0.0"))
        assertEquals(
            PlatformBrowserProfiles.MOBILE_ANDROID,
            PlatformBrowserProfiles.loginUserAgent(SourcePlatform.CHAOXING),
        )
    }

    @Test
    fun `雨课堂使用移动浏览器身份`() {
        val ua = PlatformBrowserProfiles.userAgent(SourcePlatform.YUKETANG)
        assertEquals(PlatformBrowserProfiles.MOBILE_ANDROID, ua)
        assertTrue(ua.contains("Mobile Safari"))
    }

    @Test
    fun `学在重邮使用移动浏览器身份`() {
        val ua = PlatformBrowserProfiles.userAgent(SourcePlatform.TRONCLASS)
        assertEquals(PlatformBrowserProfiles.MOBILE_ANDROID, ua)
    }

    @Test
    fun `批改网使用桌面 Chrome 131`() {
        val ua = PlatformBrowserProfiles.userAgent(SourcePlatform.PIGAI)
        assertEquals(PlatformBrowserProfiles.DESKTOP_WINDOWS, ua)
        assertTrue(ua.contains("Chrome/131.0"))
    }

    @Test
    fun `四个登录页都用手机 UA 打开官方移动版`() {
        SourcePlatform.entries.forEach { platform ->
            assertEquals(
                PlatformBrowserProfiles.MOBILE_ANDROID,
                PlatformBrowserProfiles.loginUserAgent(platform),
            )
        }
    }

    @Test
    fun `雨课堂和批改网登录入口指向仍可用的移动版`() {
        assertEquals("https://www.yuketang.cn/web/login", SourcePlatform.YUKETANG.loginUrl)
        assertEquals("https://m.pigai.org/?c=m&a=login", SourcePlatform.PIGAI.loginUrl)
    }
}
