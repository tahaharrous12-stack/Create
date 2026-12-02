package com.create.core.ai.engine

import com.create.core.ai.Attempt
import com.create.core.ai.BudgetDecision
import com.create.core.ai.BudgetPolicy
import com.create.core.ai.BudgetState
import com.create.core.ai.CircuitBreaker
import com.create.core.ai.FailoverPlanner
import com.create.core.ai.LlmEvent
import com.create.core.ai.LlmPortResolver
import com.create.core.ai.LlmRequest
import com.create.core.ai.ModelCatalogRepository
import com.create.core.ai.ProviderKeyRepository
import com.create.core.ai.UsageRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.time.CreateClock
import com.create.core.model.Modality
import javax.inject.Inject
import kotlin.Result.getOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Router "mejor primero" con failover:
 *
 *   mejor modelo + primera clave sana → siguiente clave → siguiente modelo
 *   del mismo proveedor → siguiente proveedor.
 *
 * Reglas duras de la especificación:
 * - En streaming SOLO hay failover antes del primer token. Después, el error
 *   se entrega tal cual (LlmEvent.Failed) para no duplicar contenido.
 * - Un tool_call nunca se ejecuta dos veces: la deduplicación vive en la tabla
 *   executed_tool_calls y la garantiza el executor de herramientas (bloque E);
 *   este motor nunca reintenta tras haber emitido tokens/tool calls.
 * - Presupuesto diario: aviso al 80% (LlmEvent.BudgetWarning) y corte al 100%
 *   (Failed con QUOTA) antes de gastar.
 */
class LlmFailoverEngine @Inject constructor(
    private val portResolver: LlmPortResolver,
    private val providers: ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
    private val usage: UsageRepository,
    private val breaker: CircuitBreaker,
    private val clock: CreateClock,
) {

    fun stream(
        chatId: String,
        request: LlmRequest,
        preferredProviderId: String? = null,
        preferredModelId: String? = null,
        modality: Modality = Modality.TEXT,
    ): Flow<LlmEvent> = flow {
        val previousBudget = usage.budgetState()
        when (val decision = BudgetPolicy.evaluate(previousBudget)) {
            is BudgetDecision.Blocked -> {
                emit(LlmEvent.Failed(CreateError.Quota(detail = "Presupuesto diario alcanzado")))
                return@flow
            }
            is BudgetDecision.Warning ->
                emit(LlmEvent.BudgetWarning(decision.spentUsd, decision.limitUsd))
            BudgetDecision.Allowed -> Unit
        }

        val providerList = providers.providers()
        val modelsByProvider = providerList.associate { it.id to catalog.models(it.id) }
        val keysByProvider = providerList.associate { it.id to providers.keys(it.id) }
        val attempts = FailoverPlanner.plan(
            providers = providerList,
            modelsByProvider = modelsByProvider,
            keysByProvider = keysByProvider,
            modality = modality,
            preferredProviderId = preferredProviderId,
            preferredModelId = preferredModelId,
            isBlocked = { keyId -> breaker.isOpen("key:$keyId") },
            budgetDecision = BudgetPolicy.evaluate(previousBudget),
        )

        var lastError: CreateError? = null
        for (attempt in attempts) {
            if (breaker.isOpen("provider:${attempt.providerId}")) continue

            val secret = (providers.decryptKey(attempt.keyId) as AppResult<String>).getOrNull() ?: continue
            val port = try {
                portResolver.port(providerOf(attempt, providerList))
            } catch (error: CreateError) {
                lastError = error
                continue
            }

            var streamStarted = false
            var completed: LlmEvent.Completed? = null
            try {
                port.stream(request.copy(modelId = attempt.modelId), secret).collect { event ->
                    when (event) {
                        is LlmEvent.Token, is LlmEvent.ToolCallStarted, is LlmEvent.ToolCallDelta -> {
                            streamStarted = true
                            emit(event)
                        }
                        is LlmEvent.Completed -> completed = event
                        is LlmEvent.BudgetWarning, is LlmEvent.Failed -> Unit
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: CreateError) {
                lastError = error
                if (streamStarted) {
                    // Sin failover tras el primer token: nunca duplicar trabajo.
                    emit(LlmEvent.Failed(error))
                    return@flow
                }
                breaker.onFailure("key:${attempt.keyId}", error)
                breaker.onFailure("provider:${attempt.providerId}", error)
                providers.markKeyResult(attempt.keyId, error)
                continue
            }

            // Éxito: cerrar breaker, sanear la clave y registrar el uso.
            breaker.onSuccess("key:${attempt.keyId}")
            breaker.onSuccess("provider:${attempt.providerId}")
            providers.markKeyResult(attempt.keyId, null)

            val finished = completed ?: LlmEvent.Completed(null, null)
            val newState = (usage.recordUsage(
                chatId = chatId,
                providerId = attempt.providerId,
                modelId = attempt.modelId,
                inputTokens = finished.inputTokens,
                outputTokens = finished.outputTokens,
            ) as AppResult<BudgetState>).getOrNull()
            if (newState != null && BudgetPolicy.evaluate(newState) is BudgetDecision.Warning &&
                BudgetPolicy.evaluate(previousBudget) is BudgetDecision.Allowed
            ) {
                val spent = newState.spentTodayUsd
                val limit = newState.dailyLimitUsd ?: 0.0
                emit(LlmEvent.BudgetWarning(spent, limit))
            }

            emit(finished)
            return@flow
        }

        emit(LlmEvent.Failed(lastError ?: CreateError.Bad(detail = "No hay proveedores, claves ni modelos disponibles")))
    }

    private fun providerOf(attempt: Attempt, providers: List<com.create.core.model.Provider>): com.create.core.model.Provider =
        providers.first { it.id == attempt.providerId }
}
