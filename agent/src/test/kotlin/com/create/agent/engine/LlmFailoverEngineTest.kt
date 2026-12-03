package com.create.agent.engine

import com.create.agent.FakeCatalogRepository
import com.create.agent.FakeClock
import com.create.agent.FakeProviderRepository
import com.create.agent.FakeResolver
import com.create.agent.FakeUsageRepository
import com.create.agent.ScriptedPort
import com.create.agent.key
import com.create.agent.model
import com.create.agent.provider
import com.create.core.ai.BudgetState
import com.create.core.ai.CircuitBreaker
import com.create.core.ai.LlmEvent
import com.create.core.ai.LlmRequest
import com.create.core.common.result.CreateError
import com.create.core.ai.ChatTurn
import com.create.core.ai.Role
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.create.core.ai.engine.LlmFailoverEngine

class LlmFailoverEngineTest {

    private val request = LlmRequest(
        modelId = "cualquiera",
        messages = listOf(ChatTurn(Role.USER, "hola")),
    )

    private fun successPort(text: String = "respuesta"): ScriptedPort = ScriptedPort().apply {
        scripts += { _: LlmRequest ->
            emit(LlmEvent.Token(text))
            emit(LlmEvent.Completed(inputTokens = 10, outputTokens = 5))
        }
    }

    @Test
    fun `tres claves con dos devolviendo 429 no producen fallos visibles`() = runTest {
        val port = ScriptedPort().apply {
            scripts += { _: LlmRequest -> throw CreateError.RateLimit(retryAfterSeconds = 30) }
            scripts += { _: LlmRequest -> throw CreateError.RateLimit() }
            scripts += { collector: FlowCollector<LlmEvent>, _: LlmRequest ->
                collector.emit(LlmEvent.Token("hola"))
                collector.emit(LlmEvent.Completed(10, 5))
            }
        }
        val fakeProviders = FakeProviderRepository(
            providerList = listOf(provider("nvidia")),
            keys = mapOf("nvidia" to listOf(key("k1", "nvidia"), key("k2", "nvidia"), key("k3", "nvidia"))),
            secrets = mapOf("k1" to "s1", "k2" to "s2", "k3" to "s3"),
        )
        val engine = LlmFailoverEngine(
            portResolver = FakeResolver(mapOf("nvidia" to port)),
            providers = fakeProviders,
            catalog = FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm-5.3")))),
            usage = FakeUsageRepository(),
            breaker = CircuitBreaker(FakeClock()),
            clock = FakeClock(),
        )

        val events = engine.stream("chat-1", request).toList()

        assertEquals(listOf(LlmEvent.Token("hola"), LlmEvent.Completed(10, 5)), events)
        assertTrue(events.none { it is LlmEvent.Failed })
        assertEquals(
            listOf("k1" to "RATE_LIMIT", "k2" to "RATE_LIMIT", "k3" to null),
            fakeProviders.keyResults,
        )
    }

    @Test
    fun `401 marca AUTH_FAILED y usa la siguiente clave`() = runTest {
        val port = ScriptedPort().apply {
            scripts += { _: LlmRequest -> throw CreateError.Auth(detail = "invalid api key") }
            scripts += { collector: FlowCollector<LlmEvent>, _: LlmRequest ->
                collector.emit(LlmEvent.Token("ok"))
                collector.emit(LlmEvent.Completed(1, 1))
            }
        }
        val nvidia = provider("nvidia")
        val fakeProviders = FakeProviderRepository(
            providerList = listOf(nvidia),
            keys = mapOf("nvidia" to listOf(key("k1", "nvidia"), key("k2", "nvidia"))),
            secrets = mapOf("k1" to "s1", "k2" to "s2"),
        )
        val engine = LlmFailoverEngine(
            portResolver = FakeResolver(mapOf("nvidia" to port)),
            providers = fakeProviders,
            catalog = FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm-5.3")))),
            usage = FakeUsageRepository(),
            breaker = CircuitBreaker(FakeClock()),
            clock = FakeClock(),
        )

        val events = engine.stream("chat-1", request).toList()

        assertTrue(events.last() is LlmEvent.Completed)
        assertEquals("k1" to "AUTH", fakeProviders.keyResults.first())
    }

