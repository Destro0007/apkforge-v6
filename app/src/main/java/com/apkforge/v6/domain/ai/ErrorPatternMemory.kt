package com.apkforge.v6.domain.ai

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ErrorPatternMemory — the app gets smarter after each build.
 *
 * Every time the auto-fix loop succeeds, it stores:
 *   (error_fingerprint) → (fix_that_worked)
 *
 * On subsequent builds with the same error, the fix is applied
 * INSTANTLY without any AI call — free and instant.
 *
 * After ~10 builds, common errors (import issues, missing deps,
 * typos in Compose APIs) are fixed automatically.
 */
@Entity(tableName = "error_patterns")
data class ErrorPattern(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fingerprint: String,      // normalized error signature
    val errorSample: String,      // first 500 chars of error for display
    val fixDescription: String,   // what the fix does
    val fixCode: String,          // the actual code change applied
    val successCount: Int = 1,    // how many times this fix worked
    val lastUsed: Long = System.currentTimeMillis()
)

@Dao
interface ErrorPatternDao {
    @Query("SELECT * FROM error_patterns WHERE fingerprint = :fp LIMIT 1")
    suspend fun findByFingerprint(fp: String): ErrorPattern?

    @Query("SELECT * FROM error_patterns ORDER BY successCount DESC LIMIT 50")
    suspend fun getTopPatterns(): List<ErrorPattern>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(p: ErrorPattern): Long

    @Query("UPDATE error_patterns SET successCount = successCount + 1, lastUsed = :now WHERE fingerprint = :fp")
    suspend fun incrementSuccess(fp: String, now: Long = System.currentTimeMillis())

    @Query("SELECT COUNT(*) FROM error_patterns")
    suspend fun count(): Int
}

/**
 * High-level manager — call from AutoFixAgent.
 */
class ErrorPatternMemory(private val dao: ErrorPatternDao) {

    /**
     * Try to fix an error using stored patterns.
     * Returns a fix description if found, null if unknown error.
     */
    suspend fun tryKnownFix(errorLog: String): StoredFix? = withContext(Dispatchers.IO) {
        val fp = fingerprint(errorLog)
        dao.findByFingerprint(fp)?.let { pattern ->
            dao.incrementSuccess(fp)
            StoredFix(
                description = pattern.fixDescription,
                code = pattern.fixCode,
                confidence = minOf(1.0, pattern.successCount / 5.0) // 5+ successes = 100% confidence
            )
        }
    }

    /**
     * Store a successful fix for future use.
     */
    suspend fun learnFix(errorLog: String, fixDescription: String, fixCode: String) =
        withContext(Dispatchers.IO) {
            val fp = fingerprint(errorLog)
            val existing = dao.findByFingerprint(fp)
            if (existing == null) {
                dao.insert(ErrorPattern(
                    fingerprint = fp,
                    errorSample = errorLog.take(500),
                    fixDescription = fixDescription,
                    fixCode = fixCode
                ))
            } else {
                dao.incrementSuccess(fp)
            }
        }

    suspend fun knownPatternsCount(): Int = withContext(Dispatchers.IO) { dao.count() }

    data class StoredFix(
        val description: String,
        val code: String,
        val confidence: Double  // 0.0–1.0
    )

    companion object {
        /**
         * Normalize an error log into a stable fingerprint.
         * Strips line numbers, file paths, and variable names
         * so the same type of error always maps to the same key.
         */
        fun fingerprint(errorLog: String): String {
            val normalized = errorLog
                .lines()
                .filter { line ->
                    // Keep only lines that contain the actual error type
                    line.contains("error:", true) ||
                    line.contains("unresolved reference", true) ||
                    line.contains("type mismatch", true) ||
                    line.contains("cannot find symbol", true) ||
                    line.contains("none of the following", true) ||
                    line.contains("overload resolution ambiguity", true) ||
                    line.contains("AAPT:", true)
                }
                .take(5)  // Use first 5 error lines for fingerprint
                .joinToString("\n")
                // Remove line numbers: :123:45:
                .replace(Regex(":\\d+:\\d+:"), ":?:?:")
                // Remove file paths
                .replace(Regex("[A-Za-z]+\\.kt"), "FILE.kt")
                // Remove variable/function names in quotes
                .replace(Regex("'[^']{1,50}'"), "'X'")
                // Normalize whitespace
                .replace(Regex("\\s+"), " ")
                .trim()

            return normalized.hashCode().toString(16)
        }

        /**
         * Built-in known fixes for the most common Android/Kotlin errors.
         * These are pre-loaded so the app works smart from day one.
         */
        val BUILTIN_FIXES = listOf(
            BuiltinFix(
                pattern = "unresolved reference: remember",
                description = "Missing Compose runtime import",
                hint = "Add: import androidx.compose.runtime.*"
            ),
            BuiltinFix(
                pattern = "unresolved reference: LazyColumn",
                description = "Missing Compose foundation import",
                hint = "Add: import androidx.compose.foundation.lazy.*"
            ),
            BuiltinFix(
                pattern = "unresolved reference: Icons",
                description = "Missing Material Icons import",
                hint = "Add: import androidx.compose.material.icons.*"
            ),
            BuiltinFix(
                pattern = "none of the following functions can be called with the arguments supplied",
                description = "Compose API signature mismatch — usually a deprecated overload",
                hint = "Check Compose BOM version: compose-bom:2024.06.00"
            ),
            BuiltinFix(
                pattern = "type mismatch: inferred type is String but Int was expected",
                description = "Type mismatch — string to int conversion needed",
                hint = "Use .toInt() or .toString() to convert"
            ),
            BuiltinFix(
                pattern = "AAPT: error: resource drawable",
                description = "Missing drawable resource referenced in XML/code",
                hint = "Add the missing drawable or use a vector icon instead"
            )
        )
    }

    data class BuiltinFix(val pattern: String, val description: String, val hint: String)
}
