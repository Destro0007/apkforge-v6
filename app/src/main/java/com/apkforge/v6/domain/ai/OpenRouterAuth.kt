package com.apkforge.v6.domain.ai

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/**
 * "Sign in with OpenRouter" using OAuth PKCE (no app registration and no client secret).
 *
 * Headless mode: we omit callback_url, so OpenRouter shows a one-time code after the user authorizes.
 * The user copies it, returns to the app, and we exchange code + verifier for the user's own API key.
 */
object OpenRouterAuth {
    private const val B64 = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** 64-character URL-safe random string (RFC 7636 allows 43-128). */
    fun newVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, B64)
    }

    /** BASE64URL(SHA256(verifier)), RFC 7636 "S256". */
    fun challenge(verifier: String): String =
        Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            B64
        )

    fun authUrl(challenge: String): String =
        "https://openrouter.ai/auth?code_challenge=$challenge&code_challenge_method=S256"

    /** Exchange the code shown by OpenRouter for the user's API key. */
    fun exchange(code: String, verifier: String): String {
        val json = JSONObject()
            .put("code", code)
            .put("code_verifier", verifier)
            .put("code_challenge_method", "S256")
        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/auth/keys")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(
                    "OpenRouter sign-in failed (HTTP ${resp.code}). The code may have expired or been used already - tap Sign in again."
                )
            }
            val key = JSONObject(text).optString("key", "")
            if (key.isBlank()) throw IllegalStateException("OpenRouter did not return a key. Please try again.")
            return key
        }
    }
}
