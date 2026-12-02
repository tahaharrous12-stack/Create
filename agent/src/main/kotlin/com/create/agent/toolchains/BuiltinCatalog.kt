package com.create.agent.toolchains

import com.create.core.common.result.AppResult
import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject

/**
 * Catálogo builtin (modo allowlist): solo se aceptan URLs de hosts de confianza.
 * Si hay índice firmado válido, PackageManager usa esos specs en su lugar.
 */
object BuiltinCatalog {

    val ALLOWED_HOSTS: List<String> = listOf(
        "github.com",
        "objects.githubusercontent.com",
        "api.github.com",
        "www.python.org",
        "files.pythonhosted.org",
        "dl.google.com",
        "services.gradle.org",
    )

    /** Paquetes base mínimos que el APK ofrece al primer uso. */
    fun specs(): List<ToolchainSpec> = listOf(
        ToolchainSpec(
            id = "jdk",
            name = "JDK 17",
            version = "17.0.12",
            downloadUrl = "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.12%2B7/OpenJDK17U-jdk_aarch64_android.zip",
            sha256 = "REEMPLAZAR_POR_SHA256_DEL_RELEASE",
            smokeCommand = "bin/java -version",
            installedSizeHintBytes = 320_000_000,
        ),
        ToolchainSpec(
            id = "gradle",
            name = "Gradle",
            version = "8.10.2",
            downloadUrl = "https://services.gradle.org/distributions/gradle-8.10.2-bin.zip",
            sha256 = "REEMPLAZAR_POR_SHA256_OFICIAL",
            smokeCommand = "bin/gradle --version",
            requires = listOf(ToolchainSpec.Requirement("jdk", "17")),
            installedSizeHintBytes = 140_000_000,
        ),
        ToolchainSpec(
            id = "python",
            name = "Python",
            version = "3.12.4",
            downloadUrl = "https://www.python.org/ftp/python/3.12.4/python-3.12.4-embed-aarch64.zip",
            sha256 = "REEMPLAZAR_POR_SHA256_OFICIAL",
            smokeCommand = "python --version",
            installedSizeHintBytes = 25_000_000,
        ),
        ToolchainSpec(
            id = "godot",
            name = "Godot (runtime headless)",
            version = "4.3",
            downloadUrl = "https://github.com/godotengine/godot/releases/download/4.3-stable/Godot_v4.3-stable_linux.arm64.zip",
            sha256 = "REEMPLAZAR_POR_SHA256_OFICIAL",
            smokeCommand = "godot --version",
            requires = listOf(ToolchainSpec.Requirement("jdk", "17")),
            installedSizeHintBytes = 120_000_000,
        ),
    )
}

class OkHttpToolchainDownloader @Inject constructor(
    private val client: OkHttpClient,
) : ToolchainDownloader {

    override fun download(url: String, target: File, onProgress: (Long, Long) -> Unit): AppResult<Unit> =
        com.create.core.common.result.runAppResult {
            val host = runCatching { java.net.URI(url).host }.getOrNull()
            require(host != null && host in BuiltinCatalog.ALLOWED_HOSTS || isTrusted(host)) {
                "URL fuera de la allowlist: $host"
            }
            val response = client.newCall(Request.Builder().url(url).build()).execute()
            response.use { res ->
                require(res.isSuccessful) { "HTTP ${res.code} al descargar $url" }
                val body = res.body ?: error("Sin cuerpo de descarga")
                val total = body.contentLength()
                target.parentFile?.mkdirs()
                val tmp = File(target.absolutePath + ".part")
                tmp.outputStream().use { output ->
                    val input = body.byteStream()
                    val buffer = ByteArray(16_384)
                    var read: Int
                    var totalRead = 0L
                    while (input.read(buffer).also { read = it } > 0) {
                        output.write(buffer, 0, read)
                        totalRead += read
                        onProgress(totalRead, total)
                    }
                }
                java.nio.file.Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            }
        }

    private fun isTrusted(host: String?): Boolean =
        host != null && (BuiltinCatalog.ALLOWED_HOSTS.contains(host) || host.endsWith(".githubusercontent.com"))
}
