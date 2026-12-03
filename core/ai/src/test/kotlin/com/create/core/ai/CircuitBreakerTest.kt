package com.create.core.ai

import com.create.core.common.result.CreateError
import com.create.core.common.time.CreateClock
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class MutableClock(var now: Long = 1_000_000) : CreateClock {
    override fun nowMillis(): Long = now
}

class CircuitBreakerTest {

    private fun newBreaker(clock: MutableClock, random: Random = Random(0)) =
        CircuitBreaker(clock, random = random, failureThreshold = 3, baseCooldownMillis = 2_000, maxCooldownMillis = 60_000)

    @Test
    fun `rate limit con Retry-After abre el cooldown inmediatamente`() {
        val clock = MutableClock()
        val breaker = newBreaker(clock)
        breaker.onFailure("key:k1", CreateError.RateLimit(retryAfterSeconds = 30))
        assertTrue(breaker.isOpen("key:k1"))
        val snapshot = breaker.snapshot("key:k1")
        assertEquals(CircuitBreaker.State.OPEN, snapshot.state)
        assertEquals(clock.now + 30_000, snapshot.openUntilMillis)
    }

    @Test
    fun `errores de servidor abren solo al superar el umbral`() {
        val clock = MutableClock()
        val breaker = newBreaker(clock)
        breaker.onFailure("key:k1", CreateError.Server(500))
        assertFalse(breaker.isOpen("key:k1"))
        breaker.onFailure("key:k1", CreateError.Server(500))
        assertFalse(breaker.isOpen("key:k1"))
        breaker.onFailure("key:k1", CreateError.Server(500))
        assertTrue(breaker.isOpen("key:k1"))
        assertEquals(3, breaker.snapshot("key:k1").consecutiveFailures)
    }

    @Test
    fun `auth abre por el maximo cooldown`() {
        val clock = MutableClock()
        val breaker = newBreaker(clock)
        breaker.onFailure("key:k1", CreateError.Auth())
        assertTrue(breaker.isOpen("key:k1"))
        clock.now += 60_000
        assertFalse(breaker.isOpen("key:k1"))
    }

    @Test
    fun `tras el cooldown pasa a HALF_OPEN y el exito cierra`() {
        val clock = MutableClock()
        val breaker = newBreaker(clock, random = Random(0))
        breaker.onFailure("key:k1", CreateError.RateLimit())
        clock.now += 5_000
        assertEquals(CircuitBreaker.State.HALF_OPEN, breaker.snapshot("key:k1").state)
        breaker.onSuccess("key:k1")
        assertEquals(CircuitBreaker.State.CLOSED, breaker.snapshot("key:k1").state)
        assertEquals(0, breaker.snapshot("key:k1").consecutiveFailures)
    }

    @Test
    fun `backoff exponencial crece con los fallos y mantiene jitter en rango`() {
        val clock = MutableClock()
        val breaker = newBreaker(clock, random = Random(0))
        breaker.onFailure("key:p1", CreateError.Server(500))
        breaker.onFailure("key:p1", CreateError.Server(500))
        breaker.onFailure("key:p1", CreateError.Server(500))
        val firstOpen = breaker.snapshot("key:p1").openUntilMillis
        val cooldown1 = firstOpen - clock.now
        assertTrue("cooldown1=$cooldown1", cooldown1 in 2_000..3_000)

        clock.now = firstOpen + 1
        breaker.onFailure("key:p1", CreateError.Server(500))
        val cooldown2 = breaker.snapshot("key:p1").openUntilMillis - clock.now
        assertTrue("cooldown2=$cooldown2", cooldown2 in 4_000..5_000)
    }

    @Test
    fun `ids distintos son independientes`() {
        val clock = MutableClock()
        val breaker = newBreaker(clock)
        breaker.onFailure("key:k1", CreateError.RateLimit(retryAfterSeconds = 10))
        assertTrue(breaker.isOpen("key:k1"))
        assertFalse(breaker.isOpen("key:k2"))
        assertFalse(breaker.isOpen("provider:p1"))
    }
}
