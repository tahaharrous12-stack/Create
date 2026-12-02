package com.create.core.common.result

/**
 * Errores clasificados usados por el router para decidir failover (bloque B):
 * AUTH, RATE_LIMIT, QUOTA, CONTEXT, MODEL, SERVER, NETWORK, FILTER, BAD, CANCELLED.
 *
 * Hereda de Exception para poder viajar por corutinas/callStack, pero el contrato
 * de módulo es siempre AppResult.Failure(error).
 */
sealed class CreateError(
    val messageText: String,
    override val cause: Throwable? = null,
) : Exception(messageText, cause) {

    /** Credenciales rechazadas (401/403): marca la clave AUTH_FAILED y pasa a la siguiente. */
    data class Auth(val detail: String? = null) :
        CreateError(messageText = detail ?: "Autenticación rechazada por el proveedor")

    /** 429. Respeta retryAfterSeconds (Retry-After) o backoff exponencial con jitter. */
    data class RateLimit(val retryAfterSeconds: Long? = null) :
        CreateError(messageText = "Límite de peticiones alcanzado (429)")

    /** Cuota/créditos agotados en el proveedor. */
    data class Quota(val scope: String? = null, val detail: String? = null) :
        CreateError(messageText = detail?.let { "Cuota agotada: $it" } ?: "Cuota agotada en el proveedor")

    /** Ventana de contexto excedida. */
    data class ContextWindow(val excessTokens: Long? = null) :
        CreateError(messageText = "Ventana de contexto excedida")

    /** Modelo inexistente, desplegado o no disponible para la clave. */
    data class Model(val modelId: String? = null, val detail: String? = null) :
        CreateError(messageText = detail?.let { "Modelo no disponible: $it" } ?: "Modelo no disponible")

    /** Error 5xx del proveedor. */
    data class Server(val code: Int? = null, val detail: String? = null) :
        CreateError(messageText = detail?.let { "Error del servidor ($code): $it" } ?: "Error del servidor del proveedor")

    /** Fallo de red (DNS, timeout, conexión). */
    data class Network(override val cause: Throwable? = null) :
        CreateError(messageText = "Error de red", cause = cause)

    /** Contenido bloqueado por filtros del proveedor. */
    data class Filter(val filterCategory: String? = null, val detail: String? = null) :
        CreateError(messageText = detail?.let { "Contenido filtrado: $it" } ?: "Contenido filtrado por el proveedor")

    /** Petición malformada o error local no clasificable. */
    data class Bad(val detail: String? = null, override val cause: Throwable? = null) :
        CreateError(messageText = detail ?: "Solicitud inválida", cause = cause)

    /** Operación cancelada por el usuario o por STOP. */
    data class Cancelled(val reason: String? = null) :
        CreateError(messageText = "Operación cancelada")

    /** Identificador de categoría, igual al listado de la especificación. */
    val category: String
        get() = when (this) {
            is Auth -> "AUTH"
            is RateLimit -> "RATE_LIMIT"
            is Quota -> "QUOTA"
            is ContextWindow -> "CONTEXT"
            is Model -> "MODEL"
            is Server -> "SERVER"
            is Network -> "NETWORK"
            is Filter -> "FILTER"
            is Bad -> "BAD"
            is Cancelled -> "CANCELLED"
        }

    /** ¿Merece reintento con la MISMA clave (tras cooldown/backoff)? */
    val isRetryableWithSameKey: Boolean
        get() = when (this) {
            is RateLimit, is Server, is Network -> true
            else -> false
        }

    /** ¿Merece salto inmediato a la siguiente clave/modelo/proveedor? */
    val shouldFailover: Boolean
        get() = when (this) {
            is Auth, is Quota, is ContextWindow, is Model, is Server, is Network -> true
            is RateLimit -> true
            else -> false
        }
}
