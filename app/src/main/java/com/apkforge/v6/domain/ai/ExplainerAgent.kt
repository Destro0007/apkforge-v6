package com.apkforge.v6.domain.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ExplainerAgent — "Explain My App" AI tutor (v6).
 *
 * Tap any generated source file → get a plain-English explanation:
 *   - What this file does (1 sentence)
 *   - How it works (3–6 bullet points, beginner-friendly)
 *   - Key concepts (vocabulary the user might not know)
 *   - How it connects to other files
 *
 * Uses Phi-4 (microsoft/phi-4:free) — optimised for concise explanations.
 * Falls back to Llama-3.3-70b if Phi-4 is unavailable.
 */
class ExplainerAgent(
    private val aiProvider: AiProvider
) {
    data class Explanation(
        val summary: String,           // one sentence
        val howItWorks: List<String>,  // 3-6 bullets
        val keyConcepts: List<KeyConcept>,
        val connections: List<String>, // "This file calls X in Y.kt"
        val error: String? = null
    )

    data class KeyConcept(val term: String, val definition: String)

    suspend fun explain(
        filePath: String,
        fileContent: String,
        otherFilePaths: List<String> = emptyList()
    ): Explanation {
        val model = ModelRouter.route(ModelRouter.Task.CLARIFY_QUESTIONS).modelId
            .let { if (it.isBlank()) "microsoft/phi-4:free" else it }

        val lang = when {
            filePath.endsWith(".kt") || filePath.endsWith(".java") -> "Kotlin/Android"
            filePath.endsWith(".xml") -> "Android XML"
            filePath.endsWith(".gradle.kts") || filePath.endsWith(".gradle") -> "Gradle build file"
            filePath.endsWith(".json") -> "JSON"
            else -> "code"
        }

        val otherFiles = if (otherFilePaths.isNotEmpty())
            "\n\nOther files in the project: ${otherFilePaths.joinToString(", ")}"
        else ""

        val prompt = """
You are a friendly Android coding tutor. Explain the following $lang file to a beginner developer in simple English.

File: $filePath
$otherFiles

---
$fileContent
---

Respond ONLY in this exact format (no extra text):

SUMMARY: <one sentence explaining what this file does>

HOW_IT_WORKS:
- <bullet 1>
- <bullet 2>
- <bullet 3>
- <bullet 4 (optional)>
- <bullet 5 (optional)>

KEY_CONCEPTS:
TERM: <word or phrase> | DEFINITION: <plain English definition, max 15 words>
TERM: <word or phrase> | DEFINITION: <plain English definition, max 15 words>
TERM: <word or phrase> | DEFINITION: <plain English definition, max 15 words>

CONNECTIONS:
- <how this file relates to or calls another file (if applicable)>
- <another connection (if applicable)>
""".trimIndent()

        return try {
            val raw = withContext(Dispatchers.IO) {
                aiProvider.chat(
                    model,
                    "You are a helpful Android coding tutor. Be concise, friendly, and use simple language a beginner can understand.",
                    listOf(ChatMessage.user(prompt))
                )
            }
            parseExplanation(raw)
        } catch (e: Exception) {
            Explanation(
                summary = "Could not generate explanation: ${e.message}",
                howItWorks = emptyList(),
                keyConcepts = emptyList(),
                connections = emptyList(),
                error = e.message
            )
        }
    }

    private fun parseExplanation(raw: String): Explanation {
        val lines = raw.lines()

        fun section(tag: String): List<String> {
            val start = lines.indexOfFirst { it.trimStart().startsWith(tag) }
            if (start < 0) return emptyList()
            return lines.drop(start + 1)
                .takeWhile { it.isNotBlank() && !it.trim().matches(Regex("[A-Z_]+:.*")) }
                .filter { it.trimStart().startsWith("-") }
                .map { it.trimStart('-', ' ') }
        }

        val summary = lines.firstOrNull { it.startsWith("SUMMARY:") }
            ?.removePrefix("SUMMARY:")?.trim() ?: ""

        val howItWorks = section("HOW_IT_WORKS:")

        val keyConcepts = lines.filter { it.startsWith("TERM:") }.mapNotNull { line ->
            val parts = line.removePrefix("TERM:").split("|")
            if (parts.size >= 2) {
                val term = parts[0].trim()
                val def = parts[1].removePrefix("DEFINITION:").trim()
                if (term.isNotBlank() && def.isNotBlank()) KeyConcept(term, def)
                else null
            } else null
        }

        val connections = section("CONNECTIONS:")

        return Explanation(
            summary = summary.ifBlank { raw.lines().firstOrNull { it.isNotBlank() } ?: "" },
            howItWorks = howItWorks,
            keyConcepts = keyConcepts,
            connections = connections
        )
    }
}
