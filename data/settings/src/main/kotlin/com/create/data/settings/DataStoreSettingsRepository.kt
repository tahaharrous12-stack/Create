package com.create.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.create.core.common.settings.AppSettings
import com.create.core.common.settings.AppLanguage
import com.create.core.common.settings.SettingsRepository
import com.create.core.common.settings.ThemeMode
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.create.core.common.result.getOrNull

class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            language = prefs[KEY_LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.SYSTEM,
            globalInstructions = prefs[KEY_INSTRUCTIONS] ?: "",
            fontScale = prefs[KEY_FONT_SCALE] ?: 1.0f,
            autoUpdateToolchains = prefs[KEY_AUTO_UPDATE] ?: false,
        )
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME] = mode.name }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANGUAGE] = language.name }
    }

    override suspend fun setGlobalInstructions(text: String) {
        dataStore.edit { it[KEY_INSTRUCTIONS] = text }
    }

    override suspend fun setFontScale(scale: Float) {
        dataStore.edit { it[KEY_FONT_SCALE] = scale.coerceIn(MIN_SCALE, MAX_SCALE) }
    }

    override suspend fun setAutoUpdateToolchains(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_UPDATE] = enabled }
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_INSTRUCTIONS = stringPreferencesKey("global_instructions")
        private val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        private val KEY_AUTO_UPDATE = androidx.datastore.preferences.core.booleanPreferencesKey("auto_update_toolchains")
        const val MIN_SCALE = 0.8f
        const val MAX_SCALE = 1.6f
    }
}
