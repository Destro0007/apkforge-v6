package com.apkforge.v6.domain.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GroqProvider(private val apiKey: String) : AiProvider {

    override val name = AiProviderName.GROQ

    companion object {
        private val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

        val KNOWN_MODELS = listOf(
            AiModel("llama-3.3-70b-versatile",   "Llama 3.3 70B",          128000, false),
            AiModel("llama3-8b-8192",             "Llama 3 8B",             8192,   false),
            AiModel("llama3-70b-8192",            "Llama 3 70B",            8192,   false),
            AiModel("mixtral-8x7b-32768",         "Mixtral 8x7B",           32768,  false),
            AiModel("gemma2-9b-it",               "Gemma 2 9B",             8192,   false),
        )
    }

    override fun listModels(): List<AiModel> {
        return try {
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/models")
                .header("Authorization", "Bearer $apiKey")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return KNOWN_MODELS
                val data = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return KNOWN_MODELS
                (0 until data.length()).map { i ->
                    val m = data.getJSONObject(i)
                    AiModel(m.getString("id"), m.optString("id"), 0, false)
                }.ifEmpty { KNOWN_MODELS }
            }
        } catch (e: Exception) { KNOWN_MODELS }
    }

    override fun chat(model: String, systemPrompt: String, messages: List<ChatMessage>): String {
        val messagesArr = JSONArray()
        messagesArr.put(JSONObject().put("role", "system").put("content", systemPrompt))
        for (m in messages) messagesArr.put(JSONObject().put("role", m.role).put("content", m.content))

        val body = JSONObject()
            .put("model", model)
            .put("temperature", 0.2)
            .put("messages", messagesArr)

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()

        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = try { JSONObject(text).optJSONObject("error")?.optString("message", "").orEmpty() } catch (_: Exception) { "" }
                throw AiException(when (resp.code) {
                    401 -> "Invalid Groq API key."
                    429 -> "Groq rate limit reached."
                    else -> "Groq ${resp.code}: ${msg.take(120)}"
                })
            }
            val content = JSONObject(text)
                .optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content", "")
                ?: throw AiException("Could not parse Groq response")
            if (content.isBlank()) throw AiException("Empty Groq reply")
            return content
        }
    }

    override fun test(model: String): String? = try {
        chat(model, "You are a test.", listOf(ChatMessage.user("Reply with OK.")))
        null
    } catch (e: Exception) { e.message }
}
