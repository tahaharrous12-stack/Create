package com.create.agent.apps

import com.create.agent.toolchains.BuildManager
import com.create.agent.toolchains.BuildRequest
import com.create.core.chat.AppsRepository
import com.create.core.chat.BuildRecordInfo
import com.create.core.common.io.JsonLines
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import com.create.core.model.AppEntry
import com.create.core.model.AppKind
import com.create.core.model.BuildStatus
import com.create.core.model.BuildTarget
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
internal data class AppRecordRec(
    val id: String,
    val projectId: String,
    val name: String,
    val kind: String,
    val status: String,
    val entryPath: String,
    val versionName: String = "1.0.0",
    val modelId: String? = null,
    val autoMode: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
internal data class BuildRec(
    val id: String,
    val appId: String,
    val target: String,
    val status: String,
    val versionName: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val sha256: String? = null,
    val sizeBytes: Long? = null,
    val artifactPath: String? = null,
    val logPath: String? = null,
)

internal fun AppRecordRec.toApp() = AppEntry(
    id = id, projectId = projectId, name = name,
    kind = runCatching { AppKind.valueOf(kind) }.getOrDefault(AppKind.HTML5),
    status = runCatching { com.create.core.model.AppStatus.valueOf(status) }
        .getOrDefault(com.create.core.model.AppStatus.CREATING),
    entryPath = entryPath, versionName = versionName, modelId = modelId,
    autoMode = autoMode, createdAt = createdAt, updatedAt = updatedAt,
)

internal fun AppEntry.toRec() = AppRecordRec(
    id = id, projectId = projectId, name = name, kind = kind.name, status = status.name,
    entryPath = entryPath, versionName = versionName, modelId = modelId,
    autoMode = autoMode, createdAt = createdAt, updatedAt = updatedAt,
)

internal fun BuildRec.toInfo() = BuildRecordInfo(
    id = id, appId = appId,
    target = runCatching { BuildTarget.valueOf(target) }.getOrDefault(BuildTarget.WEB_HTML5),
    status = runCatching { BuildStatus.valueOf(status) }.getOrDefault(BuildStatus.ERROR),
    versionName = versionName, startedAt = startedAt, endedAt = endedAt,
    sha256 = sha256, sizeBytes = sizeBytes, artifactPath = artifactPath, logPath = logPath,
)

@Singleton
class AppsRepositoryImpl @Inject constructor(
    private val buildManager: BuildManager,
    private val clock: CreateClock,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : AppsRepository {

    private val filesRoot: File get() = context.filesDir
    private val cache = MutableStateFlow<List<AppRecordRec>>(emptyList())
    private var loaded = false

    private fun indexFile(): File = File(filesRoot, "apps/index.jsonl")

    private fun buildsFile(appId: String): File = File(filesRoot, "apps/$appId/builds.jsonl")

    private fun ensureLoaded() {
        if (!loaded) {
            cache.value = JsonLines(indexFile(), AppRecordRec.serializer()).readAll()
            loaded = true
        }
    }

    private fun persist(rec: AppRecordRec) {
        JsonLines(indexFile(), AppRecordRec.serializer()).append(rec)
        cache.value = cache.value.filterNot { it.id == rec.id } + rec
    }

    override fun observeApps(): Flow<List<AppEntry>> {
        ensureLoaded()
        return cache.map { list -> list.sortedByDescending { it.updatedAt }.map { it.toApp() } }
    }

    override suspend fun create(projectId: String, name: String, kind: AppKind, entryPath: String): AppResult<AppEntry> = runAppResult {
        require(name.isNotBlank()) { "El nombre no puede estar vacío" }
        val now = clock.nowMillis()
        val rec = AppRecordRec(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = name,
            kind = kind.name,
            status = com.create.core.model.AppStatus.CREATING.name,
            entryPath = entryPath,
            createdAt = now,
            updatedAt = now,
        )
        persist(rec)
        rec.toApp()
    }

    override suspend fun update(app: AppEntry): AppResult<Unit> = runAppResult {
        persist(app.toRec().copy(updatedAt = clock.nowMillis()))
    }

    override suspend fun delete(id: String): AppResult<Unit> = runAppResult {
        ensureLoaded()
        val rec = cache.value.firstOrNull { it.id == id } ?: error("App inexistente: $id")
        File(filesRoot, "apps/$id").deleteRecursively()
        persist(rec.copy(status = "DELETED", updatedAt = clock.nowMillis()))
    }

    override suspend fun get(id: String): AppEntry? {
        ensureLoaded()
        return cache.value.lastOrNull { it.id == id }?.takeIf { it.status != "DELETED" }?.toApp()
    }

    override suspend fun build(
        appId: String,
        target: BuildTarget,
        onLog: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): AppResult<BuildRecordInfo> = runAppResult {
        val app = get(appId) ?: throw CreateError.Bad(detail = "App inexistente: $appId")
        val workspace = File(app.entryPath).takeIf { it.isDirectory } ?: File(app.entryPath).parentFile
            ?: throw CreateError.Bad(detail = "Sin workspace para ${app.name}")

        update(app.copy(status = com.create.core.model.AppStatus.BUILDING))
        val startedAt = clock.nowMillis()
        val logLines = StringBuilder()
        val outcome = buildManager.runBuild(
            BuildRequest(appId = appId, workspace = workspace, target = target, versionName = app.versionName),
            onLog = { line ->
                logLines.appendLine(line)
                onLog(line)
            },
            isCancelled = isCancelled,
        )
        val endedAt = clock.nowMillis()

        val buildId = UUID.randomUUID().toString()
        val logFile = File(filesRoot, "apps/$appId/logs/$buildId.log")
        logFile.parentFile?.mkdirs()
        logFile.writeText(logLines.toString())

        val artifactCopy = outcome.artifactPath?.let { original ->
            val copy = File(filesRoot, "apps/$appId/artifacts/$buildId-${File(original).name}")
            copy.parentFile?.mkdirs()
            File(original).copyTo(copy, overwrite = true)
            copy.absolutePath
        }

        val rec = BuildRec(
            id = buildId,
            appId = appId,
            target = target.name,
            status = if (outcome.ok) BuildStatus.READY.name else BuildStatus.ERROR.name,
            versionName = app.versionName,
            startedAt = startedAt,
            endedAt = endedAt,
            sha256 = outcome.sha256,
            sizeBytes = outcome.sizeBytes,
            artifactPath = artifactCopy,
            logPath = logFile.absolutePath,
        )
        JsonLines(buildsFile(appId), BuildRec.serializer()).append(rec)

        update(
            app.copy(
                status = if (outcome.ok) com.create.core.model.AppStatus.READY else com.create.core.model.AppStatus.ERROR,
                versionName = app.versionName,
            ),
        )
        rec.toInfo()
    }

    override fun builds(appId: String): List<BuildRecordInfo> =
        JsonLines(buildsFile(appId), BuildRec.serializer())
            .readAll()
            .map { it.toInfo() }
            .sortedByDescending { it.startedAt }

    override suspend fun revertTo(appId: String, buildId: String): AppResult<BuildRecordInfo> = runAppResult {
        val target = builds(appId).firstOrNull { it.id == buildId }
            ?: throw CreateError.Bad(detail = "Build inexistente: $buildId")
        val originalArtifact = target.artifactPath
            ?: throw CreateError.Bad(detail = "Esa build no tiene artefacto")
        val copy = File(filesRoot, "apps/$appId/artifacts/revert-${clock.nowMillis()}-${File(originalArtifact).name}")
        copy.parentFile?.mkdirs()
        File(originalArtifact).copyTo(copy, overwrite = true)
        val rec = BuildRec(
            id = UUID.randomUUID().toString(),
            appId = appId,
            target = target.target.name,
            status = BuildStatus.READY.name,
            versionName = target.versionName,
            startedAt = clock.nowMillis(),
            endedAt = clock.nowMillis(),
            sha256 = target.sha256,
            sizeBytes = target.sizeBytes,
            artifactPath = copy.absolutePath,
            logPath = target.logPath,
        )
        JsonLines(buildsFile(appId), BuildRec.serializer()).append(rec)
        rec.toInfo()
    }

    override fun openEntry(appId: String): AppResult<String> = runAppResult {
        val app = get(appId) ?: error("App inexistente: $appId")
        when (app.kind) {
            AppKind.HTML5 -> {
                val file = File(app.entryPath)
                if (file.isDirectory) file.absolutePath
                else file.parentFile?.absolutePath ?: file.absolutePath
            }
            else -> app.entryPath
        }
    }
}
