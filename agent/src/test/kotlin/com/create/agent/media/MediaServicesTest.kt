import com.create.core.common.result.getOrNull
import com.create.core.ai.BudgetState
package com.create.agent.media

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.create.core.ai.GeneratedImage
import com.create.core.ai.ImageGenerationPort
import com.create.core.ai.ImagePortResolver
import com.create.core.ai.VideoGenerationPort
import com.create.core.ai.VideoJobRemote
import com.create.core.ai.VideoJobState
import com.create.core.ai.VideoPortResolver
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.time.CreateClock
import com.create.core.model.KeyHealth
import com.create.core.model.KeyStatus
import com.create.core.model.Modality
import com.create.core.model.ModelInfo
import com.create.core.model.Provider
import com.create.core.model.ProviderType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class SeqClock : CreateClock {
    private var n = 1L
    override fun nowMillis(): Long = n++ * 1000
}

private class FakeProviderRepo(
    private val providerList: List<Provider>,
) : com.create.core.ai.ProviderKeyRepository {

    override fun observeProviders() = kotlinx.coroutines.flow.MutableStateFlow(providerList)
    override suspend fun providers() = providerList
    override suspend fun addProvider(type: ProviderType, name: String, baseUrl: String?, rank: Int) =
        AppResult.Failure(CreateError.Bad())
    override suspend fun updateProvider(provider: Provider) = AppResult.Success(Unit)
    override suspend fun removeProvider(providerId: String) = AppResult.Success(Unit)
    override suspend fun ensureNvidiaPreset() = AppResult.Success(providerList.first())
    override suspend fun keys(providerId: String) = listOf(
        KeyHealth("k-$providerId", providerId, "l", "fp", KeyStatus.HEALTHY, 1),
    )
    override suspend fun addKey(providerId: String, label: String, secret: String) =
        AppResult.Failure(CreateError.Bad())
    override suspend fun removeKey(keyId: String) = AppResult.Success(Unit)
    override suspend fun decryptKey(keyId: String) = AppResult.Success("clave-simulada")
    override suspend fun markKeyResult(keyId: String, error: CreateError?) = AppResult.Success(Unit)
}

private class FakeCatalog(private val models: List<ModelInfo>) : com.create.core.ai.ModelCatalogRepository {
    override fun observeModels(providerId: String) =
        kotlinx.coroutines.flow.MutableStateFlow(models.filter { it.providerId == providerId })
    override suspend fun models(providerId: String, modality: Modality?) =
        models.filter { it.providerId == providerId && (modality == null || it.modality == modality) }
    override suspend fun model(providerId: String, modelId: String) = models.firstOrNull { it.modelId == modelId }
    override suspend fun setRank(providerId: String, modelId: String, rank: Int) = AppResult.Success(Unit)
    override suspend fun setEnabled(providerId: String, modelId: String, enabled: Boolean) = AppResult.Success(Unit)
    override suspend fun applyRemoteModels(providerId: String, remote: List<com.create.core.ai.RemoteModel>) = AppResult.Success(0)
}

private class FakeUsage : com.create.core.ai.UsageRepository {
    var recorded = 0
    override suspend fun budgetState() = com.create.core.ai.BudgetState()
    override suspend fun setDailyBudgetUsd(limit: Double?) = AppResult.Success(Unit)
    override suspend fun recordUsage(chatId: String?, providerId: String, modelId: String, inputTokens: Long?, outputTokens: Long?) =
        AppResult.Success(com.create.core.ai.BudgetState()).also { recorded += 1 }
    override suspend fun recentUsage(limit: Int) = emptyList<com.create.core.model.UsageEntry>()
}

private class FakeImagePort(private val failFirst: Boolean) : ImageGenerationPort {

    var calls = 0

    override fun generate(prompt: String, count: Int, apiKey: String): AppResult<List<GeneratedImage>> {
        calls += 1
        return if (failFirst && calls == 1) {
            AppResult.Failure(CreateError.RateLimit(retryAfterSeconds = 1))
        } else {
            AppResult.Success(listOf(GeneratedImage(ByteArray(10) { 1 }, "image/png")))
        }
    }
}

