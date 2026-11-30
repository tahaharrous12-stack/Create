package com.create.core.model

/** Modos de la app; cada uno tiene su sección en el drawer. */
enum class ChatMode {
    CHAT,
    CODE,
    AUTO_CODE,
    AUTO_IMAGE,
    AUTO_VIDEO,
}

data class Chat(
    val id: String,
    val projectId: String? = null,
    val title: String,
    val mode: ChatMode = ChatMode.CHAT,
    val providerId: String? = null,
    val modelId: String? = null,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)
