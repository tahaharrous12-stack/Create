package com.create.core.chat

import android.net.Uri
import com.create.core.common.result.AppResult
import com.create.core.model.Project
import kotlinx.coroutines.flow.Flow

/** Proyectos (metadatos en Room; proyecto.json dentro del proyecto). */
interface ProjectRepository {

    fun observeAll(): Flow<List<Project>>

    suspend fun create(name: String, safUri: String?): AppResult<Project>

    suspend fun get(id: String): Project?

    suspend fun updateInstructions(id: String, instructions: String): AppResult<Unit>

    suspend fun updateDefaultModel(id: String, modelId: String?): AppResult<Unit>

    suspend fun delete(id: String): AppResult<Unit>
}

data class FileNode(
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0,
)

data class FileConflict(
    val projectId: String,
    val path: String,
    val stashedAt: Long,
    val stashedFile: String,
)

/**
 * Sistema de archivos del proyecto: SAF como origen de verdad, mirror privado
 * en filesDir como caché/área de trabajo del agente, conflictos en
 * .create/conflicts/.
 */
interface ProjectFileRepository {

    /** Toma permiso persistible sobre el árbol SAF elegido por el usuario. */
    fun takePersistablePermission(uri: Uri)

    suspend fun listTree(projectId: String): AppResult<List<FileNode>>

    suspend fun readFile(projectId: String, path: String): AppResult<String>

    /** Escribe en el mirror y vuelca a SAF; si SAF falla, guarda conflicto. */
    suspend fun writeFile(projectId: String, path: String, content: String): AppResult<Unit>

    /** Sincroniza SAF → mirror por hash. Devuelve nº de archivos actualizados. */
    suspend fun syncFromSaf(projectId: String): AppResult<Int>

    fun conflicts(projectId: String): Flow<List<FileConflict>>

    suspend fun deleteConflict(projectId: String, conflict: FileConflict): AppResult<Unit>
}
