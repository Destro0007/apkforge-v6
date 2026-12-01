package com.apkforge.v6.domain.ai

/**
 * ClarifyingAgent — asks smart questions before generating code.
 *
 * Instead of one-shot generation, this agent analyzes the user's
 * description and produces 2–4 targeted questions that dramatically
 * improve output quality.
 *
 * Example:
 *   User: "make a habit tracker"
 *   Questions:
 *     1. Should habits have daily streaks and notifications?
 *     2. Do you want to store data offline (works without internet)?
 *     3. Light theme, dark theme, or follow phone setting?
 */
class ClarifyingAgent(private val provider: AiProvider, private val model: String) {

    data class Question(
        val id: String,
        val text: String,
        val options: List<String>,   // quick-tap options (empty = free text)
        val defaultOption: String = ""
    )

    data class ClarifyResult(
        val questions: List<Question>,
        val canSkip: Boolean,         // true if description is already detailed enough
        val enrichedDescription: String // description + answers combined
    )

    /**
     * Analyze the description and generate clarifying questions.
     * Returns questions to ask the user, or signals it can skip if
     * the description is already detailed enough.
     */
    suspend fun analyze(description: String, category: String): ClarifyResult {
        val systemPrompt = """
You analyze an app description and decide what clarifying questions to ask.

Output format (STRICT):
SKIP: yes   (if description is already very detailed, no questions needed)
OR
SKIP: no
Q1: <question text>
O1: <option1> | <option2> | <option3>
Q2: <question text>
O2: <option1> | <option2>
(max 4 questions)

Rules:
- Ask only questions that CHANGE how the code is written
- Ask about: data persistence, user accounts, notifications, theme, key features
- Do NOT ask about color schemes unless it's a creative app
- Do NOT ask obvious things already in the description
- Keep questions simple — a 10-year-old should understand them
        """.trimIndent()

        val userPrompt = "App description: \"$description\"\nCategory: $category"

        return try {
            val response = provider.chat(model, systemPrompt, listOf(
                ChatMessage("user", userPrompt)
            ))
            parseClarifyResponse(response, description)
        } catch (e: Exception) {
            // On failure, skip clarification
            ClarifyResult(
                questions = emptyList(),
                canSkip = true,
                enrichedDescription = description
            )
        }
    }

    /**
     * Merge user answers back into the description for richer AI generation.
     */
    fun buildEnrichedDescription(
        original: String,
        questions: List<Question>,
        answers: Map<String, String>
    ): String {
        if (answers.isEmpty()) return original
        val answersText = questions.mapNotNull { q ->
            answers[q.id]?.let { ans -> "- ${q.text} → $ans" }
        }.joinToString("\n")
        return "$original\n\nAdditional requirements:\n$answersText"
    }

    private fun parseClarifyResponse(response: String, originalDesc: String): ClarifyResult {
        val lines = response.lines().map { it.trim() }.filter { it.isNotBlank() }

        val skipLine = lines.firstOrNull { it.startsWith("SKIP:", true) }
        val shouldSkip = skipLine?.substringAfter(":")?.trim()?.lowercase() == "yes"

        if (shouldSkip) {
            return ClarifyResult(emptyList(), canSkip = true, enrichedDescription = originalDesc)
        }

        val questions = mutableListOf<Question>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val qMatch = Regex("^Q(\\d+):\\s*(.+)$", RegexOption.IGNORE_CASE).find(line)
            if (qMatch != null) {
                val idx = qMatch.groupValues[1]
                val text = qMatch.groupValues[2]
                // Look for options on the next line
                val nextLine = lines.getOrNull(i + 1) ?: ""
                val oMatch = Regex("^O$idx:\\s*(.+)$", RegexOption.IGNORE_CASE).find(nextLine)
                val options = oMatch?.groupValues?.get(1)
                    ?.split("|")?.map { it.trim() }?.filter { it.isNotBlank() }
                    ?: emptyList()
                questions.add(Question(id = "q$idx", text = text, options = options,
                    defaultOption = options.firstOrNull() ?: ""))
                if (oMatch != null) i++ // skip options line
            }
            i++
        }

        return ClarifyResult(
            questions = questions.take(4),
            canSkip = questions.isEmpty(),
            enrichedDescription = originalDesc
        )
    }

    companion object {
        /** Smart default questions when AI is unavailable */
        fun defaultQuestions(category: String): List<Question> = when {
            category.contains("game", true) -> listOf(
                Question("q1", "What type of game?",
                    listOf("Puzzle", "Quiz", "Clicker", "Platformer"), "Puzzle"),
                Question("q2", "Save high scores?",
                    listOf("Yes, locally", "No"), "Yes, locally")
            )
            category.contains("fitness", true) || category.contains("health", true) -> listOf(
                Question("q1", "Track data over time?",
                    listOf("Yes, with history", "Just today"), "Yes, with history"),
                Question("q2", "Send reminders?",
                    listOf("Yes, daily notifications", "No"), "No")
            )
            else -> listOf(
                Question("q1", "Should the app save data between sessions?",
                    listOf("Yes, offline storage", "No, start fresh each time"), "Yes, offline storage"),
                Question("q2", "Theme preference?",
                    listOf("Follow phone setting", "Always dark", "Always light"), "Follow phone setting")
            )
        }
    }
}
