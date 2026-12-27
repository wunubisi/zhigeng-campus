package com.zhigeng.app.data.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 平台登录态的本地保险箱：AES-256-GCM 密钥由 Android Keystore 托管，密文存私有 SharedPreferences。
 * 这里存的是用户自己在官方页面登录后产生的会话 cookie，不保存账号和密码。
 */
class PlatformCredentialStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("zhigeng_platform_credentials_v1", Context.MODE_PRIVATE)

    @Synchronized
    fun save(platform: SourcePlatform, cookie: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, obtainKey())
        val encrypted = cipher.doFinal(cookie.toByteArray(Charsets.UTF_8))
        val blob = ByteArray(1 + cipher.iv.size + encrypted.size)
        blob[0] = cipher.iv.size.toByte()
        System.arraycopy(cipher.iv, 0, blob, 1, cipher.iv.size)
        System.arraycopy(encrypted, 0, blob, 1 + cipher.iv.size, encrypted.size)
        // 登录态需要在用户马上退出应用时也已经落盘，使用同步提交而不是异步 apply。
        prefs.edit().putString(platform.name, Base64.encodeToString(blob, Base64.NO_WRAP)).commit()
    }

    @Synchronized
    fun get(platform: SourcePlatform): String? {
        val encoded = prefs.getString(platform.name, null) ?: return null
        return try {
            val blob = Base64.decode(encoded, Base64.NO_WRAP)
            if (blob.size < 2) return null
            val ivLength = blob[0].toInt() and 0xFF
            if (ivLength !in 12..16 || blob.size <= 1 + ivLength) return null
            val iv = blob.copyOfRange(1, 1 + ivLength)
            val encrypted = blob.copyOfRange(1 + ivLength, blob.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, obtainKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: Exception) {
            // 密钥轮换、备份恢复不匹配或数据损坏时宁可要求重新登录，也不留一个半坏会话。
            prefs.edit().remove(platform.name).commit()
            null
        }
    }

    @Synchronized
    fun remove(platform: SourcePlatform) {
        prefs.edit().remove(platform.name).commit()
    }

    private fun obtainKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "zhigeng_platform_cookie_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
