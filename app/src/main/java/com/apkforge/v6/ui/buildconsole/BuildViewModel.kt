package com.apkforge.v6.ui.buildconsole

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.FileProvider
import com.apkforge.v6.data.model.*
import com.apkforge.v6.data.repository.ProjectRepository
import com.apkforge.v6.data.db.AppDatabase
import com.apkforge.v6.domain.ai.AiProvider
import com.apkforge.v6.domain.ai.ErrorPatternMemory
import com.apkforge.v6.domain.github.GitHubClient
import com.apkforge.v6.domain.sandbox.BuildOrchestrator
import com.apkforge.v6.domain.sandbox.SandboxEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class BuildViewModel(application: Application) : AndroidViewModel(application) {

    // ── Exposed state (UI observes these) ─────────────────────────────────────
    val status = MutableStateFlow(BuildStatus.WAITING)
    val log = MutableStateFlow("")
    val stage = MutableStateFlow("")
    val progress = MutableStateFlow(false)
    val apkFile = MutableStateFlow<File?>(null)
    val error = MutableStateFlow<String?>(null)
    val fixAttempt = MutableStateFlow(0)
    val fixStatus = MutableStateFlow("")
    val fixHistory = MutableStateFlow<List<BuildOrchestrator.FixHistoryEntry>>(emptyList())
    val parsedErrors = MutableStateFlow<List<SandboxEngine.CompileError>>(emptyList())

    private var orchestrator: BuildOrchestrator? = null
    private var buildJob: Job? = null

    // ── Build entry point ─────────────────────────────────────────────────────

    fun startBuild(
        repo: ProjectRepository,
        project: Project,
        files: List<SourceFile>,
        buildType: String,
        github: GitHubClient,
        aiProvider: AiProvider?,
        aiModel: String,
        autoFix: Boolean,
        maxRetries: Int
    ) {
        buildJob?.cancel()

        // Reset state
        status.value = BuildStatus.WAITING
        log.value = ""
        stage.value = ""
        progress.value = true
        apkFile.value = null
        error.value = null
        fixAttempt.value = 0
        fixStatus.value = ""
        fixHistory.value = emptyList()
        parsedErrors.value = emptyList()

        val context = getApplication<Application>()

        // v5: wire ErrorPatternMemory so the app gets smarter over time
        val errorMemory = ErrorPatternMemory(AppDatabase.getInstance(context).errorPatternDao())

        val orch = BuildOrchestrator(
            context = context,
            repo = repo,
            github = github,
            aiProvider = aiProvider,
            aiModel = aiModel,
            autoFix = autoFix,
            maxRetries = maxRetries,
            errorMemory = errorMemory
        )
        orchestrator = orch

        buildJob = viewModelScope.launch {
            // Mirror orchestrator flows into our own
            launch { orch.status.collect { status.value = it } }
            launch { orch.log.collect { log.value = it } }
            launch { orch.stage.collect { stage.value = it } }
            launch { orch.progress.collect { progress.value = it } }
            launch { orch.apkFile.collect { apkFile.value = it } }
            launch { orch.error.collect { error.value = it } }
            launch { orch.fixAttempt.collect { fixAttempt.value = it } }
            launch { orch.fixStatus.collect { fixStatus.value = it } }
            launch { orch.fixHistory.collect { fixHistory.value = it } }

            // Parse errors from log in real time
            launch {
                orch.log.collect { logText ->
                    if (logText.isNotBlank()) {
                        val errs = SandboxEngine.parseErrors(logText)
                        if (errs.isNotEmpty()) parsedErrors.value = errs
                    }
                }
            }

            // Run the full pipeline
            orch.run(project, buildType, files)

            // After completion, save APK record if we got one
            apkFile.value?.let { apk ->
                if (apk.exists()) {
                    try {
                        val record = ApkRecord(
                            buildId = 0L,
                            projectId = project.id,
                            localPath = apk.absolutePath,
                            packageName = project.applicationId,
                            versionName = project.versionName,
                            versionCode = project.versionCode.toLong(),
                            sizeBytes = apk.length(),
                            signatureInfo = null,
                            isDebugSigned = buildType == "debug"
                        )
                        repo.saveApk(record)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun cancelBuild() {
        orchestrator?.cancel()
        buildJob?.cancel()
        status.value = BuildStatus.CANCELLED
        progress.value = false
        fixStatus.value = "Build cancelled"
    }

    fun installApk(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            error.value = "Install failed: ${e.message}"
        }
    }

    /** Export the full build log to a file and return its path */
    fun exportLog(context: Context): File? {
        val logText = log.value
        if (logText.isBlank()) return null
        return try {
            val dir = File(context.filesDir, "build_logs")
            dir.mkdirs()
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val f = File(dir, "build_log_$ts.txt")
            f.writeText(logText)
            f
        } catch (_: Exception) { null }
    }

    override fun onCleared() {
        super.onCleared()
        buildJob?.cancel()
    }
}
