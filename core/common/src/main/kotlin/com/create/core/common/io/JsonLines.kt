import com.create.core.common.result.getOrNull
package com.create.core.common.io

import java.io.File
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Registro JSONL append-only (chats, logs de compilación, checkpoints).
 *
 * - append: una línea JSON por registro + '\n' (nunca reescribe lo anterior).
 * - readAll: tolerante a la última línea corrupta tras un corte de energía;
 *   descarta solo esa línea y conserva el resto.
 */
class JsonLines<T>(
    private val file: File,
    private val serializer: KSerializer<T>,
) {

    fun append(value: T) {
        repairTornTail()
        AtomicFiles.appendText(file, json.encodeToString(serializer, value) + "\n")
    }

    fun appendAll(values: List<T>) {
        values.forEach { append(it) }
    }

    /**
     * Si un corte de energía dejó la última línea sin '\n', el siguiente append
     * pegaría el registro nuevo al fragmento corrupto y la lectura descartaría
     * ambos. Antes de escribir, completa el salto pendiente (O(1), lee 1 byte).
     */
    private fun repairTornTail() {
        if (!file.exists() || file.length() == 0L) return
        val needsNewline = java.io.RandomAccessFile(file, "r").use { raf ->
            raf.seek(raf.length() - 1)
            raf.read() != '\n'.code
        }
        if (needsNewline) AtomicFiles.appendText(file, "\n")
    }

    fun readAll(): List<T> {
        if (!file.exists()) return emptyList()
        return file.useLines { lines ->
            lines.mapNotNull { line ->
                when {
                    line.isBlank() -> null
                    else -> runCatching { json.decodeFromString(serializer, line) }.getOrNull()
                }
            }.toList()
        }
    }

    fun exists(): Boolean = file.exists()

    fun delete() {
        file.delete()
    }

    companion object {
        val json: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
            prettyPrint = false
        }
    }
}
