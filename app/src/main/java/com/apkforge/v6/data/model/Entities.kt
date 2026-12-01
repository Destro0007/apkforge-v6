package com.apkforge.v6.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ───────────────────────────────────────────────────────────────
// Project
// ───────────────────────────────────────────────────────────────
@Entity(tableName = "projects")
data class Project(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val applicationId: String,
    val description: String = "",
    val language: String = "Kotlin",          // "Kotlin" | "Java"
    val minSdk: Int = 24,
    val compileSdk: Int = 34,
    val targetSdk: Int = 34,
    val versionCode: Int = 1,
    val versionName: String = "1.0",
    val githubRepo: String = "",              // "owner/repo"
    val githubBranch: String = "main",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isArchived: Boolean = false
)

// ───────────────────────────────────────────────────────────────
// Source file
// ───────────────────────────────────────────────────────────────
@Entity(
    tableName = "source_files",
    foreignKeys = [ForeignKey(
        entity = Project::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId")]
)
data class SourceFile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val path: String,          // relative to app/src/main/
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

// ───────────────────────────────────────────────────────────────
// Build record
// ───────────────────────────────────────────────────────────────
@Entity(
    tableName = "builds",
    foreignKeys = [ForeignKey(
        entity = Project::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId")]
)
data class Build(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val runId: Long = 0,
    val runNumber: Int = 0,
    val status: String = BuildStatus.WAITING,  // see BuildStatus
    val buildType: String = "debug",           // "debug" | "release"
    val startedAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null,
    val logUrl: String = "",
    val apkPath: String = "",                  // local path after download
    val apkSize: Long = 0,
    val errorSummary: String = ""
)

object BuildStatus {
    const val WAITING   = "WAITING"
    const val QUEUED    = "QUEUED"
    const val RUNNING   = "RUNNING"
    const val SUCCESS   = "SUCCESS"
    const val FAILED    = "FAILED"
    const val CANCELLED = "CANCELLED"
}

// ───────────────────────────────────────────────────────────────
// APK record
// ───────────────────────────────────────────────────────────────
@Entity(
    tableName = "apks",
    foreignKeys = [ForeignKey(
        entity = Build::class,
        parentColumns = ["id"],
        childColumns = ["buildId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("buildId")]
)
data class ApkRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val buildId: Long = 0,
    val projectId: Long,
    val localPath: String = "",
    val packageName: String = "",
    val versionName: String = "1.0",
    val versionCode: Int = 1,
    val sizeBytes: Long = 0L,
    val signatureInfo: String = "",    // JSON summary
    val isDebugSigned: Boolean = true,
    val downloadedAt: Long = System.currentTimeMillis(),
    // ── v6: version history fields ────────────────────────────────
    val buildType: String = "debug",          // "debug" | "release"
    val githubRunId: Long = 0L,
    val apkPath: String = "",                 // local APK file path
    val apkSizeBytes: Long = 0L,
    val builtAt: Long = System.currentTimeMillis(),
    val fileSnapshotJson: String = ""         // JSON snapshot of source files at build time
)

// ───────────────────────────────────────────────────────────────
// AI conversation message
// ───────────────────────────────────────────────────────────────
@Entity(
    tableName = "ai_messages",
    foreignKeys = [ForeignKey(
        entity = Project::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId")]
)
data class AiMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val role: String,              // "user" | "assistant"
    val content: String,
    val provider: String = "",
    val model: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

// ───────────────────────────────────────────────────────────────
// Project backup
// ───────────────────────────────────────────────────────────────
@Entity(
    tableName = "backups",
    foreignKeys = [ForeignKey(
        entity = Project::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId")]
)
data class Backup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val label: String,              // "Before AI fix", "Manual", …
    val filesJson: String,          // JSON snapshot of all source files
    val createdAt: Long = System.currentTimeMillis()
)
