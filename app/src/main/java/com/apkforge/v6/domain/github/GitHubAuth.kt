package com.apkforge.v6.domain.github

import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * GitHub OAuth Device Flow (RFC 8628).
 *
 * Usage:
 *   val (userCode, verificationUri, deviceCode, interval) = GitHubAuth.requestDeviceCode(clientId)
 *   // Show userCode and verificationUri to the user, then poll:
 *   val token = GitHubAuth.pollForToken(clientId, deviceCode, interval)
 *
 * The client_id MUST be provided by the user (from their own GitHub OAuth App).
 * APKForge never embeds a client_secret — the Device Flow doesn't require one for
 * public GitHub OAuth Apps, which is a legal Device Flow design.
 *
 * Required OAuth App scopes: repo, workflow
 */
object GitHubAuth {

    /** Public OAuth App client id used when the user has not entered their own. A client id is not a secret. */
    const val DEFAULT_CLIENT_ID = "Ov23liAXGaMHcr1yBZtA"

    data class DeviceCodeResponse(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val expiresIn: Int,
        val interval: Int
    )

    sealed class PollResult {
        data class Success(val token: String, val tokenType: String) : PollResult()
        object Pending : PollResult()
        object SlowDown : PollResult()
        data class Error(val message: String) : PollResult()
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * Step 1: Request a device code.
     * Returns the info the user needs to authorize.
     */
    fun requestDeviceCode(clientId: String): DeviceCodeResponse {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("scope", "repo workflow")
            .build()
        val request = Request.Builder()
            .url("https://github.com/login/device/code")
            .header("Accept", "application/json")
            .post(body)
            .build()

        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string() ?: throw IllegalStateException("Empty response from GitHub")
            if (!resp.isSuccessful) throw IllegalStateException("GitHub Device Code request failed: ${resp.code}")
            val j = JSONObject(text)
            return DeviceCodeResponse(
                deviceCode      = j.getString("device_code"),
                userCode        = j.getString("user_code"),
                verificationUri = j.getString("verification_uri"),
                expiresIn       = j.optInt("expires_in", 900),
                interval        = j.optInt("interval", 5)
            )
        }
    }

    /**
     * Step 2: Poll for the access token.
     * Call this after [interval] seconds until Success or Error(non-pending).
     */
    fun pollForToken(clientId: String, deviceCode: String): PollResult {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("device_code", deviceCode)
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .build()
        val request = Request.Builder()
            .url("https://github.com/login/oauth/access_token")
            .header("Accept", "application/json")
            .post(body)
            .build()

        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string() ?: return PollResult.Error("Empty response")
            if (!resp.isSuccessful) return PollResult.Error("HTTP ${resp.code}")
            val j = JSONObject(text)
            val err = j.optString("error", "")
            return when (err) {
                ""                         -> PollResult.Success(
                    token = j.getString("access_token"),
                    tokenType = j.optString("token_type", "bearer")
                )
                "authorization_pending"    -> PollResult.Pending
                "slow_down"                -> PollResult.SlowDown
                "expired_token"            -> PollResult.Error("The code expired. Please restart.")
                "access_denied"            -> PollResult.Error("Access was denied by the user.")
                else                       -> PollResult.Error(j.optString("error_description", err))
            }
        }
    }

    /** Verify a token and return the GitHub login, or throw on failure. */
    fun verifyToken(token: String): String {
        val request = Request.Builder()
            .url("https://api.github.com/user")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string() ?: throw IllegalStateException("Empty GitHub response")
            if (!resp.isSuccessful) throw IllegalStateException("GitHub auth failed: ${resp.code}")
            return JSONObject(text).getString("login")
        }
    }
}
