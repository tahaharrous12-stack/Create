package com.create.agent.tools

import com.create.agent.toolchains.BuildAppTool
import com.create.agent.toolchains.PkgCheckTool
import com.create.agent.toolchains.PkgListTool
import com.create.agent.toolchains.PkgRollbackTool
import com.create.agent.toolchains.PkgUpdateTool
import com.create.core.common.time.CreateClock
import com.create.data.db.dao.ToolCallDao
import com.create.data.db.entity.ExecutedToolCallEntity
import com.create.sandbox.SandboxPolicy
import com.create.sandbox.ShellRunner
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject

/**
 * Ejecuta tool calls con dos garantías de la especificación:
 * 1. Un tool_call NUNCA se ejecuta dos veces: hash determinista
 *    (chatId + herramienta + argumentos) contra la tabla executed_tool_calls.
 * 2. EXEC/NETWORK/DESTRUCTIVE requieren aprobación humana (o política
 *    auto-aprobar activada en Ajustes).
 */
class ToolExecutor @Inject constructor(
    private val toolCallDao: ToolCallDao,
    private val shellRunner: ShellRunner,
    private val okHttpClient: okhttp3.OkHttpClient,
    private val policy: SandboxPolicy,
    private val pkgManager: com.create.agent.toolchains.PackageManager,
    private val buildManager: com.create.agent.toolchains.BuildManager,
    private val pluginRegistry: com.create.agent.plugins.PluginRegistry,
    private val clock: CreateClock,
) {

    private val baseTools: Map<String, Tool> = listOf<Tool>(
        FsReadTool(),
        FsWriteTool(),
        FsListTool(),
        GrepTool(),
        GlobTool(),
        ShellTool(shellRunner),
        WebFetchTool(okHttpClient, policy),
        PkgListTool(pkgManager),
        PkgCheckTool(pkgManager),
        PkgUpdateTool(pkgManager),
        PkgRollbackTool(pkgManager),
        BuildAppTool(buildManager),
    ).associateBy { it.name }

    private val tools: Map<String, Tool> by lazy {
        val plugins = runCatching {
            pluginRegistry.tools(File(System.getProperty("create.plugins.dir", "/nonexistent")))
        }.getOrDefault(emptyList())
        baseTools + plugins.associateBy { it.name }
    }

    fun toolNames(): List<String> = tools.keys.toList()

    fun toolSpecsJson(): String = tools.values.joinToString(",") { tool ->
        """{"name":"${tool.name}","risk":"${tool.risk}"}"""
    }

    suspend fun execute(
        chatId: String,
        workspace: File,
        call: ToolCall,
        approve: suspend (ToolRisk, String) -> Boolean,
    ): ToolResult {
        val tool = tools[call.tool]
            ?: return ToolResult("Herramienta desconocida: ${call.tool}", isError = true)

        if (toolCallDao.wasExecuted(chatId, callHash(chatId, call))) {
            return ToolResult("SKIPPED: ya ejecutado (deduplicación executed_tool_calls)", skipped = true)
        }

        if (tool.risk != ToolRisk.SAFE) {
            val approved = approve(tool.risk, call.tool)
            if (!approved) {
                return ToolResult("DENEGADO por el usuario (${tool.risk})", isError = true)
            }
        }

        val result = runCatching { tool.run(workspace, call.args) }
            .getOrElse { throwable -> ToolResult("Error: ${throwable.message}", isError = true) }

        // Registro post-ejecución: si el hash ya existía (carrera), devuelve -1 y
        // se reporta como saltado para no duplicar efectos.
        val inserted = toolCallDao.insert(
            ExecutedToolCallEntity(
                chatId = chatId,
                callHash = callHash(chatId, call),
                toolName = call.tool,
                executedAt = clock.nowMillis(),
            ),
        )
        if (inserted == -1L) {
            return ToolResult("SKIPPED: ya ejecutado (deduplicación executed_tool_calls)", skipped = true)
        }
        return result
    }

    companion object {

        fun callHash(chatId: String, call: ToolCall): String {
            val canonical = "$chatId|${call.tool}|${call.args.toString().replace(Regex("\\s"), "")}"
            return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }
    }
}
