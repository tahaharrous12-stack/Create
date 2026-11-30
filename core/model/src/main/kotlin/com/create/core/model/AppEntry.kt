package com.create.core.model

enum class AppKind {
    HTML5,
    SCRIPT,
    APK,
    GODOT,
}

enum class AppStatus {
    CREATING,
    BUILDING,
    READY,
    ERROR,
}

/**
 * Una app o juego creado por el usuario, ligado a un proyecto.
 * Se muestra como tarjeta en la sección "Apps" (bloque H).
 */
data class AppEntry(
    val id: String,
    val projectId: String,
    val name: String,
    val kind: AppKind,
    val status: AppStatus = AppStatus.CREATING,
    val entryPath: String,
    val iconPath: String? = null,
    val versionName: String = "0.1.0",
    val modelId: String? = null,
    val autoMode: Boolean = false,
    val keystoreAlias: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
