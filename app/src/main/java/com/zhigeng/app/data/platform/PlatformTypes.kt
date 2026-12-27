package com.zhigeng.app.data.platform

/**
 * 知更主动接入的平台。学习通、雨课堂、学在重邮、批改网的登录入口都由用户自己打开并授权。
 * 登录页只用于把作业带回本机，不保存账号密码。
 */
enum class SourcePlatform(
    val code: String,
    val label: String,
    val loginUrl: String,
    val cookieProbeUrl: String,
    val cookieName: String,
    val available: Boolean,
) {
    CHAOXING(
        "chaoxing", "学习通",
        "https://passport2.chaoxing.com/login?fid=&refer=https%3A%2F%2Fi.xuexitong.com",
        "https://mooc1-api.chaoxing.com", "", true,
    ),
    YUKETANG(
        "yuketang", "雨课堂", "https://www.yuketang.cn/web/login",
        "https://changjiang.yuketang.cn/", "sessionid", true,
    ),
    TRONCLASS(
        "tronclass", "学在重邮", "http://lms.tc.cqupt.edu.cn/user/index",
        "http://lms.tc.cqupt.edu.cn/", "session", true,
    ),
    PIGAI(
        "pigai", "批改网", "https://m.pigai.org/?c=m&a=login",
        "https://www.pigai.org/", "_JUKU_USER", true,
    );

    companion object {
        fun fromCode(code: String?): SourcePlatform? = entries.firstOrNull { it.code == code }
    }
}

/** 各平台协议层最终只交这一种统一形状。 */
data class PlatformAssignment(
    val dedupKey: String,
    val title: String,
    val course: String,
    val dueAt: Long?,
    val submitted: Boolean?,
    val requirement: String = "",
    val sourceUrl: String? = null,
)

data class PlatformSyncResult(
    val assignments: List<PlatformAssignment>,
    /** 平台在响应里轮换了会话时，用新值覆盖本地加密保存的那一份。 */
    val refreshedCookie: String? = null,
    val warning: String? = null,
)

open class PlatformException(message: String) : Exception(message)
class PlatformAuthException(message: String) : PlatformException(message)
class PlatformDataException(message: String) : PlatformException(message)
