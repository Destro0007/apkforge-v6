package com.apkforge.v6.data.repository

import android.content.Context
import com.apkforge.v6.data.db.AppDatabase
import com.apkforge.v6.data.model.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class ProjectRepository(context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val projectDao    = db.projectDao()
    private val fileDao       = db.sourceFileDao()
    private val buildDao      = db.buildDao()
    private val apkDao        = db.apkDao()
    private val aiMessageDao  = db.aiMessageDao()
    private val backupDao     = db.backupDao()

    // ── Projects ──────────────────────────────────────────────
    fun observeProjects(): Flow<List<Project>> = projectDao.observeAll()
    fun observeAllProjects(): Flow<List<Project>> = projectDao.observeAllIncludingArchived()
    suspend fun getProject(id: Long): Project? = projectDao.getById(id)

    suspend fun createProject(p: Project): Long = projectDao.insert(p)
    suspend fun updateProject(p: Project) = projectDao.update(p.copy(updatedAt = System.currentTimeMillis()))
    suspend fun archiveProject(id: Long) = projectDao.archive(id)
    suspend fun deleteProject(p: Project) = projectDao.delete(p)

    suspend fun duplicateProject(original: Project, newName: String): Long {
        val newId = projectDao.insert(original.copy(id = 0, name = newName, createdAt = System.currentTimeMillis()))
        val files = fileDao.getForProject(original.id)
        fileDao.insertAll(files.map { it.copy(id = 0, projectId = newId) })
        return newId
    }

    // ── Source files ──────────────────────────────────────────
    fun observeFiles(projectId: Long): Flow<List<SourceFile>> = fileDao.observeForProject(projectId)
    suspend fun getFiles(projectId: Long): List<SourceFile> = fileDao.getForProject(projectId)
    suspend fun getFile(id: Long): SourceFile? = fileDao.getById(id)
    suspend fun saveFile(f: SourceFile): Long = fileDao.insert(f)
    suspend fun updateFile(f: SourceFile) = fileDao.update(f.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteFile(f: SourceFile) = fileDao.delete(f)

    suspend fun replaceAllFiles(projectId: Long, files: List<SourceFile>) {
        fileDao.deleteForProject(projectId)
        fileDao.insertAll(files.map { it.copy(projectId = projectId) })
    }

    // ── Builds ────────────────────────────────────────────────
    fun observeBuilds(projectId: Long): Flow<List<Build>> = buildDao.observeForProject(projectId)
    suspend fun getLatestBuild(projectId: Long): Build? = buildDao.latestForProject(projectId)
    suspend fun getBuild(id: Long): Build? = buildDao.getById(id)
    suspend fun createBuild(b: Build): Long = buildDao.insert(b)
    suspend fun updateBuild(b: Build) = buildDao.update(b)

    // ── APKs ──────────────────────────────────────────────────
    fun observeApks(projectId: Long): Flow<List<ApkRecord>> = apkDao.observeForProject(projectId)
    /** Alias used by VersionHistoryManager */
    fun observeApkRecordsForProject(projectId: Long): Flow<List<ApkRecord>> = apkDao.observeForProject(projectId)
    fun observeRecentApks(): Flow<List<ApkRecord>> = apkDao.observeRecent()
    suspend fun saveApk(a: ApkRecord): Long = apkDao.insert(a)
    /** Alias used by VersionHistoryManager */
    suspend fun saveApkRecord(a: ApkRecord): Long = apkDao.insert(a)
    suspend fun deleteApk(a: ApkRecord) = apkDao.delete(a)
    /** Alias used by VersionHistoryManager */
    suspend fun deleteApkRecord(a: ApkRecord) = apkDao.delete(a)
    /** Replaces all source files for a project (used by rollback). */
    suspend fun replaceAllFilesForProject(projectId: Long, files: List<SourceFile>) =
        replaceAllFiles(projectId, files)

    // ── AI history ────────────────────────────────────────────
    fun observeAiMessages(projectId: Long): Flow<List<AiMessage>> = aiMessageDao.observeForProject(projectId)
    suspend fun addAiMessage(m: AiMessage): Long = aiMessageDao.insert(m)
    suspend fun clearAiHistory(projectId: Long) = aiMessageDao.clearForProject(projectId)

    // ── Backups ───────────────────────────────────────────────
    fun observeBackups(projectId: Long): Flow<List<Backup>> = backupDao.observeForProject(projectId)
    suspend fun getBackup(id: Long): Backup? = backupDao.getById(id)

    suspend fun createBackup(projectId: Long, label: String) {
        val files = fileDao.getForProject(projectId)
        val arr = JSONArray()
        for (f in files) {
            arr.put(JSONObject().put("path", f.path).put("content", f.content))
        }
        backupDao.insert(Backup(projectId = projectId, label = label, filesJson = arr.toString()))
        backupDao.pruneOld(projectId)
    }

    suspend fun restoreBackup(backup: Backup) {
        val arr = JSONArray(backup.filesJson)
        val files = (0 until arr.length()).map { i ->
            val j = arr.getJSONObject(i)
            SourceFile(projectId = backup.projectId, path = j.getString("path"), content = j.getString("content"))
        }
        replaceAllFiles(backup.projectId, files)
        projectDao.touch(backup.projectId)
    }

    suspend fun deleteBackup(b: Backup) = backupDao.delete(b)
}
