package com.create.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.create.core.model.ChatMode

/**
 * Índice de chats. El contenido de los mensajes NO está en Room: vive en el
 * JSONL append-only del chat (filesDir), tolerante a cortes de energía.
 */
@Entity(
    tableName = "chats",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("projectId"), Index("updatedAt")],
)
data class ChatEntity(
    @PrimaryKey val id: String,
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
