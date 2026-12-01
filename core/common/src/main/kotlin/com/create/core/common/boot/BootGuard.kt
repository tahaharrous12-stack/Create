package com.create.core.common.boot

import com.create.core.common.io.AtomicFiles
import java.io.File

/**
 * Modo seguro tras 2 arranques fallidos (regla de la especificación).
 *
 * - [registerStartup] se llama en Application.onCreate: cuenta intentos.
 * - [markHealthy] se llama cuando la UI llega a su primer frame estable: resetea.
 * - Al llegar al umbral, [shouldEnterSafeMode] = true y la app arranca con
 *   funcionalidad reducida (sin bootstrap de red ni descargas).
 */
class BootGuard(private val stateFile: File, private val threshold: Int = 2) {

    fun registerStartup(): Int {
        val current = read().coerceAtLeast(0) + 1
        AtomicFiles.writeText(stateFile, current.toString())
        return current
    }

    fun markHealthy() {
        AtomicFiles.writeText(stateFile, "0")
    }

    fun failedBootCount(): Int = read()

    fun shouldEnterSafeMode(): Boolean = read() >= threshold

    fun clear() {
        AtomicFiles.writeText(stateFile, "0")
    }

    private fun read(): Int = runCatching { stateFile.readText().trim().toIntOrNull() ?: 0 }.getOrDefault(0)
}
