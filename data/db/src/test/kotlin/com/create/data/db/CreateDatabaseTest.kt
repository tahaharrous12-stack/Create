package com.create.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.create.data.db.entity.ChatEntity
import com.create.data.db.entity.ExecutedToolCallEntity
import com.create.data.db.entity.ProjectEntity
import com.create.data.db.entity.UsageLedgerEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CreateDatabaseTest {

    private lateinit var database: CreateDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, CreateDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `proyecto hace ida y vuelta`() = runTest {
        val project = ProjectEntity(
            id = "p1",
            name = "Mi juego",
            dirName = "mi-juego",
            createdAt = 1,
            updatedAt = 1,
        )
        database.projectDao().upsert(project)
        val loaded = database.projectDao().getById("p1")
        assertEquals("Mi juego", loaded?.name)
        assertEquals("mi-juego", loaded?.dirName)
    }

    @Test
    fun `borrar proyecto pone projectId del chat a NULL sin perder el chat`() = runTest {
        database.projectDao().upsert(
            ProjectEntity(id = "p1", name = "Proyecto", dirName = "proyecto", createdAt = 1, updatedAt = 1),
        )
        database.chatDao().upsert(
            ChatEntity(id = "c1", projectId = "p1", title = "Chat", createdAt = 2, updatedAt = 2),
        )
        database.projectDao().deleteById("p1")
        val chat = database.chatDao().getById("c1")
        assertEquals("Chat", chat?.title)
        assertNull(chat?.projectId)
    }

    @Test
    fun `un tool_call no se ejecuta dos veces`() = runTest {
        val call = ExecutedToolCallEntity(
            chatId = "c1",
            callHash = "hash-shell-ls-1",
            toolName = "shell",
            executedAt = 5,
        )
        val first = database.toolCallDao().insert(call)
        assertTrue(first > 0)
        // Segunda inserción del mismo callHash en el mismo chat: rechazada por el índice único.
        val second = database.toolCallDao().insert(call.copy(id = 0))
        assertEquals(-1L, second)
        assertTrue(database.toolCallDao().wasExecuted("c1", "hash-shell-ls-1"))
        assertEquals(1, database.toolCallDao().byChat("c1").size)
    }

    @Test
    fun `el mismo callHash en otro chat si se permite`() = runTest {
        val call = ExecutedToolCallEntity(chatId = "c1", callHash = "hash-1", toolName = "fs", executedAt = 5)
        assertTrue(database.toolCallDao().insert(call) > 0)
        assertTrue(database.toolCallDao().insert(call.copy(chatId = "c2")) > 0)
    }

    @Test
    fun `usageLedger suma totales dentro de la ventana`() = runTest {
        val dao = database.usageDao()
        dao.insert(
            UsageLedgerEntity(ts = 100, providerId = "nvidia", modelId = "m1", inputTokens = 10, outputTokens = 20, costUsd = 0.5),
        )
        dao.insert(
            UsageLedgerEntity(ts = 200, providerId = "nvidia", modelId = "m1", inputTokens = 30, outputTokens = 40, costUsd = 1.5),
        )
        dao.insert(
            UsageLedgerEntity(ts = 9_000, providerId = "nvidia", modelId = "m1", inputTokens = 100, outputTokens = 100, costUsd = 9.0),
        )
        val totals = dao.totalsBetween(from = 0, to = 999)
        assertEquals(40L, totals.inputTokens)
        assertEquals(60L, totals.outputTokens)
        assertEquals(2.0, totals.costUsd, 0.0001)
    }

    @Test
    fun `busqueda de chats por titulo`() = runTest {
        database.chatDao().upsert(ChatEntity(id = "c1", title = "Juego de naves", createdAt = 1, updatedAt = 1))
        database.chatDao().upsert(ChatEntity(id = "c2", title = "App de notas", createdAt = 2, updatedAt = 2))
        val results = database.chatDao().search("naves")
        assertEquals(1, results.size)
        assertEquals("c1", results.first().id)
    }
}
