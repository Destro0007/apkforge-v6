package com.apkforge.v6.domain.history

import android.content.Context
import com.apkforge.v6.data.db.AppDatabase
import com.apkforge.v6.data.model.ApkRecord
import com.apkforge.v6.data.model.SourceFile
import com.apkforge.v6.data.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * VersionHistoryManager — tracks every APK build and lets the user roll back.
 *
 * Each successful build produces one ApkRecord. This manager:
 *   - Lists all builds for a project in reverse-chronological order
 *   - Provides a "restore" operation that makes an old file snapshot the
 *     current set of source files for a project (triggers a rebuild)
 *   - Prunes old APK files from disk when records are deleted
 *
 * Data model: an `ApkRecord` row (already in Room) stores:
 *   - projectId, buildType, githubRunId
 *   - apkPath (local file on device), apkSizeBytes
 *   - buildAt (epoch ms), versionCode, versionName
 *   - fileSnapshotJson (JSON array of SourceFile paths+contents at that build)
 *
 * The file snapshot is serialised with a minimal hand-written JSON builder
 * so there is no Gson/Moshi dependency added here.
 */
class VersionHistoryManager(
    private val context: Context,
    private val repo: ProjectRepository
) {
    // ── Observe ───────────────────────────────────────────────────────────────

    /** Live list of APK records for [projectId], newest first. */
    fun observeHistory(projectId: Long): Flow<List<ApkRecord>> =
        repo.observeApkRecordsForProject(projectId)

    // ── Record a new build ────────────────────────────────────────────────────

    /**
     * Called by BuildOrchestrator after a successful build.
     * Persists metadata + file snapshot so the user can roll back later.
     */
    suspend fun recordBuild(
        projectId: Long,
        apkFile: File?,
        buildType: String,
        githubRunId: Long,
        versionCode: Int,
        versionName: String,
        filesAtBuild: List<SourceFile>
    ): Long {
        val snapshot = serialiseSnapshot(filesAtBuild)
        val record = ApkRecord(
            projectId     = projectId,
            buildType     = buildType,
            githubRunId   = githubRunId,
            apkPath       = apkFile?.absolutePath ?: "",
            apkSizeBytes  = apkFile?.length() ?: 0L,
            builtAt       = System.currentTimeMillis(),
            versionCode   = versionCode,
            versionName   = versionName,
            fileSnapshotJson = snapshot
        )
        return repo.saveApkRecord(record)
    }

    // ── Rollback ─────────────────────────────────────────────────────────────

    /**
     * Restores the source files from [record] as the project's current files.
     * Returns the restored list (ready to pass to BuildOrchestrator for a rebuild).
     */
    suspend fun rollback(record: ApkRecord): List<SourceFile> {
        val files = deserialiseSnapshot(record.projectId, record.fileSnapshotJson)
        // Replace every existing file for this project with the snapshot
        repo.replaceAllFilesForProject(record.projectId, files)
        return files
    }

    // ── Delete ────────────────────────────────────────────────────────────────

    suspend fun deleteRecord(record: ApkRecord) {
        // Remove APK from disk if it exists
        if (record.apkPath.isNotBlank()) {
            val f = File(record.apkPath)
            if (f.exists()) f.delete()
        }
        repo.deleteApkRecord(record)
    }

    // ── Snapshot serialisation (simple JSON, no library needed) ──────────────

    private fun serialiseSnapshot(files: List<SourceFile>): String = buildString {
        append("[")
        files.forEachIndexed { i, f ->
            if (i > 0) append(",")
            append("{")
            append("\"path\":").append(jsonStr(f.path)).append(",")
            append("\"content\":").append(jsonStr(f.content))
            append("}")
        }
        append("]")
    }

    private fun deserialiseSnapshot(projectId: Long, json: String): List<SourceFile> {
        // Minimal JSON parser for the array of {path, content} objects
        val result = mutableListOf<SourceFile>()
        try {
            var idx = json.indexOf('{')
            while (idx >= 0 && idx < json.length) {
                val end = findObjectEnd(json, idx)
                val obj = json.substring(idx, end + 1)
                val path    = extractJsonStr(obj, "path")
                val content = extractJsonStr(obj, "content")
                if (path.isNotBlank()) {
                    result.add(SourceFile(projectId = projectId, path = path, content = content))
                }
                idx = json.indexOf('{', end + 1)
            }
        } catch (_: Exception) {}
        return result
    }

    private fun jsonStr(s: String): String {
        val escaped = s.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
        return "\"$escaped\""
    }

    private fun extractJsonStr(obj: String, key: String): String {
        val prefix = "\"$key\":"
        val start = obj.indexOf(prefix)
        if (start < 0) return ""
        var i = start + prefix.length
        while (i < obj.length && obj[i] != '"') i++
        if (i >= obj.length) return ""
        i++ // skip opening quote
        val sb = StringBuilder()
        while (i < obj.length) {
            when {
                obj[i] == '\\' && i + 1 < obj.length -> {
                    when (obj[i + 1]) {
                        '"'  -> { sb.append('"'); i += 2 }
                        '\\' -> { sb.append('\\'); i += 2 }
                        'n'  -> { sb.append('\n'); i += 2 }
                        'r'  -> { sb.append('\r'); i += 2 }
                        't'  -> { sb.append('\t'); i += 2 }
                        else -> { sb.append(obj[i + 1]); i += 2 }
                    }
                }
                obj[i] == '"' -> break
                else -> { sb.append(obj[i]); i++ }
            }
        }
        return sb.toString()
    }

    private fun findObjectEnd(json: String, openBrace: Int): Int {
        var depth = 0
        var inStr = false
        var escape = false
        for (i in openBrace until json.length) {
            val c = json[i]
            if (escape) { escape = false; continue }
            if (c == '\\' && inStr) { escape = true; continue }
            if (c == '"') { inStr = !inStr; continue }
            if (inStr) continue
            if (c == '{') depth++
            else if (c == '}') {
                depth--
                if (depth == 0) return i
            }
        }
        return json.length - 1
    }

    companion object {
        /** Human-readable build label, e.g. "Nov 15 · 14:32  debug" */
        fun buildLabel(record: ApkRecord): String {
            val df = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault())
            val date = df.format(Date(record.builtAt))
            val type = if (record.buildType == "release") "release" else "debug"
            val kb = record.apkSizeBytes / 1024
            return "$date  $type  ${kb}KB"
        }
    }
}
