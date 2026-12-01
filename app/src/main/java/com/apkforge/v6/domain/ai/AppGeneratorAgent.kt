package com.apkforge.v6.domain.ai

import com.apkforge.v6.data.model.SourceFile
import com.apkforge.v6.domain.build.ProjectAssembler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * AppGeneratorAgent v5 — now with:
 *  1. Reasoning chain (PLAN block before code)
 *  2. Smart dependency resolution
 *  3. Model routing (best model per task)
 *  4. Fallback chain if primary model fails
 *  5. Streamed status updates
 */
class AppGeneratorAgent(private val provider: AiProvider, private val model: String) {

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status

    private val _streamedFiles = MutableStateFlow<List<String>>(emptyList())
    val streamedFiles: StateFlow<List<String>> = _streamedFiles  // Live list as files are parsed

    data class GenerationResult(
        val files: List<SourceFile>,
        val projectName: String,
        val packageName: String,
        val description: String,
        val plan: ReasoningEngine.AppPlan? = null,
        val resolvedDeps: String = "",
        val error: String? = null
    )

    suspend fun generateApp(
        userDescription: String,
        appCategory: String,
        projectId: Long = 0L
    ): GenerationResult {

        _status.value = "🧠 AI is planning your app…"
        _streamedFiles.value = emptyList()

        // Use model routing to pick best model for generation
        val routedModel = if (model == "auto") {
            ModelRouter.route(ModelRouter.Task.GENERATE_APP).modelId
        } else model

        val systemPrompt = ReasoningEngine.planningSystemPrompt() + """

After the PLAN_END block, output every file using:
### FILE: path/relative/to/project/root

First line of your ENTIRE response must be:
APP_NAME: <name>
PACKAGE: com.apkforge.user.<lowercase_no_spaces>
DESCRIPTION: <one line>

Then PLAN_START...PLAN_END, then all files.

RULES:
- minSdk=24, targetSdk=34, compileSdk=34, Kotlin 1.9.24
- Use Jetpack Compose + Material 3 ONLY
- Use androidx.compose:compose-bom:2024.06.00
- Every file must be COMPLETE — no TODOs, no placeholders
- Keep code SIMPLE — a beginner should understand it
        """

        val userPrompt = """
Create an Android app:

"$userDescription"

Category: $appCategory

Make it simple, beautiful, and fully functional.
        """.trimIndent()

        return try {
            _status.value = "✨ Generating with ${getDisplayName(routedModel)}…"

            val response = callWithFallback(
                task = ModelRouter.Task.GENERATE_APP,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                preferredModel = routedModel
            )

            _status.value = "🧠 Parsing AI plan…"
            val plan = ReasoningEngine.parsePlan(response)

            _status.value = "📦 Resolving ${plan.dependencies.size} dependencies…"
            val resolvedDeps = ReasoningEngine.resolveGradleDeps(plan.dependencies)

            _status.value = "📄 Parsing generated files…"
            val files = parseAndStream(response, projectId)

            val meta = extractMeta(response)

            _status.value = "✅ Generated ${files.size} files!"

            GenerationResult(
                files = files,
                projectName = meta.first,
                packageName = meta.second,
                description = meta.third,
                plan = plan,
                resolvedDeps = resolvedDeps
            )
        } catch (e: Exception) {
            _status.value = "❌ ${e.message?.take(80) ?: "Generation failed"}"
            GenerationResult(
                files = emptyList(),
                projectName = "My App",
                packageName = "com.apkforge.user.myapp",
                description = userDescription,
                error = e.message
            )
        }
    }

