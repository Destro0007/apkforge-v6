package com.apkforge.v6.domain.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiProvider(private val apiKey: String) : AiProvider {

    override val name = AiProviderName.GEMINI

    companion object {
        private val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .build()
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

        val KNOWN_MODELS = listOf(
            AiModel("gemini-2.0-flash",         "Gemini 2.0 Flash",         1048576, false),
            AiModel("gemini-2.0-flash-lite",    "Gemini 2.0 Flash Lite",    1048576, false),
            AiModel("gemini-1.5-flash",         "Gemini 1.5 Flash",         1048576, false),
            AiModel("gemini-1.5-flash-8b",      "Gemini 1.5 Flash 8B",      1048576, false),
            AiModel("gemini-1.5-pro",           "Gemini 1.5 Pro",           2097152, false),
        )
    }

    override fun listModels(): List<AiModel> = KNOWN_MODELS

    override fun chat(model: String, systemPrompt: String, messages: List<ChatMessage>): String {
        val contentsArr = JSONArray()
        for (m in messages) {
            val role = if (m.role == "assistant") "model" else "user"
            contentsArr.put(JSONObject()
                .put("role", role)
                .put("parts", JSONArray().put(JSONObject().put("text", m.content)))
            )
        }
        val systemInstruction = JSONObject()
            .put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))

        val body = JSONObject()
            .put("systemInstruction", systemInstruction)
            .put("contents", contentsArr)
            .put("generationConfig", JSONObject()
                .put("temperature", 0.2)
                .put("maxOutputTokens", 8192)
            )

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()

        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = try { JSONObject(text).optJSONObject("error")?.optString("message", "").orEmpty() } catch (_: Exception) { "" }
                throw AiException(when (resp.code) {
                    400 -> "Invalid request: ${msg.take(120)}"
                    403 -> "Gemini API key is invalid."
                    429 -> "Gemini rate limit reached."
                    else -> "Gemini ${resp.code}: ${msg.take(120)}"
                })
            }
            val candidates = JSONObject(text).optJSONArray("candidates")
                ?: throw AiException("No candidates in Gemini response")
            val content = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts")
                ?.getJSONObject(0)
                ?.optString("text", "")
                ?: throw AiException("Could not parse Gemini response")
            if (content.isBlank()) throw AiException("Empty Gemini reply")
            return content
        }
    }

    override fun test(model: String): String? = try {
        chat(model, "You are a test.", listOf(ChatMessage.user("Reply with OK.")))
        null
    } catch (e: Exception) { e.message }
}
