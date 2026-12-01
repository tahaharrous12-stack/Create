package com.create.core.chat

import com.create.core.common.result.AppResult

/** Toolchain instalada (para Ajustes → Motores). */
data class ToolchainInfo(
    val id: String,
    val version: String,
    val installPath: String,
    val sizeBytes: Long,
)

data class ToolchainUpdateInfo(
    val packageId: String,
    val currentVersion: String?,
    val newVersion: String,
    val sizeHintBytes: Long,
)

data class ToolchainChangeInfo(
    val ts: Long,
    val packageId: String,
    val action: String,
    val result: String,
    val detail: String,
)

/**
 * Motores y toolchains, gestionados por la IA con pkg_list/pkg_check/
 * pkg_update/pkg_rollback. La UI solo observa y pide.
 */
interface ToolchainsRepository {

    fun installed(): List<ToolchainInfo>

    fun diskUsageBytes(): Long

    fun changelog(limit: Int): List<ToolchainChangeInfo>

    /** Busca actualizaciones en el índice firmado (o catálogo builtin). */
    fun checkUpdates(): List<ToolchainUpdateInfo>

    /** Actualiza un paquete (requiere aprobación salvo política automática). */
    fun installOrUpdate(packageId: String): String

    fun delete(packageId: String): AppResult<Unit>
}
