package com.create.data.providers.repo

import com.create.core.ai.CircuitBreaker
import com.create.core.ai.HealthRepository
import com.create.core.ai.ProviderHealth
import com.create.data.db.dao.ApiKeyDao
import com.create.data.db.dao.ModelDao
import com.create.data.db.dao.ProviderDao
import com.create.data.db.entity.asExternalModel
import com.create.data.db.entity.asKeyHealth
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** Panel "Salud": proveedores con sus claves (estado DB + breaker) y nº de modelos. */
class HealthRepositoryImpl @Inject constructor(
    private val providerDao: ProviderDao,
    private val apiKeyDao: ApiKeyDao,
    private val modelDao: ModelDao,
    private val breaker: CircuitBreaker,
) : HealthRepository {

    override suspend fun snapshot(): List<ProviderHealth> =
        providerDao.observeAll().first().map { provider ->
            ProviderHealth(
                provider = provider.asExternalModel(),
                keys = apiKeyDao.byProvider(provider.id).map { key ->
                    com.create.core.ai.KeyHealthView(
                        health = key.asKeyHealth(),
                        breaker = breaker.snapshot("key:${key.id}"),
                    )
                },
                modelCount = modelDao.countByProvider(provider.id),
            )
        }
}
