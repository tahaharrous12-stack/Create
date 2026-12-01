package com.create.data.chats

import com.create.core.chat.TranscriptRepository
import com.create.core.common.io.AtomicFiles
import com.create.core.common.io.JsonLines
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import com.create.core.model.Message
import com.create.core.model.MessageKind
import com.create.core.model.MessageRole
import com.create.data.db.dao.ChatDao
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

@Serializable
internal data class TranscriptRecord(
    val id: String,
    val chatId: String,
    val role: String,
    val content: String,
    val kind: String,
    val createdAt: Long,
    val editedFromId: String? = null,
    val branchOfId: String? = null,
    val meta: Map<String, String> = emptyMap(),
)

internal fun TranscriptRecord.toMessage(): Message = Message(
    id = id,
    chatId = chatId,
    role = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.USER),
    content = content,
    kind = runCatching { MessageKind.valueOf(kind) }.getOrDefault(MessageKind.TEXT),
    createdAt = createdAt,
    editedFromId = editedFromId,
    branchOfId = branchOfId,
    meta = meta,
)

internal fun Message.toRecord(): TranscriptRecord = TranscriptRecord(
    id = id,
    chatId = chatId,
    role = role.name,
    content = content,
    kind = kind.name,
    createdAt = createdAt,
    editedFromId = editedFromId,
    branchOfId = branchOfId,
    meta = meta,
)

/**
 * Transcripciones JSONL append-only en filesDir/chats/<chatId>/messages.jsonl.
 * Un corte de energía solo puede corromper la última línea (se descarta al leer).
 */
class JsonlTranscriptRepository @Inject constructor(
    private val chatDao: ChatDao,
    private val baseDir: File,
    private val clock: CreateClock,
) : TranscriptRepository {

    private val caches = ConcurrentHashMap<String, MutableStateFlow<List<Message>>>()

    private fun fileFor(chatId: String): File = File(baseDir, "$chatId/messages.jsonl")

    private fun readFromDisk(chatId: String): List<Message> =
        JsonLines(fileFor(chatId), TranscriptRecord.serializer()).readAll().map { it.toMessage() }

    private fun cacheFor(chatId: String): MutableStateFlow<List<Message>> =
        caches.getOrPut(chatId) { MutableStateFlow(readFromDisk(chatId)) }

    override fun messages(chatId: String): Flow<List<Message>> = cacheFor(chatId)

    override suspend fun append(message: Message): AppResult<Unit> = runAppResult {
        JsonLines(fileFor(message.chatId), TranscriptRecord.serializer()).append(message.toRecord())
        val cache = cacheFor(message.chatId)
        cache.value = cache.value + message
        chatDao.touch(message.chatId, clock.nowMillis())
    }

    override suspend fun clear(chatId: String): AppResult<Unit> = runAppResult {
        val file = fileFor(chatId)
        AtomicFiles.writeBytes(file, ByteArray(0))
        cacheFor(chatId).value = emptyList()
    }
}
