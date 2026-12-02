package com.create.agent.auto

import com.create.core.ai.LlmEvent
import com.create.core.ai.engine.LlmFailoverEngine
import com.create.core.ai.LlmRequest
import com.create.core.ai.ModelCatalogRepository
import com.create.core.ai.ProviderKeyRepository
import com.create.core.ai.UsageRepository
import com.create.core.chat.ApprovalRequested
import com.create.core.chat.AutoCodeEvent
import com.create.core.chat.AutoCodeLimits
import com.create.core.chat.AutoCodeRunner
import com.create.core.chat.AutoFinishReason
import com.create.core.chat.ChatTurn
import com.create.core.chat.ProjectFileRepository
import com.create.core.chat.Role
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.time.CreateClock
import com.create.core.model.Modality
import com.create.agent.tools.GitCheckpointManager
import com.create.agent.tools.ToolCall
import com.create.agent.tools.ToolExecutor
import com.create.agent.tools.ToolRisk
import com.create.data.files.mirror.ProjectMirror
import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * Motor Auto Code: bucle autónomo "mejor modelo + salto automático".
 *
 * Protocolo: cada paso responde con razonamiento y, si necesita actuar, UN
 * bloque ```create-tool con {"tool":"...","args":{...}}. Sin bloque = DONE.
 * Límites (30 pasos, 500k tokens, 15 min, coste máximo), detección de bucles,
 * checkpoints JGit por paso con vuelco al SAF, STOP inmediato y deduplicación
 * de tool calls vía executed_tool_calls.
 */
class AutoCodeEngine @Inject constructor(
    private val engine: LlmFailoverEngine,
    private val toolExecutor: ToolExecutor,
    private val providers: ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
    private val projectFiles: ProjectFileRepository,
    private val mirror: ProjectMirror,
    private val usage: UsageRepository,
    private val clock: CreateClock,
) : AutoCodeRunner {

    private val approvalResponse = AtomicReference<CompletableDeferred<Boolean>?>(null)
    private val stopped = AtomicBoolean(false)
    private val checkpoints = AtomicReference<GitCheckpointManager?>(null)

    override fun start(
        chatId: String,
        projectId: String,
        goal: String,
        limits: AutoCodeLimits,
        autoApprove: Boolean,
    ): Flow<AutoCodeEvent> = flow {
        stopped.set(false)
        val workspace: File = mirror.rootDir(projectId)
        workspace.mkdirs()
        val git = GitCheckpointManager(workspace)
        checkpoints.set(git)
        emit(AutoCodeEvent.Started(goal, workspace.absolutePath))

        val deadline = clock.nowMillis() + limits.deadlineMillis
        var usedTokens = 0L
        val recentCalls = ArrayDeque<String>()
        var step = 0

        git.snapshot(0, "inicio de sesión")

        val transcript = mutableListOf<ChatTurn>()
        transcript += ChatTurn(Role.USER, buildString {
            append("OBJETIVO:\n$goal\n\n")
            append("Trabajas SOLO dentro del workspace del proyecto. Responde con un razonamiento breve y, ")
            append("si necesitas actuar, un único bloque:\n```create-tool\n{\"tool\":\"...\",\"args\":{...}}\n```\n")
            append("Herramientas: ${toolExecutor.toolNames().joinToString(", ")}. ")
            append("Cuando el objetivo esté cumplido, responde SOLO un resumen, sin bloque create-tool.")
        })

        var finishReason: AutoFinishReason? = null
        var lastModelText = ""

        while (finishReason == null) {
            if (stopped.get()) {
                finishReason = AutoFinishReason.STOP
                break
            }
            if (step >= limits.maxSteps) {
                finishReason = AutoFinishReason.STEP_LIMIT
                break
            }
            if (clock.nowMillis() > deadline) {
                finishReason = AutoFinishReason.TIME_LIMIT
                break
            }
            if (limits.maxCostUsd != null) {
                val spent = usage.budgetState().spentTodayUsd
                if (spent >= limits.maxCostUsd) {
                    finishReason = AutoFinishReason.COST_LIMIT
                    break
                }
            }

            step += 1
            var stepTokens = 0L
            val modelId = bestModelId() ?: run {
                finishReason = AutoFinishReason.NO_MODEL
                break
            }

            val buffer = StringBuilder()
            try {
                engine.stream(
                    chatId = chatId,
                    request = LlmRequest(modelId = modelId, messages = transcript.toList()),
                ).collect { event ->
                    when (event) {
                        is LlmEvent.Token -> buffer.append(event.delta)
                        is LlmEvent.Completed -> stepTokens = (event.inputTokens ?: 0) + (event.outputTokens ?: 0)
                        is LlmEvent.Failed -> throw event.error
                        else -> Unit
                    }
                }
            } catch (cancellation: kotlin.coroutines.cancellation.CancellationException) {
                finishReason = AutoFinishReason.STOP
                break
            } catch (error: CreateError) {
                emit(AutoCodeEvent.Finished(AutoFinishReason.ERROR, error.messageText))
                finishReason = AutoFinishReason.ERROR
                break
            }
            usedTokens += stepTokens
            if (usedTokens > limits.maxTokens) {
                finishReason = AutoFinishReason.TOKEN_LIMIT
                break
            }

            lastModelText = buffer.toString()
            emit(AutoCodeEvent.Thought(step, lastModelText.take(2_000)))
            transcript += ChatTurn(Role.ASSISTANT, lastModelText)

            val call = parseToolCall(lastModelText)
            if (call == null) {
                finishReason = AutoFinishReason.DONE
                break
            }

            // Detección de bucles: misma firma de tool_call 3 veces seguidas.
            val signature = ToolExecutor.callHash("loop", call)
            recentCalls.addLast(signature)
            while (recentCalls.size > 3) recentCalls.removeFirst()
            if (recentCalls.size == 3 && recentCalls.toSet().size == 1) {
                finishReason = AutoFinishReason.LOOP_DETECTED
                break
            }

            // Aprobación humana para EXEC/NETWORK/DESTRUCTIVE.
            val risk = riskOf(call.tool)
            if (risk != ToolRisk.SAFE && !autoApprove) {
                emit(ApprovalRequested(step, call.tool, risk.name))
                val deferred = CompletableDeferred<Boolean>()
                approvalResponse.set(deferred)
                val approved = deferred.await()
                approvalResponse.set(null)
                if (!approved) {
                    transcript += ChatTurn(Role.TOOL, "[denegado por el usuario]")
                    emit(AutoCodeEvent.ToolUsed(step, call.tool, "denegado", risk.name, isError = true))
                    continue
                }
            }

            val result = toolExecutor.execute(
                chatId = chatId,
                workspace = workspace,
                call = call,
                approve = { _, _ -> true }, // la aprobación ya se gestionó arriba
            )
            emit(
                AutoCodeEvent.ToolUsed(step, call.tool, result.content.take(1_000), risk.name, result.isError),
            )
            transcript += ChatTurn(Role.TOOL, "[${call.tool}] ${result.content.take(2_000)}")

            // Vuelco best-effort de archivos tocados al SAF + checkpoint del paso.
            flushToSaf(projectId, workspace)
            val checkpoint = git.snapshot(step, "${call.tool}${if (result.isError) " (error)" else ""}")
            if (checkpoint is AppResult.Success) {
                emit(AutoCodeEvent.Checkpoint(step, checkpoint.data.commitId))
            }
        }

        val summary = buildString {
            append("Sesión Auto Code terminada ($finishReason) tras $step paso(s).")
            if (lastModelText.isNotBlank()) append("\n\nÚltima respuesta:\n").append(lastModelText.take(1_500))
        }
        emit(AutoCodeEvent.Finished(finishReason ?: AutoFinishReason.ERROR, summary))
    }

    private suspend fun flushToSaf(projectId: String, workspace: File) {
        workspace.walkTopDown()
            .filter { it.isFile && !it.path.contains("/.git/") && !it.path.contains("/.create/") }
            .take(200)
            .forEach { file ->
                val relative = file.relativeTo(workspace).path
                if (mirror.readLocal(projectId, relative) != null) {
                    runCatching { projectFiles.writeFile(projectId, relative, file.readText()) }
                }
            }
    }

    override fun respondApproval(approved: Boolean) {
        approvalResponse.get()?.complete(approved)
    }

    override fun stop() {
        stopped.set(true)
        approvalResponse.get()?.complete(false)
    }

    override fun revertStep(step: Int): AppResult<Unit> =
        checkpoints.get()?.revertToStep(step) ?: AppResult.Failure(
            CreateError.Bad(detail = "No hay sesión activa"),
        )

    override fun revertSession(): AppResult<Unit> =
        checkpoints.get()?.revertSession() ?: AppResult.Failure(
            CreateError.Bad(detail = "No hay sesión activa"),
        )

    private fun riskOf(toolName: String): ToolRisk = when (toolName) {
        "shell" -> ToolRisk.EXEC
        "web_fetch" -> ToolRisk.NETWORK
        else -> ToolRisk.SAFE
    }

    private suspend fun bestModelId(): String? =
        providers.providers()
            .mapNotNull { provider -> catalog.models(provider.id, Modality.TEXT).firstOrNull { it.enabled } }
            .firstOrNull()
            ?.id

    internal fun parseToolCall(text: String): ToolCall? {
        val regex = Regex("```create-tool\\s*\\n(\\{[\\s\\S]*?})\\s*```")
        val match = regex.find(text) ?: return null
        val json = runCatching {
            Json { ignoreUnknownKeys = true }.decodeFromString(JsonObject.serializer(), match.groupValues[1])
        }.getOrNull() ?: return null
        val tool = (json["tool"] as? JsonPrimitive)?.content ?: return null
        val args = (json["args"] as? JsonObject)?.jsonObject ?: JsonObject(emptyMap())
        return ToolCall(tool, args)
    }
}
