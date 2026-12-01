package com.create.data.providers.repo

import com.create.core.ai.BudgetDecision
import com.create.core.ai.BudgetPolicy
import com.create.data.providers.FakeBudgetStore
import com.create.data.providers.FakeModelDao
import com.create.data.providers.FakeUsageDao
import com.create.data.providers.MutableClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class UsageRepositoryImplTest {

    private lateinit var usageDao: FakeUsageDao
    private lateinit var modelDao: FakeModelDao
    private lateinit var budgetStore: FakeBudgetStore
    private lateinit var clock: MutableClock
    private lateinit var repository: UsageRepositoryImpl

    @Before
    fun setUp() {
        usageDao = FakeUsageDao()
        modelDao = FakeModelDao()
        budgetStore = FakeBudgetStore(limit = 1.0)
        clock = MutableClock(now = 5_000_000)
        repository = UsageRepositoryImpl(usageDao, modelDao, budgetStore, clock)
    }

    @Test
    fun `el coste se calcula con los precios del catalogo`() = runTest {
        modelDao.upsertAll(
            listOf(
                com.create.data.db.entity.ModelEntity(
                    providerId = "nvidia",
                    modelId = "glm-5.3",
                    displayName = "GLM",
                    inputPricePer1M = 1.0,
                    outputPricePer1M = 2.0,
                    rank = 0,
                ),
            ),
        )
        repository.recordUsage(chatId = "c1", providerId = "nvidia", modelId = "glm-5.3", inputTokens = 1_000_000, outputTokens = 500_000)
        val state = repository.budgetState()
        assertEquals(1.0 + 1.0, state.spentTodayUsd, 0.0001) // 1M*1.0 + 0.5M*2.0
    }

    @Test
    fun `corte al 100 por ciento del presupuesto`() = runTest {
        budgetStore.limit = 1.0
        // Sin precios el coste del registro es 0; simulamos gasto insertando directamente.
        usageDao.insert(
            com.create.data.db.entity.UsageLedgerEntity(ts = clock.nowMillis(), providerId = "nvidia", modelId = "m", costUsd = 1.5),
        )
        val blocked = repository.budgetState()
        assertEquals(1.5, blocked.spentTodayUsd, 0.0001)
        assertEquals(BudgetDecision.Blocked, BudgetPolicy.evaluate(blocked))
    }

    @Test
    fun `sin limite siempre permitido`() = runTest {
        budgetStore.limit = null
        val state = repository.budgetState()
        assertEquals(BudgetDecision.Allowed, BudgetPolicy.evaluate(state))
    }

    @Test
    fun `el gasto de ayer no cuenta para hoy`() = runTest {
        val ayer = clock.nowMillis() - 24L * 60 * 60 * 1000
        usageDao.insert(
            com.create.data.db.entity.UsageLedgerEntity(ts = ayer, providerId = "nvidia", modelId = "m", costUsd = 9.0),
        )
        val state = repository.budgetState()
        assertEquals(0.0, state.spentTodayUsd, 0.0001)
    }
}
