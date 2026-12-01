package com.create.app.navigation

/** Rutas de navegación de la app. */
object Routes {

    /** Crea un chat nuevo y navega a él. */
    const val CREATE_CHAT = "create"

    fun chat(chatId: String) = "chat/$chatId"

    const val SETTINGS = "settings"
    const val SETTINGS_PROVIDERS = "settings/providers"
    const val SETTINGS_MODELS = "settings/models"
    const val SETTINGS_PERSONALIZATION = "settings/personalization"
    const val SETTINGS_ENGINES = "settings/engines"
    const val SETTINGS_USAGE = "settings/usage"
    const val SETTINGS_HEALTH = "settings/health"

    const val PROJECTS = "projects"
    const val APPS = "apps"
    const val CODE = "code"
    const val AUTO_CODE = "auto-code"
    const val AUTO_IMAGE = "auto-image"
    const val AUTO_VIDEO = "auto-video"
}
