package com.create.core.ai

import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.model.KeyHealth
import com.create.core.model.Modality
import com.create.core.model.ModelInfo
import com.create.core.model.Provider
import com.create.core.model.ProviderType
import com.create.core.model.UsageEntry
import kotlinx.coroutines.flow.Flow

/**
 * Contratos del dominio de proveedores. Las implementaciones viven en
 * :data:providers (Room + KeyVault); el router (:agent) solo usa interfaces.
 */
interface ProviderKeyRepository {

    fun observeProviders(): Flow<List<Provider>>

    suspend fun providers(): List<Provider>

    suspend fun addProvider(type: ProviderType, name: String, baseUrl: String?, rank: Int): AppResult<Provider>

    suspend fun updateProvider(provider: Provider): AppResult<Unit>

    suspend fun removeProvider(providerId: String): AppResult<Unit>

    /** Crea el proveedor NVIDIA (si falta) y siembra el ranking inicial de modelos. */
    suspend fun ensureNvidiaPreset(): AppResult<Provider>

    suspend fun keys(providerId: String): List<KeyHealth>

    /** Cifra la clave con el KeyVault; nunca se guarda ni se loguea en claro. */
    suspend fun addKey(providerId: String, label: String, secret: String): AppResult<KeyHealth>

    suspend fun removeKey(keyId: String): AppResult<Unit>

    /** Descifra solo en memoria. Resultado NUNCA debe llegar a logs ni persistencia. */
    suspend fun decryptKey(keyId: String): AppResult<String>

    /** error == null marca éxito (HEALTHY); AUTH marca AUTH_FAILED. */
    suspend fun markKeyResult(keyId: String, error: CreateError?): AppResult<Unit>
}

interface ModelCatalogRepository {

    fun observeModels(providerId: String): Flow<List<ModelInfo>>

    suspend fun models(providerId: String, modality: Modality? = null): List<ModelInfo>

    suspend fun model(providerId: String, modelId: String): ModelInfo?

    /** Rank editable por el usuario (marca rankEdited y sobrevive a los refrescos). */
    suspend fun setRank(providerId: String, modelId: String, rank: Int): AppResult<Unit>

    suspend fun setEnabled(providerId: String, modelId: String, enabled: Boolean): AppResult<Unit>

    /**
     * Fusiona el listado remoto con el catálogo local. Los IDs del preset que no
     * existan en remoto se omiten sin error; los ranks editados se conservan.
     */
    suspend fun applyRemoteModels(providerId: String, remote: List<RemoteModel>): AppResult<Int>
}

interface UsageRepository {

    suspend fun budgetState(): BudgetState

    suspend fun setDailyBudgetUsd(limit: Double?): AppResult<Unit>

    /** Registra en el ledger y devuelve el estado del presupuesto tras el gasto. */
    suspend fun recordUsage(
        chatId: String?,
        providerId: String,
        modelId: String,
        inputTokens: Long?,
        outputTokens: Long?,
    ): AppResult<BudgetState>

    suspend fun recentUsage(limit: Int): List<UsageEntry>
}

data class KeyHealthView(
    val health: KeyHealth,
    val breaker: CircuitBreaker.Snapshot,
)

data class ProviderHealth(
    val provider: Provider,
    val keys: List<KeyHealthView>,
    val modelCount: Int,
)

interface HealthRepository {

    suspend fun snapshot(): List<ProviderHealth>
}

/** Sincroniza el catálogo desde el proveedor; implementación HTTP en :agent. */
interface CatalogSynchronizer {

    suspend fun refresh(providerId: String): AppResult<Int>
}

data class PromptEntry(
    val id: String,
    val title: String,
    val body: String,
    val category: String = "general",
    val builtin: Boolean = false,
    val source: String = "local",
)

/** Biblioteca de prompts y comandos "/": builtin + usuario + plugins. */
interface PromptRepository {

    suspend fun all(): List<PromptEntry>

    suspend fun add(title: String, body: String, category: String, source: String = "usuario"): AppResult<PromptEntry>

    suspend fun delete(id: String): AppResult<Unit>
}

data class AppUpdateInfo(val versionName: String, val versionCode: Int, val sha256: String)

/** Actualizaciones de la app con índice firmado Ed25519. */
interface AppUpdatesRepository {

    suspend fun check(): AppResult<AppUpdateInfo>

    suspend fun download(info: AppUpdateInfo): AppResult<String>
}
