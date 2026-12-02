package com.create.data.files.repo

import com.create.core.chat.ProjectFileRepository
import com.create.core.chat.ProjectRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import com.create.core.model.Project
import com.create.data.db.dao.ProjectDao
import com.create.data.db.entity.asEntity
import com.create.data.db.entity.asExternalModel
import com.create.data.files.mirror.ProjectMirror
import com.create.data.files.saf.SafTree
import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class ProjectRepositoryImpl @Inject constructor(
    private val projectDao: ProjectDao,
    private val clock: CreateClock,
) : ProjectRepository {

    override fun observeAll(): Flow<List<Project>> =
        projectDao.observeAll().map { list -> list.map { it.asExternalModel() } }

    override suspend fun create(name: String, safUri: String?): AppResult<Project> = runAppResult {
        require(name.isNotBlank()) { "El nombre del proyecto no puede estar vacío" }
        val now = clock.nowMillis()
        val project = Project(
            id = UUID.randomUUID().toString(),
            name = name,
            dirName = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "proyecto" },
            safUri = safUri,
            createdAt = now,
            updatedAt = now,
        )
        projectDao.upsert(project.asEntity())
        project
    }

    override suspend fun get(id: String): Project? = projectDao.getById(id)?.asExternalModel()

    override suspend fun updateInstructions(id: String, instructions: String): AppResult<Unit> = runAppResult {
        val existing = projectDao.getById(id) ?: throw CreateError.Bad(detail = "Proyecto inexistente: $id")
        projectDao.upsert(existing.copy(instructions = instructions, updatedAt = clock.nowMillis()))
    }

    override suspend fun updateDefaultModel(id: String, modelId: String?): AppResult<Unit> = runAppResult {
        val existing = projectDao.getById(id) ?: throw CreateError.Bad(detail = "Proyecto inexistente: $id")
        projectDao.upsert(existing.copy(defaultModelId = modelId, updatedAt = clock.nowMillis()))
    }

    override suspend fun delete(id: String): AppResult<Unit> = runAppResult {
        projectDao.deleteById(id)
    }
}

/**
 * Implementación SAF+mirror. El árbol SAF del proyecto es el origen de verdad;
 * el mirror privado habilita al agente (fs, grep, git) sin tocar el almacenamiento
 * compartido salvo al volcar cambios.
 */
