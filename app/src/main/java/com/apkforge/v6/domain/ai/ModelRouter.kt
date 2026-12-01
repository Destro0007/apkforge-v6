package com.apkforge.v6.domain.ai

/**
 * ModelRouter — picks the right free AI model for each task.
 *
 * Different tasks need different model strengths:
 *   - Code generation  → Qwen3-Coder (best for code)
 *   - Error fixing     → Deepseek (strong reasoning)
 *   - Clarifications   → Phi-4 (fast, cheap, friendly)
 *   - Explanations     → Llama-3.3 (natural language)
 *   - Large context    → Gemini Flash (longest context window)
 */
object ModelRouter {

    enum class Task {
        GENERATE_APP,       // Full app generation from description
        FIX_BUILD_ERROR,    // Fix a compile/runtime error
        CLARIFY_QUESTIONS,  // Generate clarifying questions
        IMPROVE_APP,        // Improve existing app
        EXPLAIN_CODE,       // Explain code to the user
        ANALYZE_ERROR       // Analyze error root cause
    }

    data class ModelChoice(
        val modelId: String,
        val displayName: String,
        val reason: String,
        val maxTokens: Int,
        val temperature: Double
    )

    /** Route a task to the best available free model */
    fun route(task: Task, provider: String = "openrouter"): ModelChoice = when (task) {

        Task.GENERATE_APP -> ModelChoice(
            modelId      = "qwen/qwen3-coder:free",
            displayName  = "Qwen3 Coder",
            reason       = "Best free model for code generation",
            maxTokens    = 8192,
            temperature  = 0.2  // Low temp = more deterministic code
        )

        Task.FIX_BUILD_ERROR -> ModelChoice(
            modelId      = "deepseek/deepseek-chat-v3-0324:free",
            displayName  = "Deepseek V3",
            reason       = "Strong logical reasoning for error analysis",
            maxTokens    = 4096,
            temperature  = 0.1  // Very low = precise fixes
        )

        Task.CLARIFY_QUESTIONS -> ModelChoice(
            modelId      = "microsoft/phi-4:free",
            displayName  = "Phi-4",
            reason       = "Fast and cheap for simple Q&A",
            maxTokens    = 1024,
            temperature  = 0.5
        )

        Task.IMPROVE_APP -> ModelChoice(
            modelId      = "qwen/qwen3-coder:free",
            displayName  = "Qwen3 Coder",
            reason       = "Best for surgical code improvements",
            maxTokens    = 8192,
            temperature  = 0.3
        )

        Task.EXPLAIN_CODE -> ModelChoice(
            modelId      = "meta-llama/llama-3.3-70b-instruct:free",
            displayName  = "Llama 3.3",
            reason       = "Natural language explanations",
            maxTokens    = 2048,
            temperature  = 0.7
        )

        Task.ANALYZE_ERROR -> ModelChoice(
            modelId      = "deepseek/deepseek-chat-v3-0324:free",
            displayName  = "Deepseek V3",
            reason       = "Deep reasoning for root cause analysis",
            maxTokens    = 2048,
            temperature  = 0.1
        )
    }

    /** Fallback chain if primary model fails */
    fun fallbackChain(task: Task): List<ModelChoice> = when (task) {
        Task.GENERATE_APP -> listOf(
            route(task),
            ModelChoice("google/gemini-2.0-flash-exp:free", "Gemini Flash", "Large context fallback", 8192, 0.2),
            ModelChoice("meta-llama/llama-3.3-70b-instruct:free", "Llama 3.3", "General fallback", 4096, 0.3)
        )
        Task.FIX_BUILD_ERROR -> listOf(
            route(task),
            ModelChoice("qwen/qwen3-coder:free", "Qwen3 Coder", "Code-aware fallback", 4096, 0.1),
            ModelChoice("google/gemini-2.0-flash-exp:free", "Gemini Flash", "Last resort", 4096, 0.1)
        )
        else -> listOf(route(task))
    }

    /** All free models for the settings picker */
    val ALL_FREE_MODELS = listOf(
        "qwen/qwen3-coder:free"                    to "Qwen3 Coder (Best for code)",
        "deepseek/deepseek-chat-v3-0324:free"      to "Deepseek V3 (Best for fixes)",
        "google/gemini-2.0-flash-exp:free"         to "Gemini Flash (Longest context)",
        "meta-llama/llama-3.3-70b-instruct:free"   to "Llama 3.3 (Best explanations)",
        "microsoft/phi-4:free"                     to "Phi-4 (Fastest responses)"
    )
}
