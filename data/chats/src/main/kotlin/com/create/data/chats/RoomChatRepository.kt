package com.create.data.chats

import com.create.core.chat.ChatRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import com.create.core.model.Chat
import com.create.core.model.ChatMode
import com.create.data.db.dao.ChatDao
import com.create.data.db.entity.asEntity
import com.create.data.db.entity.asExternalModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomChatRepository @Inject constructor(
    private val chatDao: ChatDao,
    private val clock: CreateClock,
) : ChatRepository {

    override fun observeRecent(): Flow<List<Chat>> =
        chatDao.observeRecent().map { list -> list.map { it.asExternalModel() } }

    override fun observeByProject(projectId: String): Flow<List<Chat>> =
        chatDao.observeByProject(projectId).map { list -> list.map { it.asExternalModel() } }

    override suspend fun search(query: String): List<Chat> =
        chatDao.search(query).map { it.asExternalModel() }

    override suspend fun create(mode: ChatMode, projectId: String?, title: String): AppResult<Chat> = runAppResult {
        val now = clock.nowMillis()
        val chat = Chat(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            title = title,
            mode = mode,
            createdAt = now,
            updatedAt = now,
        )
        chatDao.upsert(chat.asEntity())
        chat
    }

    override suspend fun rename(id: String, title: String): AppResult<Unit> = runAppResult {
        chatDao.rename(id, title, clock.nowMillis())
    }

    override suspend fun setPinned(id: String, pinned: Boolean) {
        chatDao.setPinned(id, pinned)
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        chatDao.setArchived(id, archived)
    }

    override suspend fun delete(id: String): AppResult<Unit> = runAppResult {
        chatDao.deleteById(id)
    }

    override suspend fun get(id: String): Chat? = chatDao.getById(id)?.asExternalModel()

    override suspend fun touch(id: String) {
        chatDao.touch(id, clock.nowMillis())
    }

    override suspend fun setModel(id: String, providerId: String?, modelId: String?) {
        chatDao.setModel(id, providerId, modelId, clock.nowMillis())
    }
}
