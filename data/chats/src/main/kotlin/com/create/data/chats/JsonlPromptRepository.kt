package com.create.data.chats

import com.create.core.ai.PromptEntry
import com.create.core.ai.PromptRepository
import com.create.core.common.io.AtomicFiles
import com.create.core.common.io.JsonLines
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

@Serializable
internal data class PromptRec(
    val id: String,
    val title: String,
    val body: String,
    val category: String,
    val builtin: Boolean,
    val source: String,
)

/**
 * Biblioteca de prompts en JSONL. Semilla builtin en el primer uso; los
 * plugins declarativos añaden entradas con source="plugin".
 */
class JsonlPromptRepository @Inject constructor(
    private val baseDir: File,
    private val clock: CreateClock,
) : PromptRepository {

    private fun file(): File = File(baseDir, "prompts.jsonl")

    private fun seedIfEmpty() {
        val jsonl = JsonLines(file(), PromptRec.serializer())
        if (!file().exists() || jsonl.readAll().isEmpty()) {
            BUILTIN_PROMPTS.forEach { (title, body, category) ->
                jsonl.append(
                    PromptRec(
                        id = "builtin-${title.hashCode()}",
                        title = title,
                        body = body,
                        category = category,
                        builtin = true,
                        source = "builtin",
                    ),
                )
            }
        }
    }

    override suspend fun all(): List<PromptEntry> {
        seedIfEmpty()
        return JsonLines(file(), PromptRec.serializer()).readAll().map { rec ->
            PromptEntry(rec.id, rec.title, rec.body, rec.category, rec.builtin, rec.source)
        }
    }

    override suspend fun add(title: String, body: String, category: String, source: String): AppResult<PromptEntry> = runAppResult {
        require(title.isNotBlank() && body.isNotBlank()) { "Título y cuerpo obligatorios" }
        seedIfEmpty()
        val rec = PromptRec(UUID.randomUUID().toString(), title, body, category, builtin = false, source = source)
        JsonLines(file(), PromptRec.serializer()).append(rec)
        PromptEntry(rec.id, rec.title, rec.body, rec.category, rec.builtin, rec.source)
    }

    override suspend fun delete(id: String): AppResult<Unit> = runAppResult {
        seedIfEmpty()
        val existing = JsonLines(file(), PromptRec.serializer()).readAll()
        require(existing.any { it.id == id }) { "Prompt inexistente" }
        // Reescritura atómica del índice sin el prompt borrado.
        AtomicFiles.writeText(file(), "")
        existing.filter { it.id != id }.forEach { JsonLines(file(), PromptRec.serializer()).append(it) }
    }

    private companion object {

        val BUILTIN_PROMPTS = listOf(
            Triple("Revisar código", "Revisa este código y lista bugs, riesgos y mejoras concretas.", "código"),
            Triple("Escribir test", "Escribe tests unitarios que cubran casos límite para este código.", "código"),
            Triple("Explicar error", "Explica este error de compilación y cómo arreglarlo paso a paso.", "código"),
            Triple("Idea de juego", "Proponme 3 ideas de juego simple para HTML5 con mecánicas concretas.", "juegos"),
            Triple("Prompt de imagen", "Convierte esta descripción en un prompt de imagen detallado.", "imagen"),
        )
    }
}
