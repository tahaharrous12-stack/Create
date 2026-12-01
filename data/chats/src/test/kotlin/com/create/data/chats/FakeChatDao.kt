package com.create.data.chats

import com.create.data.db.dao.ChatDao
import com.create.data.db.entity.ChatEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeChatDao : ChatDao {

    private val backing = MutableStateFlow<List<ChatEntity>>(emptyList())
    val touched = mutableListOf<String>()

    override suspend fun upsert(chat: ChatEntity) {
        backing.value = backing.value.filterNot { it.id == chat.id } + chat
    }

    override fun observeRecent(): Flow<List<ChatEntity>> =
        backing.map { list -> list.filter { !it.archived }.sortedByDescending { it.updatedAt } }

    override fun observeByProject(projectId: String): Flow<List<ChatEntity>> =
        backing.map { list -> list.filter { it.projectId == projectId } }

    override suspend fun search(query: String): List<ChatEntity> =
        backing.value.filter { it.title.contains(query, ignoreCase = true) }

    override suspend fun getById(id: String): ChatEntity? = backing.value.firstOrNull { it.id == id }

    override suspend fun rename(id: String, title: String, updatedAt: Long) {
        backing.value = backing.value.map { if (it.id == id) it.copy(title = title, updatedAt = updatedAt) else it }
    }

    override suspend fun setPinned(id: String, pinned: Boolean) {
        backing.value = backing.value.map { if (it.id == id) it.copy(pinned = pinned) else it }
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        backing.value = backing.value.map { if (it.id == id) it.copy(archived = archived) else it }
    }

    override suspend fun touch(id: String, updatedAt: Long) {
        touched += id
        backing.value = backing.value.map { if (it.id == id) it.copy(updatedAt = updatedAt) else it }
    }

    override suspend fun setModel(id: String, providerId: String?, modelId: String?, updatedAt: Long) {
        backing.value = backing.value.map {
            if (it.id == id) it.copy(providerId = providerId, modelId = modelId, updatedAt = updatedAt) else it
        }
    }

    override suspend fun deleteById(id: String) {
        backing.value = backing.value.filterNot { it.id == id }
    }
}
