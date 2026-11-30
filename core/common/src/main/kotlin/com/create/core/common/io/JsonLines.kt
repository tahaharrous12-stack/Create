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
        AtomicFiles.appendText(file, json.encodeToString(serializer, value) + "\n")
    }

    fun appendAll(values: List<T>) {
        values.forEach { append(it) }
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
