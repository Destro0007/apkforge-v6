package com.apkforge.v6.domain.sandbox

import android.content.Context
import com.apkforge.v6.data.model.BuildStatus
import com.apkforge.v6.data.model.SourceFile
import com.apkforge.v6.domain.build.LogParser
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.InputStream

/**
 * SandboxEngine — orchestrates the full build lifecycle inside the app.
 *
 * Strategy:
 *   1. Write all source files to an isolated sandbox dir in app's internal storage.
 *   2. Dispatch a GitHub Actions workflow (cloud build) OR invoke the local
 *      Termux-based Gradle if the user has Termux installed (detected at runtime).
 *   3. Stream build output line-by-line into a hot Flow<String>.
 *   4. Parse each chunk for errors, warnings, and stage changes.
 *   5. If the build fails, extract structured errors → emit them as BuildFailure.
 *   6. The AutoFixAgent (separate class) handles the AI → patch → rebuild loop.
 *
 * The sandbox directory layout:
 *   <filesDir>/sandbox/<projectId>/
 *     src/main/...   — project source files
 *     build/         — Gradle build output
 *     logs/          — full logfiles per run
 */
object SandboxEngine {

    data class BuildEvent(
        val type: Type,
        val line: String = "",
        val stage: String = "",
        val errors: List<CompileError> = emptyList(),
        val apkPath: String? = null,
        val exitCode: Int = -1
    ) {
        enum class Type { LOG, STAGE_CHANGE, ERROR_DETECTED, SUCCESS, FAILURE, CANCELLED }
    }

    data class CompileError(
        val file: String,       // relative path e.g. "java/com/example/Main.kt"
        val line: Int,          // 0 if unknown
        val column: Int,        // 0 if unknown
        val message: String,    // raw error text
        val context: String,    // surrounding lines for AI context
        val severity: Severity
    ) {
        enum class Severity { ERROR, WARNING, NOTE }
    }

    /** Write project source files to sandboxed directory, return root path. */
    fun prepareSandbox(context: Context, projectId: Long, files: List<SourceFile>): File {
        val sandboxRoot = File(context.filesDir, "sandbox/$projectId")
        sandboxRoot.mkdirs()
        for (file in files) {
            val dest = File(sandboxRoot, "src/main/${file.path}")
            dest.parentFile?.mkdirs()
            dest.writeText(file.content)
        }
        return sandboxRoot
    }

    /** Parse a full log string into structured CompileErrors. */
    fun parseErrors(log: String): List<CompileError> {
        val errors = mutableListOf<CompileError>()
        val lines = log.lines()

        // Pattern: e: file.kt:42:10: error: message
        val ktPattern = Regex("""e:\s*(.+\.kt):(\d+):(\d+):\s*(.+)""")
        // Pattern: /path/to/File.java:42: error: message
        val javaPattern = Regex("""(.+\.java):(\d+):\s*error:\s*(.+)""")
        // Pattern: AAPT / resource errors
        val aaptPattern = Regex("""(.+\.xml):(\d+):\s*error:\s*(.+)""")
        // Gradle task failure
        val gradleError = Regex("""(?:FAILURE|Build failed).+""")
        // Unresolved reference
        val unresolvedRef = Regex("""error: unresolved reference: (.+)""")

        lines.forEachIndexed { idx, line ->
            val stripped = line.replace(Regex("\u001B\\[[;\\d]*m"), "").trim()

            ktPattern.find(stripped)?.let { m ->
                val (file, lineNo, col, msg) = m.destructured
                val ctx = lines.subList(maxOf(0, idx - 2), minOf(lines.size, idx + 3)).joinToString("\n")
                errors += CompileError(
                    file = file.substringAfterLast("/"),
                    line = lineNo.toIntOrNull() ?: 0,
                    column = col.toIntOrNull() ?: 0,
                    message = msg.trim(),
                    context = ctx,
                    severity = CompileError.Severity.ERROR
                )
            }

            javaPattern.find(stripped)?.let { m ->
                val file = m.groupValues[1]
                val lineNo = m.groupValues[2].toIntOrNull() ?: 0
                val msg = m.groupValues[3]
                val ctx = lines.subList(maxOf(0, idx - 1), minOf(lines.size, idx + 3)).joinToString("\n")
                errors += CompileError(
                    file = file.substringAfterLast("/"),
                    line = lineNo, column = 0,
                    message = msg, context = ctx,
                    severity = CompileError.Severity.ERROR
                )
            }

            aaptPattern.find(stripped)?.let { m ->
                val file = m.groupValues[1]
                val lineNo = m.groupValues[2].toIntOrNull() ?: 0
                val msg = m.groupValues[3]
                errors += CompileError(
                    file = file.substringAfterLast("/"),
                    line = lineNo, column = 0,
                    message = msg, context = stripped,
                    severity = CompileError.Severity.ERROR
                )
            }
        }

        // Deduplicate by file+line+message
        return errors.distinctBy { "${it.file}:${it.line}:${it.message}" }
            .sortedBy { it.severity }
    }

