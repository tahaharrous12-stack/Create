package com.create.core.common.io

import java.io.File
import java.nio.file.Files
import kotlinx.serialization.Serializable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@Serializable
private data class SampleLine(val id: Int, val text: String)

class JsonLinesTest {

    private lateinit var tempDir: File
    private lateinit var file: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("jsonl-test").toFile()
        file = File(tempDir, "chats/chat-1.jsonl")
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun newJsonLines() = JsonLines(file, SampleLine.serializer())

    @Test
    fun `append y readAll hacen ida y vuelta`() {
        val jsonl = newJsonLines()
        jsonl.append(SampleLine(1, "hola"))
        jsonl.append(SampleLine(2, "mundo"))
        assertEquals(
            listOf(SampleLine(1, "hola"), SampleLine(2, "mundo")),
            jsonl.readAll(),
        )
    }

    @Test
    fun `descarta solo la ultima linea corrupta tras un corte de energia`() {
        val jsonl = newJsonLines()
        jsonl.append(SampleLine(1, "hola"))
        file.appendText("{\"id\":2,\"tex") // línea cortada por corte de energía
        assertEquals(1, jsonl.readAll().size)
        // y se puede seguir añadiendo después
        jsonl.append(SampleLine(3, "recuperado"))
        assertEquals(2, jsonl.readAll().size)
    }

    @Test
    fun `readAll sobre archivo inexistente devuelve lista vacia`() {
        assertTrue(newJsonLines().readAll().isEmpty())
    }
}
