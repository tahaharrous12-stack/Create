package com.create.agent.media

import com.create.core.ai.GeneratedImage
import com.create.core.ai.ImageGenerationService
import com.create.core.ai.ImageGenerationPort
import com.create.core.ai.ImagePortResolver
import com.create.core.ai.LlmEvent
import com.create.core.ai.engine.LlmFailoverEngine
import com.create.core.ai.LlmRequest
import com.create.core.ai.ModelCatalogRepository
import com.create.core.ai.ProviderKeyRepository
import com.create.core.ai.UsageRepository
import com.create.core.ai.VideoGenerationPort
import com.create.core.ai.VideoJobInfo
import com.create.core.ai.VideoJobService
import com.create.core.ai.VideoJobState
import com.create.core.ai.VideoPortResolver
import com.create.core.common.io.AtomicFiles
import com.create.core.common.io.JsonLines
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.runAppResult
import com.create.core.common.time.CreateClock
import com.create.core.model.Modality
import com.create.core.model.ProviderType
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow

/** Resuelve puertos de media: solo OpenAI-compatible/custom; otros → null. */
@Singleton
class MediaPortResolvers @Inject constructor(
    private val client: okhttp3.OkHttpClient,
    private val catalog: ModelCatalogRepository,
) {

    internal fun bestModel(providerId: String, modality: Modality): String? =
        catalog.models(providerId, modality).firstOrNull { it.enabled }?.id

    internal fun imagePort(provider: com.create.core.model.Provider): ImageGenerationPort? = when (provider.type) {
        ProviderType.OPENAI_COMPATIBLE, ProviderType.CUSTOM ->
            bestModel(provider.id, Modality.IMAGE)?.let { modelId ->
                OpenAiImageAdapter(client, provider.baseUrl ?: return null, modelId)
            }
        else -> null
    }

    internal fun videoPort(provider: com.create.core.model.Provider): VideoGenerationPort? = when (provider.type) {
        ProviderType.OPENAI_COMPATIBLE, ProviderType.CUSTOM ->
            bestModel(provider.id, Modality.VIDEO)?.let { modelId ->
                OpenAiVideoAdapter(client, provider.baseUrl ?: return null, modelId)
            }
        else -> null
    }
}

/** Adapter de imagen para el contrato ImagePortResolver. */
@Singleton
class MediaImagePortResolver @Inject constructor(
    private val resolvers: MediaPortResolvers,
) : ImagePortResolver {

    override fun port(provider: com.create.core.model.Provider): ImageGenerationPort? =
        resolvers.imagePort(provider)
}

/** Adapter de vídeo para el contrato VideoPortResolver. */
@Singleton
class MediaVideoPortResolver @Inject constructor(
    private val resolvers: MediaPortResolvers,
) : VideoPortResolver {

    override fun port(provider: com.create.core.model.Provider): VideoGenerationPort? =
        resolvers.videoPort(provider)
}

/** Router de imagen: mejor modelo con primera clave sana → siguiente modelo → siguiente proveedor. */
class ImageGenerationRouter @Inject constructor(
    private val providers: ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
    private val resolvers: ImagePortResolver,
    private val usage: UsageRepository,
) {

    suspend fun generate(prompt: String, count: Int): AppResult<List<GeneratedImage>> {
        val candidates = providers.providers()
            .flatMap { provider ->
                catalog.models(provider.id, Modality.IMAGE)
                    .filter { it.enabled }
                    .sortedBy { it.rank }
                    .map { model -> Triple(provider, model, resolvers.port(provider)) }
            }
            .filter { it.third != null }
            .sortedBy { it.second.rank }

        if (candidates.isEmpty()) {
            return AppResult.Failure(
                CreateError.Bad(detail = "Ningún proveedor disponible ofrece generación de imágenes"),
            )
        }

        var lastError: CreateError? = null
        for ((provider, model, port) in candidates) {
            val key = providers.keys(provider.id).firstOrNull { it.status == com.create.core.model.KeyStatus.HEALTHY }
                ?: continue
            val secret = providers.decryptKey(key.keyId).getOrNull() ?: continue

            val result = runCatching { (port!!).generate(prompt, count, secret) }.getOrElse {
                lastError = CreateError.Bad(detail = it.message ?: "error de imagen")
                continue
            }
            result.onFailure { error ->
                lastError = error
            }.onSuccess { images ->
                usage.recordUsage(null, provider.id, model.id, null, null)
                return AppResult.Success(images)
            }
        }
        return AppResult.Failure(lastError ?: CreateError.Bad(detail = "No se pudo generar la imagen"))
    }
}

