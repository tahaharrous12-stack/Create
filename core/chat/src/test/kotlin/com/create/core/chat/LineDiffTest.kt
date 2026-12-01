package com.create.core.chat

import com.create.core.chat.LineDiff.Type.ADDED
import com.create.core.chat.LineDiff.Type.CONTEXT
import com.create.core.chat.LineDiff.Type.REMOVED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineDiffTest {

    @Test
    fun `textos identicos solo contexto`() {
        val diff = LineDiff.diff("a\nb\nc", "a\nb\nc")
        assertTrue(diff.all { it.type == CONTEXT })
        assertEquals(3, diff.size)
    }

    @Test
    fun `edicion simple produce eliminado y añadido`() {
        val diff = LineDiff.diff("fun a() {}\n", "fun b() {}\n")
        assertEquals(2, diff.size)
        assertEquals(REMOVED, diff[0].type)
        assertEquals("fun a() {}", diff[0].text)
        assertEquals(ADDED, diff[1].type)
        assertEquals("fun b() {}", diff[1].text)
        assertEquals(1, diff[0].oldLine)
        assertEquals(1, diff[1].newLine)
    }

    @Test
    fun `linea añadida al final`() {
        val diff = LineDiff.diff("a\nb", "a\nb\nc")
        assertEquals(3, diff.size)
        assertEquals(ADDED, diff.last().type)
        assertEquals("c", diff.last().text)
        assertEquals(null, diff.last().oldLine)
    }

    @Test
    fun `archivo vacio a lleno y viceversa`() {
        assertTrue(LineDiff.diff("", "una linea").all { it.type == ADDED })
        assertTrue(LineDiff.diff("una linea", "").all { it.type == REMOVED })
        assertTrue(LineDiff.diff("", "").isEmpty())
    }

    @Test
    fun `cambio multiple mantiene orden de lectura`() {
        val diff = LineDiff.diff("1\n2\n3\n4", "1\n2x\n3\n4y")
        val types = diff.map { it.type }
        assertEquals(listOf(CONTEXT, REMOVED, ADDED, CONTEXT, REMOVED, ADDED), types)
    }
}
