package com.create.data.providers.repo

import com.create.core.ai.ModelCatalogRepository
import com.create.core.ai.NvidiaPreset
import com.create.core.ai.RemoteModel
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.runAppResult
import com.create.core.model.Modality
import com.create.core.model.ModelInfo
import com.create.data.db.dao.ModelDao
import com.create.data.db.dao.ProviderDao
import com.create.data.db.entity.ModelEntity
import com.create.data.db.entity.asExternalModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ModelCatalogRepositoryImpl @Inject constructor(
    private val modelDao: ModelDao,
    private val providerDao: ProviderDao,
) : ModelCatalogRepository {

    override fun observeModels(providerId: String): Flow<List<ModelInfo>> =
        modelDao.observeByProvider(providerId).map { list -> list.map { it.asExternalModel() } }

    override suspend fun models(providerId: String, modality: Modality?): List<ModelInfo> =
        modelDao.byProvider(providerId)
            .filter { modality == null || it.modality == modality }
            .map { it.asExternalModel() }

    override suspend fun model(providerId: String, modelId: String): ModelInfo? =
        modelDao.find(providerId, modelId)?.asExternalModel()

    override suspend fun setRank(providerId: String, modelId: String, rank: Int): AppResult<Unit> = runAppResult {
        modelDao.updateRank(providerId, modelId, rank)
    }

    override suspend fun setEnabled(providerId: String, modelId: String, enabled: Boolean): AppResult<Unit> = runAppResult {
        modelDao.setEnabled(providerId, modelId, enabled)
    }

    override suspend fun applyRemoteModels(providerId: String, remote: List<RemoteModel>): AppResult<Int> = runAppResult {
        val provider = providerDao.getById(providerId)
            ?: throw CreateError.Bad(detail = "Proveedor inexistente: $providerId")
        val presetTag = provider.preset
        val existing = modelDao.byProvider(providerId).associateBy { it.modelId }

        // Los IDs del preset que no existan en remoto se omiten sin error.
        val remoteById = remote.associateBy { it.id }

        val entities = remote.mapIndexed { index, remoteModel ->
            val previous = existing[remoteModel.id]
            val presetRank = if (presetTag == NvidiaPreset.PRESET_TAG) NvidiaPreset.presetRankOf(remoteModel.id) else null
            ModelEntity(
                rowId = previous?.rowId ?: 0,
                providerId = providerId,
                modelId = remoteModel.id,
                displayName = previous?.displayName ?: remoteModel.displayName ?: remoteModel.id,
                modality = remoteModel.modality,
                capabilities = previous?.capabilities ?: emptySet(),
                contextTokens = remoteModel.contextTokens ?: previous?.contextTokens ?: 0,
                inputPricePer1M = previous?.inputPricePer1M,
                outputPricePer1M = previous?.outputPricePer1M,
                rank = when {
                    previous?.rankEdited == true -> previous.rank
                    presetRank != null -> presetRank
                    previous != null -> previous.rank
                    else -> DEFAULT_RANK_BASE + index
                },
                enabled = previous?.enabled ?: true,
                rankEdited = previous?.rankEdited ?: false,
            )
        }

        // Filas locales que ya no reporta el proveedor se retiran del catálogo.
        val removed = existing.values.filter { entity -> entity.modelId !in remoteById }
        removed.forEach { modelDao.deleteById(it.rowId) }

        if (entities.isNotEmpty()) modelDao.upsertAll(entities)
        entities.size
    }

    companion object {
        const val DEFAULT_RANK_BASE = 1000
    }
}
