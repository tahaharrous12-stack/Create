package com.create.agent.net

import com.create.core.ai.LlmEvent
import com.create.core.ai.LlmPort
import com.create.core.ai.LlmRequest
import com.create.core.ai.ModelListPort
import com.create.core.ai.RemoteModel
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.runAppResult
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Adaptador OpenAI-compatible: cubre NVIDIA (integrate.api.nvidia.com/v1),
 * OpenAI y cualquier proveedor "custom" con este protocolo.
 * El secreto viaja solo en el header Authorization; nunca en logs.
 */
class OpenAiCompatibleAdapter @Inject constructor(
    private val client: OkHttpClient,
    baseUrl: String,
) : LlmPort, ModelListPort {

    private val base = baseUrl.trimEnd('/')

    @Serializable
    internal data class Chunk(
        val choices: List<Choice>? = null,
        val usage: Usage? = null,
    )

    @Serializable
    internal data class Choice(val delta: Delta? = null)

    @Serializable
    internal data class Delta(
        val content: String? = null,
        @SerialName("tool_calls") val toolCalls: List<ToolCall>? = null,
    )

    @Serializable
    internal data class ToolCall(val index: Int? = null, val id: String? = null, val function: FunctionCall? = null)

    @Serializable
    internal data class FunctionCall(val name: String? = null, val arguments: String? = null)

    @Serializable
    internal data class Usage(
        @SerialName("prompt_tokens") val promptTokens: Long? = null,
        @SerialName("completion_tokens") val completionTokens: Long? = null,
    )

    @Serializable
    internal data class ModelList(val data: List<ModelEntry> = emptyList())

    @Serializable
    internal data class ModelEntry(val id: String, @SerialName("owned_by") val ownedBy: String? = null)

    override fun stream(request: LlmRequest, apiKey: String): Flow<LlmEvent> = flow {
        val body = buildJsonObject {
            put("model", request.modelId)
            put("messages", JsonArray(request.messages.map { turn ->
                buildJsonObject {
                    put("role", turn.role.name.lowercase())
                    put("content", turn.content)
                }
            }))
            put("stream", true)
            request.maxTokens?.let { put("max_tokens", it) }
            request.temperature?.let { put("temperature", it) }
            if (request.tools.isNotEmpty()) {
                put("tools", JsonArray(request.tools.map { tool ->
                    buildJsonObject {
                        put("type", "function")
                        put("function", buildJsonObject {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("parameters", AgentJson.json.parseToJsonElement(tool.parametersJsonSchema))
                        })
                    }
                }))
            }
        }

        val httpRequest = Request.Builder()
            .url("$base/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "text/event-stream")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        var inputTokens: Long? = null
        var outputTokens: Long? = null
        try {
            client.newCall(httpRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    throw HttpErrorMapper.fromResponse(
                        code = response.code,
                        body = response.body?.string(),
                        retryAfterHeader = response.header("Retry-After"),
                    )
                }
                val reader = response.body?.charStream()?.buffered()
                    ?: throw CreateError.Network()
                Sse.events(reader) { _, data ->
                    if (data == DONE) return@events true
                    val chunk = runCatching { AgentJson.json.decodeFromString(Chunk.serializer(), data) }
                        .getOrElse { return@events true }
                    val delta = chunk.choices?.firstOrNull()?.delta
                    delta?.content?.takeIf { it.isNotEmpty() }?.let { emit(LlmEvent.Token(it)) }
                    delta?.toolCalls?.forEach { toolCall ->
                        val index = toolCall.index ?: 0
                        if (toolCall.id != null || toolCall.function?.name != null) {
                            emit(LlmEvent.ToolCallStarted(index, toolCall.id ?: "", toolCall.function?.name ?: ""))
                        }
                        toolCall.function?.arguments?.takeIf { it.isNotEmpty() }?.let { args ->
                            emit(LlmEvent.ToolCallDelta(index, args))
                        }
                    }
                    chunk.usage?.let { usage ->
                        usage.promptTokens?.let { inputTokens = it }
                        usage.completionTokens?.let { outputTokens = it }
                    }
                    true
                }
            }
            emit(LlmEvent.Completed(inputTokens, outputTokens))
        } catch (e: java.io.IOException) {
            throw CreateError.Network(cause = e)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun listModels(apiKey: String): AppResult<List<RemoteModel>> = runAppResult {
        val request = Request.Builder()
            .url("$base/models")
            .header("Authorization", "Bearer $apiKey")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw HttpErrorMapper.fromResponse(response.code, response.body?.string(), response.header("Retry-After"))
            }
            val text = response.body?.string() ?: throw CreateError.Bad(detail = "Respuesta sin cuerpo")
            val parsed = AgentJson.json.decodeFromString(ModelList.serializer(), text)
            parsed.data.map { RemoteModel(id = it.id, displayName = it.id) }
        }
    }

    companion object {
        private const val DONE = "[DONE]"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
