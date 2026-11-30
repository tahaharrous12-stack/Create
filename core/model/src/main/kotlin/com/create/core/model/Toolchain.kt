package com.create.core.model

enum class ToolchainStatus {
    NOT_INSTALLED,
    DOWNLOADING,
    INSTALLED,
    BROKEN,
    ROLLED_BACK,
}

/**
 * Paquete de motor/toolchain versionado (JDK, Android SDK, Gradle, Godot, Python,
 * Node, Lua, QuickJS, git). Se instala en filesDir/toolchains/<paquete>/<versión>
 * y solo se ejecuta en el proceso :sandbox (bloque F).
 */
data class ToolchainPackage(
    val id: String,
    val name: String,
    val version: String? = null,
    val status: ToolchainStatus = ToolchainStatus.NOT_INSTALLED,
    val installPath: String? = null,
    val sha256: String? = null,
    val installedAt: Long? = null,
    val updatedAt: Long,
)
