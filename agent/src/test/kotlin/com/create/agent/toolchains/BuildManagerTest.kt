package com.create.agent.toolchains

import com.create.agent.toolchains.BuildRequest
import com.create.core.model.BuildTarget
import com.create.core.security.KeyVault
import com.create.core.security.SoftwareKeyWrapper
import com.create.sandbox.SandboxPolicy
import com.create.sandbox.ShellRunner
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BuildManagerTest {

    private lateinit var tempDir: File
    private lateinit var buildManager: BuildManager
    private lateinit var workspace: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("build-test").toFile()
        workspace = Files.createTempDirectory("ws-test").toFile()
        workspace.resolve("index.html").writeText("<html><body><h1>Hola Create</h1></body></html>")
        buildManager = BuildManager(
            filesRoot = tempDir,
            packageManager = PackageManager(
                toolchainsRoot = File(tempDir, "toolchains"),
                downloader = FakeDownloader(ByteArray(0)),
                shellRunner = ShellRunner(SandboxPolicy()),
                clock = SeqClock(),
            ),
            shellRunner = ShellRunner(SandboxPolicy()),
            keyVault = KeyVault(SoftwareKeyWrapper(), File(tempDir, "keys")),
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
        workspace.deleteRecursively()
    }

    @Test
    fun `build_web_html5 empaqueta index html y assets sin toolchain`() {
        workspace.resolve("assets/style.css").parentFile.mkdirs()
        workspace.resolve("assets/style.css").writeText("body{color:red}")

        val outcome = buildManager.runBuild(
            BuildRequest(appId = "mi-juego", workspace = workspace, target = BuildTarget.WEB_HTML5),
        )

        assertTrue(outcome.ok)
        val artifact = File(outcome.artifactPath!!)
        assertTrue(artifact.isFile)
        assertTrue(outcome.sizeBytes!! > 0)
        assertTrue(outcome.sha256!!.length == 64)
        // El zip contiene index.html y el asset.
        val names = mutableListOf<String>()
        java.util.zip.ZipInputStream(artifact.inputStream()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                names += entry.name
            }
        }
        assertTrue(names.contains("index.html"))
        assertTrue(names.contains("assets/style.css"))
    }

    @Test
    fun `build_web sin index html falla con mensaje claro`() {
        workspace.resolve("index.html").delete()
        val outcome = buildManager.runBuild(
            BuildRequest(appId = "x", workspace = workspace, target = BuildTarget.WEB_HTML5),
        )
        assertTrue(!outcome.ok)
        assertTrue(outcome.log.contains("index.html"))
    }

    @Test
    fun `apk sin jdk y gradle instalados da error accionable`() {
        val outcome = buildManager.runBuild(
            BuildRequest(appId = "x", workspace = workspace, target = BuildTarget.APK_DEBUG),
        )
        assertTrue(!outcome.ok)
        assertTrue(outcome.log.contains("JDK"))
        assertTrue(outcome.log.contains("Motores"))
    }
}
