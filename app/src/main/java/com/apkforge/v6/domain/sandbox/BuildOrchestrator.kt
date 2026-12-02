package com.apkforge.v6.domain.sandbox

import android.content.Context
import com.apkforge.v6.data.model.Build
import com.apkforge.v6.data.model.BuildStatus
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.data.model.SourceFile
import com.apkforge.v6.data.repository.ProjectRepository
import com.apkforge.v6.domain.ai.AiProvider
import com.apkforge.v6.domain.ai.AutoFixAgent
import com.apkforge.v6.domain.ai.ErrorPatternMemory
import com.apkforge.v6.domain.ai.ModelRouter
import com.apkforge.v6.domain.build.ProjectAssembler
import com.apkforge.v6.domain.github.GitHubClient
import com.apkforge.v6.domain.notify.BuildNotificationManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.util.zip.ZipInputStream

/**
 * BuildOrchestrator — the top-level build pipeline with autonomous fix loop.
 *
 * Full pipeline:
 *   1. Assemble project files → commit to GitHub
 *   2. Dispatch GitHub Actions workflow
 *   3. Poll for run completion, streaming log updates
 *   4. If SUCCESS → download APK, done
 *   5. If FAILURE + autoFix → extract errors → call AutoFixAgent
 *   6. AutoFixAgent patches files → update project in DB
 *   7. Re-commit patched files → re-dispatch workflow → back to step 3
 *   8. Loop until success or maxRetries exhausted
 *
 * All state is emitted via StateFlows for the UI to observe.
 */
