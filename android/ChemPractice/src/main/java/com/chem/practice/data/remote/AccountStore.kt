package com.chem.practice.data.remote

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 本地写操作追踪：UserRepository 每次改动 4 张同步表后调用，供同步层判断「本地是否有新变更」。 */
interface LocalChangeTracker {
    fun markDirty()
}

/**
 * 账号与同步元信息。
 *
 * token 用 Android Keystore 中的 AES-GCM 密钥加密后存 SharedPreferences，不落明文；
 * 用户名 / 服务器地址 / 同步基线 / 脏标记本身不敏感，直接存 SharedPreferences。
 */
class AccountStore(context: Context) : LocalChangeTracker {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val username: String? get() = prefs.getString(KEY_USER, null)?.takeIf { it.isNotEmpty() }
    /** 内置云端地址；用户无需填写。若以后换域名，改 DEFAULT_SERVER_URL 即可。 */
    val serverUrl: String get() = prefs.getString(KEY_SERVER, null)?.takeIf { it.isNotEmpty() } ?: DEFAULT_SERVER_URL
    val isLoggedIn: Boolean get() = username != null && !token().isNullOrEmpty()

    /** 上次成功同步时服务端的 updated_at；0 表示从未建立基线。 */
    var lastSyncedAt: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0L)
        set(value) { prefs.edit().putLong(KEY_LAST_SYNC, value).commit() }

    /** 自上次成功同步以来，本地是否有写操作。 */
    var localDirty: Boolean
        get() = prefs.getBoolean(KEY_DIRTY, false)
        set(value) { prefs.edit().putBoolean(KEY_DIRTY, value).commit() }

    override fun markDirty() {
        localDirty = true
    }

    fun setServerUrl(url: String) {
        prefs.edit().putString(KEY_SERVER, normalizeServerUrl(url)).commit()
    }

    fun saveSession(user: String, token: String, server: String) {
        prefs.edit()
            .putString(KEY_USER, user)
            .putString(KEY_SERVER, normalizeServerUrl(server))
            .putLong(KEY_LAST_SYNC, 0L)
            .putBoolean(KEY_DIRTY, true)
            .commit()
        saveToken(token)
    }

    /** 登出只清凭据与同步基线，本地练习数据保留（App 仍然完全离线可用）。 */
    fun clearSession() {
        prefs.edit()
            .remove(KEY_USER)
            .remove(KEY_TOKEN_IV)
            .remove(KEY_TOKEN_CT)
            .putLong(KEY_LAST_SYNC, 0L)
            .putBoolean(KEY_DIRTY, false)
            .commit()
    }

    fun token(): String? {
        val iv = prefs.getString(KEY_TOKEN_IV, null) ?: return null
        val cipherText = prefs.getString(KEY_TOKEN_CT, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, decode(iv)))
            String(cipher.doFinal(decode(cipherText)), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private fun saveToken(token: String) {
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        prefs.edit()
            .putString(KEY_TOKEN_IV, encode(cipher.iv))
            .putString(KEY_TOKEN_CT, encode(cipher.doFinal(token.toByteArray(Charsets.UTF_8))))
            .commit()
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(spec)
            generateKey()
        }
    }

    companion object {
        /** 项目部署的 Cloudflare Pages 域名，登录/同步固定使用此地址。 */
        const val DEFAULT_SERVER_URL = "https://high-school-chemistry.pages.dev"

        private const val PREFS_NAME = "chem_cloud_prefs"
        private const val KEY_USER = "username"
        private const val KEY_SERVER = "server_url"
        private const val KEY_TOKEN_IV = "token_iv"
        private const val KEY_TOKEN_CT = "token_ct"
        private const val KEY_LAST_SYNC = "last_synced_at"
        private const val KEY_DIRTY = "local_dirty"

        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "chem_cloud_token_v1"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        private fun encode(bytes: ByteArray): String =
            Base64.encodeToString(bytes, Base64.NO_WRAP)

        private fun decode(text: String): ByteArray =
            Base64.decode(text, Base64.NO_WRAP)

        /** 用户可输入 pages.dev 域名或完整 URL；统一去掉尾部斜杠并补 https。 */
        fun normalizeServerUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
    }
}
