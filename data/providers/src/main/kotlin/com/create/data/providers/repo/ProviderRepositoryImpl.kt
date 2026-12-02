package com.create.data.providers.repo

import com.create.core.ai.NvidiaPreset
import com.create.core.ai.ProviderKeyRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.getOrThrow
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import com.create.core.model.KeyHealth
import com.create.core.model.KeyStatus
import com.create.core.model.Provider
import com.create.core.model.ProviderType
import com.create.core.security.KeyVault
import com.create.data.db.dao.ApiKeyDao
import com.create.data.db.dao.ModelDao
import com.create.data.db.dao.ProviderDao
import com.create.data.db.entity.ApiKeyEntity
import com.create.data.db.entity.ModelEntity
import com.create.data.db.entity.ProviderEntity
import com.create.data.db.asExternalModel
import com.create.data.db.asKeyHealth
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class ProviderRepositoryImpl @Inject constructor(
    private val providerDao: ProviderDao,
    private val apiKeyDao: ApiKeyDao,
    private val modelDao: ModelDao,
    private val vault: KeyVault,
    private val clock: CreateClock,
) : ProviderKeyRepository {

    override fun observeProviders(): Flow<List<Provider>> =
        providerDao.observeAll().map { list -> list.map { it.asExternalModel() } }

    override suspend fun providers(): List<Provider> =
        providerDao.observeAll().first().map { it.asExternalModel() }

    override suspend fun addProvider(type: ProviderType, name: String, baseUrl: String?, rank: Int): AppResult<Provider> = runAppResult {
        require(name.isNotBlank()) { "El nombre del proveedor no puede estar vacío" }
        val now = clock.nowMillis()
        val entity = ProviderEntity(
            id = UUID.randomUUID().toString(),
            type = type,
            name = name,
            baseUrl = baseUrl?.trim()?.trimEnd('/'),
            enabled = true,
            rank = rank,
            preset = null,
            createdAt = now,
            updatedAt = now,
        )
        providerDao.upsert(entity)
        entity.asExternalModel()
    }

    override suspend fun updateProvider(provider: Provider): AppResult<Unit> = runAppResult {
        val existing = providerDao.getById(provider.id)
            ?: throw CreateError.Bad(detail = "Proveedor inexistente: ${provider.id}")
        providerDao.upsert(
            existing.copy(
                type = provider.type,
                name = provider.name,
                baseUrl = provider.baseUrl,
                enabled = provider.enabled,
                rank = provider.rank,
                updatedAt = clock.nowMillis(),
            ),
        )
    }

    override suspend fun removeProvider(providerId: String): AppResult<Unit> = runAppResult {
        providerDao.deleteById(providerId)
    }

    override suspend fun ensureNvidiaPreset(): AppResult<Provider> = runAppResult {
        val now = clock.nowMillis()
        val existing = providerDao.getById(NvidiaPreset.PROVIDER_ID)
        val entity = existing ?: ProviderEntity(
            id = NvidiaPreset.PROVIDER_ID,
            type = ProviderType.OPENAI_COMPATIBLE,
            name = NvidiaPreset.PROVIDER_NAME,
            baseUrl = NvidiaPreset.BASE_URL,
            enabled = true,
            rank = 0,
            preset = NvidiaPreset.PRESET_TAG,
            createdAt = now,
            updatedAt = now,
        ).also { providerDao.upsert(it) }

        // Siembra del ranking inicial (sin sobrescribir filas existentes).
        modelDao.insertAllIfAbsent(
            NvidiaPreset.RANKED_MODEL_IDS.mapIndexed { index, modelId ->
                ModelEntity(
                    providerId = NvidiaPreset.PROVIDER_ID,
                    modelId = modelId,
                    displayName = modelId,
                    rank = index,
                    enabled = true,
                    rankEdited = false,
                )
            },
        )
        entity.asExternalModel()
    }

    override suspend fun keys(providerId: String): List<KeyHealth> =
        apiKeyDao.byProvider(providerId).map { it.asKeyHealth() }

    override suspend fun addKey(providerId: String, label: String, secret: String): AppResult<KeyHealth> = runAppResult {
        require(label.isNotBlank()) { "La etiqueta no puede estar vacía" }
        require(secret.isNotBlank()) { "La clave no puede estar vacía" }

        val provider = providerDao.getById(providerId)
            ?: throw CreateError.Bad(detail = "Proveedor inexistente: $providerId")
        if (provider.preset == NvidiaPreset.PRESET_TAG && !NvidiaPreset.isValidKeyFormat(secret)) {
            throw CreateError.Bad(detail = "La clave de NVIDIA debe empezar por '${NvidiaPreset.KEY_PREFIX}'")
        }

        // El secreto en claro solo vive en memoria; a disco van IV + ciphertext.
        val sealed = vault.encryptSecret(secret)
        val entity = ApiKeyEntity(
            id = UUID.randomUUID().toString(),
            providerId = providerId,
            label = label,
            fingerprint = vault.fingerprint(secret),
            ciphertextB64 = sealed.ciphertextB64,
            ivB64 = sealed.ivB64,
            status = KeyStatus.HEALTHY,
            createdAt = clock.nowMillis(),
        )
        if (apiKeyDao.insert(entity) == -1L) {
            throw CreateError.Bad(detail = "Esa clave ya está registrada en el proveedor")
        }
        entity.asKeyHealth()
    }

    override suspend fun removeKey(keyId: String): AppResult<Unit> = runAppResult {
        apiKeyDao.deleteById(keyId)
    }

    override suspend fun decryptKey(keyId: String): AppResult<String> = runAppResult {
        val key = apiKeyDao.getById(keyId) ?: throw CreateError.Bad(detail = "Clave inexistente: $keyId")
        vault.decryptSecret(key.ivB64, key.ciphertextB64).getOrThrow()
    }

    override suspend fun markKeyResult(keyId: String, error: CreateError?): AppResult<Unit> = runAppResult {
        val key = apiKeyDao.getById(keyId) ?: return@runAppResult
        val now = clock.nowMillis()
        when (error) {
            null -> apiKeyDao.updateStatus(keyId, KeyStatus.HEALTHY, null, null)
            is CreateError.Auth -> apiKeyDao.updateStatus(keyId, KeyStatus.AUTH_FAILED, error.category, now)
            else -> apiKeyDao.updateStatus(keyId, key.status, error.category, now)
        }
    }
}
