package com.create.core.chat

import com.create.core.common.result.AppResult
import com.create.core.model.Chat
import com.create.core.model.ChatMode
import com.create.core.model.Message
import kotlinx.coroutines.flow.Flow

/** Índice de chats (metadatos en Room; contenido en JSONL). */
interface ChatRepository {

    fun observeRecent(): Flow<List<Chat>>

    fun observeByProject(projectId: String): Flow<List<Chat>>

    suspend fun search(query: String): List<Chat>

    suspend fun create(mode: ChatMode, projectId: String? = null, title: String): AppResult<Chat>

    suspend fun rename(id: String, title: String): AppResult<Unit>

    suspend fun setPinned(id: String, pinned: Boolean)

    suspend fun setArchived(id: String, archived: Boolean)

    suspend fun delete(id: String): AppResult<Unit>

    suspend fun get(id: String): Chat?

    suspend fun touch(id: String)

    suspend fun setModel(id: String, providerId: String?, modelId: String?)
}

/**
 * Transcripciones JSONL append-only. Editar/ramificar AÑADE mensajes nuevos con
 * editedFromId/branchOfId; nunca se reescribe el historial.
 */
interface TranscriptRepository {

    fun messages(chatId: String): Flow<List<Message>>

    suspend fun append(message: Message): AppResult<Unit>

    suspend fun clear(chatId: String): AppResult<Unit>
}

/** Artefactos (código largo, HTML, documentos) con versiones append-only. */
interface ArtifactRepository {

    fun artifacts(chatId: String): Flow<List<Artifact>>

    fun versions(artifactId: String): Flow<List<ArtifactVersion>>

    /** Crea el artefacto o añade una versión si ya existe uno con ese título en el chat. */
    suspend fun save(
        chatId: String,
        title: String,
        kind: ArtifactKind,
        language: String?,
        content: String,
    ): AppResult<Artifact>

    suspend fun latestContent(artifactId: String): AppResult<String>
}
