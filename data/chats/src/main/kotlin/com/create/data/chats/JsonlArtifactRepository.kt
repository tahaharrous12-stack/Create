package com.create.data.chats

import com.create.core.chat.Artifact
import com.create.core.chat.ArtifactKind
import com.create.core.chat.ArtifactRepository
import com.create.core.chat.ArtifactVersion
import com.create.core.common.io.JsonLines
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
internal data class ArtifactRecord(
    val id: String,
    val chatId: String,
    val title: String,
    val kind: String,
    val language: String? = null,
    val versionCount: Int = 1,
    val updatedAt: Long,
)

@Serializable
internal data class VersionRecord(
    val artifactId: String,
    val version: Int,
    val content: String,
    val createdAt: Long,
)

internal fun ArtifactRecord.toArtifact(): Artifact = Artifact(
    id = id,
    chatId = chatId,
    title = title,
    kind = runCatching { ArtifactKind.valueOf(kind) }.getOrDefault(ArtifactKind.CODE),
    language = language,
    versionCount = versionCount,
    updatedAt = updatedAt,
)

/**
 * Artefactos con versiones append-only:
 * - índice: filesDir/artifacts/index.jsonl (una fila por guardado; manda la última por id)
 * - contenido: filesDir/artifacts/<id>/versions.jsonl
 */
class JsonlArtifactRepository @Inject constructor(
    private val baseDir: File,
    private val clock: CreateClock,
) : ArtifactRepository {

    private val indexFlow = MutableStateFlow<Map<String, Artifact>>(emptyMap())
    private val initialized = ConcurrentHashMap<String, Boolean>()

    private val indexFile: File get() = File(baseDir, "index.jsonl")

    private fun versionsFile(artifactId: String): File = File(baseDir, "$artifactId/versions.jsonl")

    private fun ensureLoaded() {
        if (initialized.putIfAbsent("index", true) == null) {
            val latest = JsonLines(indexFile, ArtifactRecord.serializer())
                .readAll()
                .groupBy { it.id }
                .mapValues { (_, rows) -> rows.maxBy { it.updatedAt }.toArtifact() }
            indexFlow.value = latest
        }
    }

    private fun persistIndex(record: ArtifactRecord) {
        JsonLines(indexFile, ArtifactRecord.serializer()).append(record)
    }

    override fun artifacts(chatId: String): Flow<List<Artifact>> {
        ensureLoaded()
        return indexFlow.map { map ->
            map.values
                .filter { it.chatId == chatId }
                .sortedByDescending { it.updatedAt }
        }
    }

    override fun versions(artifactId: String): Flow<List<ArtifactVersion>> {
        ensureLoaded()
        val versions = JsonLines(versionsFile(artifactId), VersionRecord.serializer())
            .readAll()
            .map { ArtifactVersion(it.version, it.content, it.createdAt) }
        return MutableStateFlow(versions)
    }

    override suspend fun save(
        chatId: String,
        title: String,
        kind: ArtifactKind,
        language: String?,
        content: String,
    ): AppResult<Artifact> = runAppResult {
        ensureLoaded()
        val existing = indexFlow.value.values.firstOrNull { it.chatId == chatId && it.title == title }
        val now = clock.nowMillis()
        if (existing == null) {
            val artifact = Artifact(
                id = UUID.randomUUID().toString(),
                chatId = chatId,
                title = title,
                kind = kind,
                language = language,
                versionCount = 1,
                updatedAt = now,
            )
            JsonLines(versionsFile(artifact.id), VersionRecord.serializer())
                .append(VersionRecord(artifact.id, 1, content, now))
            val record = ArtifactRecord(artifact.id, chatId, title, kind.name, language, 1, now)
            persistIndex(record)
            indexFlow.value = indexFlow.value + (artifact.id to artifact)
            artifact
        } else {
            val newVersion = existing.versionCount + 1
            JsonLines(versionsFile(existing.id), VersionRecord.serializer())
                .append(VersionRecord(existing.id, newVersion, content, now))
            val updated = existing.copy(versionCount = newVersion, updatedAt = now, language = language ?: existing.language)
            persistIndex(
                ArtifactRecord(updated.id, chatId, title, updated.kind.name, updated.language, newVersion, now),
            )
            indexFlow.value = indexFlow.value + (updated.id to updated)
            updated
        }
    }

    override suspend fun latestContent(artifactId: String): AppResult<String> = runAppResult {
        val versions = JsonLines(versionsFile(artifactId), VersionRecord.serializer()).readAll()
        versions.maxByOrNull { it.version }?.content
            ?: error("Artefacto sin contenido: $artifactId")
    }
}
