package com.create.agent.tools

import com.create.core.common.result.CreateError
import kotlinx.serialization.json.JsonObject

/** Riesgo de una herramienta: pide aprobación humana salvo SAFE. */
enum class ToolRisk {
    SAFE,
    EXEC,
    NETWORK,
    DESTRUCTIVE,
}

data class ToolResult(
    val content: String,
    val isError: Boolean = false,
    val skipped: Boolean = false,
)

/**
 * Herramienta del agente. Los argumentos llegan como JSON; [run] recibe el
 * workspace del proyecto (mirror) ya confinado.
 */
interface Tool {

    val name: String

    val risk: ToolRisk

    fun run(workspace: java.io.File, args: JsonObject): ToolResult
}

data class ToolCall(val tool: String, val args: JsonObject)

/** Error de herramienta clasificado. */
class ToolException(val error: CreateError) : RuntimeException(error.messageText)
