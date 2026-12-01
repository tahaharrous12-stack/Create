package com.create.agent.toolchains

/**
 * Definición declarativa de un paquete de toolchain. El índice firmado
 * (Ed25519) es la fuente autorizada de versiones, URLs y sha256.
 */
data class ToolchainSpec(
    val id: String,
    val name: String,
    val version: String,
    val downloadUrl: String,
    val sha256: String,
    /** Comando de prueba de humo relativo a la carpeta del paquete (sh -c). */
    val smokeCommand: String,
    /** Paquete y versión mínima requeridos (matriz de compatibilidad). */
    val requires: List<Requirement> = emptyList(),
    val installedSizeHintBytes: Long = 0,
) {

    data class Requirement(val packageId: String, val minVersion: String)
}

@kotlinx.serialization.Serializable
data class ToolchainRecord(
    val id: String,
    val version: String,
    val installPath: String,
    val sha256: String,
    val installedAt: Long,
    val status: String = "INSTALLED",
)

@kotlinx.serialization.Serializable
data class ChangelogEntry(
    val ts: Long,
    val packageId: String,
    val action: String,
    val fromVersion: String? = null,
    val toVersion: String? = null,
    val result: String,
    val detail: String = "",
)

sealed interface ToolchainOpResult {

    data class Success(val detail: String) : ToolchainOpResult

    data class Failure(val reason: String, val rolledBack: Boolean = false) : ToolchainOpResult
}