class ProjectFileRepositoryImpl @Inject constructor(
    private val projectDao: ProjectDao,
    private val mirror: ProjectMirror,
    private val context: android.content.Context,
) : ProjectFileRepository {

    private suspend fun treeUri(projectId: String): android.net.Uri {
        val safUri = projectDao.getById(projectId)?.safUri
            ?: throw CreateError.Bad(detail = "El proyecto $projectId no tiene carpeta SAF asociada")
        return android.net.Uri.parse(safUri)
    }

    override fun takePersistablePermission(uri: android.net.Uri) {
        SafTree.takePersistablePermission(context, uri)
    }

    override suspend fun listTree(projectId: String): AppResult<List<com.create.core.chat.FileNode>> = runAppResult {
        val treeUri = treeUri(projectId)
        val nodes = mutableListOf<com.create.core.chat.FileNode>()
        val queue = ArrayDeque<Pair<String, android.net.Uri>>()
        queue += "" to SafTree.documentFor(context, treeUri, "").getOrThrow()
        var guard = 0
        while (queue.isNotEmpty() && guard < MAX_NODES) {
            val (path, documentUri) = queue.removeFirst()
            guard++
            if (path != "") {
                nodes += com.create.core.chat.FileNode(path = path, isDirectory = true)
            }
            SafTree.listChildren(context, treeUri, documentUri).getOrThrow().forEach { entry ->
                val childPath = if (path.isBlank()) entry.name else "$path/${entry.name}"
                if (entry.isDirectory) {
                    if (!entry.name.startsWith(".git") && entry.name != ".create") {
                        queue += childPath to entry.documentUri
                    }
                } else {
                    nodes += com.create.core.chat.FileNode(path = childPath, isDirectory = false, sizeBytes = entry.sizeBytes)
                }
            }
        }
        nodes.filter { !it.isDirectory }.sortedBy { it.path }
    }

    override suspend fun readFile(projectId: String, path: String): AppResult<String> = runAppResult {
        val treeUri = treeUri(projectId)
        val documentUri = SafTree.documentFor(context, treeUri, path).getOrThrow()
        SafTree.readText(context, documentUri).getOrThrow()
    }

    override suspend fun writeFile(projectId: String, path: String, content: String): AppResult<Unit> = runAppResult {
        mirror.writeLocal(projectId, path, content)
        val treeUri = treeUri(projectId)
        val documentUri = SafTree.documentFor(context, treeUri, path).getOrNull()
        val result = if (documentUri == null) {
            // Archivo nuevo: crear en su carpeta (y carpetas intermedias si faltan).
            val parentPath = path.trim('/').substringBeforeLast('/', "")
            val parentUri = ensureDirectories(context, treeUri, parentPath).getOrThrow()
            val created = SafTree.createFile(context, treeUri, parentUri, path.substringAfterLast('/')).getOrThrow()
            SafTree.writeText(context, created, content)
        } else {
            SafTree.writeText(context, documentUri, content)
        }
        result.getOrThrow()
        mirror.markClean(projectId, path)
    }

    override suspend fun syncFromSaf(projectId: String): AppResult<Int> = runAppResult {
        val treeUri = treeUri(projectId)
        var updated = 0
        val queue = ArrayDeque<Pair<String, android.net.Uri>>()
        queue += "" to SafTree.documentFor(context, treeUri, "").getOrThrow()
        while (queue.isNotEmpty()) {
            val (path, documentUri) = queue.removeFirst()
            SafTree.listChildren(context, treeUri, documentUri).getOrThrow().forEach { entry ->
                val childPath = if (path.isBlank()) entry.name else "$path/${entry.name}"
                if (entry.isDirectory) {
                    if (entry.name != ".create" && !entry.name.startsWith(".git")) {
                        queue += childPath to entry.documentUri
                    }
                } else {
                    val content = SafTree.readText(context, entry.documentUri).getOrNull() ?: return@forEach
                    if (mirror.syncFile(projectId, childPath, content)) updated++
                }
            }
        }
        updated
    }

    override fun conflicts(projectId: String): Flow<List<com.create.core.chat.FileConflict>> =
        mirror.conflicts(projectId).map { list ->
            list.map { com.create.core.chat.FileConflict(it.projectId, it.path, it.stashedAt, it.stashedFile) }
        }

    override suspend fun deleteConflict(projectId: String, conflict: com.create.core.chat.FileConflict): AppResult<Unit> = runAppResult {
        mirror.deleteConflict(
            projectId,
            com.create.data.files.mirror.ConflictRecord(
                projectId = conflict.projectId,
                path = conflict.path,
                stashedAt = conflict.stashedAt,
                stashedFile = conflict.stashedFile,
            ),
        )
    }

    private suspend fun ensureDirectories(
        context: android.content.Context,
        treeUri: android.net.Uri,
        dirPath: String,
    ): AppResult<android.net.Uri> = runAppResult {
        var current = SafTree.documentFor(context, treeUri, "").getOrThrow()
        if (dirPath.isBlank()) return@runAppResult current
        var currentPath = ""
        dirPath.trim('/').split('/').forEach { segment ->
            currentPath = if (currentPath.isBlank()) segment else "$currentPath/$segment"
            val existing = SafTree.documentFor(context, treeUri, currentPath).getOrNull()
            current = existing ?: SafTree.createDirectory(context, current, segment).getOrThrow()
        }
        current
    }

    companion object {
        private const val MAX_NODES = 2000
    }
}