private fun nvidia() = Provider("nvidia", ProviderType.OPENAI_COMPATIBLE, "NVIDIA", "https://integrate.api.nvidia.com/v1", true, 0)
private fun openai() = Provider("openai", ProviderType.OPENAI_COMPATIBLE, "OpenAI", "https://api.openai.com/v1", true, 1)

private fun imageModel(providerId: String, id: String, rank: Int) =
    ModelInfo(id = id, providerId = providerId, displayName = id, modality = Modality.IMAGE, rank = rank)

/** Router de imagen: solo JVM, sin contexto Android. */
class MediaServicesTest {

    @Test
    fun `router de imagen salta al siguiente modelo si el primero falla`() = runTest {
        val port = FakeImagePort(failFirst = true)
        val resolvers = object : ImagePortResolver {
            override fun port(provider: Provider): ImageGenerationPort = port
        }
        val router = ImageGenerationRouter(
            providers = FakeProviderRepo(listOf(nvidia())),
            catalog = FakeCatalog(
                listOf(
                    imageModel("nvidia", "img-1", 0),
                    imageModel("nvidia", "img-2", 1),
                ),
            ),
            resolvers = resolvers,
            usage = FakeUsage(),
        )

        val result = router.generate("un dragón dorado", 1)

        assertTrue(result is AppResult.Success)
        assertEquals(2, port.calls)
        assertEquals(1, (result as AppResult.Success).data.size)
    }

    @Test
    fun `sin modelos de imagen la seccion indica no disponible`() = runTest {
        val router = ImageGenerationRouter(
            providers = FakeProviderRepo(listOf(nvidia())),
            catalog = FakeCatalog(listOf(imageModel("nvidia", "text-only", 0).copy(modality = Modality.TEXT))),
            resolvers = object : ImagePortResolver {
                override fun port(provider: Provider): ImageGenerationPort? = null
            },
            usage = FakeUsage(),
        )
        val result = router.generate("algo", 1)
        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error.messageText.contains("Ningún proveedor"))
    }
}

/** Auto Video: usa filesDir → Robolectric. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MediaVideoTest {

    private lateinit var tempDir: java.io.File

    @Before
    fun setUp() {
        tempDir = java.nio.file.Files.createTempDirectory("media-video-test").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `video failover solo antes de crear el job y descarga al terminar`() = runTest {
        var created = 0
        val failingPort = object : VideoGenerationPort {
            override fun createJob(prompt: String, apiKey: String) = AppResult.Failure(CreateError.RateLimit())
            override fun pollJob(jobId: String, apiKey: String) = AppResult.Failure(CreateError.Bad())
            override fun download(jobId: String, apiKey: String) = AppResult.Failure(CreateError.Bad())
        }
        val okPort = object : VideoGenerationPort {
            override fun createJob(prompt: String, apiKey: String): AppResult<String> {
                created += 1
                return AppResult.Success("job-123")
            }
            override fun pollJob(jobId: String, apiKey: String) =
                AppResult.Success(VideoJobRemote(jobId, VideoJobState.RUNNING, 40))
            override fun download(jobId: String, apiKey: String) = AppResult.Success(ByteArray(5))
        }
        val resolvers = object : VideoPortResolver {
            override fun port(provider: Provider): VideoGenerationPort = if (provider.id == "openai") okPort else failingPort
        }
        val service = DefaultVideoJobService(
            providers = FakeProviderRepo(listOf(nvidia(), openai())),
            catalog = FakeCatalog(
                listOf(
                    ModelInfo("video-1", "nvidia", "v1", Modality.VIDEO, rank = 0),
                    ModelInfo("video-2", "openai", "v2", Modality.VIDEO, rank = 1),
                ),
            ),
            resolvers = resolvers,
            context = androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            filesRoot = tempDir,
            clock = SeqClock(),
        )

        val jobId = service.create("p1", "un tráiler épico").getOrNull()!!
        assertEquals("job-123", jobId)
        assertEquals(1, created)

        val refreshed = service.refresh(jobId).getOrNull()!!
        assertEquals(VideoJobState.RUNNING, refreshed.state)

        val path = service.download(jobId).getOrNull()!!
        assertTrue(path.endsWith(".mp4"))
        assertEquals(1, service.jobs("p1").size)
    }
}
