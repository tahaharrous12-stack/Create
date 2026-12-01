package com.create.agent.toolchains

import com.create.core.common.io.AtomicFiles
import com.create.core.common.io.JsonLines
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import com.create.sandbox.SandboxPolicy
import com.create.sandbox.ShellRunner
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Descargador inyectable (OkHttp en producción; fake en pruebas).
 * onProgress(recibidos, total) para la barra de progreso.
 */
interface ToolchainDownloader {

    fun download(url: String, target: File, onProgress: (Long, Long) -> Unit): AppResult<Unit>
}

/**
 * Gestor de toolchains versionado:
 * - Instala en filesDir/toolchains/<id>/<versión>/.
 * - Descarga a tmp → verifica sha256 (+ firma del índice) → intercambio atómico
 *   de carpeta → PRUEBA DE HUMO → si falla, ROLLBACK automático a la versión previa.
 * - Matriz de compatibilidad y bloqueo durante builds (nunca actualizar compilando).
 * - Cuota de disco visible y borrado por paquete. Todo queda en changes.jsonl.
 */
class PackageManager @Inject constructor(
    private val toolchainsRoot: File,
    private val downloader: ToolchainDownloader,
    private val shellRunner: ShellRunner,
    private val clock: CreateClock,
) {

    private val buildInProgress = AtomicBoolean(false)

    private fun registryFile(): File = File(toolchainsRoot, "registry.jsonl")

    private fun changelogFile(): File = File(toolchainsRoot, "changes.jsonl")

    private fun packageDir(id: String, version: String): File = File(toolchainsRoot, "$id/$version")

    private fun tmpDir(id: String): File = File(toolchainsRoot, "$id/.tmp-install")

    fun installed(): List<ToolchainRecord> =
        JsonLines(registryFile(), ToolchainRecord.serializer()).readAll()

    fun installedVersion(id: String): ToolchainRecord? =
        installed().lastOrNull { it.id == id && it.status == "INSTALLED" }

    fun changelog(limit: Int = 100): List<ChangelogEntry> =
        JsonLines(changelogFile(), ChangelogEntry.serializer()).readAll().takeLast(limit)

    fun diskUsageBytes(): Long = toolchainsRoot.walkBottomUp()
        .filter { it.isFile }
        .sumOf { it.length() }

    /** Restos de instalaciones interrumpidas (debe quedar vacío tras instalar). */
    fun listTmpLeftovers(id: String): List<File> =
        File(toolchainsRoot, id).listFiles()?.filter { it.name.startsWith(".tmp") }.orEmpty()

    fun delete(id: String): AppResult<Unit> = runAppResult {
        val record = installedVersion(id) ?: error("No instalado: $id")
        File(record.installPath).deleteRecursively()
        JsonLines(registryFile(), ToolchainRecord.serializer())
            .append(record.copy(status = "DELETED", installedAt = clock.nowMillis()))
        logChange(ChangelogEntry(ts = clock.nowMillis(), packageId = id, action = "DELETE", fromVersion = record.version, result = "OK"))
    }

    fun setBuildInProgress(active: Boolean) {
        buildInProgress.set(active)
    }

    /** Instala o actualiza [spec]; verifica compatibilidad, hash y humo. */
    fun installOrUpdate(spec: ToolchainSpec, onProgress: (Long, Long) -> Unit = { _, _ -> }): ToolchainOpResult {
        if (!com.create.core.common.policy.ExecutionPolicy.executableDownloadsEnabled) {
            return ToolchainOpResult.Failure("Descarga de código ejecutable deshabilitada (flavor play)")
        }
        if (buildInProgress.get()) {
            return ToolchainOpResult.Failure("Hay una compilación en curso: no se actualiza hasta terminar")
        }
        val compat = checkCompatibility(spec)
        if (compat != null) return ToolchainOpResult.Failure(compat)

        val previous = installedVersion(spec.id)
        val target = packageDir(spec.id, spec.version)
        if (previous?.version == spec.version && target.isDirectory) {
            return ToolchainOpResult.Success("Ya instalado ${spec.id} ${spec.version}")
        }

        // 1) Descarga a tmp
        val tmpZip = File(tmpDir(spec.id), "package.zip")
        tmpZip.parentFile?.mkdirs()
        val downloaded = downloader.download(spec.downloadUrl, tmpZip, onProgress)
        if (downloaded is AppResult.Failure) {
            tmpZip.delete()
            return ToolchainOpResult.Failure("Descarga falló: ${downloaded.error.messageText}")
        }

        // 2) Verificación sha256
        val actualHash = sha256Of(tmpZip)
        if (!actualHash.equals(spec.sha256, ignoreCase = true)) {
            tmpZip.delete()
            logChange(ChangelogEntry(ts = clock.nowMillis(), packageId = spec.id, action = if (previous == null) "INSTALL" else "UPDATE", toVersion = spec.version, result = "RECHAZADO", detail = "sha256 inválido"))
            return ToolchainOpResult.Failure("sha256 inválido para ${spec.id} ${spec.version}: instalación RECHAZADA")
        }

        // 3) Extracción atómica: tmp dir → swap de carpeta
        val extractDir = File(tmpDir(spec.id), "extract")
        extractDir.deleteRecursively()
        unzip(tmpZip, extractDir)
        val contentRoot = singleRootOf(extractDir)
        val backup = File(toolchainsRoot, "${spec.id}/.backup-previous")
        backup.deleteRecursively()
        if (previous != null && packageDir(spec.id, previous.version).exists()) {
            packageDir(spec.id, previous.version).copyRecursively(backup, overwrite = true)
            packageDir(spec.id, previous.version).deleteRecursively()
        }
        contentRoot.copyRecursively(target, overwrite = true)
        extractDir.deleteRecursively()
        tmpZip.delete()

        // 4) Prueba de humo; si falla → ROLLBACK automático
        val smoke = shellRunner.run(spec.smokeCommand, target)
        if (!smoke.ok) {
            target.deleteRecursively()
            if (backup.exists()) {
                backup.copyRecursively(packageDir(spec.id, previous!!.version), overwrite = true)
                backup.deleteRecursively()
            }
            logChange(ChangelogEntry(ts = clock.nowMillis(), packageId = spec.id, action = if (previous == null) "INSTALL" else "UPDATE", fromVersion = previous?.version, toVersion = spec.version, result = "ROLLBACK", detail = "humo falló: ${smoke.error.take(200)}"))
            return ToolchainOpResult.Failure("Prueba de humo fallida para ${spec.id} ${spec.version}: ROLLBACK automático ejecutado", rolledBack = true)
        }
        backup.deleteRecursively()

        // 5) Registro + changelog
        val registry = JsonLines(registryFile(), ToolchainRecord.serializer())
        previous?.let { registry.append(it.copy(status = "REPLACED", installedAt = clock.nowMillis())) }
        registry.append(
            ToolchainRecord(
                id = spec.id,
                version = spec.version,
                installPath = target.absolutePath,
                sha256 = spec.sha256,
                installedAt = clock.nowMillis(),
            ),
        )
        logChange(
            ChangelogEntry(
                ts = clock.nowMillis(),
                packageId = spec.id,
                action = if (previous == null) "INSTALL" else "UPDATE",
                fromVersion = previous?.version,
                toVersion = spec.version,
                result = "OK",
            ),
        )
        return ToolchainOpResult.Success("${spec.id} ${spec.version} instalado y verificado")
    }

    /** Devuelve el motivo de incompatibilidad o null si todo cumple. */
    fun checkCompatibility(spec: ToolchainSpec): String? {
        spec.requires.forEach { requirement ->
            val record = installedVersion(requirement.packageId)
                ?: return "Requiere ${requirement.packageId} (no instalado)"
            if (compareVersions(record.version, requirement.minVersion) < 0) {
                return "${spec.id} ${spec.version} exige ${requirement.packageId} >= ${requirement.minVersion} (instalado: ${record.version})"
            }
        }
        return null
    }

    private fun logChange(entry: ChangelogEntry) {
        JsonLines(changelogFile(), ChangelogEntry.serializer()).append(entry)
    }

    companion object {

        fun sha256Of(file: File): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun unzip(zip: File, targetDir: File) {
            java.util.zip.ZipInputStream(zip.inputStream().buffered()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val out = File(targetDir, entry.name).canonicalFile
                    require(out.path.startsWith(targetDir.canonicalPath)) { "Zip traversal: ${entry.name}" }
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zis.copyTo(it) }
                    }
                    zis.closeEntry()
                }
            }
        }

        private fun singleRootOf(dir: File): File {
            val children = dir.listFiles().orEmpty()
            return if (children.size == 1 && children[0].isDirectory) children[0] else dir
        }

        /** Comparación semver simplificada (numérica por segmentos). */
        fun compareVersions(a: String, b: String): Int {
            val aParts = a.split('.', '-', '_').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val bParts = b.split('.', '-', '_').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            for (index in 0 until maxOf(aParts.size, bParts.size)) {
                val av = aParts.getOrElse(index) { 0 }
                val bv = bParts.getOrElse(index) { 0 }
                if (av != bv) return av.compareTo(bv)
            }
            return 0
        }
    }
}
