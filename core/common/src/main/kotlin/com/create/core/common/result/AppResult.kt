package com.create.core.common.result

import kotlin.coroutines.cancellation.CancellationException

/**
 * Result sellado que atraviesa los límites de módulo. Prohibido lanzar excepciones
 * fuera de los límites: todo fallo se modela con [CreateError].
 */
sealed interface AppResult<out T> {

    data class Success<T>(val data: T) : AppResult<T>

    data class Failure(val error: CreateError) : AppResult<Nothing>

    val isSuccess: Boolean
        get() = this is Success

    val isFailure: Boolean
        get() = this is Failure
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Success -> AppResult.Success(transform(data))
    is AppResult.Failure -> this
}

inline fun <T, R> AppResult<T>.flatMap(transform: (T) -> AppResult<R>): AppResult<R> = when (this) {
    is AppResult.Success -> transform(data)
    is AppResult.Failure -> this
}

inline fun <T> AppResult<T>.onSuccess(block: (T) -> Unit): AppResult<T> {
    if (this is AppResult.Success) block(data)
    return this
}

inline fun <T> AppResult<T>.onFailure(block: (CreateError) -> Unit): AppResult<T> {
    if (this is AppResult.Failure) block(error)
    return this
}

fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.data

fun <T> AppResult<T>.errorOrNull(): CreateError? = (this as? AppResult.Failure)?.error

fun <T> AppResult<T>.getOrDefault(default: T): T = when (this) {
    is AppResult.Success -> data
    is AppResult.Failure -> default
}

/** Ejecuta [block] y convierte cualquier excepción (menos cancelación) en [AppResult.Failure]. */
inline fun <T> runAppResult(
    mapThrowable: (Throwable) -> CreateError = { throwable ->
        CreateError.Bad(detail = throwable.message ?: "Error desconocido", cause = throwable)
    },
    block: () -> T,
): AppResult<T> = try {
    AppResult.Success(block())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (throwable: Throwable) {
    AppResult.Failure(mapThrowable(throwable))
}

/** Convierte el Result estándar de Kotlin en AppResult clasificando el error. */
fun <T> Result<T>.asAppResult(
    mapThrowable: (Throwable) -> CreateError = { throwable ->
        CreateError.Bad(detail = throwable.message ?: "Error desconocido", cause = throwable)
    },
): AppResult<T> = fold(
    onSuccess = { AppResult.Success(it) },
    onFailure = { throwable -> AppResult.Failure(mapThrowable(throwable)) },
)

/** Lanza la excepción si es Failure; devuelve el dato si es Success. */
fun <T> AppResult<T>.getOrThrow(): T = when (this) {
    is AppResult.Success -> data
    is AppResult.Failure -> throw IllegalStateException("AppResult.Failure: ${error.messageText}", error.cause)
}
