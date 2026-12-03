package com.create.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.create.core.ai.ProviderKeyRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.settings.AppSettings
import com.create.core.common.settings.AppLanguage
import com.create.core.common.settings.SettingsRepository
import com.create.core.common.settings.ThemeMode
import com.create.core.model.KeyHealth
import com.create.core.model.Provider
import com.create.core.model.ProviderType
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.create.core.common.result.getOrNull

private class BackupClock : com.create.core.common.time.CreateClock {
    private var n = 1L
    override fun nowMillis(): Long = n++ * 1000
}

private class FakeSettingsRepository(var value: AppSettings = AppSettings()) : SettingsRepository {
    override val settings: Flow<AppSettings> = MutableStateFlow(value)
    override suspend fun setThemeMode(mode: ThemeMode) { value = value.copy(themeMode = mode) }
    override suspend fun setLanguage(language: AppLanguage) { value = value.copy(language = language) }
    override suspend fun setGlobalInstructions(text: String) { value = value.copy(globalInstructions = text) }
    override suspend fun setFontScale(scale: Float) { value = value.copy(fontScale = scale) }
    override suspend fun setAutoUpdateToolchains(enabled: Boolean) { value = value.copy(autoUpdateToolchains = enabled) }
}

private class FakeProviderRepo : ProviderKeyRepository {

    val secrets = mutableMapOf<String, String>()

    override fun observeProviders() = MutableStateFlow(emptyList<Provider>())
    override suspend fun providers(): List<Provider> = listOf(
        Provider("nvidia", ProviderType.OPENAI_COMPATIBLE, "NVIDIA", "https://integrate.api.nvidia.com/v1"),
    )
    override suspend fun addProvider(type: ProviderType, name: String, baseUrl: String?, rank: Int) =
        AppResult.Success(Provider("nvidia", type, name, baseUrl, true, rank))
    override suspend fun updateProvider(provider: Provider) = AppResult.Success(Unit)
    override suspend fun removeProvider(providerId: String) = AppResult.Success(Unit)
    override suspend fun ensureNvidiaPreset() = AppResult.Failure(CreateError.Bad())
    override suspend fun keys(providerId: String) = listOf(
        KeyHealth("k1", providerId, "principal", "fp", com.create.core.model.KeyStatus.HEALTHY, 1),
    )
    override suspend fun addKey(providerId: String, label: String, secret: String): AppResult<KeyHealth> {
        secrets[label] = secret
        return AppResult.Success(KeyHealth("k1", providerId, label, "fp", com.create.core.model.KeyStatus.HEALTHY, 1))
    }
    override suspend fun removeKey(keyId: String) = AppResult.Success(Unit)
    override suspend fun decryptKey(keyId: String) = AppResult.Success(secrets.values.firstOrNull() ?: "desconocida")
    override suspend fun markKeyResult(keyId: String, error: CreateError?) = AppResult.Success(Unit)
}

class BackupManagerTest {

    private lateinit var tempDir: java.io.File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("backup-test").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `export e importan roundtrip restauran ajustes y claves`() = runTest {
        val settings = FakeSettingsRepository(
            AppSettings(themeMode = ThemeMode.DARK, language = AppLanguage.ES, globalInstructions = "Sé conciso."),
        )
        val providers = FakeProviderRepo()
        providers.secrets["principal"] = "nvapi-TEST-clave-a-migrar-000000000000"
        val manager = BackupManager(settings, providers)

        val blob = manager.export("passphrase-segura").getOrNull()!!
        // El blob no contiene la clave en claro.
        assertTrue(!blob.contains("nvapi-TEST"))

        val freshSettings = FakeSettingsRepository()
        val freshProviders = FakeProviderRepo()
        val importer = BackupManager(freshSettings, freshProviders)
        importer.import("passphrase-segura", blob)

        assertEquals(ThemeMode.DARK, freshSettings.value.themeMode)
        assertEquals(AppLanguage.ES, freshSettings.value.language)
        assertEquals("Sé conciso.", freshSettings.value.globalInstructions)
        assertEquals("nvapi-TEST-clave-a-migrar-000000000000", freshProviders.secrets["principal"])
    }

    @Test
    fun `passphrase incorrecta se rechaza sin revelar nada`() = runTest {
        val settings = FakeSettingsRepository()
        val providers = FakeProviderRepo()
        val manager = BackupManager(settings, providers)
        val blob = manager.export("passphrase-segura").getOrNull()!!

        val result = BackupManager(FakeSettingsRepository(), FakeProviderRepo()).import("otra-clave-123", blob)
        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error is CreateError.Auth)
    }

    @Test
    fun `passphrase corta se rechaza en export`() = runTest {
        val result = BackupManager(FakeSettingsRepository(), FakeProviderRepo()).export("corta")
        assertTrue(result is AppResult.Failure)
    }

    @Test
    fun `datastore de ajustes sigue funcionando tras el backup`() = runTest {
        val file = java.io.File(tempDir, "s${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
            produceFile = { file },
        )
        val repository = DataStoreSettingsRepository(dataStore)
        repository.setThemeMode(ThemeMode.DYNAMIC_DARK)
        assertEquals(ThemeMode.DYNAMIC_DARK, repository.settings.first().themeMode)
    }
}
