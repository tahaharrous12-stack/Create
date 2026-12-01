package com.create.core.ai

import com.create.core.model.KeyHealth
import com.create.core.model.KeyStatus
import com.create.core.model.Modality
import com.create.core.model.ModelInfo
import com.create.core.model.Provider
import com.create.core.model.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FailoverPlannerTest {

    private fun provider(id: String, rank: Int, enabled: Boolean = true, baseUrl: String? = "https://x") =
        Provider(id = id, type = ProviderType.OPENAI_COMPATIBLE, name = id, baseUrl = baseUrl, enabled = enabled, rank = rank)

    private fun model(providerId: String, modelId: String, rank: Int, enabled: Boolean = true, modality: Modality = Modality.TEXT) =
        ModelInfo(id = modelId, providerId = providerId, displayName = modelId, modality = modality, rank = rank, enabled = enabled)

    private fun key(keyId: String, providerId: String, createdAt: Long, status: KeyStatus = KeyStatus.HEALTHY) =
        KeyHealth(keyId = keyId, providerId = providerId, label = keyId, fingerprint = "fp-$keyId", status = status, createdAt = createdAt)

    private val nvidia = provider("nvidia", rank = 0)
    private val openai = provider("openai", rank = 1)

    @Test
    fun `orden mejor-primero clave-antes-que-modelo`() {
        val attempts = FailoverPlanner.plan(
            providers = listOf(openai, nvidia),
            modelsByProvider = mapOf(
                "nvidia" to listOf(model("nvidia", "glm-5.3", rank = 0), model("nvidia", "glm-4.7", rank = 1)),
                "openai" to listOf(model("openai", "gpt-x", rank = 0)),
            ),
            keysByProvider = mapOf(
                "nvidia" to listOf(key("k1", "nvidia", 1), key("k2", "nvidia", 2)),
                "openai" to listOf(key("k3", "openai", 3)),
            ),
        )
        assertEquals(
            listOf(
                "nvidia/glm-5.3/k1",
                "nvidia/glm-5.3/k2",
                "nvidia/glm-4.7/k1",
                "nvidia/glm-4.7/k2",
                "openai/gpt-x/k3",
            ),
            attempts.map { "${it.providerId}/${it.modelId}/${it.keyId}" },
        )
    }

    @Test
    fun `claves AUTH_FAILED o bloqueadas se omiten sin error`() {
        val attempts = FailoverPlanner.plan(
            providers = listOf(nvidia),
            modelsByProvider = mapOf("nvidia" to listOf(model("nvidia", "glm-5.3", 0))),
            keysByProvider = mapOf(
                "nvidia" to listOf(
                    key("k1", "nvidia", 1, KeyStatus.AUTH_FAILED),
                    key("k2", "nvidia", 2),
                    key("k3", "nvidia", 3),
                ),
            ),
            isBlocked = { it == "k3" },
        )
        assertEquals(listOf("k2"), attempts.map { it.keyId })
    }

    @Test
    fun `modelo preferido va primero y proveedor preferido tambien`() {
        val attempts = FailoverPlanner.plan(
            providers = listOf(nvidia, openai),
            modelsByProvider = mapOf(
                "nvidia" to listOf(model("nvidia", "glm-5.3", 0), model("nvidia", "glm-4.7", 1)),
                "openai" to listOf(model("openai", "gpt-x", 0)),
            ),
            keysByProvider = mapOf(
                "nvidia" to listOf(key("k1", "nvidia", 1)),
                "openai" to listOf(key("k2", "openai", 2)),
            ),
            preferredProviderId = "openai",
            preferredModelId = "glm-4.7",
        )
        assertEquals("openai/gpt-x/k2", "${attempts.first().providerId}/${attempts.first().modelId}/${attempts.first().keyId}")
        assertTrue(attempts.drop(1).first().let { it.providerId == "nvidia" && it.modelId == "glm-4.7" })
    }

    @Test
    fun `presupuesto bloqueado devuelve lista vacia`() {
        val attempts = FailoverPlanner.plan(
            providers = listOf(nvidia),
            modelsByProvider = mapOf("nvidia" to listOf(model("nvidia", "glm-5.3", 0))),
            keysByProvider = mapOf("nvidia" to listOf(key("k1", "nvidia", 1))),
            budgetDecision = BudgetDecision.Blocked,
        )
        assertTrue(attempts.isEmpty())
    }

    @Test
    fun `modality filtra modelos de imagen`() {
        val attempts = FailoverPlanner.plan(
            providers = listOf(nvidia),
            modelsByProvider = mapOf(
                "nvidia" to listOf(
                    model("nvidia", "glm-5.3", 0, modality = Modality.TEXT),
                    model("nvidia", "img-1", 1, modality = Modality.IMAGE),
                ),
            ),
            keysByProvider = mapOf("nvidia" to listOf(key("k1", "nvidia", 1))),
            modality = Modality.TEXT,
        )
        assertEquals(listOf("glm-5.3"), attempts.map { it.modelId })
    }
}