/** Mejora opcional de prompt con el modelo de texto actual. */
class ImagePromptEnhancer @Inject constructor(
    private val engine: LlmFailoverEngine,
) {

    suspend fun enhance(prompt: String): String {
        val request = LlmRequest(
            modelId = "",
            messages = listOf(
                com.create.core.ai.ChatTurn(
                    com.create.core.ai.Role.SYSTEM,
                    "Eres un experto en prompts de imagen. Reescribe el prompt del usuario " +
                        "añadiendo sujeto, estilo, composición e iluminación. Responde SOLO el prompt final.",
                ),
                com.create.core.ai.ChatTurn(com.create.core.ai.Role.USER, prompt),
            ),
        )
        var text = StringBuilder()
        engine.stream("image-prompt", request).collect { event ->
            if (event is LlmEvent.Token) text.append(event.delta)
        }
        val result = text.toString().trim()
        return result.ifBlank { prompt }
    }
}

@Serializable
internal data class ImageGalleryRecord(
    val projectId: String,
    val path: String,
    val prompt: String,
    val createdAt: Long,
)

@Serializable
internal data class VideoJobRecord(
    val jobId: String,
    val projectId: String,
    val prompt: String,
    val providerId: String? = null,
    val state: String = "PENDING",
    val progressPercent: Int? = null,
    val resultPath: String? = null,
    val errorText: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Auto Image completo: genera, guarda en exports/images/<proyecto>/ y mantiene
 * la galería por proyecto en JSONL.
 */
@Singleton
class DefaultImageGenerationService @Inject constructor(
    private val router: ImageGenerationRouter,
    private val enhancer: ImagePromptEnhancer,
    private val providers: ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
    private val filesRoot: File,
    private val clock: CreateClock,
) : ImageGenerationService {

    private fun galleryIndex(): File = File(filesRoot, "gallery/index.jsonl")

    private fun imagesDir(projectId: String): File = File(filesRoot, "gallery/$projectId")

    override suspend fun generate(
        projectId: String,
        prompt: String,
        count: Int,
        enhancePrompt: Boolean,
        variationOf: String?,
    ): AppResult<List<GeneratedImageFile>> = runAppResult {
        val finalPrompt = when {
            variationOf != null -> "$variationOf — variación: $prompt"
            enhancePrompt -> enhancer.enhance(prompt)
            else -> prompt
        }
        val images = router.generate(finalPrompt, count).getOrThrow()
        images.mapIndexed { index, image ->
            val dir = imagesDir(projectId)
            dir.mkdirs()
            val file = File(dir, "${clock.nowMillis()}-$index.png")
            AtomicFiles.writeBytes(file, image.bytes)
            val record = ImageGalleryRecord(projectId, file.absolutePath, finalPrompt, clock.nowMillis())
            JsonLines(galleryIndex(), ImageGalleryRecord.serializer()).append(record)
            GeneratedImageFile(file.absolutePath, finalPrompt, record.createdAt)
        }
    }

    override fun gallery(projectId: String): List<GeneratedImageFile> =
        JsonLines(galleryIndex(), ImageGalleryRecord.serializer())
            .readAll()
            .filter { it.projectId == projectId }
            .map { GeneratedImageFile(it.path, it.prompt, it.createdAt) }
            .sortedByDescending { it.createdAt }

    override fun hasImageSupport(): Boolean =
        providers.providers().any { provider ->
            catalog.models(provider.id, Modality.IMAGE).any { it.enabled } &&
                providers.keys(provider.id).isNotEmpty()
        }
}

/** Auto Video: crear → poll (WorkManager) → descargar. Failover solo al crear. */
@Singleton
class DefaultVideoJobService @Inject constructor(
    private val providers: ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
    private val resolvers: VideoPortResolver,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val filesRoot: File,
    private val clock: CreateClock,
) : VideoJobService {

    private fun jobsFile(): File = File(filesRoot, "jobs/index.jsonl")

    private fun videoDir(projectId: String): File = File(filesRoot, "exports/video/$projectId")

    override suspend fun create(projectId: String, prompt: String): AppResult<String> = runAppResult {
        val candidates = providers.providers()
            .filter { catalog.models(it.id, Modality.VIDEO).any { model -> model.enabled } }
        if (candidates.isEmpty()) {
            throw CreateError.Bad(detail = "Ningún proveedor disponible ofrece generación de vídeo")
        }
        var lastError: CreateError? = null
        for (provider in candidates) {
            val port = resolvers.port(provider) ?: continue
            val key = providers.keys(provider.id).firstOrNull { it.status == com.create.core.model.KeyStatus.HEALTHY } ?: continue
            val secret = providers.decryptKey(key.keyId).getOrNull() ?: continue
            val created = runCatching { port.createJob(prompt, secret) }.getOrElse {
                lastError = CreateError.Bad(detail = it.message)
                continue
            }
            created.onSuccess { jobId ->
                JsonLines(jobsFile(), VideoJobRecord.serializer()).append(
                    VideoJobRecord(
                        jobId = jobId,
                        projectId = projectId,
                        prompt = prompt,
                        providerId = provider.id,
                        state = VideoJobState.PENDING.name,
                        createdAt = clock.nowMillis(),
                        updatedAt = clock.nowMillis(),
                    ),
                )
                return@runAppResult jobId
            }.onFailure { error -> lastError = error }
        }
        throw lastError ?: CreateError.Bad(detail = "No se pudo crear el job de vídeo")
    }

    private fun all(): List<VideoJobRecord> =
        JsonLines(jobsFile(), VideoJobRecord.serializer()).readAll()

    private fun recordOf(jobId: String): VideoJobRecord? =
        all().lastOrNull { it.jobId == jobId }

    override fun jobs(projectId: String?): List<VideoJobInfo> =
        all()
            .filter { projectId == null || it.projectId == projectId }
            .map { it.toInfo() }
            .sortedByDescending { it.createdAt }

    override suspend fun refresh(jobId: String): AppResult<VideoJobInfo> = runAppResult {
        val record = recordOf(jobId) ?: error("Job inexistente: $jobId")
        if (record.state == VideoJobState.DONE.name || record.state == VideoJobState.ERROR.name) {
            return@runAppResult record.toInfo()
        }
        val providerId = record.providerId ?: error("Job sin proveedor")
        val provider = providers.providers().firstOrNull { it.id == providerId }
            ?: error("Proveedor desaparecido: $providerId")
        val port = resolvers.port(provider) ?: error("El proveedor ya no admite vídeo")
        val key = providers.keys(providerId).firstOrNull { it.status == com.create.core.model.KeyStatus.HEALTHY } ?: error("Sin clave activa")
        val secret = providers.decryptKey(key.keyId).getOrThrow()
        val remote = port.pollJob(jobId, secret).getOrThrow()
        val updated = record.copy(
            state = remote.state.name,
            progressPercent = remote.progressPercent,
            errorText = remote.errorText,
            updatedAt = clock.nowMillis(),
        )
        JsonLines(jobsFile(), VideoJobRecord.serializer()).append(updated)
        updated.toInfo()
    }

    override suspend fun download(jobId: String): AppResult<String> = runAppResult {
        val record = recordOf(jobId) ?: error("Job inexistente: $jobId")
        require(record.state == VideoJobState.DONE.name) { "El job no está terminado (${record.state})" }
        val providerId = record.providerId ?: error("Job sin proveedor")
        val provider = providers.providers().firstOrNull { it.id == providerId } ?: error("Proveedor desaparecido")
        val port = resolvers.port(provider) ?: error("El proveedor ya no admite vídeo")
        val key = providers.keys(providerId).firstOrNull { it.status == com.create.core.model.KeyStatus.HEALTHY } ?: error("Sin clave activa")
        val secret = providers.decryptKey(key.keyId).getOrThrow()
        val bytes = port.download(jobId, secret).getOrThrow()
        val dir = videoDir(record.projectId)
        dir.mkdirs()
        val out = File(dir, "$jobId.mp4")
        AtomicFiles.writeBytes(out, bytes)
        JsonLines(jobsFile(), VideoJobRecord.serializer()).append(record.copy(resultPath = out.absolutePath, updatedAt = clock.nowMillis()))
        out.absolutePath
    }

    override fun schedulePolling(jobId: String) {
        com.create.agent.media.VideoJobWorker.enqueue(context, jobId)
    }

    private fun VideoJobRecord.toInfo() = VideoJobInfo(
        jobId = jobId,
        projectId = projectId,
        prompt = prompt,
        providerId = providerId,
        state = runCatching { VideoJobState.valueOf(state) }.getOrDefault(VideoJobState.ERROR),
        progressPercent = progressPercent,
        resultPath = resultPath,
        errorText = errorText,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}
