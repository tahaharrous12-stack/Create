package com.create.data.files

import com.create.core.common.time.CreateClock
import com.create.data.files.mirror.ProjectMirror
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class SequentialClock : CreateClock {
    private var n = 1L
    override fun nowMillis(): Long = n++ * 1000
}

class ProjectMirrorTest {

    private lateinit var tempDir: java.io.File
    private lateinit var mirror: ProjectMirror

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("mirror-test").toFile()
        mirror = ProjectMirror(tempDir, SequentialClock())
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `escritura local atomica y lectura de vuelta`() {
        mirror.writeLocal("p1", "src/Main.kt", "fun main() {}")
        assertEquals("fun main() {}", mirror.readLocal("p1", "src/Main.kt"))
        assertTrue(mirror.mirrorFileFor("p1", "src/Main.kt").exists())
        val parent = mirror.mirrorFileFor("p1", "src/Main.kt").parentFile
        assertEquals(1, parent.listFiles()?.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rutas con doble punto se rechazan`() {
        mirror.mirrorFileFor("p1", "../../etc/passwd")
    }

    @Test
    fun `syncFile solo toca el mirror si el hash cambio`() {
        assertTrue(mirror.syncFile("p1", "a.txt", "v1"))
        assertFalse(mirror.syncFile("p1", "a.txt", "v1"))
        assertTrue(mirror.syncFile("p1", "a.txt", "v2"))
        assertEquals("v2", mirror.readLocal("p1", "a.txt"))
    }

    @Test
    fun `archivo sucio distinto del remoto se guarda como conflicto`() = runTest {
        // Escritura local del agente (queda sucia, como si el vuelco a SAF hubiera fallado).
        mirror.writeLocal("p1", "notes.md", "version local del agente")
        // El remoto llegó con otro contenido: el local se guarda en .create/conflicts/.
        assertTrue(mirror.syncFile("p1", "notes.md", "version del SAF"))

        val conflicts = mirror.conflicts("p1").first()
        assertEquals(1, conflicts.size)
        assertEquals("notes.md", conflicts.single().path)
        val stashed = java.io.File(conflicts.single().stashedFile)
        assertTrue(stashed.exists())
        assertEquals("version local del agente", stashed.readText())

        // Resolver conflicto: borra el stash.
        mirror.deleteConflict("p1", conflicts.single())
        assertFalse(stashed.exists())
    }

    @Test
    fun `hash estable y distinto por contenido`() {
        assertEquals(mirror.hash("abc"), mirror.hash("abc"))
        assertNotEquals(mirror.hash("abc"), mirror.hash("abd"))
    }

    @Test
    fun `borrar proyecto borra su mirror`() {
        mirror.writeLocal("p1", "a.txt", "hola")
        mirror.deleteProject("p1")
        assertFalse(mirror.rootDir("p1").exists())
    }
}