    suspend fun improveApp(
        userInstruction: String,
        existingFiles: List<SourceFile>,
        projectId: Long
    ): GenerationResult {

        _status.value = "🧠 Planning improvements…"

        val routedModel = if (model == "auto") {
            ModelRouter.route(ModelRouter.Task.IMPROVE_APP).modelId
        } else model

        val fileBundle = existingFiles
            .filter { it.path.endsWith(".kt") || it.path.endsWith(".xml") }
            .take(10)
            .joinToString("\n\n") { "### FILE: ${it.path}\n${it.content}" }
            .take(30_000)

        val systemPrompt = """
You are improving an existing Android app.
Output ONLY files that need to change using ### FILE: path with COMPLETE content.
Fix any bugs you notice too.
        """.trimIndent()

        val userPrompt = "Improve this app:\n$userInstruction\n\nCurrent files:\n$fileBundle"

        return try {
            _status.value = "✨ Applying improvements…"
            val response = provider.chat(routedModel, systemPrompt, listOf(
                ChatMessage("user", userPrompt)
            ))

            val patch = ProjectAssembler.parseAiResponse(projectId, response)
            val merged = existingFiles.toMutableList()
            for (pf in patch) {
                val idx = merged.indexOfFirst { it.path == pf.path }
                if (idx >= 0) merged[idx] = pf else merged.add(pf)
            }

            _status.value = "✅ Improved ${patch.size} files!"

            GenerationResult(
                files = merged,
                projectName = existingFiles.firstOrNull()?.path
                    ?.substringAfter("java/")?.substringBefore("/")
                    ?.replace("_", " ")?.replaceFirstChar { it.uppercase() } ?: "My App",
                packageName = "com.apkforge.user.app",
                description = userInstruction
            )
        } catch (e: Exception) {
            GenerationResult(
                files = existingFiles,
                projectName = "My App",
                packageName = "com.apkforge.user.app",
                description = userInstruction,
                error = e.message
            )
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private suspend fun callWithFallback(
        task: ModelRouter.Task,
        systemPrompt: String,
        userPrompt: String,
        preferredModel: String
    ): String {
        val chain = ModelRouter.fallbackChain(task)
        val modelsToTry = listOf(preferredModel) +
            chain.map { it.modelId }.filter { it != preferredModel }

        var lastError: Exception? = null
        for (m in modelsToTry.distinct()) {
            try {
                _status.value = "✨ Trying ${getDisplayName(m)}…"
                return provider.chat(m, systemPrompt, listOf(ChatMessage("user", userPrompt)))
            } catch (e: Exception) {
                lastError = e
                _status.value = "⚠️ ${getDisplayName(m)} failed, trying next…"
            }
        }
        throw lastError ?: Exception("All models failed")
    }

    /** Parse files AND update streamedFiles live as each file is found */
    private fun parseAndStream(response: String, projectId: Long): List<SourceFile> {
        val marker = Regex("""^\s*###\s*FILE\s*:\s*(\S+)\s*$""", RegexOption.IGNORE_CASE)
        val lines = response.lines()
        val result = mutableListOf<SourceFile>()
        var currentPath: String? = null
        val currentContent = StringBuilder()
        val seenPaths = mutableListOf<String>()

        fun flush() {
            if (currentPath != null) {
                result.add(SourceFile(projectId = projectId, path = currentPath!!, content = currentContent.toString().trimEnd()))
                currentContent.clear()
            }
        }

        for (line in lines) {
            val m = marker.matchEntire(line)
            if (m != null) {
                flush()
                currentPath = m.groupValues[1]
                seenPaths.add(currentPath!!)
                _streamedFiles.value = seenPaths.toList()  // Live update!
            } else if (currentPath != null) {
                currentContent.append(line).append("\n")
            }
        }
        flush()
        return result
    }

    private fun extractMeta(response: String): Triple<String, String, String> {
        var name = "My App"
        var pkg = "com.apkforge.user.myapp"
        var desc = ""
        for (line in response.lines().take(10)) {
            when {
                line.startsWith("APP_NAME:") -> name = line.substringAfter(":").trim()
                    .replace(Regex("[^a-zA-Z0-9 ]"), "").take(30)
                line.startsWith("PACKAGE:") -> pkg = line.substringAfter(":").trim()
                    .replace(Regex("[^a-z0-9.]"), "").take(60)
                    .let { if (it.startsWith("com.")) it else "com.apkforge.user.${it.take(20)}" }
                line.startsWith("DESCRIPTION:") -> desc = line.substringAfter(":").trim().take(200)
            }
        }
        return Triple(name, pkg, desc)
    }

    private fun getDisplayName(modelId: String): String =
        ModelRouter.ALL_FREE_MODELS.firstOrNull { it.first == modelId }?.second
            ?.substringBefore(" (") ?: modelId.substringAfterLast("/").substringBefore(":")

    companion object {
        const val AUTO_MODEL = "auto"  // Let ModelRouter decide

        val APP_CATEGORIES = listOf(
            "📝 Notes & Productivity",
            "🎮 Simple Game",
            "🛒 Shopping & Lists",
            "💪 Health & Fitness",
            "📚 Education & Quiz",
            "💰 Finance & Budget",
            "⏰ Timer & Utility",
            "🍕 Food & Recipes",
            "🌤️ Weather & Info",
            "📸 Photo & Media",
            "💬 Chat & Social",
            "🎵 Music & Audio"
        )

        val EXAMPLE_PROMPTS = listOf(
            "A simple to-do list with colored categories",
            "A habit tracker with daily streaks and progress",
            "A tip calculator that splits bills between friends",
            "A quiz app about world capitals",
            "A countdown timer for workouts",
            "A simple budget tracker with categories",
            "A recipe collection app to save favorites",
            "A random quote generator with share button",
            "A BMI calculator with health tips",
            "A flashcard app for learning vocabulary"
        )
    }
}
