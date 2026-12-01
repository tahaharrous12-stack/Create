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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Adaptador Gemini (Generative Language API, SSE con alt=sse). */
class GeminiAdapter @Inject constructor(
    private val client: OkHttpClient,
    baseUrl: String,
) : LlmPort, ModelListPort {

    private val base = baseUrl.trimEnd('/')

    @Serializable
    internal data class StreamChunk(
        val candidates: List<Candidate>? = null,
        val usageMetadata: Usage? = null,
        val error: ErrorBody? = null,
    )

    @Serializable
    internal data class Candidate(val content: Content? = null)

    @Serializable
    internal data class Content(val parts: List<Part>? = null, val role: String? = null)

    @Serializable
    internal data class Part(val text: String? = null, val functionCall: FunctionCall? = null)

    @Serializable
    internal data class FunctionCall(val name: String? = null, val args: JsonObject? = null)

    @Serializable
    internal data class Usage(
        @SerialName("promptTokenCount") val promptTokenCount: Long? = null,
        @SerialName("candidatesTokenCount") val candidatesTokenCount: Long? = null,
    )

    @Serializable
    internal data class ErrorBody(val code: Int? = null, val message: String? = null, val status: String? = null)

    @Serializable
    internal data class ModelList(val models: List<ModelEntry> = emptyList())

    @Serializable
    internal data class ModelEntry(
        val name: String,
        val displayName: String? = null,
        @SerialName("inputTokenLimit") val inputTokenLimit: Long? = null,
        @SerialName("supportedGenerationMethods") val supportedGenerationMethods: List<String> = emptyList(),
    )

    override fun stream(request: LlmRequest, apiKey: String): Flow<LlmEvent> = flow {
        val systemText = request.messages
            .filter { it.role == com.create.core.ai.Role.SYSTEM }
            .joinToString("\n") { it.content }
        val contents = request.messages
            .filter { it.role != com.create.core.ai.Role.SYSTEM }
            .map { turn ->
                buildJsonObject {
                    put("role", if (turn.role == com.create.core.ai.Role.ASSISTANT) "model" else "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", turn.content) })
                    })
                }
            }

        val body = buildJsonObject {
            put("contents", JsonArray(contents))
            if (systemText.isNotBlank()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", systemText) }) })
                })
            }
            val generation = buildJsonObject {
                request.maxTokens?.let { put("maxOutputTokens", it) }
                request.temperature?.let { put("temperature", it) }
            }
            if (generation.isNotEmpty()) put("generationConfig", generation)
            if (request.tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("functionDeclarations", buildJsonArray {
                            request.tools.forEach { tool ->
                                add(buildJsonObject {
                                    put("name", tool.name)
                                    put("description", tool.description)
                                    put("parameters", AgentJson.json.parseToJsonElement(tool.parametersJsonSchema))
                                })
                            }
                        })
                    })
                })
            }
        }

        val httpRequest = Request.Builder()
            .url("$base/v1beta/models/${request.modelId}:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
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
                    val chunk = runCatching { AgentJson.json.decodeFromString(StreamChunk.serializer(), data) }
                        .getOrElse { return@events true }
                    chunk.error?.let { throw toCreateError(it) }
                    val parts = chunk.candidates?.firstOrNull()?.content?.parts.orEmpty()
                    parts.forEach { part ->
                        part.text?.takeIf { it.isNotEmpty() }?.let { emit(LlmEvent.Token(it)) }
                        part.functionCall?.let { call ->
                            val argsJson = AgentJson.json.encodeToString(
                                JsonObject.serializer(),
                                call.args ?: buildJsonObject { },
                            )
                            emit(LlmEvent.ToolCallStarted(0, call.name ?: "", call.name ?: ""))
                            emit(LlmEvent.ToolCallDelta(0, argsJson))
                        }
                    }
                    chunk.usageMetadata?.let { usage ->
                        usage.promptTokenCount?.let { inputTokens = it }
                        usage.candidatesTokenCount?.let { outputTokens = it }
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
            .url("$base/v1beta/models")
            .header("x-goog-api-key", apiKey)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw HttpErrorMapper.fromResponse(response.code, response.body?.string(), response.header("Retry-After"))
            }
            val text = response.body?.string() ?: throw CreateError.Bad(detail = "Respuesta sin cuerpo")
            val parsed = AgentJson.json.decodeFromString(ModelList.serializer(), text)
            parsed.models
                .filter { "generateContent" in it.supportedGenerationMethods }
                .map { model ->
                    RemoteModel(
                        id = model.name.removePrefix("models/"),
                        displayName = model.displayName ?: model.name,
                        contextTokens = model.inputTokenLimit,
                    )
                }
        }
    }

    private fun toCreateError(error: ErrorBody): CreateError = when (error.status) {
        "UNAUTHENTICATED", "PERMISSION_DENIED" -> CreateError.Auth(detail = error.message)
        "RESOURCE_EXHAUSTED" -> CreateError.RateLimit()
        "NOT_FOUND" -> CreateError.Model(detail = error.message)
        "INVALID_ARGUMENT" -> {
            val lower = (error.message ?: "").lowercase()
            if ("context" in lower && ("length" in lower || "maximum" in lower || "token" in lower)) {
                CreateError.ContextWindow()
            } else {
                CreateError.Bad(detail = error.message)
            }
        }
        "INTERNAL", "UNAVAILABLE" -> CreateError.Server(code = error.code, detail = error.message)
        else -> CreateError.Bad(detail = error.message)
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
