package com.create.core.ai

import com.create.core.common.result.AppResult
import com.create.core.model.Provider

data class GeneratedImage(val bytes: ByteArray, val mimeType: String)

enum class VideoJobState { PENDING, RUNNING, DONE, ERROR }

data class VideoJobRemote(
    val jobId: String,
    val state: VideoJobState,
    val progressPercent: Int? = null,
    val errorText: String? = null,
)

/**
 * Puertos de generación de imagen y vídeo. Un proveedor que no ofrece
 * generación devuelve null desde su resolver; las secciones lo indican.
 */
interface ImageGenerationPort {

    fun generate(prompt: String, count: Int, apiKey: String): AppResult<List<GeneratedImage>>
}

interface VideoGenerationPort {

    fun createJob(prompt: String, apiKey: String): AppResult<String>

    fun pollJob(jobId: String, apiKey: String): AppResult<VideoJobRemote>

    fun download(jobId: String, apiKey: String): AppResult<ByteArray>
}

interface ImagePortResolver {

    /** null si el proveedor no admite generación de imágenes. */
    fun port(provider: Provider): ImageGenerationPort?
}

interface VideoPortResolver {

    /** null si el proveedor no admite generación de vídeo. */
    fun port(provider: Provider): VideoGenerationPort?
}

data class GeneratedImageFile(val path: String, val prompt: String, val createdAt: Long)

/** Auto Image: genera con el mejor modelo y salta a otro si falla o se agota. */
interface ImageGenerationService {

    suspend fun generate(
        projectId: String,
        prompt: String,
        count: Int = 1,
        enhancePrompt: Boolean = false,
        variationOf: String? = null,
    ): AppResult<List<GeneratedImageFile>>

    fun gallery(projectId: String): List<GeneratedImageFile>

    fun hasImageSupport(): Boolean
}

data class VideoJobInfo(
    val jobId: String,
    val projectId: String,
    val prompt: String,
    val providerId: String?,
    val state: VideoJobState,
    val progressPercent: Int? = null,
    val resultPath: String? = null,
    val errorText: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Auto Video: jobs asíncronos (crear, consultar, descargar) con WorkManager. */
interface VideoJobService {

    /** Crea el job (failover solo ANTES de crear); devuelve jobId. */
    suspend fun create(projectId: String, prompt: String): AppResult<String>

    fun jobs(projectId: String? = null): List<VideoJobInfo>

    suspend fun refresh(jobId: String): AppResult<VideoJobInfo>

    /** Descarga el resultado cuando el job está DONE. */
    suspend fun download(jobId: String): AppResult<String>

    fun schedulePolling(jobId: String)
}
