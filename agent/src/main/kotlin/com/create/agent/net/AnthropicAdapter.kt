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
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Adaptador Anthropic (Messages API, SSE). CUSTOM con baseUrl propio usa este mismo código. */
class AnthropicAdapter @Inject constructor(
    private val client: OkHttpClient,
    baseUrl: String,
) : LlmPort, ModelListPort {

    private val base = baseUrl.trimEnd('/')

    @Serializable
    internal data class StreamEvent(
        val type: String? = null,
        val index: Int? = null,
        val message: MessageInfo? = null,
        val contentBlock: Block? = null,
        val delta: Delta? = null,
        val usage: Usage? = null,
        val error: ErrorBody? = null,
    )

    @Serializable
    internal data class MessageInfo(val usage: Usage? = null)

    @Serializable
    internal data class Block(val type: String? = null, val id: String? = null, val name: String? = null)

    @Serializable
    internal data class Delta(
        val type: String? = null,
        val text: String? = null,
        @SerialName("partial_json") val partialJson: String? = null,
    )

    @Serializable
    internal data class Usage(
        @SerialName("input_tokens") val inputTokens: Long? = null,
        @SerialName("output_tokens") val outputTokens: Long? = null,
    )

    @Serializable
    internal data class ErrorBody(val type: String? = null, val message: String? = null)

    @Serializable
    internal data class ModelList(val data: List<ModelEntry> = emptyList())

    @Serializable
    internal data class ModelEntry(val id: String, @SerialName("display_name") val displayName: String? = null)

    override fun stream(request: LlmRequest, apiKey: String): Flow<LlmEvent> = flow {
        val systemText = request.messages
            .filter { it.role == com.create.core.ai.Role.SYSTEM }
            .joinToString("\n") { it.content }
        val messages = request.messages
            .filter { it.role != com.create.core.ai.Role.SYSTEM }
            .map { turn ->
                buildJsonObject {
                    put("role", turn.role.name.lowercase())
                    put("content", turn.content)
                }
            }

        val body = buildJsonObject {
            put("model", request.modelId)
            put("max_tokens", request.maxTokens ?: DEFAULT_MAX_TOKENS)
            if (systemText.isNotBlank()) put("system", systemText)
            put("messages", JsonArray(messages))
            put("stream", true)
            if (request.tools.isNotEmpty()) {
                put("tools", JsonArray(request.tools.map { tool ->
                    buildJsonObject {
                        put("name", tool.name)
                        put("description", tool.description)
                        put("input_schema", AgentJson.json.parseToJsonElement(tool.parametersJsonSchema))
                    }
                }))
            }
        }

        val httpRequest = Request.Builder()
            .url("$base/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .header("Accept", "text/event-stream")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        var inputTokens: Long? = null
        var outputTokens: Long? = null
        val blockTypes = HashMap<Int, String>()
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
                    val event = runCatching { AgentJson.json.decodeFromString(StreamEvent.serializer(), data) }
                        .getOrElse { return@events true }
                    event.error?.let { throw toCreateError(it) }
                    when (event.type) {
                        "message_start" -> event.message?.usage?.inputTokens?.let { inputTokens = it }
                        "content_block_start" -> {
                            val block = event.contentBlock
                            val index = event.index ?: 0
                            blockTypes[index] = block?.type ?: "text"
                            if (block?.type == "tool_use") {
                                emit(LlmEvent.ToolCallStarted(index, block.id ?: "", block.name ?: ""))
                            }
                        }
                        "content_block_delta" -> {
                            val index = event.index ?: 0
                            when (event.delta?.type) {
                                "text_delta" -> event.delta.text?.takeIf { it.isNotEmpty() }?.let { emit(LlmEvent.Token(it)) }
                                "input_json_delta" -> event.delta.partialJson?.takeIf { it.isNotEmpty() }?.let {
                                    emit(LlmEvent.ToolCallDelta(index, it))
                                }
                            }
                        }
                        "message_delta" -> event.usage?.outputTokens?.let { outputTokens = it }
                    }
                    event.type != "message_stop"
                }
            }
            emit(LlmEvent.Completed(inputTokens, outputTokens))
        } catch (e: java.io.IOException) {
            throw CreateError.Network(cause = e)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun listModels(apiKey: String): AppResult<List<RemoteModel>> = runAppResult {
        val request = Request.Builder()
            .url("$base/v1/models?limit=1000")
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw HttpErrorMapper.fromResponse(response.code, response.body?.string(), response.header("Retry-After"))
            }
            val text = response.body?.string() ?: throw CreateError.Bad(detail = "Respuesta sin cuerpo")
            val parsed = AgentJson.json.decodeFromString(ModelList.serializer(), text)
            parsed.data.map { RemoteModel(id = it.id, displayName = it.displayName ?: it.id) }
        }
    }

    private fun toCreateError(error: ErrorBody): CreateError = when (error.type) {
        "authentication_error", "permission_error" -> CreateError.Auth(detail = error.message)
        "rate_limit_error" -> CreateError.RateLimit()
        "billing_error" -> CreateError.Quota(detail = error.message)
        "not_found_error" -> CreateError.Model(detail = error.message)
        "overloaded_error", "api_error" -> CreateError.Server(detail = error.message)
        "invalid_request_error" -> {
            val lower = (error.message ?: "").lowercase()
            if ("context" in lower && ("length" in lower || "maximum" in lower)) {
                CreateError.ContextWindow()
            } else {
                CreateError.Bad(detail = error.message)
            }
        }
        else -> CreateError.Bad(detail = error.message)
    }

    companion object {
        private const val DEFAULT_MAX_TOKENS = 4096
        private const val ANTHROPIC_VERSION = "2023-06-01"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
