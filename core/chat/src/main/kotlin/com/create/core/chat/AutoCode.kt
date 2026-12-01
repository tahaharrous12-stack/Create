package com.create.core.chat

import com.create.core.common.result.AppResult
import kotlinx.coroutines.flow.Flow

data class AutoCodeLimits(
    val maxSteps: Int = 30,
    val maxTokens: Long = 500_000,
    val deadlineMillis: Long = 15 * 60_000,
    val maxCostUsd: Double? = 2.0,
)

enum class AutoFinishReason {
    DONE,
    STOP,
    STEP_LIMIT,
    TOKEN_LIMIT,
    TIME_LIMIT,
    COST_LIMIT,
    LOOP_DETECTED,
    NO_MODEL,
    ERROR,
}

sealed interface AutoCodeEvent {

    data class Started(val goal: String, val workspacePath: String) : AutoCodeEvent

    data class Thought(val step: Int, val text: String) : AutoCodeEvent

    data class ApprovalRequested(val step: Int, val tool: String, val risk: String) : AutoCodeEvent

    data class ToolUsed(val step: Int, val tool: String, val summary: String, val risk: String, val isError: Boolean) : AutoCodeEvent

    data class Checkpoint(val step: Int, val commitId: String) : AutoCodeEvent

    data class Finished(val reason: AutoFinishReason, val summary: String) : AutoCodeEvent
}

/**
 * Sesión Auto Code: autónoma, con límites (30 pasos, 500k tokens, 15 min,
 * coste máximo), checkpoints por paso y STOP.
 */
interface AutoCodeRunner {

    fun start(chatId: String, projectId: String, goal: String, limits: AutoCodeLimits, autoApprove: Boolean): Flow<AutoCodeEvent>

    fun respondApproval(approved: Boolean)

    fun stop()

    fun revertStep(step: Int): AppResult<Unit>

    fun revertSession(): AppResult<Unit>
}
