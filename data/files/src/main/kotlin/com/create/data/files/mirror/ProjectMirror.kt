package com.create.data.files.mirror

import com.create.core.common.io.AtomicFiles
import com.create.core.common.io.JsonLines
import com.create.core.common.time.CreateClock
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
internal data class ConflictRecord(
    val projectId: String,
    val path: String,
    val stashedAt: Long,
    val stashedFile: String,
)

/**
 * Mirror privado del proyecto en filesDir/projects/<projectId>/root.
 *
 * - El SAF es el origen de verdad; el mirror es caché y área de trabajo del agente.
 * - Toda escritura del agente pasa por [writeLocal] (atómica) y se vuelca a SAF;
 *   si el vuelco falla, el contenido local se guarda en .create/conflicts/ y se
 *   registra en conflicts.jsonl para que el usuario decida.
 * - syncFromSaf sobrescribe el mirror salvo para archivos "sucios" cuyo contenido
 *   local difiera del remoto: en ese caso se guarda conflicto y gana el remoto.
 */
@Singleton
class ProjectMirror @Inject constructor(
    private val projectsRoot: File,
    private val clock: CreateClock,
) {

    private val dirty = ConcurrentHashMap.newKeySet<String>()
    private val conflictsFlow = MutableStateFlow<List<ConflictRecord>>(emptyList())
    private var conflictsLoaded = false

    fun rootDir(projectId: String): File = File(projectsRoot, "$projectId/root")

    fun mirrorFileFor(projectId: String, path: String): File {
        require(!path.contains("..") && !path.startsWith('/')) { "Ruta no permitida: $path" }
        return File(rootDir(projectId), path.trim('/'))
    }

    private fun conflictsFile(projectId: String): File = File(rootDir(projectId), ".create/conflicts.jsonl")

    fun conflictsDir(projectId: String): File = File(rootDir(projectId), ".create/conflicts")

    fun markClean(projectId: String, path: String) {
        dirty.remove("$projectId:$path")
    }

    private fun markDirty(projectId: String, path: String) {
        dirty.add("$projectId:$path")
    }

    fun writeLocal(projectId: String, path: String, content: String): File {
        val file = mirrorFileFor(projectId, path)
        AtomicFiles.writeText(file, content)
        markDirty(projectId, path)
        return file
    }

    fun readLocal(projectId: String, path: String): String? {
        val file = mirrorFileFor(projectId, path)
        return if (file.exists()) runCatching { file.readText() }.getOrNull() else null
    }

    fun hash(content: String): String =
        MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /**
     * Sincroniza un archivo remoto (SAF) al mirror por hash.
     * @return true si el mirror cambió.
     */
    fun syncFile(projectId: String, path: String, remoteContent: String): Boolean {
        val local = readLocal(projectId, path)
        if (local == remoteContent) {
            markClean(projectId, path)
            return false
        }
        if (local != null && dirty.contains("$projectId:$path") && local != remoteContent) {
            stashConflict(projectId, path, local)
        }
        AtomicFiles.writeText(mirrorFileFor(projectId, path), remoteContent)
        markClean(projectId, path)
        return true
    }

    fun stashConflict(projectId: String, path: String, content: String) {
        val dir = conflictsDir(projectId)
        val timestamp = clock.nowMillis()
        val safeName = path.trim('/').replace('/', '_')
        val stashed = File(dir, "$timestamp-$safeName")
        AtomicFiles.writeText(stashed, content)
        val record = ConflictRecord(projectId, path, timestamp, stashed.absolutePath)
        JsonLines(conflictsFile(projectId), ConflictRecord.serializer()).append(record)
    }

    private fun ensureConflictsLoaded(projectId: String) {
        if (!conflictsLoaded) {
            conflictsFlow.value = JsonLines(conflictsFile(projectId), ConflictRecord.serializer()).readAll()
            conflictsLoaded = true
        }
    }

    /** Internal: ConflictRecord es internal y no puede exponerse desde API pública. */
    internal fun conflicts(projectId: String): Flow<List<ConflictRecord>> {
        ensureConflictsLoaded(projectId)
        return conflictsFlow.map { list -> list.filter { it.projectId == projectId } }
    }

    internal fun deleteConflict(projectId: String, record: ConflictRecord) {
        File(record.stashedFile).delete()
        conflictsFlow.value = conflictsFlow.value - record
    }

    /** Borra todo el mirror del proyecto. */
    fun deleteProject(projectId: String) {
        rootDir(projectId).deleteRecursively()
    }
}
