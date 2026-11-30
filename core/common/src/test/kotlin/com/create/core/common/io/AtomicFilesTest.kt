package com.create.core.common.io

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AtomicFilesTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("atomic-test").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `writeText escribe y se lee de vuelta`() {
        val target = File(tempDir, "config/project.json")
        AtomicFiles.writeText(target, "{\"ok\":true}")
        assertEquals("{\"ok\":true}", target.readText())
    }

    @Test
    fun `sobrescribir no deja archivos tmp residuales`() {
        val target = File(tempDir, "data.bin")
        AtomicFiles.writeBytes(target, byteArrayOf(1))
        AtomicFiles.writeBytes(target, byteArrayOf(2, 3))
        val filesLeft = tempDir.walkTopDown().filter { it.isFile }.toList()
        assertEquals(listOf(target), filesLeft)
        assertTrue(target.readBytes().contentEquals(byteArrayOf(2, 3)))
    }

    @Test
    fun `appendText crea directorios padre`() {
        val target = File(tempDir, "projects/p1/chats/chat.jsonl")
        AtomicFiles.appendText(target, "hola\n")
        AtomicFiles.appendText(target, "mundo\n")
        assertEquals("hola\nmundo\n", target.readText())
    }
}
