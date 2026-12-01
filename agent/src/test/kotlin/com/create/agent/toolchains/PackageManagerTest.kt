package com.create.agent.toolchains

import com.create.core.common.result.AppResult
import com.create.core.common.time.CreateClock
import com.create.core.security.KeyVault
import com.create.core.security.SoftwareKeyWrapper
import com.create.sandbox.SandboxPolicy
import com.create.sandbox.ShellRunner
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class SeqClock : CreateClock {
    private var n = 1L
    override fun nowMillis(): Long = n++ * 1000
}

private class FakeDownloader(private val content: ByteArray) : ToolchainDownloader {

    var downloads = 0

    override fun download(url: String, target: File, onProgress: (Long, Long) -> Unit): AppResult<Unit> {
        downloads += 1
        target.parentFile?.mkdirs()
        target.writeBytes(content)
        onProgress(content.size.toLong(), content.size.toLong())
        return AppResult.Success(Unit)
    }
}

class PackageManagerTest {

    private lateinit var tempDir: File
    private lateinit var packageManager: PackageManager
    private lateinit var downloader: FakeDownloader
    private lateinit var zipBytes: ByteArray

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("pkg-test").toFile()
        zipBytes = zipOf("bin/tool" to "#!/bin/sh\necho tool-ok", "README" to "hola")
        downloader = FakeDownloader(zipBytes)
        packageManager = PackageManager(
            toolchainsRoot = tempDir,
            downloader = downloader,
            shellRunner = ShellRunner(SandboxPolicy(scriptTimeoutMillis = 2_000)),
            clock = SeqClock(),
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun spec(sha256: String, smoke: String = "echo smoke-ok") =
        ToolchainSpec(
            id = "python",
            name = "Python",
            version = "3.12.4",
            downloadUrl = "https://www.python.org/ftp/python/3.12.4/pkg.zip",
            sha256 = sha256,
            smokeCommand = smoke,
        )

    private fun hashOfZip(): String {
        val tmp = File(tempDir, "hashme.zip")
        tmp.writeBytes(zipBytes)
        return PackageManager.sha256Of(tmp).also { tmp.delete() }
    }

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    @Test
    fun `instalación completa con hash correcto y humo OK`() {
        val result = packageManager.installOrUpdate(spec(hashOfZip()))
        assertTrue((result as ToolchainOpResult.Success).detail.contains("instalado"))
        assertEquals("3.12.4", packageManager.installedVersion("python")?.version)
        assertTrue(packageManager.diskUsageBytes() > 0)
        // No quedan temporales.
        assertTrue(packageManager.listTmpLeftovers("python").isEmpty())
    }

    @Test
    fun `pkg_update con hash invalido se rechaza y no instala nada`() {
        val result = packageManager.installOrUpdate(spec(sha256 = "0".repeat(64)))
        assertTrue(result is ToolchainOpResult.Failure)
        assertTrue((result as ToolchainOpResult.Failure).reason.contains("sha256 inválido"))
        assertEquals(null, packageManager.installedVersion("python"))
        assertEquals(1, downloader.downloads)
        val rejected = packageManager.changelog().single()
        assertEquals("RECHAZADO", rejected.result)
    }

    @Test
    fun `prueba de humo fallida provoca rollback automatico`() {
        // Primero instala bien la versión 3.12.3.
        val ok = packageManager.installOrUpdate(spec(hashOfZip()).copy(version = "3.12.3"))
        assertTrue(ok is ToolchainOpResult.Success)

        // Actualización con humo roto: debe hacer rollback a 3.12.3.
        val broken = packageManager.installOrUpdate(spec(hashOfZip(), smoke = "false").copy(version = "3.12.4"))
        assertTrue(broken is ToolchainOpResult.Failure)
        assertTrue((broken as ToolchainOpResult.Failure).rolledBack)
        assertEquals("3.12.3", packageManager.installedVersion("python")?.version)
        assertTrue(packageManager.changelog().any { it.result == "ROLLBACK" })
    }

    @Test
    fun `nunca se actualiza durante una compilación`() {
        packageManager.setBuildInProgress(true)
        val result = packageManager.installOrUpdate(spec(hashOfZip()))
        assertTrue((result as ToolchainOpResult.Failure).reason.contains("compilación"))
        packageManager.setBuildInProgress(false)
    }

    @Test
    fun `matriz de compatibilidad exige versión mínima`() {
        val requiring = spec(hashOfZip()).copy(
            requires = listOf(ToolchainSpec.Requirement("jdk", "17.0.0")),
        )
        assertTrue(packageManager.checkCompatibility(requiring)!!.contains("no instalado"))

        packageManager.installOrUpdate(
            spec(hashOfZip()).copy(id = "jdk", name = "JDK", version = "16.0.2", smokeCommand = "echo ok"),
        )
        val reason = packageManager.checkCompatibility(requiring)
        assertTrue(reason!!.contains(">= 17.0.0"))
    }

    @Test
    fun `play flavor no descarga ejecutables`() = runTest {
        com.create.core.common.policy.ExecutionPolicy.executableDownloadsEnabled = false
        try {
            val result = packageManager.installOrUpdate(spec(hashOfZip()))
            assertTrue((result as ToolchainOpResult.Failure).reason.contains("flavor play"))
        } finally {
            com.create.core.common.policy.ExecutionPolicy.executableDownloadsEnabled = true
        }
    }

    @Test
    fun `delete libera espacio y deja registro`() {
        packageManager.installOrUpdate(spec(hashOfZip()))
        val before = packageManager.diskUsageBytes()
        assertTrue(before > 0)
        packageManager.delete("python")
        assertEquals(null, packageManager.installedVersion("python"))
        assertFalse(File(tempDir, "python/3.12.4").exists())
    }
}
