package com.create.core.ai

import com.create.core.model.KeyStatus
import com.create.core.model.Modality
import com.create.core.model.ModelInfo
import com.create.core.model.KeyHealth
import com.create.core.model.Provider
import com.create.core.model.ProviderType

/** Un intento concreto: proveedor + clave + modelo. */
data class Attempt(
    val providerId: String,
    val providerType: ProviderType,
    val baseUrl: String?,
    val keyId: String,
    val modelId: String,
)

/**
 * Política "mejor primero": mejor modelo con la primera clave sana → siguiente
 * clave → siguiente modelo del mismo proveedor → siguiente proveedor.
 * Orden de proveedores por rank (editable), de modelos por rank (editable).
 */
object FailoverPlanner {

    fun plan(
        providers: List<Provider>,
        modelsByProvider: Map<String, List<ModelInfo>>,
        keysByProvider: Map<String, List<KeyHealth>>,
        modality: Modality = Modality.TEXT,
        preferredProviderId: String? = null,
        preferredModelId: String? = null,
        isBlocked: (String) -> Boolean = { false },
        budgetDecision: BudgetDecision = BudgetDecision.Allowed,
    ): List<Attempt> = buildList {
        if (budgetDecision is BudgetDecision.Blocked) return@buildList

        val sortedProviders = providers
            .filter { it.enabled }
            .sortedWith(
                compareBy<Provider> { if (it.id == preferredProviderId) 0 else 1 }
                    .thenBy { it.rank }
                    .thenBy { it.id },
            )

        for (provider in sortedProviders) {
            val models = (modelsByProvider[provider.id] ?: emptyList())
                .filter { it.enabled && it.modality == modality }
                .sortedBy { it.rank }
                .toMutableList()
            if (preferredModelId != null) {
                val index = models.indexOfFirst { it.modelId == preferredModelId }
                if (index > 0) models.add(0, models.removeAt(index))
            }

            val keys = (keysByProvider[provider.id] ?: emptyList())
                .filter { it.status == KeyStatus.HEALTHY && !isBlocked(it.keyId) }
                .sortedBy { it.createdAt }

            for (model in models) {
                for (key in keys) {
                    add(
                        Attempt(
                            providerId = provider.id,
                            providerType = provider.type,
                            baseUrl = provider.baseUrl,
                            keyId = key.keyId,
                            modelId = model.modelId,
                        ),
                    )
                }
            }
        }
    }
}
