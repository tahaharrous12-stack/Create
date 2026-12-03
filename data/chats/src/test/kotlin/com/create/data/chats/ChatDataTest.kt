package com.create.data.chats

import com.create.core.common.time.CreateClock
import com.create.core.model.ChatMode
import com.create.core.model.Message
import com.create.core.model.MessageKind
import com.create.core.model.MessageRole
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.create.core.common.result.getOrNull

private class FixedClock : CreateClock {
    private var n = 1L
    override fun nowMillis(): Long = n++ * 1000
}

class ChatDataTest {

    private lateinit var tempDir: java.io.File
    private lateinit var chatDao: FakeChatDao

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("chats-test").toFile()
        chatDao = FakeChatDao()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `crear chat con Room y buscar`() = runTest {
        val repository = RoomChatRepository(chatDao, FixedClock())
        val chat = repository.create(ChatMode.CODE, title = "Juego de naves").getOrNull()!!
        assertTrue(chatDao.getById(chat.id) != null)
        assertEquals(1, repository.search("naves").size)
        assertEquals(0, repository.search("otro").size)

        repository.setModel(chat.id, "nvidia", "z-ai/glm-5.3")
        assertEquals("z-ai/glm-5.3", repository.get(chat.id)?.modelId)

        repository.delete(chat.id)
        assertEquals(null, repository.get(chat.id))
    }

    @Test
    fun `transcripcion jsonl append-only sobrevive a reinicios`() = runTest {
        val clock = FixedClock()
        val repository = JsonlTranscriptRepository(chatDao, tempDir, clock)
        val chatId = "chat-1"

        repository.append(Message(id = "m1", chatId = chatId, role = MessageRole.USER, content = "hola", createdAt = clock.nowMillis()))
        repository.append(Message(id = "m2", chatId = chatId, role = MessageRole.ASSISTANT, content = "¿qué tal?", createdAt = clock.nowMillis()))
        // Edición: se AÑADE un mensaje nuevo que referencia al original.
        repository.append(
            Message(
                id = "m3", chatId = chatId, role = MessageRole.USER, content = "hola editado",
                createdAt = clock.nowMillis(), editedFromId = "m1",
            ),
        )

        assertEquals(3, repository.messages(chatId).first().size)
        // Nueva instancia (reinicio): lee del disco, sin caché.
        val reloaded = JsonlTranscriptRepository(chatDao, tempDir, FixedClock())
        val messages = reloaded.messages(chatId).first()
        assertEquals(3, messages.size)
        assertEquals("hola editado", messages[2].content)
        assertEquals("m1", messages[2].editedFromId)
        // El historial original sigue intacto (append-only).
        assertEquals("hola", messages[0].content)
        assertTrue(chatDao.touched.contains(chatId))
    }

    @Test
    fun `mensaje con meta y kind hace ida y vuelta`() = runTest {
        val repository = JsonlTranscriptRepository(chatDao, tempDir, FixedClock())
        repository.append(
            Message(
                id = "t1", chatId = "c", role = MessageRole.TOOL, content = "{\"ok\":true}",
                kind = MessageKind.TOOL_RESULT, createdAt = 1, meta = mapOf("tool" to "fs", "ms" to "12"),
            ),
        )
        val message = repository.messages("c").first().single()
        assertEquals(MessageKind.TOOL_RESULT, message.kind)
        assertEquals("fs", message.meta["tool"])
        assertEquals("12", message.meta["ms"])
    }

    @Test
    fun `artefactos con versiones append-only`() = runTest {
        val clock = FixedClock()
        val repository = JsonlArtifactRepository(tempDir, clock)

        val first = repository.save("chat-1", "Código", com.create.core.chat.ArtifactKind.CODE, "kotlin", "fun a() {}").getOrNull()!!
        val second = repository.save("chat-1", "Código", com.create.core.chat.ArtifactKind.CODE, "kotlin", "fun a() { println() }").getOrNull()!!

        assertEquals(first.id, second.id)
        assertEquals(2, second.versionCount)

        val versions = repository.versions(first.id).first()
        assertEquals(2, versions.size)
        assertEquals(1, versions[0].version)
        assertEquals(2, versions[1].version)
        assertEquals("fun a() { println() }", repository.latestContent(first.id).getOrNull())

        val artifacts = repository.artifacts("chat-1").first()
        assertEquals(1, artifacts.size)
        assertEquals("Código", artifacts.single().title)
    }

    @Test
    fun `mismo titulo en otro chat es un artefacto distinto`() = runTest {
        val repository = JsonlArtifactRepository(tempDir, FixedClock())
        val a = repository.save("c1", "Código", com.create.core.chat.ArtifactKind.CODE, null, "x").getOrNull()!!
        val b = repository.save("c2", "Código", com.create.core.chat.ArtifactKind.CODE, null, "y").getOrNull()!!
        assertTrue(a.id != b.id)
        assertEquals(1, repository.artifacts("c1").first().size)
        assertEquals(1, repository.artifacts("c2").first().size)
    }
}
