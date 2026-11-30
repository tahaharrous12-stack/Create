package com.create.core.common.io

import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Escrituras atómicas: siempre tmp + rename. Un corte de energía nunca deja un
 * archivo de configuración o checkpoint a medias (queda el tmp, no el original).
 */
object AtomicFiles {

    fun writeBytes(target: File, bytes: ByteArray) {
        val parent = target.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val tmp = File(parent ?: File("."), "${target.name}.tmp-${UUID.randomUUID()}")
        try {
            FileOutputStream(tmp).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            moveOrReplace(tmp, target)
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    fun writeText(target: File, text: String) {
        writeBytes(target, text.toByteArray(Charsets.UTF_8))
    }

    /** Añadido puro (JSONL append-only): la última línea cortada se descarta al leer. */
    fun appendText(target: File, text: String) {
        val parent = target.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        target.appendText(text)
    }

    private fun moveOrReplace(tmp: File, target: File) {
        if (tmp.renameTo(target)) return
        try {
            Files.move(
                tmp.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
