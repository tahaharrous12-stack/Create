import com.create.core.common.result.getOrNull
package com.create.agent.apps

import com.create.agent.toolchains.BuildManager
import com.create.agent.toolchains.PackageManager
import com.create.agent.toolchains.FakeDownloader
import com.create.core.model.AppKind
import com.create.core.model.BuildStatus
import com.create.core.model.BuildTarget
import com.create.core.common.time.CreateClock
import com.create.core.security.KeyVault
import com.create.core.security.SoftwareKeyWrapper
import com.create.sandbox.SandboxPolicy
import com.create.sandbox.ShellRunner
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class AppsClock : CreateClock {
    private var n = 1L
    override fun nowMillis(): Long = n++ * 1000
}

class AppsRepositoryTest {

    private lateinit var tempDir: File
    private lateinit var repository: AppsRepositoryImpl
    private lateinit var workspace: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("apps-test").toFile()
        workspace = Files.createTempDirectory("apps-ws").toFile()
        workspace.resolve("index.html").writeText("<html><body>juego</body></html>")
        val pkgManager = PackageManager(
            toolchainsRoot = File(tempDir, "toolchains"),
            downloader = FakeDownloader(ByteArray(0)),
            shellRunner = ShellRunner(SandboxPolicy()),
            clock = AppsClock(),
        )
        repository = AppsRepositoryImpl(
            buildManager = BuildManager(
                filesRoot = tempDir,
                packageManager = pkgManager,
                shellRunner = ShellRunner(SandboxPolicy()),
                keyVault = KeyVault(SoftwareKeyWrapper(), File(tempDir, "keys")),
            ),
            clock = AppsClock(),
            context = androidx.test.core.app.ApplicationProvider.getApplicationContext(),
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
        workspace.deleteRecursively()
    }

    @Test
    fun `crear app y listarla`() = runTest {
        val app = repository.create("p1", "Mi juego", AppKind.HTML5, File(workspace, "index.html").absolutePath).getOrNull()!!
        val apps = repository.observeApps().first()
        assertEquals(1, apps.size)
        assertEquals("Mi juego", apps.single().name)
    }

    @Test
    fun `build html5 registra historial con artefacto sha y tamano`() = runTest {
        val app = repository.create("p1", "Mi juego", AppKind.HTML5, File(workspace, "index.html").absolutePath).getOrNull()!!
        val logs = mutableListOf<String>()
        val record = repository.build(app.id, BuildTarget.WEB_HTML5, onLog = { logs += it }, isCancelled = { false }).getOrNull()!!

        assertEquals(BuildStatus.READY, record.status)
        assertTrue(File(record.artifactPath!!).isFile)
        assertTrue(record.sha256!!.length == 64)
        assertTrue(record.sizeBytes!! > 0)
        assertTrue(File(record.logPath!!).isFile)
        assertTrue(logs.isNotEmpty())
        assertEquals(BuildStatus.READY, repository.get(app.id)?.status)
        assertEquals(1, repository.builds(app.id).size)
    }

    @Test
    fun `revertir a una build anterior publica su artefacto`() = runTest {
        val app = repository.create("p1", "Juego", AppKind.HTML5, File(workspace, "index.html").absolutePath).getOrNull()!!
        val first = repository.build(app.id, BuildTarget.WEB_HTML5, onLog = {}, isCancelled = { false }).getOrNull()!!
        // Cambia el proyecto y recompila.
        workspace.resolve("index.html").writeText("<html><body>v2</body></html>")
        val second = repository.build(app.id, BuildTarget.WEB_HTML5, onLog = {}, isCancelled = { false }).getOrNull()!!
        assertEquals(2, repository.builds(app.id).size)

        val reverted = repository.revertTo(app.id, first.id).getOrNull()!!
        assertEquals(BuildStatus.READY, reverted.status)
        assertEquals(3, repository.builds(app.id).size)
        // El artefacto revertido es una copia del de la primera build (mismo sha256).
        assertEquals(first.sha256, reverted.sha256)
    }

    @Test
    fun `delete borra historial y artefactos`() = runTest {
        val app = repository.create("p1", "Juego", AppKind.HTML5, File(workspace, "index.html").absolutePath).getOrNull()!!
        repository.build(app.id, BuildTarget.WEB_HTML5, onLog = {}, isCancelled = { false })
        repository.delete(app.id)
        assertEquals(null, repository.get(app.id))
        assertTrue(repository.builds(app.id).isEmpty())
    }
}
