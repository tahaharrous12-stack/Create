package com.create.data.providers.repo

import com.create.core.ai.BudgetState
import com.create.core.ai.UsageRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import com.create.core.model.UsageEntry
import com.create.data.db.dao.ModelDao
import com.create.data.db.dao.UsageDao
import com.create.data.db.entity.UsageLedgerEntity
import com.create.data.db.entity.asExternalModel
import com.create.data.providers.store.BudgetStore
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class UsageRepositoryImpl @Inject constructor(
    private val usageDao: UsageDao,
    private val modelDao: ModelDao,
    private val budgetStore: BudgetStore,
    private val clock: CreateClock,
) : UsageRepository {

    override suspend fun budgetState(): BudgetState =
        BudgetState(
            dailyLimitUsd = budgetStore.dailyLimitUsd(),
            spentTodayUsd = usageDao.totalsBetween(from = startOfDayMillis(), to = clock.nowMillis()).costUsd,
        )

    override suspend fun setDailyBudgetUsd(limit: Double?): AppResult<Unit> =
        budgetStore.setDailyLimitUsd(limit)

    override suspend fun recordUsage(
        chatId: String?,
        providerId: String,
        modelId: String,
        inputTokens: Long?,
        outputTokens: Long?,
    ): AppResult<BudgetState> = runAppResult {
        val model = modelDao.find(providerId, modelId)
        val input = inputTokens ?: 0L
        val output = outputTokens ?: 0L
        val cost = model?.let { entity ->
            var value = 0.0
            entity.inputPricePer1M?.let { price -> value += input / 1_000_000.0 * price }
            entity.outputPricePer1M?.let { price -> value += output / 1_000_000.0 * price }
            value
        } ?: 0.0

        usageDao.insert(
            UsageLedgerEntity(
                ts = clock.nowMillis(),
                providerId = providerId,
                modelId = modelId,
                chatId = chatId,
                kind = "LLM",
                inputTokens = input,
                outputTokens = output,
                costUsd = cost,
            ),
        )
        budgetState()
    }

    override suspend fun recentUsage(limit: Int): List<UsageEntry> {
        val now = clock.nowMillis()
        return usageDao.between(from = now - 30L * 24 * 60 * 60 * 1000, to = now)
            .takeLast(limit)
            .map { it.asExternalModel() }
    }

    private fun startOfDayMillis(): Long =
        Instant.ofEpochMilli(clock.nowMillis())
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
}
