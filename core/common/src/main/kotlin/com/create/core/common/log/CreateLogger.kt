package com.create.core.common.log

/**
 * Logger de Create. Regla de seguridad: NUNCA se registran claves de API,
 * contenido completo de mensajes ni secretos; solo metadatos y mensajes cortos.
 * Los adaptadores de red usan niveles sin cuerpo de petición (bloque B).
 */
interface CreateLogger {

    fun d(tag: String, message: String)

    fun i(tag: String, message: String)

    fun w(tag: String, message: String, error: Throwable? = null)

    fun e(tag: String, message: String, error: Throwable? = null)
}

/** Implementación por defecto: silenciosa en debug-level, println en el resto. */
class ConsoleLogger : CreateLogger {

    override fun d(tag: String, message: String) {
        // Detalle excesivo suprimido en la implementación por defecto.
    }

    override fun i(tag: String, message: String) {
        println("INFO  [$tag] $message")
    }

    override fun w(tag: String, message: String, error: Throwable?) {
        println("WARN  [$tag] $message${error?.let { " (${it.javaClass.simpleName})" } ?: ""}")
    }

    override fun e(tag: String, message: String, error: Throwable?) {
        println("ERROR [$tag] $message${error?.let { " (${it.javaClass.simpleName}: ${it.message})" } ?: ""}")
    }
}
