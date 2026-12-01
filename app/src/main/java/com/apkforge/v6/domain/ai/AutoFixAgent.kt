package com.apkforge.v6.domain.ai

import com.apkforge.v6.data.model.SourceFile
import com.apkforge.v6.domain.build.ProjectAssembler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * AutoFixAgent v5 — Layered autonomous repair loop.
 *
 * Four passes, escalating intelligence:
 *   Pass 1: Check ErrorPatternMemory — instant fix if known error
 *   Pass 2: Syntax/import fixes (fast model: Phi-4)
 *   Pass 3: Logic/architectural fixes (strong model: Deepseek)
 *   Pass 4: Fresh perspective (different model: Qwen3)
 *
 * Each pass learns from success and stores fixes in ErrorPatternMemory.
 */
class AutoFixAgent(
    private val provider: AiProvider,
    private val errorMemory: ErrorPatternMemory? = null
) {
    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status

    data class FixResult(
        val files: List<SourceFile>,
        val fixDescription: String,
        val pass: Int,           // which pass fixed it (1-4)
        val usedMemory: Boolean, // true if fixed from stored patterns
        val success: Boolean
    )

    suspend fun fix(
        errorLog: String,
        currentFiles: List<SourceFile>,
        projectId: Long,
        maxPasses: Int = 4
    ): FixResult {

        // ── Pass 1: Check ErrorPatternMemory ─────────────────────────────────
        if (errorMemory != null) {
            _status.value = "🔍 Checking known fixes (${errorMemory.knownPatternsCount()} patterns)…"
            val knownFix = errorMemory.tryKnownFix(errorLog)
            if (knownFix != null && knownFix.confidence > 0.6) {
                _status.value = "⚡ Applying known fix (${(knownFix.confidence * 100).toInt()}% confidence)…"
                // The stored fix is a description — apply it via AI with just the fix code
                val fixed = applyStoredFix(knownFix, currentFiles, errorLog, projectId)
                if (fixed != null) {
                    return FixResult(fixed, knownFix.description, pass = 1, usedMemory = true, success = true)
                }
            }
        }

        // ── Passes 2–4: AI repair ─────────────────────────────────────────────
        var files = currentFiles
        for (pass in 2..maxPasses) {
            val (modelId, passLabel) = when (pass) {
                2 -> ModelRouter.route(ModelRouter.Task.ANALYZE_ERROR).modelId to "Syntax Pass"
                3 -> ModelRouter.route(ModelRouter.Task.FIX_BUILD_ERROR).modelId to "Logic Pass"
                4 -> ModelRouter.route(ModelRouter.Task.GENERATE_APP).modelId to "Fresh Perspective"
                else -> break
            }
            _status.value = "🔧 Pass $pass: $passLabel with ${getDisplayName(modelId)}…"

            val fixed = runFixPass(pass, modelId, errorLog, files, projectId)
            if (fixed != null) {
                // Learn from this success
                errorMemory?.learnFix(
                    errorLog = errorLog,
                    fixDescription = "Pass $pass ($passLabel) fix",
                    fixCode = fixed.firstOrNull()?.content?.take(500) ?: ""
                )
                return FixResult(fixed, "Pass $pass: $passLabel", pass, usedMemory = false, success = true)
            }
        }

        return FixResult(currentFiles, "Could not auto-fix after $maxPasses passes", maxPasses, false, false)
    }

    private suspend fun runFixPass(
        pass: Int,
        modelId: String,
        errorLog: String,
        files: List<SourceFile>,
        projectId: Long
    ): List<SourceFile>? {

        val systemPrompt = when (pass) {
            2 -> """
Fix ONLY syntax errors, missing imports, and unresolved references.
Do NOT refactor. Output only files that need changes using ### FILE: path.
Every output file must be COMPLETE — no truncation.
            """.trimIndent()
            3 -> """
Analyze the build errors deeply. Fix logical issues:
- Wrong function signatures
- Missing Room annotations
- Incorrect Compose API usage
- Type mismatches
Output only changed files using ### FILE: path with COMPLETE content.
            """.trimIndent()
            4 -> """
Previous fix attempts failed. Take a FRESH approach:
- Simplify the problematic code
- Replace complex patterns with simpler ones
- If a feature can't compile, provide a working stub
Output ALL files using ### FILE: path with COMPLETE content.
            """.trimIndent()
            else -> return null
        }

        val errorSummary = errorLog.lines()
            .filter { it.contains("error:", true) || it.contains("^e:", true) }
            .take(20)
            .joinToString("\n")

        val relevantFiles = getRelevantFiles(errorLog, files)
            .joinToString("\n\n") { "### FILE: ${it.path}\n${it.content}" }
            .take(if (pass == 4) 20_000 else 15_000)

        val userPrompt = """
Build errors:
```
$errorSummary
```

Relevant files:
$relevantFiles
        """.trimIndent()

        return try {
            val response = provider.chat(modelId, systemPrompt, listOf(
                ChatMessage("user", userPrompt)
            ))
            val patch = ProjectAssembler.parseAiResponse(projectId, response)
            if (patch.isEmpty()) return null

            val merged = files.toMutableList()
            for (pf in patch) {
                val idx = merged.indexOfFirst { it.path == pf.path }
                if (idx >= 0) merged[idx] = pf else merged.add(pf)
            }
            merged
        } catch (e: Exception) {
            _status.value = "⚠️ Pass $pass failed: ${e.message?.take(60)}"
            null
        }
    }

    private suspend fun applyStoredFix(
        fix: ErrorPatternMemory.StoredFix,
        files: List<SourceFile>,
        errorLog: String,
        projectId: Long
    ): List<SourceFile>? {
        // Use a cheap model to apply the fix description
        return try {
            val systemPrompt = "Apply this exact fix to the code: ${fix.description}. Output only changed files using ### FILE: path."
            val errorSummary = errorLog.lines()
                .filter { it.contains("error:", true) }.take(10).joinToString("\n")
            val relevantFiles = getRelevantFiles(errorLog, files)
                .joinToString("\n\n") { "### FILE: ${it.path}\n${it.content}" }
                .take(10_000)
            val response = provider.chat(
                ModelRouter.route(ModelRouter.Task.ANALYZE_ERROR).modelId,
                systemPrompt,
                listOf(ChatMessage("user", "Errors:\n$errorSummary\n\nFiles:\n$relevantFiles"))
            )
            val patch = ProjectAssembler.parseAiResponse(projectId, response)
            if (patch.isEmpty()) return null
            val merged = files.toMutableList()
            for (pf in patch) {
                val idx = merged.indexOfFirst { it.path == pf.path }
                if (idx >= 0) merged[idx] = pf else merged.add(pf)
            }
            merged
        } catch (e: Exception) { null }
    }

    /** Find which files are most likely related to the errors */
    private fun getRelevantFiles(errorLog: String, files: List<SourceFile>): List<SourceFile> {
        val mentionedFiles = Regex("""(\w+\.kt)""").findAll(errorLog)
            .map { it.value }.toSet()
        val relevant = files.filter { f ->
            mentionedFiles.any { mentioned -> f.path.endsWith(mentioned) }
        }
        // Always include build.gradle.kts and AndroidManifest.xml
        val extras = files.filter { it.path.contains("build.gradle") || it.path.contains("AndroidManifest") }
        return (relevant + extras).distinctBy { it.path }.take(8)
    }

    private fun getDisplayName(modelId: String): String =
        ModelRouter.ALL_FREE_MODELS.firstOrNull { it.first == modelId }?.second
            ?.substringBefore(" (") ?: modelId.substringAfterLast("/").substringBefore(":")
}
