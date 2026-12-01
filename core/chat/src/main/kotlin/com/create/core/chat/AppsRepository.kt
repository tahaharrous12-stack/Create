package com.create.core.chat

import com.create.core.common.result.AppResult
import com.create.core.model.AppEntry
import com.create.core.model.AppKind
import com.create.core.model.BuildStatus
import com.create.core.model.BuildTarget
import kotlinx.coroutines.flow.Flow

data class BuildRecordInfo(
    val id: String,
    val appId: String,
    val target: BuildTarget,
    val status: BuildStatus,
    val versionName: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val sha256: String? = null,
    val sizeBytes: Long? = null,
    val artifactPath: String? = null,
    val logPath: String? = null,
)

/**
 * Sección Apps: apps y juegos creados por el usuario, ligados a un proyecto.
 * El usuario solo pulsa Abrir/Compilar; los motores los maneja la IA.
 */
interface AppsRepository {

    fun observeApps(): Flow<List<AppEntry>>

    suspend fun create(projectId: String, name: String, kind: AppKind, entryPath: String): AppResult<AppEntry>

    suspend fun update(app: AppEntry): AppResult<Unit>

    suspend fun delete(id: String): AppResult<Unit>

    suspend fun get(id: String): AppEntry?

    /** Compila y registra el artefacto; los logs van a onLog y a un archivo. */
    suspend fun build(
        appId: String,
        target: BuildTarget,
        onLog: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): AppResult<BuildRecordInfo>

    fun builds(appId: String): List<BuildRecordInfo>

    /** Revertir a una build anterior: re-publica su artefacto como actual. */
    suspend fun revertTo(appId: String, buildId: String): AppResult<BuildRecordInfo>

    /** Ruta a abrir en la vista previa (:game para HTML5). */
    fun openEntry(appId: String): AppResult<String>
}
