package com.create.agent

import com.create.core.ai.BudgetState
import com.create.core.ai.LlmEvent
import com.create.core.ai.LlmPort
import com.create.core.ai.LlmPortResolver
import com.create.core.ai.LlmRequest
import com.create.core.ai.ModelCatalogRepository
import com.create.core.ai.ModelListPort
import com.create.core.ai.ModelListResolver
import com.create.core.ai.ProviderKeyRepository
import com.create.core.ai.RemoteModel
import com.create.core.ai.UsageRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.time.CreateClock
import com.create.core.model.KeyHealth
import com.create.core.model.KeyStatus
import com.create.core.model.Modality
import com.create.core.model.ModelInfo
import com.create.core.model.Provider
import com.create.core.model.ProviderType
import com.create.core.model.UsageEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow

class FakeClock(var now: Long = 1_000_000) : CreateClock {
    override fun nowMillis(): Long = now
}

fun provider(id: String, rank: Int = 0, baseUrl: String? = "https://x") = Provider(
    id = id,
    type = ProviderType.OPENAI_COMPATIBLE,
    name = id,
    baseUrl = baseUrl,
    enabled = true,
    rank = rank,
)

fun model(providerId: String, modelId: String, rank: Int = 0) = ModelInfo(
    id = modelId,
    providerId = providerId,
    displayName = modelId,
    modality = Modality.TEXT,
    rank = rank,
)

fun key(keyId: String, providerId: String, status: KeyStatus = KeyStatus.HEALTHY) = KeyHealth(
    keyId = keyId,
    providerId = providerId,
    label = keyId,
    fingerprint = "fp-$keyId",
    status = status,
    createdAt = 1,
)

class FakeProviderRepository(
    private val providerList: List<Provider>,
    private val keys: Map<String, List<KeyHealth>> = emptyMap(),
    private val secrets: Map<String, String> = emptyMap(),
) : ProviderKeyRepository {

    val keyResults = mutableListOf<Pair<String, String?>>()

    override fun observeProviders(): Flow<List<Provider>> = MutableStateFlow(providerList)

    override suspend fun providers(): List<Provider> = providerList

    override suspend fun addProvider(type: ProviderType, name: String, baseUrl: String?, rank: Int): AppResult<Provider> =
        AppResult.Success(Provider(id = name, type = type, name = name, baseUrl = baseUrl, rank = rank))

    override suspend fun updateProvider(provider: Provider): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun removeProvider(providerId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun ensureNvidiaPreset(): AppResult<Provider> = AppResult.Success(providerList.first())

    override suspend fun keys(providerId: String): List<KeyHealth> = keys[providerId].orEmpty()

    override suspend fun addKey(providerId: String, label: String, secret: String): AppResult<KeyHealth> =
        AppResult.Success(key(providerId, providerId))

    override suspend fun removeKey(keyId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun decryptKey(keyId: String): AppResult<String> =
        secrets[keyId]?.let { AppResult.Success(it) } ?: AppResult.Failure(CreateError.Bad(detail = "sin clave"))

    override suspend fun markKeyResult(keyId: String, error: CreateError?): AppResult<Unit> {
        keyResults += keyId to error?.category
        return AppResult.Success(Unit)
    }
}

class FakeCatalogRepository(
    private val models: Map<String, List<ModelInfo>>,
) : ModelCatalogRepository {

    override fun observeModels(providerId: String): Flow<List<ModelInfo>> = MutableStateFlow(models[providerId].orEmpty())

    override suspend fun models(providerId: String, modality: Modality?): List<ModelInfo> =
        models[providerId].orEmpty().filter { modality == null || it.modality == modality }

    override suspend fun model(providerId: String, modelId: String): ModelInfo? =
        models[providerId].orEmpty().firstOrNull { it.modelId == modelId }

    override suspend fun setRank(providerId: String, modelId: String, rank: Int): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun setEnabled(providerId: String, modelId: String, enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun applyRemoteModels(providerId: String, remote: List<RemoteModel>): AppResult<Int> = AppResult.Success(remote.size)
}

class FakeUsageRepository(var state: BudgetState = BudgetState()) : UsageRepository {

    val recorded = mutableListOf<Pair<String, String>>()

    override suspend fun budgetState(): BudgetState = state

    override suspend fun setDailyBudgetUsd(limit: Double?): AppResult<Unit> {
        state = state.copy(dailyLimitUsd = limit)
        return AppResult.Success(Unit)
    }

    override suspend fun recordUsage(
        chatId: String?,
        providerId: String,
        modelId: String,
        inputTokens: Long?,
        outputTokens: Long?,
    ): AppResult<BudgetState> {
        recorded += providerId to modelId
        state = state.copy(spentTodayUsd = state.spentTodayUsd + 0.01)
        return AppResult.Success(state)
    }

    override suspend fun recentUsage(limit: Int): List<UsageEntry> = emptyList()
}

class ScriptedPort : LlmPort {

    val scripts = ArrayDeque<suspend FlowCollector<LlmEvent>.(LlmRequest) -> Unit>()
    val requests = mutableListOf<LlmRequest>()

    override fun stream(request: LlmRequest, apiKey: String): Flow<LlmEvent> = flow {
        requests += request
        scripts.removeFirst()(this, request)
    }
}

class FakeResolver(private val ports: Map<String, LlmPort>) : LlmPortResolver, ModelListResolver {

    val calledProviders = mutableListOf<String>()

    override fun port(provider: Provider): LlmPort {
        calledProviders += provider.id
        return ports.getValue(provider.id)
    }

    override fun listPort(provider: Provider): ModelListPort = object : ModelListPort {
        override suspend fun listModels(apiKey: String): AppResult<List<RemoteModel>> =
            AppResult.Success(listOf(RemoteModel(id = "z-ai/glm-5.3"), RemoteModel(id = "z-ai/glm-4.7")))
    }
}
