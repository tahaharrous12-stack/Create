package com.create.data.providers.repo

import com.create.core.ai.NvidiaPreset
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.model.KeyStatus
import com.create.core.security.KeyVault
import com.create.core.security.SoftwareKeyWrapper
import com.create.data.providers.FakeApiKeyDao
import com.create.data.providers.FakeModelDao
import com.create.data.providers.FakeProviderDao
import com.create.data.providers.MutableClock
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.create.core.common.result.getOrNull

class ProviderRepositoryImplTest {

    private lateinit var tempDir: java.io.File
    private lateinit var providerDao: FakeProviderDao
    private lateinit var apiKeyDao: FakeApiKeyDao
    private lateinit var modelDao: FakeModelDao
    private lateinit var repository: ProviderRepositoryImpl

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("provider-repo-test").toFile()
        providerDao = FakeProviderDao()
        apiKeyDao = FakeApiKeyDao()
        modelDao = FakeModelDao()
        repository = ProviderRepositoryImpl(
            providerDao = providerDao,
            apiKeyDao = apiKeyDao,
            modelDao = modelDao,
            vault = KeyVault(SoftwareKeyWrapper(), tempDir),
            clock = MutableClock(),
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `la clave se guarda cifrada y nunca en claro en la base de datos`() = runTest {
        repository.ensureNvidiaPreset()
        val secret = "nvapi-TEST-SIMULADA-0000000000000000"
        val key = repository.addKey("nvidia", "principal", secret).getOrNull()
        assertNotNull(key)

        val stored = apiKeyDao.rows.first { it.id == key!!.keyId }
        assertTrue(!stored.ciphertextB64.contains(secret))
        assertTrue(!stored.ivB64.contains(secret))
        assertTrue(stored.fingerprint != secret)
        assertEquals(secret, repository.decryptKey(stored.id).getOrNull())
    }

    @Test
    fun `clave duplicada se rechaza por fingerprint`() = runTest {
        repository.ensureNvidiaPreset()
        val secret = "nvapi-TEST-DUPLICADA-00000000000000"
        repository.addKey("nvidia", "a", secret)
        val second = repository.addKey("nvidia", "b", secret)
        assertTrue(second is AppResult.Failure)
        assertEquals("BAD", (second as AppResult.Failure).error.category)
    }

    @Test
    fun `clave de NVIDIA sin prefijo nvapi se rechaza`() = runTest {
        repository.ensureNvidiaPreset()
        val result = repository.addKey("nvidia", "mala", "sk-EXAMPLE-no-es-nvapi-0000")
        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error.messageText.contains("nvapi-"))
    }

    @Test
    fun `401 marca AUTH_FAILED y el exito restaura HEALTHY`() = runTest {
        repository.ensureNvidiaPreset()
        val key = repository.addKey("nvidia", "principal", "nvapi-TEST-0000000000").getOrNull()
        assertNotNull(key)

        repository.markKeyResult(key!!.keyId, CreateError.Auth(detail = "401"))
        assertEquals(KeyStatus.AUTH_FAILED, repository.keys("nvidia").first { it.keyId == key.keyId }.status)

        repository.markKeyResult(key.keyId, null)
        assertEquals(KeyStatus.HEALTHY, repository.keys("nvidia").first { it.keyId == key.keyId }.status)
    }

    @Test
    fun `ensureNvidiaPreset crea proveedor y siembra el ranking una sola vez`() = runTest {
        val provider = repository.ensureNvidiaPreset().getOrNull()
        assertNotNull(provider)
        assertEquals(NvidiaPreset.PROVIDER_ID, provider!!.id)
        assertEquals(NvidiaPreset.BASE_URL, provider.baseUrl)
        assertEquals(NvidiaPreset.RANKED_MODEL_IDS.size, modelDao.countByProvider("nvidia"))

        repository.ensureNvidiaPreset()
        val models = modelDao.byProvider("nvidia")
        assertEquals(NvidiaPreset.RANKED_MODEL_IDS.size, models.size)
        assertEquals(0, models.first { it.modelId == "z-ai/glm-5.3" }.rank)
    }

    @Test
    fun `preset re-ejecutado no rescribir ranks editados`() = runTest {
        repository.ensureNvidiaPreset()
        modelDao.updateRank("nvidia", "z-ai/glm-5.3", 42)
        repository.ensureNvidiaPreset()
        val model = modelDao.byProvider("nvidia").first { it.modelId == "z-ai/glm-5.3" }
        assertEquals(42, model.rank)
        assertEquals(true, model.rankEdited)
    }
}
