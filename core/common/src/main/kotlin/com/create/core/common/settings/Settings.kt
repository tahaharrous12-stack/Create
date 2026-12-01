package com.create.core.common.settings

import kotlinx.coroutines.flow.Flow

/** Modo de tema elegido en Ajustes → Personalización. SYSTEM sigue al sistema. */
enum class ThemeMode {
    LIGHT,
    DARK,
    DYNAMIC_LIGHT,
    DYNAMIC_DARK,
    SYSTEM,
}

enum class AppLanguage {
    SYSTEM,
    EN,
    ES,
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val globalInstructions: String = "",
    val fontScale: Float = 1.0f,
    val autoUpdateToolchains: Boolean = false,
)

/** Contrato de Ajustes; implementado con DataStore en :data:settings. */
interface SettingsRepository {

    val settings: Flow<AppSettings>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setLanguage(language: AppLanguage)

    suspend fun setGlobalInstructions(text: String)

    suspend fun setFontScale(scale: Float)

    suspend fun setAutoUpdateToolchains(enabled: Boolean)
}
