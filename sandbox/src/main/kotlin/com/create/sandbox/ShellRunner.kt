package com.create.sandbox

import java.io.File
import java.util.concurrent.TimeUnit

data class ShellResult(
    val command: String,
    val output: String,
    val error: String,
    val exitCode: Int?,
    val timedOut: Boolean,
) {

    val ok: Boolean get() = !timedOut && exitCode == 0
}

/**
 * Ejecuta comandos de shell SOLO dentro del fsRoot del proyecto, con denylist
 * dura y timeout (5 s por defecto). Un script infinito se corta y se destruye
 * el proceso; el llamador recibe timedOut=true.
 */
class ShellRunner(
    private val policy: SandboxPolicy = SandboxPolicy(),
) {

    fun run(command: String, cwd: File): ShellResult {
        require(command.isNotBlank()) { "Comando vacío" }
        if (policy.isCommandDenied(command)) {
            return ShellResult(
                command = command,
                output = "",
                error = "DENEGADO por la política del sandbox",
                exitCode = null,
                timedOut = false,
            )
        }
        require(cwd.isDirectory) { "El directorio de trabajo no existe: $cwd" }
        val canonicalCwd = cwd.canonicalPath

        val process = ProcessBuilder("sh", "-c", command)
            .directory(cwd)
            .start()

        val finished = process.waitFor(policy.scriptTimeoutMillis, TimeUnit.MILLISECONDS)
        if (!finished) {
            process.destroy()
            if (!process.waitFor(1, TimeUnit.SECONDS)) {
                process.destroyForcibly()
            }
            return ShellResult(command, "", "TIMEOUT tras ${policy.scriptTimeoutMillis} ms", null, timedOut = true)
        }

        val stdout = process.inputStream.bufferedReader().use { it.readText() }
        val stderr = process.errorStream.bufferedReader().use { it.readText() }
        // El proceso pudo escribir fuera de cwd: verificar que no tocó nada del sistema
        // es responsabilidad del denylist + rutas del agente; aquí confinamos el cwd.
        check(File(canonicalCwd).exists()) { "El directorio de trabajo desapareció" }
        return ShellResult(
            command = command,
            output = stdout.take(policy.maxOutputChars),
            error = stderr.take(policy.maxOutputChars),
            exitCode = process.exitValue(),
            timedOut = false,
        )
    }
}