    @Test
    fun `modelo caido salta al siguiente modelo y proveedor caido al siguiente proveedor`() = runTest {
        val portA = ScriptedPort().apply {
            scripts += { _: LlmRequest -> throw CreateError.Model(detail = "model not found") }
            scripts += { _: LlmRequest -> throw CreateError.Server(503) }
        }
        val portB = successPort()
        val a = provider("a", rank = 0)
        val b = provider("b", rank = 1)
        val resolver = FakeResolver(mapOf("a" to portA, "b" to portB))
        val engine = LlmFailoverEngine(
            portResolver = resolver,
            providers = FakeProviderRepository(
                providerList = listOf(a, b),
                keys = mapOf("a" to listOf(key("ka", "a")), "b" to listOf(key("kb", "b"))),
                secrets = mapOf("ka" to "sa", "kb" to "sb"),
            ),
            catalog = FakeCatalogRepository(
                mapOf(
                    "a" to listOf(model("a", "ma1", 0), model("a", "ma2", 1)),
                    "b" to listOf(model("b", "mb", 0)),
                ),
            ),
            usage = FakeUsageRepository(),
            breaker = CircuitBreaker(FakeClock()),
            clock = FakeClock(),
        )

        val events = engine.stream("chat-1", request).toList()

        assertTrue(events.last() is LlmEvent.Completed)
        assertEquals(listOf("a", "a", "b"), resolver.calledProviders)
        // El intento exitoso fue el modelo del proveedor B.
        assertEquals("mb", portB.requests.single().modelId)
    }

    @Test
    fun `tras el primer token no hay failover, el error se entrega tal cual`() = runTest {
        val portA = ScriptedPort().apply {
            scripts += { collector: FlowCollector<LlmEvent>, _: LlmRequest ->
                collector.emit(LlmEvent.Token("parcial"))
                throw CreateError.Server(500)
            }
        }
        val portB = successPort()
        val a = provider("a", rank = 0)
        val b = provider("b", rank = 1)
        val resolver = FakeResolver(mapOf("a" to portA, "b" to portB))
        val engine = LlmFailoverEngine(
            portResolver = resolver,
            providers = FakeProviderRepository(
                providerList = listOf(a, b),
                keys = mapOf("a" to listOf(key("ka", "a")), "b" to listOf(key("kb", "b"))),
                secrets = mapOf("ka" to "sa", "kb" to "sb"),
            ),
            catalog = FakeCatalogRepository(
                mapOf("a" to listOf(model("a", "ma")), "b" to listOf(model("b", "mb"))),
            ),
            usage = FakeUsageRepository(),
            breaker = CircuitBreaker(FakeClock()),
            clock = FakeClock(),
        )

        val events = engine.stream("chat-1", request).toList()

        assertEquals(listOf(LlmEvent.Token("parcial")), events.dropLast(1))
        val failed = events.last()
        assertTrue(failed is LlmEvent.Failed)
        assertEquals("SERVER", (failed as LlmEvent.Failed).error.category)
        assertEquals(listOf("a"), resolver.calledProviders)
    }

    @Test
    fun `presupuesto al 100 por ciento corta antes de gastar`() = runTest {
        val resolver = FakeResolver(mapOf("nvidia" to successPort()))
        val engine = LlmFailoverEngine(
            portResolver = resolver,
            providers = FakeProviderRepository(
                providerList = listOf(provider("nvidia")),
                keys = mapOf("nvidia" to listOf(key("k1", "nvidia"))),
                secrets = mapOf("k1" to "s"),
            ),
            catalog = FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm")))),
            usage = FakeUsageRepository(state = BudgetState(dailyLimitUsd = 10.0, spentTodayUsd = 10.0)),
            breaker = CircuitBreaker(FakeClock()),
            clock = FakeClock(),
        )

        val events = engine.stream("chat-1", request).toList()

        assertEquals(1, events.size)
        val failed = events.single()
        assertTrue(failed is LlmEvent.Failed)
        assertEquals("QUOTA", (failed as LlmEvent.Failed).error.category)
        assertEquals(emptyList<String>(), resolver.calledProviders)
    }

    @Test
    fun `presupuesto al 80 por ciento emite BudgetWarning una vez`() = runTest {
        val engine = LlmFailoverEngine(
            portResolver = FakeResolver(mapOf("nvidia" to successPort())),
            providers = FakeProviderRepository(
                providerList = listOf(provider("nvidia")),
                keys = mapOf("nvidia" to listOf(key("k1", "nvidia"))),
                secrets = mapOf("k1" to "s"),
            ),
            catalog = FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm")))),
            usage = FakeUsageRepository(state = BudgetState(dailyLimitUsd = 10.0, spentTodayUsd = 8.5)),
            breaker = CircuitBreaker(FakeClock()),
            clock = FakeClock(),
        )

        val events = engine.stream("chat-1", request).toList()

        val warnings = events.filterIsInstance<LlmEvent.BudgetWarning>()
        assertEquals(1, warnings.size)
        assertEquals(8.5, warnings.single().spentUsd, 0.0001)
        assertTrue(events.last() is LlmEvent.Completed)
    }
}
