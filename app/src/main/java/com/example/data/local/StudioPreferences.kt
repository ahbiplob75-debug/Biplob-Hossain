package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.StudioLanguage
import com.example.domain.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "creative_studio_prefs")

data class StudioSettings(
    val uiLanguage: StudioLanguage = StudioLanguage.BENGALI,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val offlineOnlyMode: Boolean = false,
    val aiImageConsentGranted: Boolean = false
)

class StudioPreferences(private val context: Context) {
    private object Keys {
        val UI_LANGUAGE = stringPreferencesKey("ui_language")
        val THEME_PREF = stringPreferencesKey("theme_pref")
        val OFFLINE_ONLY = booleanPreferencesKey("offline_only")
        val AI_IMAGE_CONSENT = booleanPreferencesKey("ai_image_consent")
    }

    val settingsFlow: Flow<StudioSettings> = context.studioDataStore.data.map { prefs ->
        val lang = prefs[Keys.UI_LANGUAGE]?.let { code ->
            StudioLanguage.entries.firstOrNull { it.code == code }
        } ?: StudioLanguage.BENGALI

        val theme = prefs[Keys.THEME_PREF]?.let { name ->
            ThemePreference.entries.firstOrNull { it.name == name }
        } ?: ThemePreference.DARK

        StudioSettings(
            uiLanguage = lang,
            themePreference = theme,
            offlineOnlyMode = prefs[Keys.OFFLINE_ONLY] ?: false,
            aiImageConsentGranted = prefs[Keys.AI_IMAGE_CONSENT] ?: false
        )
    }

    suspend fun setUiLanguage(language: StudioLanguage) {
        context.studioDataStore.edit { it[Keys.UI_LANGUAGE] = language.code }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.studioDataStore.edit { it[Keys.THEME_PREF] = theme.name }
    }

    suspend fun setOfflineOnlyMode(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.OFFLINE_ONLY] = enabled }
    }

    suspend fun setAiImageConsentGranted(granted: Boolean) {
        context.studioDataStore.edit { it[Keys.AI_IMAGE_CONSENT] = granted }
    }
}
