package com.apkforge.v6

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom

/** Receives the sign-in code that arrives through the apkforge://openrouter link. */
object AuthInbox {
    var code by mutableStateOf<String?>(null)
}

/**
 * "Connect with OpenRouter": opens openrouter.ai in the browser, the user signs in and approves,
 * the browser comes back to this app with a one-time code, and the code is exchanged for the user's own API key.
 * Nothing is stored on any server of ours. The key is saved by AiSettingsStore (encrypted).
 */
object OpenRouterConnect {
    // A small page on the DestroHub site that forwards the code into the app (apkforge://openrouter?code=...)
    const val CALLBACK = "https://destro0007.github.io/windows-phone-launcher/apkforge-connect.html"
    private const val PREFS = "apkforge_openrouter_oauth"

    private fun random(n: Int): String {
        val b = ByteArray(n); SecureRandom().nextBytes(b)
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun challenge(verifier: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(d, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    /** Creates a fresh secret (kept on this phone) and returns the page the user should open. */
    fun startUrl(context: Context): String {
        val verifier = random(48)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("verifier", verifier).apply()
        return Uri.parse("https://openrouter.ai/auth").buildUpon()
            .appendQueryParameter("callback_url", CALLBACK)
            .appendQueryParameter("code_challenge", challenge(verifier))
            .appendQueryParameter("code_challenge_method", "S256")
            .build().toString()
    }

    /** Pulls the code out of a link like apkforge://openrouter?code=abc. Returns null for any other link. */
    fun codeFrom(uri: Uri?): String? {
        if (uri == null || uri.scheme != "apkforge" || uri.host != "openrouter") return null
        return uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
    }

    /** Swaps the one-time code for the user's API key. Run on a background thread. */
    fun exchange(context: Context, code: String): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val verifier = prefs.getString("verifier", null)
            ?: throw IllegalStateException("Start the connection again from this screen (the first step was lost).")
        val c = URL("https://openrouter.ai/api/v1/auth/keys").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 20000; c.readTimeout = 30000
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        val body = JSONObject().put("code", code).put("code_verifier", verifier).put("code_challenge_method", "S256")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val status = c.responseCode
        val text = (if (status < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
        if (status !in 200..299) throw IllegalStateException("OpenRouter said no ($status). The code may have expired (10 minutes). Try Connect again.")
        val key = JSONObject(text).optString("key")
        if (key.isBlank()) throw IllegalStateException("OpenRouter did not return a key.")
        prefs.edit().remove("verifier").apply()
        return key
    }
}
