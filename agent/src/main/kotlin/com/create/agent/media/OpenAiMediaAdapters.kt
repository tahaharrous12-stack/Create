package com.create.agent.media

import com.create.core.ai.GeneratedImage
import com.create.core.ai.ImageGenerationPort
import com.create.core.ai.VideoGenerationPort
import com.create.core.ai.VideoJobRemote
import com.create.core.ai.VideoJobState
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.runAppResult
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Adaptador de imágenes para proveedores OpenAI-compatibles (POST /v1/images/generations). */
class OpenAiImageAdapter(
    private val client: OkHttpClient,
    baseUrl: String,
    private val modelId: String,
) : ImageGenerationPort {

    private val base = baseUrl.trimEnd('/')

    @Serializable
    internal data class ImageResponse(val data: List<ImageEntry> = emptyList())

    @Serializable
    internal data class ImageEntry(val b64_json: String? = null, val url: String? = null)

    override fun generate(prompt: String, count: Int, apiKey: String): AppResult<List<GeneratedImage>> = runAppResult {
        val body = """{"model":"$modelId","prompt":${jsonString(prompt)},"n":$count}"""
        val request = Request.Builder()
            .url("$base/images/generations")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw com.create.agent.net.HttpErrorMapper.fromResponse(
                    response.code,
                    response.body?.string(),
                    response.header("Retry-After"),
                )
            }
            val text = response.body?.string() ?: throw CreateError.Bad(detail = "Respuesta sin cuerpo")
            val parsed = com.create.agent.net.AgentJson.json.decodeFromString(ImageResponse.serializer(), text)
            parsed.data.mapNotNull { entry ->
                entry.b64_json?.let { b64 ->
                    GeneratedImage(
                        bytes = java.util.Base64.getDecoder().decode(b64),
                        mimeType = "image/png",
                    )
                }
            }.ifEmpty { throw CreateError.Bad(detail = "El proveedor no devolvió imágenes") }
        }
    }

    private fun jsonString(value: String): String {
        val escaped = value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        return "\"$escaped\""
    }
}

/**
 * Adaptador de vídeo para endpoints "estilo jobs" OpenAI-compatibles:
 * POST /v1/videos → {id}; GET /v1/videos/{id} → {status, progress, error};
 * GET /v1/videos/{id}/content → bytes. Proveedores sin esta API devolverán
 * 404 y el router lo tratará como "no soportado".
 */
class OpenAiVideoAdapter(
    private val client: OkHttpClient,
    baseUrl: String,
    private val modelId: String,
) : VideoGenerationPort {

    private val base = baseUrl.trimEnd('/')

    @Serializable
    internal data class VideoJobResponse(
        val id: String,
        val status: String = "queued",
        val progress: Double? = null,
        val error: VideoError? = null,
    )

    @Serializable
    internal data class VideoError(val message: String? = null)

    private fun stateOf(raw: String): VideoJobState = when (raw.lowercase()) {
        "queued", "pending" -> VideoJobState.PENDING
        "running", "processing", "in_progress" -> VideoJobState.RUNNING
        "succeeded", "completed", "done" -> VideoJobState.DONE
        else -> VideoJobState.ERROR
    }

    override fun createJob(prompt: String, apiKey: String): AppResult<String> = runAppResult {
        val body = """{"model":"$modelId","prompt":${promptJson(prompt)}}"""
        val request = Request.Builder()
            .url("$base/videos")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw com.create.agent.net.HttpErrorMapper.fromResponse(
                    response.code,
                    response.body?.string(),
                    response.header("Retry-After"),
                )
            }
            val text = response.body?.string() ?: throw CreateError.Bad(detail = "Respuesta sin cuerpo")
            val parsed = com.create.agent.net.AgentJson.json.decodeFromString(VideoJobResponse.serializer(), text)
            parsed.id
        }
    }

    override fun pollJob(jobId: String, apiKey: String): AppResult<VideoJobRemote> = runAppResult {
        val request = Request.Builder().url("$base/videos/$jobId").header("Authorization", "Bearer $apiKey").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw com.create.agent.net.HttpErrorMapper.fromResponse(response.code, response.body?.string())
            }
            val text = response.body?.string() ?: throw CreateError.Bad(detail = "Respuesta sin cuerpo")
            val parsed = com.create.agent.net.AgentJson.json.decodeFromString(VideoJobResponse.serializer(), text)
            VideoJobRemote(
                jobId = parsed.id,
                state = stateOf(parsed.status),
                progressPercent = parsed.progress?.times(100)?.toInt(),
                errorText = parsed.error?.message,
            )
        }
    }

    override fun download(jobId: String, apiKey: String): AppResult<ByteArray> = runAppResult {
        val request = Request.Builder().url("$base/videos/$jobId/content").header("Authorization", "Bearer $apiKey").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw com.create.agent.net.HttpErrorMapper.fromResponse(response.code, response.body?.string())
            }
            response.body?.bytes() ?: throw CreateError.Bad(detail = "Sin contenido")
        }
    }

    private fun promptJson(value: String): String {
        val escaped = value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        return "\"$escaped\""
    }
}
