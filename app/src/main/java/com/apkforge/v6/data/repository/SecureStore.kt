package com.apkforge.v6.data.repository

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.util.Base64

/**
 * AES-GCM encrypted SharedPreferences using the Android Keystore.
 * Keys are NEVER written to disk unencrypted.
 */
class SecureStore(context: Context) {

    companion object {
        private const val KEYSTORE_ALIAS  = "apkforge_v4_key"
        private const val PREFS_FILE      = "apkforge_secure"
        private const val KEY_GITHUB_TOKEN     = "github_token"
        private const val KEY_OPENROUTER_KEY   = "openrouter_key"
        private const val KEY_GEMINI_KEY       = "gemini_key"
        private const val KEY_GROQ_KEY         = "groq_key"
        private const val KEY_GITHUB_CLIENT_ID = "github_client_id"   // set by user if self-hosting OAuth
    }

    private val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    // ── Keystore helpers ──────────────────────────────────────
    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv   = cipher.iv
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = iv + data
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val iv   = combined.sliceArray(0..11)
        val data = combined.sliceArray(12 until combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    // ── Public API ────────────────────────────────────────────
    private fun store(key: String, value: String) {
        if (value.isBlank()) prefs.edit().remove(key).apply()
        else prefs.edit().putString(key, encrypt(value)).apply()
    }

    private fun load(key: String): String =
        try { prefs.getString(key, null)?.let { decrypt(it) } ?: "" }
        catch (e: Exception) { "" }

    var githubToken: String
        get() = load(KEY_GITHUB_TOKEN)
        set(v) = store(KEY_GITHUB_TOKEN, v)

    var openRouterKey: String
        get() = load(KEY_OPENROUTER_KEY)
        set(v) = store(KEY_OPENROUTER_KEY, v)

    var geminiKey: String
        get() = load(KEY_GEMINI_KEY)
        set(v) = store(KEY_GEMINI_KEY, v)

    var groqKey: String
        get() = load(KEY_GROQ_KEY)
        set(v) = store(KEY_GROQ_KEY, v)

    var githubClientId: String
        get() = load(KEY_GITHUB_CLIENT_ID)
        set(v) = store(KEY_GITHUB_CLIENT_ID, v)

    fun clearAll() { prefs.edit().clear().apply() }

    fun hasGitHubToken() = githubToken.isNotBlank()
    fun hasAnyAiKey() = openRouterKey.isNotBlank() || geminiKey.isNotBlank() || groqKey.isNotBlank()

    // ── Method-style accessors (used by AppViewModel, SettingsScreen) ─────────
    @JvmName("readGithubToken") fun getGithubToken(): String? = load(KEY_GITHUB_TOKEN).ifBlank { null }
    fun storeGithubToken(v: String) = store(KEY_GITHUB_TOKEN, v)
    fun clearGithubToken() = store(KEY_GITHUB_TOKEN, "")

    @JvmName("readOpenRouterKey") fun getOpenRouterKey(): String? = load(KEY_OPENROUTER_KEY).ifBlank { null }
    fun storeOpenRouterKey(v: String) = store(KEY_OPENROUTER_KEY, v)

    @JvmName("readGeminiKey") fun getGeminiKey(): String? = load(KEY_GEMINI_KEY).ifBlank { null }
    fun storeGeminiKey(v: String) = store(KEY_GEMINI_KEY, v)

    @JvmName("readGroqKey") fun getGroqKey(): String? = load(KEY_GROQ_KEY).ifBlank { null }
    fun storeGroqKey(v: String) = store(KEY_GROQ_KEY, v)

    @JvmName("readGithubClientId") fun getGithubClientId(): String? = load(KEY_GITHUB_CLIENT_ID).ifBlank { null }
    fun storeGithubClientId(v: String) = store(KEY_GITHUB_CLIENT_ID, v)
}
