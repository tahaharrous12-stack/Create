package com.create.core.common.result

import kotlin.coroutines.cancellation.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AppResultTest {

    @Test
    fun `map transforma el valor de Success`() {
        val result: AppResult<Int> = AppResult.Success(2)
        val mapped = result.map { it * 10 }
        assertEquals(20, (mapped as AppResult.Success).data)
    }

    @Test
    fun `map conserva el Failure`() {
        val result: AppResult<Int> = AppResult.Failure(CreateError.Network())
        val mapped = result.map { it * 10 }
        assertEquals("NETWORK", (mapped as AppResult.Failure).error.category)
    }

    @Test
    fun `onSuccess y onFailure solo disparan su rama`() {
        var successCalled = 0
        var failureCalled = 0
        AppResult.Success("ok")
            .onSuccess { successCalled++ }
            .onFailure { failureCalled++ }
        assertEquals(1, successCalled)
        assertEquals(0, failureCalled)

        AppResult.Failure(CreateError.Auth())
            .onSuccess { successCalled++ }
            .onFailure { failureCalled++ }
        assertEquals(1, successCalled)
        assertEquals(1, failureCalled)
    }

    @Test
    fun `runAppResult convierte excepciones en Bad`() {
        val result = runAppResult { error("boom") }
        val error = (result as AppResult.Failure).error
        assertTrue(error is CreateError.Bad)
        assertEquals("BAD", error.category)
    }

    @Test
    fun `runAppResult relanza CancellationException sin tragar la cancelacion`() {
        try {
            runAppResult { throw CancellationException("stop") }
            fail("Debía relanzar la cancelación")
        } catch (expected: CancellationException) {
            assertEquals("stop", expected.message)
        }
    }

    @Test
    fun `clasificacion de errores coincide con la especificacion`() {
        assertEquals("AUTH", CreateError.Auth().category)
        assertEquals("RATE_LIMIT", CreateError.RateLimit(retryAfterSeconds = 30).category)
        assertEquals("QUOTA", CreateError.Quota().category)
        assertEquals("CONTEXT", CreateError.ContextWindow(excessTokens = 1_000).category)
        assertEquals("MODEL", CreateError.Model(modelId = "x").category)
        assertEquals("SERVER", CreateError.Server(code = 502).category)
        assertEquals("NETWORK", CreateError.Network().category)
        assertEquals("FILTER", CreateError.Filter().category)
        assertEquals("BAD", CreateError.Bad().category)
        assertEquals("CANCELLED", CreateError.Cancelled().category)
    }

    @Test
    fun `RateLimit Server y Network son reintentables y provocan failover`() {
        assertTrue(CreateError.RateLimit().isRetryableWithSameKey)
        assertTrue(CreateError.Server().isRetryableWithSameKey)
        assertTrue(CreateError.Network().isRetryableWithSameKey)
        assertTrue(CreateError.RateLimit().shouldFailover)
        assertTrue(CreateError.Auth().shouldFailover)
        assertTrue(!CreateError.Bad().isRetryableWithSameKey)
        assertTrue(!CreateError.Cancelled().shouldFailover)
    }
}
