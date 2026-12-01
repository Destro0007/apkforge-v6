package com.apkforge.v6.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.apkforge.v6.data.model.*
import com.apkforge.v6.domain.ai.ErrorPattern
import com.apkforge.v6.domain.ai.ErrorPatternDao

@Database(
    entities = [Project::class, SourceFile::class, Build::class, ApkRecord::class,
                AiMessage::class, Backup::class, ErrorPattern::class],
    version = 2,  // v6: added version history columns to ApkRecord
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun sourceFileDao(): SourceFileDao
    abstract fun buildDao(): BuildDao
    abstract fun apkDao(): ApkDao
    abstract fun aiMessageDao(): AiMessageDao
    abstract fun backupDao(): BackupDao
    abstract fun errorPatternDao(): ErrorPatternDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "apkforge_v6.db"
                ).fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
