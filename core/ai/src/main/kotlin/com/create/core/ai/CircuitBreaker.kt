package com.create.core.ai

import com.create.core.common.result.CreateError
import com.create.core.common.time.CreateClock
import kotlin.random.Random

/**
 * Circuit breaker por clave ("key:<id>") y por proveedor ("provider:<id>").
 *
 * - RATE_LIMIT: abre cooldown inmediato con Retry-After si viene, o backoff
 *   exponencial con jitter.
 * - AUTH: abre por el máximo (la clave además se marca AUTH_FAILED en la DB).
 * - Resto (SERVER, NETWORK...): abre al alcanzar [failureThreshold] fallos
 *   consecutivos.
 */
class CircuitBreaker(
    private val clock: CreateClock,
    private val random: Random = Random.Default,
    private val failureThreshold: Int = 3,
    private val baseCooldownMillis: Long = 2_000,
    private val maxCooldownMillis: Long = 10 * 60_000,
) {

    enum class State { CLOSED, OPEN, HALF_OPEN }

    data class Snapshot(
        val state: State,
        val openUntilMillis: Long,
        val consecutiveFailures: Int,
        val lastErrorCategory: String?,
    )

    private class Entry {
        var failures: Int = 0
        var openUntil: Long = 0
        var lastErrorCategory: String? = null
    }

    private val entries = HashMap<String, Entry>()

    @Synchronized
    fun snapshot(id: String): Snapshot {
        val entry = entries[id] ?: Entry()
        val now = clock.nowMillis()
        val state = when {
            entry.openUntil > now -> State.OPEN
            entry.failures > 0 -> State.HALF_OPEN
            else -> State.CLOSED
        }
        return Snapshot(state, entry.openUntil, entry.failures, entry.lastErrorCategory)
    }

    @Synchronized
    fun isOpen(id: String): Boolean = (entries[id]?.openUntil ?: 0L) > clock.nowMillis()

    @Synchronized
    fun onSuccess(id: String) {
        entries.remove(id)
    }

    @Synchronized
    fun onFailure(id: String, error: CreateError) {
        val entry = entries.getOrPut(id) { Entry() }
        entry.lastErrorCategory = error.category
        val now = clock.nowMillis()
        when (error) {
            is CreateError.RateLimit -> {
                entry.failures += 1
                entry.openUntil = now + (error.retryAfterSeconds?.times(1000) ?: backoffMillis(entry.failures))
            }
            is CreateError.Auth -> {
                entry.failures += 1
                entry.openUntil = now + maxCooldownMillis
            }
            else -> {
                entry.failures += 1
                if (entry.failures >= failureThreshold) {
                    entry.openUntil = now + backoffMillis(entry.failures)
                }
            }
        }
    }

    /**
     * Backoff exponencial desde el umbral (base * 2^(n - failureThreshold))
     * con jitter aleatorio en [0, base/2), con techo. El primer cierre usa el
     * cooldown base: con 3 fallos y base 2 s ⇒ rango [2_000, 3_000).
     */
    private fun backoffMillis(failures: Int): Long {
        val shift = (failures - failureThreshold).coerceIn(0, 10)
        val exponential = (baseCooldownMillis shl shift).coerceAtMost(maxCooldownMillis)
        val jitter = if (baseCooldownMillis > 1) random.nextLong(0, baseCooldownMillis / 2) else 0L
        return (exponential + jitter).coerceAtMost(maxCooldownMillis)
    }
}
