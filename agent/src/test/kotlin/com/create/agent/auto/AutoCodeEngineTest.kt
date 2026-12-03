package com.create.agent.auto

import com.create.agent.FakeCatalogRepository
import com.create.agent.FakeClock
import com.create.agent.FakeProviderRepository
import com.create.agent.FakeResolver
import com.create.agent.FakeUsageRepository
import com.create.agent.ScriptedPort
import com.create.agent.key
import com.create.agent.model
import com.create.agent.provider
import com.create.core.chat.AutoCodeLimits
import com.create.core.chat.AutoCodeRunner
import com.create.core.chat.AutoFinishReason
import com.create.core.ai.CircuitBreaker
import com.create.core.chat.AutoCodeEvent
import com.create.core.chat.ProjectFileRepository
import com.create.core.chat.ProjectRepository
import com.create.core.chat.FileNode
import com.create.core.chat.FileConflict
import com.create.core.common.result.AppResult
import com.create.core.common.time.CreateClock
import com.create.data.db.dao.ToolCallDao
import com.create.data.db.entity.ExecutedToolCallEntity
import com.create.data.files.mirror.ProjectMirror
import com.create.sandbox.SandboxPolicy
import com.create.sandbox.ShellRunner
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class SeqClock : CreateClock {
    private var n = 1L
    override fun nowMillis(): Long = n++ * 1000
}

private class NoToolCallDao : ToolCallDao {

    val rows = mutableListOf<ExecutedToolCallEntity>()

    override suspend fun insert(call: ExecutedToolCallEntity): Long {
        if (rows.any { it.chatId == call.chatId && it.callHash == call.callHash }) return -1L
        rows += call
        return rows.size.toLong()
    }

    override suspend fun wasExecuted(chatId: String, callHash: String): Boolean =
        rows.any { it.chatId == chatId && it.callHash == callHash }

    override suspend fun byChat(chatId: String): List<ExecutedToolCallEntity> = rows.filter { it.chatId == chatId }

    override suspend fun deleteByChat(chatId: String) {
        rows.removeAll { it.chatId == chatId }
    }
}

private class FakeProjectFiles : ProjectFileRepository {

    val written = mutableListOf<Pair<String, String>>()

    override fun takePersistablePermission(uri: android.net.Uri) = Unit

    override suspend fun listTree(projectId: String): AppResult<List<FileNode>> = AppResult.Success(emptyList())

    override suspend fun readFile(projectId: String, path: String): AppResult<String> = AppResult.Success("")

    override suspend fun writeFile(projectId: String, path: String, content: String): AppResult<Unit> {
        written += path to content
        return AppResult.Success(Unit)
    }

    override suspend fun syncFromSaf(projectId: String): AppResult<Int> = AppResult.Success(0)

    override fun conflicts(projectId: String): kotlinx.coroutines.flow.Flow<List<FileConflict>> =
        kotlinx.coroutines.flow.MutableStateFlow(emptyList())

    override suspend fun deleteConflict(projectId: String, conflict: FileConflict): AppResult<Unit> =
        AppResult.Success(Unit)
}

private class FakeProjects : ProjectRepository {
    override fun observeAll() = kotlinx.coroutines.flow.MutableStateFlow(emptyList<com.create.core.model.Project>())
    override suspend fun create(name: String, safUri: String?) = AppResult.Failure(com.create.core.common.result.CreateError.Bad())
    override suspend fun get(id: String) = null
    override suspend fun updateInstructions(id: String, instructions: String) = AppResult.Success(Unit)
    override suspend fun updateDefaultModel(id: String, modelId: String?) = AppResult.Success(Unit)
    override suspend fun delete(id: String) = AppResult.Success(Unit)
}

class AutoCodeEngineTest {

