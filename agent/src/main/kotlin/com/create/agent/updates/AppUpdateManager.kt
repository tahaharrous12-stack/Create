import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow
package com.create.agent.updates

import com.create.agent.toolchains.PackageManager
import com.create.agent.toolchains.SignedIndex
import com.create.core.ai.AppUpdateInfo
import com.create.core.ai.AppUpdatesRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.runAppResult
import java.io.File
import javax.inject.Inject
import kotlinx.serialization.Serializable

@Serializable
internal data class AppUpdateIndex(
    val versionName: String = "",
    val versionCode: Int = 0,
    val url: String = "",
    val sha256: String = "",
    val signature: String = "",
    val minSupportedCode: Int = 0,
)

/**
 * Actualizaciones de la app con índice firmado Ed25519 (mismo mecanismo que
 * toolchains). Sin firma válida → nada se descarga (kill switch). El APK se
 * descarga a filesDir/updates/ verificado por sha256; la instalación la hace
 * el usuario con el instalador del sistema.
 */
class AppUpdateManager @Inject constructor(
    private val downloader: com.create.agent.toolchains.ToolchainDownloader,
    private val client: okhttp3.OkHttpClient,
    private val updatesRoot: File,
    private val currentVersionCode: Int,
) : AppUpdatesRepository {

    internal fun fetchIndex(url: String): AppResult<AppUpdateIndex> = runAppResult {
        val host = runCatching { java.net.URI(url).host }.getOrNull()
        require(host != null && AppUpdateHosts.isAllowed(host)) { "Host de actualizaciones no permitido: $host" }
        val request = okhttp3.Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            require(response.isSuccessful) { "HTTP ${response.code}" }
            val text = response.body?.string() ?: throw CreateError.Bad(detail = "Índice vacío")
            val index = json.decodeFromString(AppUpdateIndex.serializer(), text)
            val canonical = json.encodeToString(
                AppUpdateIndex.serializer(),
                index.copy(signature = ""),
            )
            require(SignedIndex.verify(canonical.toByteArray(Charsets.UTF_8), index.signature)) {
                "Índice de actualización con firma INVÁLIDA"
            }
            index
        }
    }

    override suspend fun check(): AppResult<AppUpdateInfo> = runAppResult {
        val url = System.getProperty("create.update.index", DEFAULT_INDEX_URL)
        val index = fetchIndex(url).getOrThrow()
        require(index.versionCode > currentVersionCode) { "Ya tienes la última versión (${index.versionName})" }
        AppUpdateInfo(index.versionName, index.versionCode, index.sha256)
    }

    override suspend fun download(info: AppUpdateInfo): AppResult<String> = runAppResult {
        val url = System.getProperty("create.update.index", DEFAULT_INDEX_URL)
        val index = fetchIndex(url).getOrThrow()
        val target = File(updatesRoot, "create-${index.versionName}.apk")
        downloader.download(index.url, target) { _, _ -> }
        val actual = PackageManager.sha256Of(target)
        require(actual.equals(index.sha256, ignoreCase = true)) { "sha256 del APK inválido: descarta el archivo" }
        target.absolutePath
    }

    companion object {

        private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        private const val DEFAULT_INDEX_URL = "https://raw.githubusercontent.com/create-app/create-index/main/app-index.json"
    }
}

object AppUpdateHosts {

    private val allowed = listOf("raw.githubusercontent.com", "github.com", "objects.githubusercontent.com")

    fun isAllowed(host: String): Boolean = allowed.any { host == it || host.endsWith(".$it") }
}
