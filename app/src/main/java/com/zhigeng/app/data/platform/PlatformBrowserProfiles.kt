package com.zhigeng.app.data.platform

/**
 * 登录页与同步客户端各自明确浏览器身份。
 *
 * 登录页统一用手机 UA，让四个平台返回能在手机上完整操作的移动版页面；
 * 同步客户端仍用平台接口适配过的 UA（学习通、批改网为桌面 UA）。
 * 两边共用 WebView 保存的 Cookie，浏览器身份只决定页面/响应的形态。
 */
object PlatformBrowserProfiles {
    const val MOBILE_ANDROID =
        "Mozilla/5.0 (Linux; Android 16; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
    const val DESKTOP_WINDOWS =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
    const val DESKTOP_WINDOWS_CHAOXING =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

    fun userAgent(platform: SourcePlatform): String = when (platform) {
        SourcePlatform.CHAOXING -> DESKTOP_WINDOWS_CHAOXING
        SourcePlatform.YUKETANG -> MOBILE_ANDROID
        SourcePlatform.TRONCLASS -> MOBILE_ANDROID
        SourcePlatform.PIGAI -> DESKTOP_WINDOWS
    }

    /** 登录页只负责完成官方登录；移动版页面在 WebView 内不需要桌面宽度。 */
    fun loginUserAgent(platform: SourcePlatform): String = when (platform) {
        SourcePlatform.CHAOXING,
        SourcePlatform.YUKETANG,
        SourcePlatform.TRONCLASS,
        SourcePlatform.PIGAI -> MOBILE_ANDROID
    }
}
