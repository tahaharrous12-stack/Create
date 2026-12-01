package com.create.core.ai

/** Estado del presupuesto diario (USD). */
data class BudgetState(
    val dailyLimitUsd: Double? = null,
    val spentTodayUsd: Double = 0.0,
)

sealed interface BudgetDecision {

    data object Allowed : BudgetDecision

    data class Warning(val spentUsd: Double, val limitUsd: Double) : BudgetDecision

    data object Blocked : BudgetDecision
}

/** Presupuesto diario: aviso al 80% y corte al 100%. Sin límite = Allowed. */
object BudgetPolicy {

    const val WARNING_RATIO = 0.8

    fun evaluate(state: BudgetState): BudgetDecision {
        val limit = state.dailyLimitUsd ?: return BudgetDecision.Allowed
        if (limit <= 0.0) return BudgetDecision.Blocked
        return when {
            state.spentTodayUsd >= limit -> BudgetDecision.Blocked
            state.spentTodayUsd >= limit * WARNING_RATIO ->
                BudgetDecision.Warning(state.spentTodayUsd, limit)
            else -> BudgetDecision.Allowed
        }
    }
}
