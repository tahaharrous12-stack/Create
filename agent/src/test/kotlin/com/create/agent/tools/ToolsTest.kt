package com.create.agent.tools

import com.create.agent.toolchains.BuildManager
import com.create.agent.toolchains.FakeDownloader
import com.create.agent.toolchains.PackageManager
import com.create.core.common.time.CreateClock
import com.create.core.security.KeyVault
import com.create.core.security.SoftwareKeyWrapper
import com.create.data.db.dao.ToolCallDao
import com.create.data.db.entity.ExecutedToolCallEntity
import com.create.sandbox.SandboxPolicy
import com.create.sandbox.ShellRunner
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.eclipse.jgit.api.Git
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FixedClock : CreateClock {
    private var n = 1L
    override fun nowMillis(): Long = n++ * 1000
}

private class FakeToolCallDao : ToolCallDao {

    val rows = mutableListOf<ExecutedToolCallEntity>()

    override suspend fun insert(call: ExecutedToolCallEntity): Long {
        if (rows.any { it.chatId == call.chatId && it.callHash == call.callHash }) return -1L
        rows += call
        return rows.size.toLong()
    }

    override suspend fun wasExecuted(chatId: String, callHash: String): Boolean =
        rows.any { it.chatId == chatId && it.callHash == callHash }

    override suspend fun byChat(chatId: String): List<ExecutedToolCallEntity> =
        rows.filter { it.chatId == chatId }

    override suspend fun deleteByChat(chatId: String) {
        rows.removeAll { it.chatId == chatId }
    }
}

class ToolsTest {

    private lateinit var workspace: File
    private lateinit var dao: FakeToolCallDao

    @Before
    fun setUp() {
        workspace = Files.createTempDirectory("tools-test").toFile()
        dao = FakeToolCallDao()
    }

    @After
    fun tearDown() {
        workspace.deleteRecursively()
    }

    private fun newExecutor() = ToolExecutor(
        toolCallDao = dao,
        shellRunner = ShellRunner(SandboxPolicy(scriptTimeoutMillis = 1_000)),
        okHttpClient = okhttp3.OkHttpClient(),
        policy = SandboxPolicy(),
        pkgManager = PackageManager(
            toolchainsRoot = File(tempDir, "toolchains"),
            downloader = FakeDownloader(ByteArray(0)),
            shellRunner = ShellRunner(SandboxPolicy()),
            clock = FixedClock(),
        ),
        buildManager = BuildManager(
            filesRoot = File(tempDir, "files"),
            packageManager = PackageManager(
                toolchainsRoot = File(tempDir, "toolchains"),
                downloader = FakeDownloader(ByteArray(0)),
                shellRunner = ShellRunner(SandboxPolicy()),
                clock = FixedClock(),
            ),
            shellRunner = ShellRunner(SandboxPolicy()),
            keyVault = KeyVault(SoftwareKeyWrapper(), File(tempDir, "keys")),
        ),
        pluginRegistry = com.create.agent.plugins.PluginRegistry(okhttp3.OkHttpClient()),
        clock = FixedClock(),
    )

    @Test
    fun `fs tools confinadas al workspace`() = runTest {
        workspace.resolve("src/Main.kt").parentFile.mkdirs()
        workspace.resolve("src/Main.kt").writeText("fun main() {}")

        val read = FsReadTool().run(workspace, buildJsonObject { put("path", "src/Main.kt") })
        assertEquals("fun main() {}", read.content)

        val escape = FsReadTool().run(workspace, buildJsonObject { put("path", "../../etc/passwd") })
        assertTrue(escape.isError)
        assertTrue(escape.content.contains("fuera del proyecto"))
    }

    @Test
    fun `grep y glob encuentran en el proyecto`() {
        workspace.resolve("src/A.kt").parentFile.mkdirs()
        workspace.resolve("src/A.kt").writeText("val objetivo = 1\n")
        val grep = GrepTool().run(workspace, buildJsonObject { put("pattern", "objetivo") })
        assertTrue(grep.content.contains("src/A.kt:1"))

        val glob = GlobTool().run(workspace, buildJsonObject { put("pattern", "src/*.kt") })
        assertTrue(glob.content.contains("src/A.kt"))
    }

    @Test
    fun `un tool_call no se ejecuta dos veces`() = runTest {
        val executor = newExecutor()
        workspace.resolve("contador.txt").writeText("0")
        val call = ToolCall("shell", buildJsonObject { put("command", "echo ejecutado-una-vez") })

        val first = executor.execute("chat-1", workspace, call, approve = { _, _ -> true })
        val second = executor.execute("chat-1", workspace, call, approve = { _, _ -> true })

        assertTrue(first.content.contains("ejecutado-una-vez"))
        assertTrue(second.skipped)
        assertTrue(second.content.contains("SKIPPED"))
        assertEquals(1, dao.rows.size)
    }

    @Test
    fun `EXEC requiere aprobacion y denegado no ejecuta`() = runTest {
        val executor = newExecutor()
        val call = ToolCall("shell", buildJsonObject { put("command", "echo deberia-no-ejecutarse") })

        val denied = executor.execute("chat-2", workspace, call, approve = { _, _ -> false })
        assertTrue(denied.isError)
        assertTrue(denied.content.contains("DENEGADO"))
        // No quedó registrado como ejecutado.
        assertEquals(0, dao.rows.size)
    }

    @Test
    fun `shell tool respeta el denylist del sandbox`() {
        val tool = ShellTool(ShellRunner(SandboxPolicy()))
        val result = tool.run(workspace, buildJsonObject { put("command", "rm -rf /") })
        assertTrue(result.isError)
        assertTrue(result.content.contains("DENEGADO"))
    }

    @Test
    fun `web_fetch rechaza hosts fuera de la allowlist`() {
        val tool = WebFetchTool(okhttp3.OkHttpClient(), SandboxPolicy())
        val result = tool.run(workspace, buildJsonObject { put("url", "http://evil.example.com/payload") })
        assertTrue(result.isError)
        assertTrue(result.content.contains("allowlist"))
    }

    @Test
    fun `checkpoints jgit revertir paso y sesion`() {
        workspace.resolve("file.txt").writeText("paso 0")
        val git = GitCheckpointManager(workspace)

        assertTrue(git.snapshot(0, "inicio") is AppResult.Success)
        workspace.resolve("file.txt").writeText("paso 1")
        workspace.resolve("extra.txt").writeText("creado en paso 1")
        val cp1 = git.snapshot(1, "primer cambio")
        assertTrue(cp1 is AppResult.Success)
        workspace.resolve("file.txt").writeText("paso 2 roto")

        // Revertir al paso 1: el contenido vuelve y extra.txt sigue existiendo.
        assertTrue(git.revertToStep(1) is AppResult.Success)
        assertEquals("paso 1", workspace.resolve("file.txt").readText())
        assertTrue(workspace.resolve("extra.txt").exists())

        // Revertir sesión (paso 0): extra.txt desaparece.
        assertTrue(git.revertSession() is AppResult.Success)
        assertEquals("paso 0", workspace.resolve("file.txt").readText())
        assertFalse(workspace.resolve("extra.txt").exists())
        assertTrue(git.list().map { it.step }.containsAll(listOf(0, 1)))
    }

    @Test
    fun `jgit funciona en el workspace sin romper fs_list`() {
        Git.init().setDirectory(workspace).call().use { repository ->
            repository.close()
        }
        val listing = FsListTool().run(workspace, buildJsonObject { put("path", ".") })
        // .git existe en disco pero fs_list lo filtra.
        assertFalse(listing.content.contains(".git/"))
    }
}
