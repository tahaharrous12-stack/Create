package com.create.data.providers

import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.time.CreateClock
import com.create.core.model.KeyStatus
import com.create.data.db.dao.ApiKeyDao
import com.create.data.db.dao.ModelDao
import com.create.data.db.dao.ProviderDao
import com.create.data.db.dao.UsageDao
import com.create.data.db.dao.UsageTotalsRow
import com.create.data.db.entity.ApiKeyEntity
import com.create.data.db.entity.ModelEntity
import com.create.data.db.entity.ProviderEntity
import com.create.data.db.entity.UsageLedgerEntity
import com.create.data.providers.store.BudgetStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class MutableClock(var now: Long = 1_000_000) : CreateClock {
    override fun nowMillis(): Long = now
}

class FakeProviderDao : ProviderDao {

    private val backing = MutableStateFlow<List<ProviderEntity>>(emptyList())

    override suspend fun upsert(provider: ProviderEntity) {
        backing.value = (backing.value.filterNot { it.id == provider.id } + provider)
            .sortedBy { it.rank }
    }

    override fun observeAll(): Flow<List<ProviderEntity>> = backing

    override suspend fun getById(id: String): ProviderEntity? = backing.value.firstOrNull { it.id == id }

    override suspend fun deleteById(id: String) {
        backing.value = backing.value.filterNot { it.id == id }
    }

    override suspend fun count(): Int = backing.value.size
}

class FakeApiKeyDao : ApiKeyDao {

    val rows = mutableListOf<ApiKeyEntity>()

    override suspend fun insert(key: ApiKeyEntity): Long {
        val duplicated = rows.any { it.providerId == key.providerId && it.fingerprint == key.fingerprint }
        if (duplicated) return -1L
        rows += key
        return rows.size.toLong()
    }

    override suspend fun byProvider(providerId: String): List<ApiKeyEntity> =
        rows.filter { it.providerId == providerId }.sortedBy { it.createdAt }

    override suspend fun getById(id: String): ApiKeyEntity? = rows.firstOrNull { it.id == id }

    override suspend fun updateStatus(id: String, status: KeyStatus, lastErrorCategory: String?, lastErrorAt: Long?) {
        val index = rows.indexOfFirst { it.id == id }
        if (index >= 0) {
            rows[index] = rows[index].copy(
                status = status,
                lastErrorCategory = lastErrorCategory,
                lastErrorAt = lastErrorAt,
            )
        }
    }

    override suspend fun deleteById(id: String) {
        rows.removeAll { it.id == id }
    }

    override suspend fun countByProvider(providerId: String): Int = rows.count { it.providerId == providerId }
}

class FakeModelDao : ModelDao {

    private var nextRowId = 1L
    private val backing = MutableStateFlow<List<ModelEntity>>(emptyList())

    override suspend fun insertAllIfAbsent(models: List<ModelEntity>): List<Long> =
        models.map { model ->
            val duplicated = backing.value.any { it.providerId == model.providerId && it.modelId == model.modelId }
            if (duplicated) {
                -1L
            } else {
                val withId = model.copy(rowId = nextRowId++)
                backing.value = backing.value + withId
                withId.rowId
            }
        }

    override suspend fun upsertAll(models: List<ModelEntity>) {
        var current = backing.value
        models.forEach { model ->
            current = current.filterNot { it.providerId == model.providerId && it.modelId == model.modelId } + model
        }
        backing.value = current
    }

    override suspend fun byProvider(providerId: String): List<ModelEntity> =
        backing.value.filter { it.providerId == providerId }.sortedBy { it.rank }

    override fun observeByProvider(providerId: String): Flow<List<ModelEntity>> =
        backing.map { list -> list.filter { it.providerId == providerId }.sortedBy { it.rank } }

    override suspend fun find(providerId: String, modelId: String): ModelEntity? =
        backing.value.firstOrNull { it.providerId == providerId && it.modelId == modelId }

    override suspend fun updateRank(providerId: String, modelId: String, rank: Int) {
        backing.value = backing.value.map {
            if (it.providerId == providerId && it.modelId == modelId) it.copy(rank = rank, rankEdited = true) else it
        }
    }

    override suspend fun setEnabled(providerId: String, modelId: String, enabled: Boolean) {
        backing.value = backing.value.map {
            if (it.providerId == providerId && it.modelId == modelId) it.copy(enabled = enabled) else it
        }
    }

    override suspend fun deleteById(rowId: Long) {
        backing.value = backing.value.filterNot { it.rowId == rowId }
    }

    override suspend fun deleteByProvider(providerId: String) {
        backing.value = backing.value.filterNot { it.providerId == providerId }
    }

    override suspend fun countByProvider(providerId: String): Int = backing.value.count { it.providerId == providerId }
}

class FakeUsageDao : UsageDao {

    val rows = mutableListOf<UsageLedgerEntity>()

    override suspend fun insert(entry: UsageLedgerEntity) {
        rows += entry
    }

    override suspend fun between(from: Long, to: Long): List<UsageLedgerEntity> =
        rows.filter { it.ts in from..to }.sortedBy { it.ts }

    override suspend fun totalsBetween(from: Long, to: Long): UsageTotalsRow {
        val window = rows.filter { it.ts in from..to }
        return UsageTotalsRow(
            inputTokens = window.sumOf { it.inputTokens },
            outputTokens = window.sumOf { it.outputTokens },
            costUsd = window.sumOf { it.costUsd },
        )
    }

    override suspend fun purge(before: Long) {
        rows.removeAll { it.ts < before }
    }
}

class FakeBudgetStore(var limit: Double? = null) : BudgetStore {

    override suspend fun dailyLimitUsd(): Double? = limit

    override suspend fun setDailyLimitUsd(value: Double?): AppResult<Unit> {
        limit = value
        return AppResult.Success(Unit)
    }
}

/** Utilidad para asertar AppResult.Failure en tests. */
fun <T> AppResult<T>.failureError(): CreateError = (this as AppResult.Failure).error
