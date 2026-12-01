package com.apkforge.v6.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.data.model.SourceFile
import com.apkforge.v6.data.repository.PreferencesRepository
import com.apkforge.v6.data.repository.ProjectRepository
import com.apkforge.v6.data.repository.SecureStore
import com.apkforge.v6.domain.ai.*
import com.apkforge.v6.domain.github.GitHubClient
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val repo   = ProjectRepository(app)
    val prefs  = PreferencesRepository(app)
    val secure = SecureStore(app)

    val projects    = repo.observeProjects().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recentApks  = repo.observeRecentApks().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val aiProvider  = prefs.aiProvider.stateIn(viewModelScope, SharingStarted.Eagerly, AiProviderName.OPENROUTER)
    val aiModel     = prefs.aiModel.stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val githubUser  = prefs.githubUser.stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val theme       = prefs.theme.stateIn(viewModelScope, SharingStarted.Eagerly, "system")

    // ── v5: AI Agent state exposed to UI ─────────────────────────────────────
    private val _generatorStatus = MutableStateFlow("")
    val generatorStatus: StateFlow<String> = _generatorStatus

    private val _streamedFiles = MutableStateFlow<List<String>>(emptyList())
    val streamedFiles: StateFlow<List<String>> = _streamedFiles

    private val _snackbar = MutableSharedFlow<String>()
    val snackbar = _snackbar.asSharedFlow()

    fun showMessage(msg: String) = viewModelScope.launch { _snackbar.emit(msg) }

    // ── AI Provider factory ───────────────────────────────────────────────────

    /** Build an AI provider from stored keys. Returns null if no key is configured. */
    fun buildAiProvider(): AiProvider? {
        val key = when (aiProvider.value) {
            AiProviderName.OPENROUTER -> secure.getOpenRouterKey()
            AiProviderName.GEMINI     -> secure.getGeminiKey()
            AiProviderName.GROQ       -> secure.getGroqKey()
            else                      -> null
        }
        if (key.isNullOrBlank()) return null
        return when (aiProvider.value) {
            AiProviderName.OPENROUTER -> OpenRouterProvider(key)
            AiProviderName.GEMINI     -> GeminiProvider(key)
            AiProviderName.GROQ       -> GroqProvider(key)
            else                      -> null
        }
    }

    /** Build a GitHubClient from stored token. Returns null if not authenticated. */
    suspend fun buildGitHubClient(): GitHubClient? {
        val token = secure.getGithubToken() ?: return null
        if (token.isBlank()) return null
        return GitHubClient(token)
    }

    fun isGithubConnected(): Boolean = !secure.getGithubToken().isNullOrBlank()

    fun isAiConfigured(): Boolean {
        val key = when (aiProvider.value) {
            AiProviderName.OPENROUTER -> secure.getOpenRouterKey()
            AiProviderName.GEMINI     -> secure.getGeminiKey()
            AiProviderName.GROQ       -> secure.getGroqKey()
            else                      -> null
        }
        return !key.isNullOrBlank()
    }

    // ── v5: Wizard flow ───────────────────────────────────────────────────────

    /**
     * Analyze description to decide if clarifying questions are needed.
     */
    suspend fun analyzeForClarification(
        description: String,
        category: String
    ): ClarifyingAgent.ClarifyResult {
        val provider = buildAiProvider() ?: return ClarifyingAgent.ClarifyResult(
            questions = ClarifyingAgent.defaultQuestions(category),
            canSkip = false,
            enrichedDescription = description
        )
        val model = ModelRouter.route(ModelRouter.Task.CLARIFY_QUESTIONS).modelId
        val agent = ClarifyingAgent(provider, model)
        return agent.analyze(description, category)
    }

    /**
     * Generate a full app from description + optional clarification answers.
     * Updates generatorStatus and streamedFiles live.
     */
    fun generateApp(
        description: String,
        category: String,
        answers: Map<String, String>,
        onDone: (AppGeneratorAgent.GenerationResult, Long) -> Unit
    ) = viewModelScope.launch {
        val provider = buildAiProvider()
        if (provider == null) {
            _generatorStatus.value = "❌ No AI key configured — go to Settings"
            onDone(AppGeneratorAgent.GenerationResult(
                files = emptyList(), projectName = "My App",
                packageName = "com.apkforge.user.myapp",
                description = description,
                error = "No AI provider configured"
            ), -1L)
            return@launch
        }

        // Enrich description with clarification answers
        val enriched = if (answers.isNotEmpty()) {
            val answersText = answers.entries.joinToString("\n") { "- ${it.value}" }
            "$description\n\nAdditional details:\n$answersText"
        } else description

        val routedModel = AppGeneratorAgent.AUTO_MODEL
        val agent = AppGeneratorAgent(provider, routedModel)

        // Bridge agent status → ViewModel state
        val statusJob = viewModelScope.launch {
            agent.status.collect { _generatorStatus.value = it }
        }
        val filesJob = viewModelScope.launch {
            agent.streamedFiles.collect { _streamedFiles.value = it }
        }

        try {
            val result = agent.generateApp(enriched, category)

            if (result.error != null || result.files.isEmpty()) {
                _generatorStatus.value = "❌ ${result.error ?: "No files generated"}"
                onDone(result, -1L)
                return@launch
            }

            // Save project + files to database
            val project = Project(
                name = result.projectName,
                applicationId = result.packageName,
                description = result.description,
                minSdk = 24, targetSdk = 34, compileSdk = 34
            )
            val projectId = repo.createProject(project)
            result.files.forEach { file ->
                repo.saveFile(file.copy(projectId = projectId))
            }

            onDone(result.copy(), projectId)
        } finally {
            statusJob.cancel()
            filesJob.cancel()
        }
    }

    /**
     * Improve an existing app.
     */
    fun improveApp(
        instruction: String,
        existingFiles: List<SourceFile>,
        projectId: Long,
        onDone: (AppGeneratorAgent.GenerationResult) -> Unit
    ) = viewModelScope.launch {
        val provider = buildAiProvider() ?: return@launch
        val agent = AppGeneratorAgent(provider, AppGeneratorAgent.AUTO_MODEL)

        val statusJob = viewModelScope.launch { agent.status.collect { _generatorStatus.value = it } }
        val filesJob  = viewModelScope.launch { agent.streamedFiles.collect { _streamedFiles.value = it } }

        try {
            val result = agent.improveApp(instruction, existingFiles, projectId)
            if (result.error == null) {
                result.files.forEach { repo.saveFile(it) }
            }
            onDone(result)
        } finally {
            statusJob.cancel()
            filesJob.cancel()
        }
    }

    suspend fun deleteProject(p: Project) = repo.deleteProject(p)
}
