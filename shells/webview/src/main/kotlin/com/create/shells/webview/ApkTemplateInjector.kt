package com.create.shells.webview

import com.create.core.apkbuild.ApkBuilder
import com.create.core.apkbuild.ApkBuildInput
import com.create.core.apkbuild.ArtifactType
import com.reandroid.apk.ApkModule
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Inyector de plantillas APK (Vía B estilo Godot).
 *
 * Flujo:
 * 1. Cargar plantilla APK precompilada (WebView shell, Godot runtime, etc.)
 * 2. Inyectar assets del proyecto en assets/ (o res/raw/).
 * 3. Parchear AndroidManifest.xml binario (package, version, label, icon).
 * 4. Añadir .so nativas con alineación de 16 KB.
 * 5. Alinear (zipalign equivalente en Java).
 * 6. Firmar v2/v3 con apksig.
 * 7. Verificar firma.
 */
@Singleton
class ApkTemplateInjector @Inject constructor(
    private val apkBuilder: ApkBuilder,
) {

    data class InjectionInput(
        val templateApk: File,
        val projectDir: File,
        val packageName: String,
        val versionCode: Int = 1,
        val versionName: String = "1.0.0",
        val appLabel: String = "Create App",
        val mainActivity: String = "com.create.shells.webview.WebViewActivity",
        val outputDir: File,
        val artifactType: ArtifactType = ArtifactType.APK_RELEASE,
        val extraPermissions: List<String> = emptyList(),
        val assetsDir: File? = null, // directorio con assets a inyectar (index.html, js, css, etc.)
        val jniLibs: Map<String, File> = emptyMap(), // abi -> .so file
        val signingKey: java.security.PrivateKey? = null,
        val signingCertChain: Array<out java.security.cert.Certificate>? = null,
    )

    data class InjectionResult(
        val ok: Boolean,
        val artifactPath: String? = null,
        val sha256: String? = null,
        val sizeBytes: Long? = null,
        val error: String? = null,
    )

    /**
     * Inyectar proyecto en plantilla y generar APK final.
     */
    fun inject(input: InjectionInput): InjectionResult {
        input.outputDir.mkdirs()
        val outputFile = File(input.outputDir, "${input.packageName.replace('.', '-')}-${input.artifactType.name.lowercase()}.apk")

        try {
            // 1. Cargar plantilla
            val templateModule = ApkModule.loadApkFile(input.templateApk)

            // 2. Parchear manifiesto
            val manifest = templateModule.getAndroidManifestBlock()
            manifest.setPackageName(input.packageName)
            manifest.setVersionCode(input.versionCode)
            manifest.setVersionName(input.versionName)

            val appElement = manifest.getOrCreateApplicationElement()
            // Label: si es @string/app_name, actualizar string en resources; si es literal, setear directamente
            // ARSCLib permite setear el label string
            try {
                appElement?.let { app ->
                    val labelAttr = app.getAttribute("android:label")
                    if (labelAttr != null && labelAttr.getValue().startsWith("@string/")) {
                        // Es una referencia a string resource - actualizar en tabla de recursos
                        updateAppLabelInResources(templateModule, input.appLabel)
                    } else {
                        app.setAttribute("android:label", input.appLabel)
                    }
                }
            } catch (e: Exception) {
                // Si falla, el label se queda como está en la plantilla
            }

            // Permisos
            listOf("android.permission.INTERNET").plus(input.extraPermissions).forEach { perm ->
                if (manifest.getUsesPermission(perm) == null) {
                    manifest.addUsesPermission(perm)
                }
            }

            // 3. Escribir APK intermedio con manifiesto parcheado
            val intermediateApk = File.createTempFile("injected-", ".apk")
            intermediateApk.deleteOnExit()
            templateModule.writeApk(intermediateApk)

            // 4. Inyectar assets y JNI libs vía manipulación ZIP directa
            val withAssetsApk = injectAssetsAndJniLibs(intermediateApk, input)

            // 5. Alinear
            val alignedApk = alignApk(withAssetsApk)

            // 6. Firmar
            val signingKey = input.signingKey ?: apkBuilder.generateEphemeralKeystore().privateKey
            val certChain = input.signingCertChain ?: arrayOf(apkBuilder.generateEphemeralKeystore().certificate)
            val signedApk = signApk(alignedApk, outputFile, signingKey, certChain)

            // 7. Verificar
            verifyApk(signedApk)

            val sha256 = computeSha256(signedApk)
            return InjectionResult(
                ok = true,
                artifactPath = signedApk.absolutePath,
                sha256 = sha256,
                sizeBytes = signedApk.length(),
            )
        } catch (e: Exception) {
            return InjectionResult(
                ok = false,
                error = "Injection failed: ${e.message}",
            )
        }
    }

    private fun updateAppLabelInResources(apkModule: ApkModule, label: String) {
        val tableBlock = apkModule.getTableBlock()
        // Buscar string "app_name" y actualizar su valor
        // ARSCLib TableBlock API para modificar strings
        tableBlock.packages.forEach { pkg ->
            pkg.typeSpecs.forEach { typeSpec ->
                if (typeSpec.type == "string") {
                    pkg.types.forEach { type ->
                        if (type.type == "string") {
                            type.entries.forEach { entry ->
                                if (entry.key == "app_name") {
                                    entry.setValue(label)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Inyectar assets y JNI libs manipulando el ZIP directamente.
     * Mantiene la alineación de 16 KB para .so.
     */
    private fun injectAssetsAndJniLibs(apkFile: File, input: InjectionInput): File {
        val out = File.createTempFile("with-injected-", ".apk")
        out.deleteOnExit()

        ZipFile(apkFile).use { zipIn ->
            ZipOutputStream(FileOutputStream(out)).use { zipOut ->
                // Copiar entradas existentes
                zipIn.entries().forEachRemaining { entry ->
                    val name = entry.name
                    // Saltar META-INF (firmas antiguas) - se regenerarán
                    if (name.startsWith("META-INF/")) return@forEachRemaining

                    val newEntry = ZipEntry(name)
                    newEntry.method = entry.method
                    newEntry.time = entry.time
                    zipOut.putNextEntry(newEntry)
                    if (!entry.isDirectory) {
                        zipIn.getInputStream(entry).use { it.copyTo(zipOut) }
                    }
                    zipOut.closeEntry()
                }

                // Inyectar assets del proyecto
                input.assetsDir?.let { assetsDir ->
                    if (assetsDir.isDirectory) {
                        assetsDir.walkTopDown()
                            .filter { it.isFile }
                            .forEach { file ->
                                val relativePath = file.path.substringAfter(assetsDir.path + "/")
                                val entryName = "assets/$relativePath".replace('\\', '/')
                                val entry = ZipEntry(entryName)
                                entry.method = ZipEntry.STORED // assets sin comprimir
                                zipOut.putNextEntry(entry)
                                file.inputStream().use { it.copyTo(zipOut) }
                                zipOut.closeEntry()
                            }
                    }
                }

                // Inyectar JNI libs con alineación de 16 KB
                input.jniLibs.forEach { (abi, soFile) ->
                    val entryName = "lib/$abi/${soFile.name}"
                    // Alinear a 16 KB antes de esta entrada
                    alignTo(zipOut, 16384)
                    val entry = ZipEntry(entryName)
                    entry.method = ZipEntry.STORED // .so sin comprimir para mmap
                    zipOut.putNextEntry(entry)
                    soFile.inputStream().use { it.copyTo(zipOut) }
                    zipOut.closeEntry()
                }
            }
        }
        return out
    }

    private fun alignTo(zipOut: ZipOutputStream, alignment: Int) {
        val written = zipOut.writtenBytes.toLong()
        val padding = (alignment - (written % alignment)) % alignment
        if (padding > 0) {
            zipOut.write(ByteArray(padding.toInt()))
        }
    }

    /** Alineación completa del APK (4 bytes general, 16 KB para .so). */
    private fun alignApk(apkFile: File): File {
        val out = File.createTempFile("aligned-", ".apk")
        out.deleteOnExit()

        ZipFile(apkFile).use { zipIn ->
            ZipOutputStream(FileOutputStream(out)).use { zipOut ->
                zipIn.entries().forEachRemaining { entry ->
                    val name = entry.name
                    val alignment = if (name.startsWith("lib/") && name.endsWith(".so")) 16384 else 4
                    alignTo(zipOut, alignment)

                    val newEntry = ZipEntry(name)
                    newEntry.method = entry.method
                    newEntry.time = entry.time
                    zipOut.putNextEntry(newEntry)
                    if (!entry.isDirectory) {
                        zipIn.getInputStream(entry).use { it.copyTo(zipOut) }
                    }
                    zipOut.closeEntry()
                }
            }
        }
        return out
    }

    private fun signApk(
        apkFile: File,
        outputFile: File,
        privateKey: java.security.PrivateKey,
        cert: java.security.cert.Certificate,
    ): File {
        val signerConfig = com.android.apksig.ApkSigner.Builder()
            .setKeyPair(privateKey, cert)
            .setSigningCertificateLineage(arrayOf(cert))
            .build()

        java.io.FileInputStream(apkFile).use { inputStream ->
            java.io.FileOutputStream(outputFile).use { outputStream ->
                signerConfig.sign(inputStream, outputStream)
            }
        }
        return outputFile
    }

    private fun verifyApk(apkFile: File) {
        val verifier = com.android.apksig.ApkVerifier.Builder(apkFile)
            .setAcceptVerified(true)
            .build()
        val result = verifier.verify()
        if (!result.isVerified) {
            throw IllegalStateException("APK verification failed: ${result.getErrors().joinToString(", ")}")
        }
    }

    private fun computeSha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var read = input.read(buffer)
            while (read != -1) {
                digest.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

/**
 * Plantillas APK precompiladas incluidas como assets de la app principal.
 * Cada plantilla es un APK mínimo funcional (WebView shell, Godot runtime, etc.)
 * que se usa como base para inyectar el proyecto del usuario.
 */
object ApkTemplates {

    /** Nombres de las plantillas en assets/templates/ */
    const val WEBVIEW_SHELL = "webview-shell.apk"
    const val GODOT_RUNTIME = "godot-runtime.apk"
    const val SCRIPT_SHELL = "script-shell.apk"

    fun templatePath(templateName: String, context: android.content.Context): File {
        val out = File(context.cacheDir, "templates/$templateName")
        if (!out.exists()) {
            out.parentFile?.mkdirs()
            context.assets.open("templates/$templateName").use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return out
    }
}