    /** Format errors into a compact summary for AI context. */
    fun formatErrorsForAi(errors: List<CompileError>, maxLength: Int = 6000): String {
        if (errors.isEmpty()) return "No specific errors detected."
        val sb = StringBuilder()
        sb.appendLine("## Compile Errors (${errors.size} total)\n")
        for (err in errors.take(15)) {
            sb.appendLine("**${err.file}:${err.line}** — ${err.message}")
            if (err.context.isNotBlank()) {
                sb.appendLine("```")
                sb.appendLine(err.context.take(300))
                sb.appendLine("```")
            }
            sb.appendLine()
        }
        return sb.toString().take(maxLength)
    }

    /** Read a log file line by line, emitting each into the flow. */
    fun streamLog(logFile: File): Flow<String> = flow {
        if (!logFile.exists()) return@flow
        logFile.bufferedReader().use { reader ->
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                emit(line!!)
                delay(1) // yield to other coroutines
            }
        }
    }.flowOn(Dispatchers.IO)

    /** Determine current build stage from log line. */
    fun detectStage(line: String): String? {
        val stripped = line.replace(Regex("\u001B\\[[;\\d]*m"), "").trim()
        return when {
            stripped.contains("> Task :app:preBuild") -> "Pre-build checks"
            stripped.contains("> Task :app:generateDebugBuildConfig") ||
            stripped.contains("> Task :app:generateReleaseBuildConfig") -> "Generating build config"
            stripped.contains("> Task :app:compileDebugKotlin") ||
            stripped.contains("> Task :app:compileReleaseKotlin") -> "Compiling Kotlin"
            stripped.contains("> Task :app:compileDebugJavaWithJavac") -> "Compiling Java"
            stripped.contains("> Task :app:mergeDebugResources") ||
            stripped.contains("> Task :app:mergeReleaseResources") -> "Merging resources"
            stripped.contains("> Task :app:processDebugManifest") ||
            stripped.contains("> Task :app:processReleaseManifest") -> "Processing manifest"
            stripped.contains("> Task :app:packageDebug") ||
            stripped.contains("> Task :app:packageRelease") -> "Packaging APK"
            stripped.contains("> Task :app:assembleDebug") -> "Assembling debug APK"
            stripped.contains("> Task :app:assembleRelease") -> "Assembling release APK"
            stripped.contains("BUILD SUCCESSFUL") -> "Build successful ✓"
            stripped.contains("BUILD FAILED") -> "Build failed ✗"
            stripped.contains("Downloading") -> "Downloading dependencies"
            stripped.contains("Resolving dependencies") -> "Resolving dependencies"
            else -> null
        }
    }

    /** Check if the device has Termux with Gradle available */
    fun isTermuxAvailable(context: Context): Boolean {
        return try {
            val termuxBin = File("/data/data/com.termux/files/usr/bin/gradle")
            termuxBin.exists()
        } catch (_: Exception) { false }
    }
}
