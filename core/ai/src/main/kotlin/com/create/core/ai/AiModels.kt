package com.create.core.ai

import com.create.core.common.result.CreateError

enum class Role { SYSTEM, USER, ASSISTANT, TOOL }

data class ChatTurn(val role: Role, val content: String)

data class ToolSpec(
    val name: String,
    val description: String,
    /** JSON Schema del parámetro, como texto. */
    val parametersJsonSchema: String,
)

data class LlmRequest(
    val modelId: String,
    val messages: List<ChatTurn>,
    val tools: List<ToolSpec> = emptyList(),
    val maxTokens: Int? = null,
    val temperature: Double? = null,
)

/**
 * Eventos del stream. Los adaptadores NUNCA emiten Failed: fallan lanzando
 * CreateError para que el router decida el failover (solo antes del primer
 * token, regla aplicada por LlmFailoverEngine).
 */
sealed interface LlmEvent {

    data class Token(val delta: String) : LlmEvent

    data class ToolCallStarted(val index: Int, val callId: String, val name: String) : LlmEvent

    data class ToolCallDelta(val index: Int, val argsDelta: String) : LlmEvent

    data class Completed(val inputTokens: Long?, val outputTokens: Long?) : LlmEvent

    data class Failed(val error: CreateError) : LlmEvent

    /** Aviso del presupuesto diario al cruzar el 80%. */
    data class BudgetWarning(val spentUsd: Double, val limitUsd: Double) : LlmEvent
}
