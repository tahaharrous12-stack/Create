package com.create.agent.toolchains

import com.create.core.apkbuild.ApkBuilder
import com.create.core.apkbuild.ApkBuildInput
import com.create.core.apkbuild.ArtifactType
import com.create.core.common.io.AtomicFiles
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.security.KeyVault
import com.create.sandbox.ShellRunner
import com.create.shells.webview.ApkTemplateInjector
import com.create.shells.webview.ApkTemplates
import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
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
 * VÍA A (Gradle): si JDK + Gradle están instalados → pipeline Gradle real.
 * VÍA B (JVM-only, plantillas): si NO hay toolchain Gradle → inyecta el proyecto
 *   en una plantilla APK precompilada (WebView shell, Godot runtime, etc.)
 *   usando ARSCLib + apksig + Bouncy Castle, 100% en JVM, sin binarios externos.
 *
 * - WEB_HTML5: empaqueta el workspace (index.html + assets) en un ZIP listo
 *   para publicar o abrir en la WebView de :game. 100% local, sin toolchain.
 * - APK_DEBUG / APK_RELEASE / AAB: usa Vía A si hay toolchain; si no, Vía B
 *   con plantilla WebView shell (para apps HTML5/Compose) o plantilla Godot.
 * - Firma: keystore por app generado con keytool (Vía A) o autofirmado efímero
 *   en memoria (Vía B); contraseña cifrada con KeyVault; NUNCA se sube a servidor.
 */
@Singleton
class BuildManager @Inject constructor(
    private val filesRoot: File,
    private val packageManager: PackageManager,
    private val shellRunner: ShellRunner,
    private val keyVault: KeyVault,
    private val apkBuilder: ApkBuilder,
    private val templateInjector: ApkTemplateInjector,
) {

    fun exportsDir(appId: String): File = File(filesRoot, "exports/$appId")

    fun runBuild(request: BuildRequest, onLog: (String) -> Unit = {}, isCancelled: () -> Boolean = { false }): BuildOutcome {
        return when (request.target) {
            com.create.core.model.BuildTarget.WEB_HTML5 -> buildWeb(request, onLog)
            com.create.core.model.BuildTarget.APK_DEBUG,
            com.create.core.model.BuildTarget.APK_RELEASE,
            com.create.core.model.BuildTarget.AAB -> buildApkOrAab(request, onLog, isCancelled)
            else -> BuildOutcome(false, null, "Objetivo no soportado: ${request.target}")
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
        // VÍA A: Gradle si está disponible
        val jdk = packageManager.installedVersion("jdk")
        val gradle = packageManager.installedVersion("gradle")
        if (jdk != null && gradle != null) {
            onLog("Toolchain Gradle detectada → Vía A (Gradle)")
            return buildWithGradle(request, onLog, isCancelled)
        }

        // VÍA B: Plantilla APK (JVM-only) si NO hay Gradle
        onLog("Sin toolchain Gradle → Vía B (plantilla APK JVM-only)")
        return buildWithTemplate(request, onLog)
    }

    private fun buildWithGradle(request: BuildRequest, onLog: (String) -> Unit, isCancelled: () -> Boolean): BuildOutcome {
        if (isCancelled()) return BuildOutcome(false, null, "Cancelado antes de empezar")

        val gradle = packageManager.installedVersion("gradle")!!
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

    private fun buildWithTemplate(request: BuildRequest, onLog: (String) -> Unit): BuildOutcome {
        // Determinar qué plantilla usar según el tipo de proyecto
        val isHtml5Project = File(request.workspace, "index.html").isFile()
        val templateName = if (isHtml5Project) ApkTemplates.WEBVIEW_SHELL else ApkTemplates.SCRIPT_SHELL
        val context = android.app.Application.getProcessName() // placeholder, we'll get context from Hilt
        
        // Obtener plantilla (se extrae de assets la primera vez)
        val templateApk = try {
            ApkTemplates.templatePath(templateName, getAppContext())
        } catch (e: Exception) {
            return BuildOutcome(false, null, "Plantilla $templateName no encontrada en assets/templates/: ${e.message}")
        }

        // Detectar package name desde build.gradle.kts o AndroidManifest.xml del workspace
        val packageName = detectPackageName(request.workspace) ?: "com.create.app"
        val versionCode = 1
        val versionName = request.versionName
        val appLabel = detectAppLabel(request.workspace) ?: "Create App"

        val artifactType = when (request.target) {
            com.create.core.model.BuildTarget.APK_DEBUG -> ArtifactType.APK_DEBUG
            com.create.core.model.BuildTarget.APK_RELEASE -> ArtifactType.APK_RELEASE
            com.create.core.model.BuildTarget.AAB -> ArtifactType.AAB
            else -> ArtifactType.APK_DEBUG
        }

        val input = ApkTemplateInjector.InjectionInput(
            templateApk = templateApk,
            projectDir = request.workspace,
            packageName = packageName,
            versionCode = versionCode,
            versionName = versionName,
            appLabel = appLabel,
            mainActivity = "com.create.shells.webview.WebViewActivity",
            outputDir = exportsDir(request.appId),
            artifactType = artifactType,
            assetsDir = if (isHtml5Project) request.workspace else null,
            signingKey = null, // usa keystore efímero autofirmado
            signingCertChain = null,
        )

        onLog("Inyectando proyecto en plantilla $templateName…")
        val result = templateInjector.inject(input)
        if (!result.ok) {
            return BuildOutcome(false, null, "Vía B falló: ${result.error}")
        }
        onLog("APK generado (Vía B): ${File(result.artifactPath!!).name}")
        return BuildOutcome(
            ok = true,
            artifactPath = result.artifactPath,
            log = "OK (Vía B - plantilla)",
            sha256 = result.sha256,
            sizeBytes = result.sizeBytes,
        )
    }

    private fun getAppContext(): android.content.Context {
        // En un módulo Hilt, esto se inyectaría. Aquí hacemos lookup simple.
        // TODO: inyectar ApplicationContext desde Hilt
        return android.app.ActivityThread.currentApplication()?.applicationContext
            ?: throw IllegalStateException("No hay Context de aplicación disponible")
    }

    private fun detectPackageName(workspace: File): String? {
        // 1. Intentar leer de build.gradle.kts (applicationId)
        val buildGradle = File(workspace, "build.gradle.kts")
        if (buildGradle.isFile) {
            val content = buildGradle.readText()
            val regex = """applicationId\s*[=:]\s*["']([^"']+)["']""".toRegex()
            regex.find(content)?.groupValues?.get(1)?.let { return it }
        }
        // 2. Intentar leer de AndroidManifest.xml
        val manifest = File(workspace, "src/main/AndroidManifest.xml")
        if (manifest.isFile) {
            val content = manifest.readText()
            val regex = """package\s*=\s*["']([^"']+)["']""".toRegex()
            regex.find(content)?.groupValues?.get(1)?.let { return it }
        }
        return null
    }

    private fun detectAppLabel(workspace: File): String? {
        val manifest = File(workspace, "src/main/AndroidManifest.xml")
        if (manifest.isFile) {
            val content = manifest.readText()
            val regex = """android:label\s*=\s*["']([^"']+)["']""".toRegex()
            regex.find(content)?.groupValues?.get(1)?.let { return it }
        }
        val stringsXml = File(workspace, "src/main/res/values/strings.xml")
        if (stringsXml.isFile) {
            val content = stringsXml.readText()
            val regex = """<string name="app_name">([^<]+)</string>""".toRegex()
            regex.find(content)?.groupValues?.get(1)?.let { return it }
        }
        return null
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