class BuildOrchestrator(
    private val context: Context,
    private val repo: ProjectRepository,
    private val github: GitHubClient,
    private val aiProvider: AiProvider?,
    private val aiModel: String,
    private val autoFix: Boolean,
    private val maxRetries: Int,
    private val errorMemory: ErrorPatternMemory? = null   // v5: learns from fixes
) {
    // ── Public state ─────────────────────────────────────────────────────────
    private val _status = MutableStateFlow(BuildStatus.WAITING)
    val status: StateFlow<String> = _status

    private val _log = MutableStateFlow("")
    val log: StateFlow<String> = _log

    private val _stage = MutableStateFlow("")
    val stage: StateFlow<String> = _stage

    private val _progress = MutableStateFlow(false)
    val progress: StateFlow<Boolean> = _progress

    private val _apkFile = MutableStateFlow<File?>(null)
    val apkFile: StateFlow<File?> = _apkFile

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _fixAttempt = MutableStateFlow(0)
    val fixAttempt: StateFlow<Int> = _fixAttempt

    private val _fixStatus = MutableStateFlow("")
    val fixStatus: StateFlow<String> = _fixStatus

    private val _fixHistory = MutableStateFlow<List<FixHistoryEntry>>(emptyList())
    val fixHistory: StateFlow<List<FixHistoryEntry>> = _fixHistory

    private val _currentFiles = MutableStateFlow<List<SourceFile>>(emptyList())
    val currentFiles: StateFlow<List<SourceFile>> = _currentFiles

    data class FixHistoryEntry(
        val attempt: Int,
        val errorsFound: Int,
        val filesFixed: List<String>,
        val explanation: String,
        val buildOutcome: String  // "retrying" / "succeeded" / "failed"
    )

    private var runId: Long = 0L
    private var repoName: String = ""
    private var cancelled = false

    // ── Main entry point ─────────────────────────────────────────────────────

    suspend fun run(project: Project, buildType: String, initialFiles: List<SourceFile>) {
        cancelled = false
        _currentFiles.value = initialFiles
        _error.value = null
        _log.value = ""
        _fixAttempt.value = 0
        _fixHistory.value = emptyList()

        // v5: use the new layered AutoFixAgent with ErrorPatternMemory
        val fixAgentV5 = if (autoFix && aiProvider != null) {
            AutoFixAgent(aiProvider, errorMemory)
        } else null

        // Observe fix agent status
        fixAgentV5?.let { fa ->
            fa.status.onEach { _fixStatus.value = it }.launchIn(CoroutineScope(Dispatchers.IO))
        }

        var currentFiles = initialFiles
        var attempt = 0

        while (true) {
            if (cancelled) { _status.value = BuildStatus.CANCELLED; return }

            attempt++
            if (attempt > 1) {
                appendLog("\n━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLog("🔄 Rebuild attempt $attempt after AI fix")
                appendLog("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n")
            }

            val outcome = runSingleBuild(project, buildType, currentFiles, attempt)

            when (outcome) {
                is BuildOutcome.Success -> {
                    _apkFile.value = outcome.apkFile
                    _status.value = BuildStatus.SUCCESS
                    _progress.value = false
                    _fixStatus.value = if (attempt > 1)
                        "✅ Build succeeded after ${attempt - 1} AI fix(es)!"
                    else "✅ Build succeeded"
                    // v6: cancel progress notif, show success notif
                    BuildNotificationManager.cancelProgress(context, project.id)
                    val apkKb = outcome.apkFile?.length()?.div(1024) ?: 0L
                    BuildNotificationManager.notifySuccess(context, project.name, apkKb, project.id)

                    // Update fix history entry if applicable
                    if (_fixHistory.value.isNotEmpty()) {
                        val updated = _fixHistory.value.toMutableList()
                        updated[updated.lastIndex] = updated.last().copy(buildOutcome = "succeeded")
                        _fixHistory.value = updated
                    }
                    return
                }

                is BuildOutcome.Failure -> {
                    if (fixAgentV5 == null || attempt > maxRetries) {
                        _status.value = BuildStatus.FAILED
                        _progress.value = false
                        _error.value = outcome.errorSummary.ifBlank { "Build failed. See log for details." }
                        // v6: cancel progress notif, show failure notif
                        BuildNotificationManager.cancelProgress(context, project.id)
                        BuildNotificationManager.notifyFailure(
                            context, project.name,
                            _error.value ?: "Build failed", project.id, attempt
                        )
                        return
                    }

                    // v5: Run layered fix (memory → syntax → logic → fresh)
                    _status.value = BuildStatus.RUNNING
                    _fixAttempt.value = attempt
                    appendLog("\n🤖 AutoFixAgent v5 — layered repair (attempt $attempt/$maxRetries)…\n")

                    val fixResult = fixAgentV5.fix(
                        errorLog = _log.value,
                        currentFiles = currentFiles,
                        projectId = project.id,
                        maxPasses = 4
                    )

                    // Record in history
                    val histEntry = FixHistoryEntry(
                        attempt = attempt,
                        errorsFound = _log.value.lines().count { it.contains("error:", true) },
                        filesFixed = fixResult.files
                            .filter { pf -> currentFiles.none { it.path == pf.path && it.content == pf.content } }
                            .map { it.path.substringAfterLast("/") },
                        explanation = fixResult.fixDescription +
                            if (fixResult.usedMemory) " ⚡ (from memory)" else "",
                        buildOutcome = "retrying"
                    )
                    _fixHistory.value = _fixHistory.value + histEntry

                    if (!fixResult.success) {
                        _status.value = BuildStatus.FAILED
                        _progress.value = false
                        _error.value = "All ${fixResult.pass} fix passes failed: ${fixResult.fixDescription.take(200)}"
                        return
                    }

                    // Save patched files to DB
                    val changed = fixResult.files.filter { pf ->
                        currentFiles.none { it.path == pf.path && it.content == pf.content }
                    }
                    for (f in changed) {
                        if (currentFiles.any { it.path == f.path }) repo.updateFile(f)
                        else repo.saveFile(f)
                    }

                    val memoryTag = if (fixResult.usedMemory) " ⚡ instant (from memory)" else " pass ${fixResult.pass}"
                    appendLog("\n✏️ AI fixed ${changed.size} file(s)$memoryTag: ${changed.joinToString { it.path.substringAfterLast("/") }}\n")
                    appendLog("💡 ${fixResult.fixDescription.take(300)}\n")

                    currentFiles = fixResult.files
                    _currentFiles.value = currentFiles

                    delay(2000)
                }

                is BuildOutcome.Cancelled -> {
                    _status.value = BuildStatus.CANCELLED
                    _progress.value = false
                    return
                }
            }
        }
    }

    fun cancel() {
        cancelled = true
        if (runId > 0 && repoName.isNotBlank()) {
            CoroutineScope(Dispatchers.IO).launch {
                try { github.cancelRun(repoName, runId) } catch (_: Exception) {}
            }
        }
    }

    // ── Single build attempt ─────────────────────────────────────────────────

    private suspend fun runSingleBuild(
        project: Project,
        buildType: String,
        files: List<SourceFile>,
        attempt: Int
    ): BuildOutcome = withContext(Dispatchers.IO) {

        try {
            _status.value = BuildStatus.QUEUED
            _progress.value = true
            setStage("Assembling project files")
            appendLog("📦 Assembling project (attempt $attempt)…")
            // v6: show persistent progress notification so user can close the app
            BuildNotificationManager.notifyProgress(context, project.name, "Assembling project…", project.id)

            if (cancelled) return@withContext BuildOutcome.Cancelled

            // Assemble all files for GitHub
            val assembled = ProjectAssembler.assemble(context, project, files, buildType)

            setStage("Connecting to GitHub")
            appendLog("🔗 Connecting to GitHub…")
            val slug = project.githubRepo.ifBlank {
                project.name.lowercase().replace(Regex("[^a-z0-9-]"), "-").trim('-').ifBlank { "apkforge-app" }
            }
            val (repoOwner, repoShort) = if (slug.contains("/"))
                slug.substringBefore("/") to slug.substringAfter("/")
            else github.whoAmI() to slug
            repoName = github.ensureRepo(repoOwner, repoShort)

            setStage("Committing source files")
            appendLog("⬆️ Pushing ${assembled.size} files to github.com/$repoName…")
            github.commitFiles(
                repo = repoName,
                branch = project.githubBranch.ifBlank { "main" },
                files = assembled,
                commitMessage = if (attempt == 1) "APKForge: initial build"
                          else "APKForge: auto-fix attempt $attempt"
            )

            val previousRunId = try { github.latestRun(repoName)?.id } catch (_: Exception) { null }
            setStage("Triggering GitHub Actions")
            appendLog("🚀 Dispatching build workflow…")
            github.dispatchWorkflow(repo = repoName, workflow = "build.yml", branch = project.githubBranch.ifBlank { "main" },
                inputs = mapOf("build_type" to buildType))

            appendLog("⏳ Waiting 20s for Actions to pick up job…")
            var waited = 0
            while (waited < 20 && !cancelled) { delay(1000); waited++ }
            if (cancelled) return@withContext BuildOutcome.Cancelled

            setStage("Fetching run")
            // Wait (up to ~90s) for the run we just triggered, not an older finished one
            var run = github.latestRun(repoName)
            var lookups = 0
            while ((run == null || run.id == previousRunId) && lookups < 18 && !cancelled) {
                delay(5000); lookups++
                run = github.latestRun(repoName)
            }
            if (cancelled) return@withContext BuildOutcome.Cancelled
            if (run == null || run.id == previousRunId) {
                throw IllegalStateException("GitHub did not start a new build for $repoName. Check that Actions is enabled for the repo.")
            }
            runId = run.id
            appendLog("📋 Run #${run.runNumber} started (id: $runId)")

            // Poll loop
            _status.value = BuildStatus.RUNNING
            var pollInterval = 12_000L
            while (!cancelled) {
                run = github.getRun(repoName, runId)

                // Try to stream log
                try {
                    val logText = github.getRunLog(repoName, runId)
                    if (logText.isNotBlank()) {
                        // Detect stage from latest log lines
                        logText.lines().takeLast(50).forEach { line ->
                            SandboxEngine.detectStage(line)?.let { setStage(it) }
                        }
                        // Append new lines only
                        val existing = _log.value
                        val newContent = if (logText.length > existing.length)
                            logText.substring(existing.length)
                        else ""
                        if (newContent.isNotBlank()) appendLog(newContent)
                    }
                } catch (_: Exception) {}

                when (run.status) {
                    "completed" -> {
                        return@withContext when (run.conclusion) {
                            "success" -> {
                                setStage("Downloading APK")
                                appendLog("\n✅ Build succeeded! Downloading APK…")
                                val apk = downloadApk(repoName, runId, project, buildType)
                                BuildOutcome.Success(apk)
                            }
                            "cancelled" -> BuildOutcome.Cancelled
                            else -> {
                                // Try to fetch the full build log artifact for richer error extraction
                                val fullLog = try {
                                    val logZip = github.downloadArtifactByName(repoName, runId, "build-log")
                                    var logText = ""
                                    ZipInputStream(logZip.inputStream()).use { zis ->
                                        var entry = zis.nextEntry
                                        while (entry != null) {
                                            if (!entry.isDirectory && entry.name.endsWith(".txt")) {
                                                logText = zis.bufferedReader().readText()
                                                break
                                            }
                                            entry = zis.nextEntry
                                        }
                                    }
                                    if (logText.isNotBlank()) {
                                        appendLog("\n📄 Full build log downloaded (${logText.length} chars)")
                                        // Append log to our running log for the fix agent
                                        _log.value = _log.value + "\n\n=== FULL BUILD LOG ===\n" + logText
                                    }
                                    _log.value
                                } catch (_: Exception) { _log.value }

                                val errSummary = extractErrorSummary(fullLog)
                                appendLog("\n❌ Build failed: $errSummary")
                                BuildOutcome.Failure(errSummary)
                            }
                        }
                    }
                    "in_progress", "queued", "waiting" -> {
                        appendLog("   [${run.status}] ${_stage.value}")
                        delay(pollInterval)
                    }
                    else -> {
                        delay(pollInterval)
                    }
                }
            }

            BuildOutcome.Cancelled
        } catch (e: CancellationException) {
            BuildOutcome.Cancelled
        } catch (e: Exception) {
            appendLog("\n💥 Build error: ${e.message}")
            BuildOutcome.Failure(e.message ?: "Unknown build error")
        }
    }

    private suspend fun downloadApk(repoName: String, runId: Long, project: Project, buildType: String): File? {
        return try {
            setStage("Downloading APK")
            val artifactName = if (buildType == "release") "app-release-apk" else "app-debug-apk"
            val zipBytes = github.downloadApkZip(repoName, runId, artifactName)
            val outDir = File(context.filesDir, "APKs/${project.id}")
            outDir.mkdirs()
            var apkFile: File? = null
            ZipInputStream(zipBytes.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".apk")) {
                        val name = "${project.name}_${buildType}_run${runId}.apk"
                        val out = File(outDir, name)
                        out.outputStream().use { os -> zis.copyTo(os) }
                        apkFile = out
                        appendLog("📲 APK saved: ${out.name} (${out.length() / 1024} KB)")
                        break
                    }
                    entry = zis.nextEntry
                }
            }
            apkFile
        } catch (e: Exception) {
            appendLog("⚠️ APK download failed: ${e.message}")
            null
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun appendLog(text: String) {
        _log.value = _log.value + text + "\n"
    }

    private fun setStage(s: String) {
        _stage.value = s
    }

    private fun extractErrorSummary(log: String): String {
        val errors = SandboxEngine.parseErrors(log)
        return if (errors.isNotEmpty())
            errors.take(3).joinToString("; ") { "${it.file}:${it.line}: ${it.message.take(60)}" }
        else
            log.lines().lastOrNull { it.contains("FAILURE") || it.contains("error:") }
                ?.take(120) ?: "Unknown build failure"
    }

    sealed class BuildOutcome {
        data class Success(val apkFile: File?) : BuildOutcome()
        data class Failure(val errorSummary: String) : BuildOutcome()
        object Cancelled : BuildOutcome()
    }
}

