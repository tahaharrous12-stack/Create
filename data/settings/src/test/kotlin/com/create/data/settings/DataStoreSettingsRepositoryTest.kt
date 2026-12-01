package com.create.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.create.core.common.settings.AppLanguage
import com.create.core.common.settings.ThemeMode
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class DataStoreSettingsRepositoryTest {

    private lateinit var tempDir: java.io.File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("settings-test").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private suspend fun newRepository(): DataStoreSettingsRepository {
        val file = java.io.File(tempDir, "s${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
            produceFile = { file },
        )
        return DataStoreSettingsRepository(dataStore)
    }

    @Test
    fun `valores por defecto`() = runTest {
        val repository = newRepository()
        val settings = repository.settings.first()
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        assertEquals(AppLanguage.SYSTEM, settings.language)
        assertEquals("", settings.globalInstructions)
        assertEquals(1.0f, settings.fontScale, 0.0001f)
    }

    @Test
    fun `ida y vuelta de tema, idioma, instrucciones y escala`() = runTest {
        val repository = newRepository()
        repository.setThemeMode(ThemeMode.DARK)
        repository.setLanguage(AppLanguage.ES)
        repository.setGlobalInstructions("Sé conciso y usa Kotlin.")
        repository.setFontScale(1.3f)

        val settings = repository.settings.first()
        assertEquals(ThemeMode.DARK, settings.themeMode)
        assertEquals(AppLanguage.ES, settings.language)
        assertEquals("Sé conciso y usa Kotlin.", settings.globalInstructions)
        assertEquals(1.3f, settings.fontScale, 0.0001f)
    }

    @Test
    fun `la escala de fuente se satura en rango`() = runTest {
        val repository = newRepository()
        repository.setFontScale(5f)
        assertEquals(DataStoreSettingsRepository.MAX_SCALE, repository.settings.first().fontScale, 0.0001f)
    }
}
