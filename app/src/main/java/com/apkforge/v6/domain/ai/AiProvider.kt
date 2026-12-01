package com.apkforge.v6.domain.ai

/** Common interface for all AI providers. */
interface AiProvider {
    val name: String

    /** List available models. May block. */
    fun listModels(): List<AiModel>

    /** Send a chat and return the assistant text. May block. */
    fun chat(model: String, systemPrompt: String, messages: List<ChatMessage>): String

    /** Quick connectivity test. Returns null on success, error string on failure. */
    fun test(model: String): String?
}

data class AiModel(
    val id: String,
    val displayName: String,
    val contextLength: Int = 0,
    val isFree: Boolean = false
)

data class ChatMessage(val role: String, val content: String) {
    companion object {
        fun user(text: String) = ChatMessage("user", text)
        fun assistant(text: String) = ChatMessage("assistant", text)
        fun system(text: String) = ChatMessage("system", text)
    }
}

object AiProviderName {
    const val OPENROUTER = "openrouter"
    const val GEMINI     = "gemini"
    const val GROQ       = "groq"
}
