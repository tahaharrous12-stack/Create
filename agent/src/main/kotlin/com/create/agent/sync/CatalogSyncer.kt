package com.create.agent.sync

import com.create.core.ai.CatalogSynchronizer
import com.create.core.model.KeyStatus
import com.create.core.ai.ModelCatalogRepository
import com.create.core.ai.ModelListResolver
import com.create.core.ai.ProviderKeyRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow
import javax.inject.Inject

/**
 * Sincroniza el catálogo de modelos desde el proveedor (GET /v1/models y
 * equivalentes) con la primera clave sana. Los IDs del preset que no existan
 * en remoto se omiten sin error (regla de la especificación).
 */
class CatalogSyncer @Inject constructor(
    private val listResolver: ModelListResolver,
    private val providers: ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
) : CatalogSynchronizer {

    suspend fun refresh(providerId: String): AppResult<Int> {
        val provider = providers.providers().firstOrNull { it.id == providerId }
            ?: return AppResult.Failure(CreateError.Model(modelId = providerId, detail = "Proveedor no configurado"))

        val healthyKey = providers.keys(providerId).firstOrNull { it.status == KeyStatus.HEALTHY }
            ?: return AppResult.Failure(CreateError.Bad(detail = "El proveedor ${provider.name} no tiene claves activas"))

        val secret = providers.decryptKey(healthyKey.keyId).getOrNull()
            ?: return AppResult.Failure(CreateError.Bad(detail = "No se pudo descifrar la clave del proveedor"))

        val remote = listResolver.listPort(provider).listModels(secret)
        return remote.flatMap { models -> catalog.applyRemoteModels(providerId, models) }
    }
}
