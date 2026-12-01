package com.apkforge.v6.data.db

import androidx.room.*
import com.apkforge.v6.data.model.*
import kotlinx.coroutines.flow.Flow

// ─── Project ───────────────────────────────────────────────────
@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE isArchived = 0 ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<Project>>

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAllIncludingArchived(): Flow<List<Project>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getById(id: Long): Project?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(p: Project): Long

    @Update
    suspend fun update(p: Project)

    @Delete
    suspend fun delete(p: Project)

    @Query("UPDATE projects SET isArchived = 1 WHERE id = :id")
    suspend fun archive(id: Long)

    @Query("UPDATE projects SET updatedAt = :ts WHERE id = :id")
    suspend fun touch(id: Long, ts: Long = System.currentTimeMillis())
}

// ─── SourceFile ────────────────────────────────────────────────
@Dao
interface SourceFileDao {
    @Query("SELECT * FROM source_files WHERE projectId = :pid ORDER BY path")
    suspend fun getForProject(pid: Long): List<SourceFile>

    @Query("SELECT * FROM source_files WHERE projectId = :pid ORDER BY path")
    fun observeForProject(pid: Long): Flow<List<SourceFile>>

    @Query("SELECT * FROM source_files WHERE id = :id")
    suspend fun getById(id: Long): SourceFile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(f: SourceFile): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(files: List<SourceFile>)

    @Update
    suspend fun update(f: SourceFile)

    @Delete
    suspend fun delete(f: SourceFile)

    @Query("DELETE FROM source_files WHERE projectId = :pid")
    suspend fun deleteForProject(pid: Long)

    @Query("SELECT * FROM source_files WHERE projectId = :pid AND path = :path LIMIT 1")
    suspend fun getByPath(pid: Long, path: String): SourceFile?
}

// ─── Build ─────────────────────────────────────────────────────
@Dao
interface BuildDao {
    @Query("SELECT * FROM builds WHERE projectId = :pid ORDER BY startedAt DESC")
    fun observeForProject(pid: Long): Flow<List<Build>>

    @Query("SELECT * FROM builds WHERE projectId = :pid ORDER BY startedAt DESC LIMIT 1")
    suspend fun latestForProject(pid: Long): Build?

    @Query("SELECT * FROM builds WHERE id = :id")
    suspend fun getById(id: Long): Build?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(b: Build): Long

    @Update
    suspend fun update(b: Build)

    @Delete
    suspend fun delete(b: Build)
}

// ─── ApkRecord ─────────────────────────────────────────────────
@Dao
interface ApkDao {
    @Query("SELECT * FROM apks WHERE projectId = :pid ORDER BY downloadedAt DESC")
    fun observeForProject(pid: Long): Flow<List<ApkRecord>>

    @Query("SELECT * FROM apks ORDER BY downloadedAt DESC LIMIT 10")
    fun observeRecent(): Flow<List<ApkRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(a: ApkRecord): Long

    @Delete
    suspend fun delete(a: ApkRecord)
}

// ─── AiMessage ─────────────────────────────────────────────────
@Dao
interface AiMessageDao {
    @Query("SELECT * FROM ai_messages WHERE projectId = :pid ORDER BY createdAt ASC")
    fun observeForProject(pid: Long): Flow<List<AiMessage>>

    @Insert
    suspend fun insert(m: AiMessage): Long

    @Query("DELETE FROM ai_messages WHERE projectId = :pid")
    suspend fun clearForProject(pid: Long)
}

// ─── Backup ────────────────────────────────────────────────────
@Dao
interface BackupDao {
    @Query("SELECT * FROM backups WHERE projectId = :pid ORDER BY createdAt DESC")
    fun observeForProject(pid: Long): Flow<List<Backup>>

    @Query("SELECT * FROM backups WHERE id = :id")
    suspend fun getById(id: Long): Backup?

    @Insert
    suspend fun insert(b: Backup): Long

    @Delete
    suspend fun delete(b: Backup)

    @Query("DELETE FROM backups WHERE projectId = :pid AND id NOT IN (SELECT id FROM backups WHERE projectId = :pid ORDER BY createdAt DESC LIMIT 20)")
    suspend fun pruneOld(pid: Long)
}