    private lateinit var tempDir: File
    private lateinit var mirror: ProjectMirror

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("autocode-test").toFile()
        mirror = ProjectMirror(tempDir, SeqClock())
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun newRunner(vararg responses: String, limits: AutoCodeLimits = AutoCodeLimits()): Pair<AutoCodeRunner, File> {
        val port = ScriptedPort()
        responses.forEach { response ->
            port.scripts += { collector, _ ->
                collector.emit(com.create.core.ai.LlmEvent.Token(response))
                collector.emit(com.create.core.ai.LlmEvent.Completed(10, 10))
            }
        }
        val nvidia = provider("nvidia")
        val engine = com.create.core.ai.LlmFailoverEngine(
            portResolver = FakeResolver(mapOf("nvidia" to port)),
            providers = FakeProviderRepository(
                providerList = listOf(nvidia),
                keys = mapOf("nvidia" to listOf(key("k1", "nvidia"))),
                secrets = mapOf("k1" to "s"),
            ),
            catalog = FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm-5.3")))),
            usage = FakeUsageRepository(),
            breaker = CircuitBreaker(FakeClock()),
            clock = FakeClock(),
        )
        val runner = AutoCodeEngine(
            engine = engine,
            toolExecutor = com.create.agent.tools.ToolExecutor(
                toolCallDao = NoToolCallDao(),
                shellRunner = ShellRunner(SandboxPolicy(scriptTimeoutMillis = 1_000)),
                okHttpClient = okhttp3.OkHttpClient(),
                policy = SandboxPolicy(),
                pluginRegistry = com.create.agent.plugins.PluginRegistry(okhttp3.OkHttpClient()),
                clock = SeqClock(),
            ),
            providers = FakeProviderRepository(
                providerList = listOf(nvidia),
                keys = mapOf("nvidia" to listOf(key("k1", "nvidia"))),
                secrets = mapOf("k1" to "s"),
            ),
            catalog = FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm-5.3")))),
            projectFiles = FakeProjectFiles(),
            mirror = mirror,
            usage = FakeUsageRepository(),
            clock = SeqClock(),
        )
        return runner to mirror.rootDir("p1")
    }

    private fun toolBlock(tool: String, argsJson: String) =
        "Pensando...\n```create-tool\n{\"tool\":\"$tool\",\"args\":$argsJson}\n```"

    @Test
    fun `objetivo cumplido sin bloque de herramienta termina DONE`() = runTest {
        val (runner, workspace) = newRunner("Listo: creé el archivo main.kt con la clase pedida.")
        val events = runner.start("chat-1", "p1", "crea main.kt", AutoCodeLimits(maxSteps = 5), autoApprove = true).toListCompat()
        val finished = events.last() as AutoCodeEvent.Finished
        assertEquals(AutoFinishReason.DONE, finished.reason)
        assertTrue(events.any { it is AutoCodeEvent.Checkpoint })
        assertTrue(workspace.exists())
    }

    @Test
    fun `ejecuta herramientas del protocolo create-tool`() = runTest {
        val (runner, workspace) = newRunner(
            toolBlock("fs_write", """{"path":"src/Main.kt","content":"fun main() {}"}"""),
            "Hecho: escribí src/Main.kt.",
        )
        val events = runner.start("chat-1", "p1", "escribe Main.kt", AutoCodeLimits(maxSteps = 5), autoApprove = true).toListCompat()
        assertEquals(AutoFinishReason.DONE, (events.last() as AutoCodeEvent.Finished).reason)
        assertTrue(events.any { it is AutoCodeEvent.ToolUsed && it.tool == "fs_write" })
        assertEquals("fun main() {}", File(workspace, "src/Main.kt").readText())
    }

    @Test
    fun `deteccion de bucles corta la sesion`() = runTest {
        val (runner, _) = newRunner(
            toolBlock("fs_write", """{"path":"loop.txt","content":"igual"}"""),
            toolBlock("fs_write", """{"path":"loop.txt","content":"igual"}"""),
            toolBlock("fs_write", """{"path":"loop.txt","content":"igual"}"""),
            toolBlock("fs_write", """{"path":"loop.txt","content":"igual"}"""),
            limits = AutoCodeLimits(maxSteps = 10),
        )
        val events = runner.start("chat-1", "p1", "bucle", AutoCodeLimits(maxSteps = 10), autoApprove = true).toListCompat()
        assertEquals(AutoFinishReason.LOOP_DETECTED, (events.last() as AutoCodeEvent.Finished).reason)
    }

    @Test
    fun `limite de pasos corta la sesion`() = runTest {
        var counter = 0
        val port = ScriptedPort()
        repeat(5) {
            counter += 1
            val n = counter
            port.scripts += { collector, _ ->
                collector.emit(com.create.core.ai.LlmEvent.Token(toolBlock("fs_write", """{"path":"f$n.txt","content":"$n"}""")))
                collector.emit(com.create.core.ai.LlmEvent.Completed(10, 10))
            }
        }
        val engine = buildEngine(port, limits = null)
        val events = engine.start("chat-1", "p1", "muchos pasos", AutoCodeLimits(maxSteps = 2), autoApprove = true).toListCompat()
        assertEquals(AutoFinishReason.STEP_LIMIT, (events.last() as AutoCodeEvent.Finished).reason)
    }

