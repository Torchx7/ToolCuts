package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.toolCutsDataStore: DataStore<Preferences> by preferencesDataStore(name = "toolcuts_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SOURCE_LANG = stringPreferencesKey("source_lang")
        val TARGET_LANG = stringPreferencesKey("target_lang")
    }

    val themePreference: Flow<ThemePreference> = context.toolCutsDataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemePreference.DARK_CRIMSON.name
        runCatching { ThemePreference.valueOf(raw) }.getOrDefault(ThemePreference.DARK_CRIMSON)
    }

    val sourceLanguageCode: Flow<String> = context.toolCutsDataStore.data.map { prefs ->
        prefs[Keys.SOURCE_LANG] ?: "auto"
    }

    val targetLanguageCode: Flow<String> = context.toolCutsDataStore.data.map { prefs ->
        prefs[Keys.TARGET_LANG] ?: "es"
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        context.toolCutsDataStore.edit { it[Keys.THEME_MODE] = preference.name }
    }

    suspend fun setSourceLanguage(code: String) {
        context.toolCutsDataStore.edit { it[Keys.SOURCE_LANG] = code }
    }

    suspend fun setTargetLanguage(code: String) {
        context.toolCutsDataStore.edit { it[Keys.TARGET_LANG] = code }
    }
}
