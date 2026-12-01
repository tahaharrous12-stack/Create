package com.create.agent.tools

import com.create.core.common.result.CreateError
import java.io.File
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Herramientas de sistema de archivos, confinadas al workspace del proyecto
 * (mirror): rutas canónicas, sin "..", nada fuera del fsRoot.
 */
object FsConfinement {

    fun resolve(workspace: File, path: String): File {
        require(path.isNotBlank()) { "Ruta vacía" }
        val candidate = File(workspace, path.trim('/'))
        val canonical = candidate.canonicalPath
        val root = workspace.canonicalPath + File.separator
        if (canonical != workspace.canonicalPath && !canonical.startsWith(root)) {
            throw ToolException(CreateError.Bad(detail = "Ruta fuera del proyecto: $path"))
        }
        return candidate
    }
}

class FsReadTool : Tool {

    override val name = "fs_read"
    override val risk = ToolRisk.SAFE

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val path = args.string("path") ?: return ToolResult("Falta 'path'", isError = true)
        val file = FsConfinement.resolve(workspace, path)
        if (!file.isFile) return ToolResult("No existe el archivo: $path", isError = true)
        return ToolResult(file.readText())
    }
}

class FsWriteTool : Tool {

    override val name = "fs_write"
    override val risk = ToolRisk.SAFE

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val path = args.string("path") ?: return ToolResult("Falta 'path'", isError = true)
        val content = args.string("content") ?: return ToolResult("Falta 'content'", isError = true)
        val file = FsConfinement.resolve(workspace, path)
        file.parentFile?.mkdirs()
        file.writeText(content)
        return ToolResult("Escrito ${content.length} chars en $path")
    }
}

class FsListTool : Tool {

    override val name = "fs_list"
    override val risk = ToolRisk.SAFE

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val path = args.string("path") ?: "."
        val dir = FsConfinement.resolve(workspace, path)
        if (!dir.isDirectory) return ToolResult("No es un directorio: $path", isError = true)
        val listing = dir.walkTopDown()
            .maxDepth(3)
            .filter { it.path != ".git" && ".git/" !in it.path && !it.path.contains("/.git") }
            .take(500)
            .joinToString("\n") { file ->
                val relative = file.relativeTo(workspace).path
                if (file.isDirectory) "$relative/" else "$relative (${file.length()}b)"
            }
        return ToolResult(listing)
    }
}

class GrepTool : Tool {

    override val name = "grep"
    override val risk = ToolRisk.SAFE

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val pattern = args.string("pattern") ?: return ToolResult("Falta 'pattern'", isError = true)
        val regex = runCatching { Regex(pattern) }.getOrElse { return ToolResult("Regex inválido: ${it.message}", isError = true) }
        val results = workspace.walkTopDown()
            .filter { it.isFile && !it.path.contains("/.git/") && it.length() < 1_000_000 }
            .take(400)
            .flatMap { file ->
                runCatching {
                    file.useLines { lines ->
                        lines.withIndex()
                            .filter { (_, line) -> regex.containsMatchIn(line) }
                            .take(20)
                            .map { (index, line) -> "${file.relativeTo(workspace).path}:${index + 1}: ${line.trim().take(200)}" }
                            .toList()
                    }
                }.getOrDefault(emptyList())
            }
            .take(100)
        return ToolResult(if (results.isEmpty()) "Sin coincidencias" else results.joinToString("\n"))
    }
}

class GlobTool : Tool {

    override val name = "glob"
    override val risk = ToolRisk.SAFE

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val pattern = args.string("pattern") ?: return ToolResult("Falta 'pattern'", isError = true)
        val regex = globToRegex(pattern)
        val matches = workspace.walkTopDown()
            .filter { !it.path.contains("/.git/") }
            .map { it.relativeTo(workspace).path }
            .filter { regex.matches(it) }
            .take(200)
            .toList()
        return ToolResult(if (matches.isEmpty()) "Sin coincidencias" else matches.joinToString("\n"))
    }

    /** Convierte un glob simple (**, *, ?) a regex anclada. */
    internal fun globToRegex(glob: String): Regex = buildString {
        append("^")
        glob.forEach { char ->
            when (char) {
                '*' -> append("[^/]*")
                '?' -> append("[^/]")
                '.' -> append("\\.")
                '/' -> append("/")
                else -> append(Regex.escape(char.toString()))
            }
        }
        append("$")
    }.toRegex()
}

internal fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.content