    @Test
    fun `aprobacion denegada por el usuario no ejecuta EXEC y sigue`() = runTest {
        val (runner, workspace) = newRunner(
            toolBlock("shell", """{"command":"echo no-debe-ejecutarse"}"""),
            "Entendido, lo dejo ahí.",
        )
        val events = mutableListOf<AutoCodeEvent>()
        val job = launch {
            runner.start("chat-1", "p1", "ejecuta", AutoCodeLimits(maxSteps = 5), autoApprove = false).collect { events += it }
        }
        // Espera a la petición de aprobación y deniega.
        while (events.none { it is AutoCodeEvent.ApprovalRequested }) kotlinx.coroutines.yield()
        runner.respondApproval(false)
        job.join()

        assertEquals(AutoFinishReason.DONE, (events.last() as AutoCodeEvent.Finished).reason)
        assertTrue(events.any { it is AutoCodeEvent.ToolUsed && it.summary.contains("denegado") })
        // El comando NO se ejecutó: no hay shell dentro del workspace que lo demuestre,
        // pero el denylist del executor dejó registro de denegación.
        assertTrue(events.filterIsInstance<AutoCodeEvent.ToolUsed>().any { it.tool == "shell" && it.isError })
    }

    @Test
    fun `STOP corta la sesion entre pasos`() = runTest {
        val port = ScriptedPort()
        repeat(3) { n ->
            port.scripts += { collector, _ ->
                collector.emit(com.create.core.ai.LlmEvent.Token(toolBlock("fs_write", """{"path":"stop$n.txt","content":"x"}""")))
                collector.emit(com.create.core.ai.LlmEvent.Completed(10, 10))
            }
        }
        val runner = buildEngine(port, limits = null)
        val events = mutableListOf<AutoCodeEvent>()
        val job = launch {
            runner.start("chat-1", "p1", "largo", AutoCodeLimits(maxSteps = 10), autoApprove = true).collect { events += it }
        }
        // Espera al primer uso de herramienta y pulsa STOP.
        while (events.none { it is AutoCodeEvent.ToolUsed }) kotlinx.coroutines.yield()
        runner.stop()
        job.join()

        assertEquals(AutoFinishReason.STOP, (events.last() as AutoCodeEvent.Finished).reason)
    }

    private fun buildEngine(port: ScriptedPort, limits: AutoCodeLimits?): AutoCodeEngine {
        val nvidia = provider("nvidia")
        val engine = com.create.core.ai.LlmFailoverEngine(
            portResolver = FakeResolver(mapOf("nvidia" to port)),
            providers = FakeProviderRepository(
                providerList = listOf(nvidia),
                keys = mapOf("nvidia" to listOf(key("k1", "nvidia"))),
                secrets = mapOf("k1" to "s"),
            ),
            catalog = FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm-5.3")))),
            usage = FakeUsageRepository(),
            breaker = CircuitBreaker(FakeClock()),
            clock = FakeClock(),
        )
        return AutoCodeEngine(
            engine = engine,
            toolExecutor = com.create.agent.tools.ToolExecutor(
                toolCallDao = NoToolCallDao(),
                shellRunner = ShellRunner(SandboxPolicy(scriptTimeoutMillis = 1_000)),
                okHttpClient = okhttp3.OkHttpClient(),
                policy = SandboxPolicy(),
                pluginRegistry = com.create.agent.plugins.PluginRegistry(okhttp3.OkHttpClient()),
                clock = SeqClock(),
            ),
            providers = FakeProviderRepository(
                providerList = listOf(nvidia),
                keys = mapOf("nvidia" to listOf(key("k1", "nvidia"))),
                secrets = mapOf("k1" to "s"),
            ),
            catalog = FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm-5.3")))),
            projectFiles = FakeProjectFiles(),
            mirror = mirror,
            usage = FakeUsageRepository(),
            clock = SeqClock(),
        )
    }
}

private suspend fun kotlinx.coroutines.flow.Flow<AutoCodeEvent>.toListCompat(): List<AutoCodeEvent> = toList()
