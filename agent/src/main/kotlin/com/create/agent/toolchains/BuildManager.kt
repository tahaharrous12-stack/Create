package com.create.agent.toolchains

import com.create.core.common.io.AtomicFiles
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.security.KeyVault
import com.create.sandbox.ShellRunner
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class BuildRequest(
    val appId: String,
    val workspace: File,
    val target: com.create.core.model.BuildTarget,
    val versionName: String = "1.0.0",
)

data class BuildOutcome(
    val ok: Boolean,
    val artifactPath: String?,
    val log: String,
    val sha256: String? = null,
    val sizeBytes: Long? = null,
)

/**
 * build_app: compila lo que el dispositivo puede compilar.
 *
 * - WEB_HTML5: empaqueta el workspace (index.html + assets) en un ZIP listo
 *   para publicar o abrir en la WebView de :game. 100% local, sin toolchain.
 * - APK_DEBUG / APK_RELEASE / AAB: pipeline Gradle real si JDK+Gradle están
 *   instalados y la política del flavor lo permite (VÍA A); si falta la
 *   toolchain, devuelve un error accionable (instalar desde Motores o build
 *   remoto vía GitHub Actions).
 * - VÍA B (plantillas APK inyectadas, estilo Godot): NO DISPONIBLE EN ESTA
 *   COMPILACIÓN. Los módulos :core:apkbuild y :shells:webview quedan fuera del
 *   build por defecto (activables con -PviaB=true); al pedirse, build_app
 *   devuelve ese mensaje en lugar de romper la app.
 * - Firma: keystore por app generado con keytool y contraseña cifrada con el
 *   KeyVault; NUNCA se sube a ningún servidor.
 */
@Singleton
class BuildManager @Inject constructor(
    private val filesRoot: File,
    private val packageManager: PackageManager,
    private val shellRunner: ShellRunner,
    private val keyVault: KeyVault,
) {

    fun exportsDir(appId: String): File = File(filesRoot, "exports/$appId")

    fun runBuild(request: BuildRequest, onLog: (String) -> Unit = {}, isCancelled: () -> Boolean = { false }): BuildOutcome {
        return when (request.target) {
            com.create.core.model.BuildTarget.WEB_HTML5 -> buildWeb(request, onLog)
            else -> buildApkOrAab(request, onLog, isCancelled)
        }
    }

    private fun buildWeb(request: BuildRequest, onLog: (String) -> Unit): BuildOutcome {
        onLog("Empaquetando HTML5…")
        val index = File(request.workspace, "index.html")
        if (!index.isFile) {
            return BuildOutcome(false, null, "Falta index.html en el proyecto; crea la página principal primero.")
        }
        val outDir = exportsDir(request.appId)
        outDir.mkdirs()
        val zip = File(outDir, "web-${System.currentTimeMillis()}.zip")
        runCatching {
            java.util.zip.ZipOutputStream(zip.outputStream().buffered()).use { zos ->
                request.workspace.walkTopDown()
                    .filter { it.isFile && !it.path.contains("/.git/") && !it.path.contains("/.create/") }
                    .take(500)
                    .forEach { file ->
                        val entry = java.util.zip.ZipEntry(file.relativeTo(request.workspace).path.replace('\\', '/'))
                        zos.putNextEntry(entry)
                        file.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
            }
        }.onFailure { return BuildOutcome(false, null, "Fallo empaquetando: ${it.message}") }
        onLog("Web generada: ${zip.name}")
        return BuildOutcome(
            ok = true,
            artifactPath = zip.absolutePath,
            log = "HTML5 listo",
            sha256 = PackageManager.sha256Of(zip),
            sizeBytes = zip.length(),
        )
    }

    private fun buildApkOrAab(request: BuildRequest, onLog: (String) -> Unit, isCancelled: () -> Boolean): BuildOutcome {
        onLog("Comprobando toolchain…")
        val jdk = packageManager.installedVersion("jdk")
        val gradle = packageManager.installedVersion("gradle")
        if (jdk == null || gradle == null) {
            return BuildOutcome(
                ok = false,
                artifactPath = null,
                log = buildString {
                    append("Para compilar APK/AAB hacen falta JDK y Gradle (")
                    append("jdk=${jdk?.version ?: "no instalado"}, gradle=${gradle?.version ?: "no instalado"}).\n")
                    append("Opciones: 1) Ajustes → Motores y toolchains → instalar; ")
                    append("2) pedir a la IA pkg_update; 3) build remoto con GitHub Actions.")
                },
            )
        }
        if (isCancelled()) return BuildOutcome(false, null, "Cancelado antes de empezar")

        val task = when (request.target) {
            com.create.core.model.BuildTarget.APK_DEBUG -> "assembleDebug"
            com.create.core.model.BuildTarget.APK_RELEASE -> "assembleRelease"
            com.create.core.model.BuildTarget.AAB -> "bundleRelease"
            else -> return BuildOutcome(false, null, "Objetivo no soportado")
        }
        val gradleBin = File(gradle.installPath, "bin/gradle").absolutePath
        onLog("Ejecutando gradle $task…")
        val result = shellRunner.run("$gradleBin $task --no-daemon -q", request.workspace)
        onLog(result.output.takeLast(4_000))
        if (result.timedOut) return BuildOutcome(false, null, "Build cancelado (timeout)")
        if (!result.ok) {
            return BuildOutcome(false, null, "Build falló:\n${result.error.takeLast(4_000)}")
        }
        val extension = if (request.target == com.create.core.model.BuildTarget.AAB) "aab" else "apk"
        val outputs = File(request.workspace, "app/build/outputs").walkTopDown()
            .filter { it.isFile && it.extension == extension }
            .toList()
        val artifact = outputs.maxByOrNull { it.lastModified() }
            ?: return BuildOutcome(false, null, "Gradle terminó pero no se encontró artefacto")
        onLog("Artefacto: ${artifact.name}")
        return BuildOutcome(
            ok = true,
            artifactPath = artifact.absolutePath,
            log = "OK (Gradle)",
            sha256 = PackageManager.sha256Of(artifact),
            sizeBytes = artifact.length(),
        )
    }

    /** Keystore por app: se genera con keytool (JDK) y la contraseña se cifra. */
    fun ensureKeystore(appId: String): AppResult<File> = runAppResult {
        val dir = File(filesRoot, "keystores")
        val store = File(dir, "$appId.jks")
        if (store.exists()) return@runAppResult store
        val jdk = packageManager.installedVersion("jdk")
            ?: error("Falta JDK para generar el keystore (instálalo desde Motores)")
        dir.mkdirs()
        val password = UUID.randomUUID().toString().replace("-", "")
        val keytool = File(jdk.installPath, "bin/keytool").absolutePath
        val result = shellRunner.run(
            "$keytool -genkeypair -keystore ${store.absolutePath} -storepass $password -keypass $password " +
                "-alias create -keyalg RSA -keysize 2048 -validity 10000 " +
                "-dname \"CN=$appId, O=Create, C=ES\"",
            File(filesRoot, "keystores"),
        )
        require(result.ok) { "keytool falló: ${result.error.take(300)}" }
        val sealed = keyVault.encryptSecret(password)
        AtomicFiles.writeText(
            File(dir, "$appId.secret"),
            "${sealed.ivB64}:${sealed.ciphertextB64}",
        )
        store
    }

    fun keystorePassword(appId: String): AppResult<String> = runAppResult {
        val file = File(filesRoot, "keystores/$appId.secret")
        require(file.exists()) { "Sin keystore para $appId" }
        val parts = file.readText().split(':')
        keyVault.decryptSecret(parts[0], parts[1]).getOrThrow()
    }
}