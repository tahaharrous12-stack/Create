package com.create.core.model

enum class MessageRole {
    SYSTEM,
    USER,
    ASSISTANT,
    TOOL,
}

enum class MessageKind {
    TEXT,
    TOOL_CALL,
    TOOL_RESULT,
    ARTIFACT,
    ERROR,
}

/**
 * Mensaje de un chat. El contenido vive en el JSONL append-only del chat
 * (filesDir); Room solo guarda el índice de chats (bloque A).
 *
 * - editedFromId: mensaje anterior que este reemplaza (editar).
 * - branchOfId: mensaje del que este se ramifica (ramificar).
 * - meta: metadatos libres (ids de artefacto, nombre de herramienta, coste...).
 */
data class Message(
    val id: String,
    val chatId: String,
    val role: MessageRole,
    val content: String,
    val kind: MessageKind = MessageKind.TEXT,
    val createdAt: Long,
    val editedFromId: String? = null,
    val branchOfId: String? = null,
    val meta: Map<String, String> = emptyMap(),
)
