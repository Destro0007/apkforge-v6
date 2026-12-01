package com.apkforge.v6.domain.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class OpenRouterProvider(private val apiKey: String) : AiProvider {

    override val name = AiProviderName.OPENROUTER

    companion object {
        private val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

        val FALLBACK_FREE_MODELS = listOf(
            AiModel("qwen/qwen3-coder:free",                     "Qwen3 Coder",          32768,  true),
            AiModel("deepseek/deepseek-chat-v3-0324:free",       "DeepSeek Chat v3",     65536,  true),
            AiModel("meta-llama/llama-3.3-70b-instruct:free",    "Llama 3.3 70B",        131072, true),
            AiModel("google/gemini-2.0-flash-exp:free",          "Gemini 2.0 Flash",     1048576,true),
            AiModel("microsoft/phi-4:free",                      "Phi-4",                16384,  true),
        )
    }

    override fun listModels(): List<AiModel> {
        return try {
            val request = Request.Builder()
                .url("https://openrouter.ai/api/v1/models")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return FALLBACK_FREE_MODELS
                val data = JSONObject(resp.body?.string().orEmpty()).getJSONArray("data")
                val free = mutableListOf<AiModel>()
                val paid = mutableListOf<AiModel>()
                for (i in 0 until data.length()) {
                    val m = data.getJSONObject(i)
                    val pricing = m.optJSONObject("pricing") ?: continue
                    val p = pricing.optString("prompt", "1").toDoubleOrNull() ?: continue
                    val c = pricing.optString("completion", "1").toDoubleOrNull() ?: continue
                    val id = m.getString("id")
                    if (id.contains("embed") || id.contains("moderation")) continue
                    val modality = m.optJSONObject("architecture")?.optString("modality").orEmpty()
                    if (modality.isNotEmpty() && !modality.endsWith("->text")) continue
                    val ctx = m.optInt("context_length", 0)
                    val name = m.optString("name", id)
                    val isFree = (p == 0.0 && c == 0.0)
                    val model = AiModel(id, name, ctx, isFree)
                    if (isFree) free.add(model) else paid.add(model)
                }
                (free.sortedByDescending { score(it) } + paid.sortedByDescending { it.contextLength })
                    .ifEmpty { FALLBACK_FREE_MODELS }
            }
        } catch (e: Exception) {
            FALLBACK_FREE_MODELS
        }
    }

    private fun score(m: AiModel): Int {
        val id = m.id.lowercase()
        var s = minOf(m.contextLength / 4000, 40)
        if ("coder" in id) s += 100
        if (listOf("qwen", "deepseek", "glm", "kimi", "llama-3.3", "gemini-2").any { it in id }) s += 25
        if (Regex("""\b(0\.5|1|1\.5|3|4|7|8)b\b""").containsMatchIn(id)) s -= 80
        return s
    }

    override fun chat(model: String, systemPrompt: String, messages: List<ChatMessage>): String {
        val messagesArr = JSONArray()
        messagesArr.put(JSONObject().put("role", "system").put("content", systemPrompt))
        for (m in messages) {
            messagesArr.put(JSONObject().put("role", m.role).put("content", m.content))
        }
        val body = JSONObject()
            .put("model", model)
            .put("temperature", 0.2)
            .put("messages", messagesArr)

        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("HTTP-Referer", "https://github.com/apkforge-v2")
            .header("X-Title", "APKForge v2")
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()

        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = try { JSONObject(text).optJSONObject("error")?.optString("message", "").orEmpty() } catch (_: Exception) { "" }
                throw AiException(friendlyError(resp.code, errMsg))
            }
            val j = JSONObject(text)
            j.optJSONObject("error")?.let { throw AiException(it.optString("message", "AI error")) }
            val choice = j.optJSONArray("choices")?.optJSONObject(0)
                ?: throw AiException("Empty AI reply")
            if (choice.optString("finish_reason") == "length")
                throw AiException("Reply was cut off. Try a model with a larger context window.")
            val content = choice.optJSONObject("message")?.optString("content", "") ?: ""
            if (content.isBlank()) throw AiException("Empty AI reply")
            return content
        }
    }

    override fun test(model: String): String? = try {
        chat(model, "You are a test.", listOf(ChatMessage.user("Reply with OK.")))
        null
    } catch (e: Exception) { e.message }

    private fun friendlyError(code: Int, msg: String) = when (code) {
        401 -> "OpenRouter rejected the API key."
        402 -> "This model requires credits. Try a free model."
        404 -> "Model not available. Enable free models at openrouter.ai/settings/privacy."
        429 -> "Rate limited. Wait a moment and try again."
        else -> "OpenRouter $code: ${msg.take(120)}"
    }
}
