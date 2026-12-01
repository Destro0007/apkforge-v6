package com.apkforge.v6.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("apkforge_prefs")

/** Stores non-sensitive preferences. API keys go through SecureStore. */
class PreferencesRepository(private val context: Context) {

    companion object {
        val KEY_GITHUB_USER        = stringPreferencesKey("github_user")
        val KEY_DEFAULT_REPO       = stringPreferencesKey("default_repo")
        val KEY_AI_PROVIDER        = stringPreferencesKey("ai_provider")       // "openrouter"|"gemini"|"groq"
        val KEY_AI_MODEL           = stringPreferencesKey("ai_model")
        val KEY_AUTO_FIX           = booleanPreferencesKey("auto_fix")
        val KEY_MAX_FIX_RETRIES    = intPreferencesKey("max_fix_retries")
        val KEY_THEME              = stringPreferencesKey("theme")              // "system"|"light"|"dark"
        val KEY_ONBOARDED          = booleanPreferencesKey("onboarded")
        val KEY_DEFAULT_MIN_SDK    = intPreferencesKey("default_min_sdk")
        val KEY_DEFAULT_TARGET_SDK = intPreferencesKey("default_target_sdk")
    }

    val githubUser: Flow<String>  = context.dataStore.data.map { it[KEY_GITHUB_USER] ?: "" }
    val defaultRepo: Flow<String> = context.dataStore.data.map { it[KEY_DEFAULT_REPO] ?: "apkforge-builds" }
    val aiProvider: Flow<String>  = context.dataStore.data.map { it[KEY_AI_PROVIDER] ?: "openrouter" }
    val aiModel: Flow<String>     = context.dataStore.data.map { it[KEY_AI_MODEL] ?: "" }
    val autoFix: Flow<Boolean>    = context.dataStore.data.map { it[KEY_AUTO_FIX] ?: true }
    val maxFixRetries: Flow<Int>  = context.dataStore.data.map { it[KEY_MAX_FIX_RETRIES] ?: 3 }
    val theme: Flow<String>       = context.dataStore.data.map { it[KEY_THEME] ?: "system" }
    val onboarded: Flow<Boolean>  = context.dataStore.data.map { it[KEY_ONBOARDED] ?: false }
    val defaultMinSdk: Flow<Int>  = context.dataStore.data.map { it[KEY_DEFAULT_MIN_SDK] ?: 24 }
    val defaultTargetSdk: Flow<Int> = context.dataStore.data.map { it[KEY_DEFAULT_TARGET_SDK] ?: 34 }

    suspend fun set(key: Preferences.Key<String>, value: String) {
        context.dataStore.edit { it[key] = value }
    }

    suspend fun set(key: Preferences.Key<Boolean>, value: Boolean) {
        context.dataStore.edit { it[key] = value }
    }

    suspend fun set(key: Preferences.Key<Int>, value: Int) {
        context.dataStore.edit { it[key] = value }
    }

    // ── Named convenience setters (called from SettingsScreen / AppViewModel) ──
    suspend fun setGithubUser(v: String)       = set(KEY_GITHUB_USER, v)
    suspend fun setDefaultRepo(v: String)      = set(KEY_DEFAULT_REPO, v)
    suspend fun setAiProvider(v: String)       = set(KEY_AI_PROVIDER, v)
    suspend fun setAiModel(v: String)          = set(KEY_AI_MODEL, v)
    suspend fun setAutoFix(v: Boolean)         = set(KEY_AUTO_FIX, v)
    suspend fun setMaxFixRetries(v: Int)       = set(KEY_MAX_FIX_RETRIES, v)
    suspend fun setTheme(v: String)            = set(KEY_THEME, v)
    suspend fun setOnboarded(v: Boolean)       = set(KEY_ONBOARDED, v)
    suspend fun setDefaultMinSdk(v: Int)       = set(KEY_DEFAULT_MIN_SDK, v)
    suspend fun setDefaultTargetSdk(v: Int)    = set(KEY_DEFAULT_TARGET_SDK, v)
}
