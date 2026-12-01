package com.create.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetPolicyTest {

    @Test
    fun `sin limite siempre permitido`() {
        assertEquals(BudgetDecision.Allowed, BudgetPolicy.evaluate(BudgetState(dailyLimitUsd = null, spentTodayUsd = 999.0)))
    }

    @Test
    fun `limite cero bloquea`() {
        assertEquals(BudgetDecision.Blocked, BudgetPolicy.evaluate(BudgetState(dailyLimitUsd = 0.0, spentTodayUsd = 0.0)))
    }

    @Test
    fun `aviso exactamente al 80 por ciento`() {
        val decision = BudgetPolicy.evaluate(BudgetState(dailyLimitUsd = 10.0, spentTodayUsd = 8.0))
        assertTrue(decision is BudgetDecision.Warning)
        assertEquals(10.0, (decision as BudgetDecision.Warning).limitUsd, 0.0001)
    }

    @Test
    fun `debajo del 80 por ciento permitido`() {
        assertEquals(BudgetDecision.Allowed, BudgetPolicy.evaluate(BudgetState(dailyLimitUsd = 10.0, spentTodayUsd = 7.99)))
    }

    @Test
    fun `corte al 100 por ciento`() {
        assertEquals(BudgetDecision.Blocked, BudgetPolicy.evaluate(BudgetState(dailyLimitUsd = 10.0, spentTodayUsd = 10.0)))
        assertEquals(BudgetDecision.Blocked, BudgetPolicy.evaluate(BudgetState(dailyLimitUsd = 10.0, spentTodayUsd = 12.0)))
    }
}
