package com.create.agent.engine

import com.create.agent.FakeCatalogRepository
import com.create.agent.FakeClock
import com.create.agent.FakeProviderRepository
import com.create.agent.FakeResolver
import com.create.agent.FakeUsageRepository
import com.create.agent.ScriptedPort
import com.create.agent.key
import com.create.agent.model
import com.create.agent.provider
import com.create.core.ai.CircuitBreaker
import com.create.core.ai.LlmEvent
import com.create.core.chat.ChatRunner
import com.create.core.common.settings.AppSettings
import com.create.core.common.settings.SettingsRepository
import com.create.core.common.settings.ThemeMode
import com.create.core.model.ChatMode
import com.create.core.model.Message
import com.create.core.model.MessageRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.create.core.ai.engine.LlmFailoverEngine

private class FakeSettingsRepository(var settingsValue: AppSettings = AppSettings()) : SettingsRepository {

    override val settings: Flow<AppSettings> = MutableStateFlow(settingsValue)

    override suspend fun setThemeMode(mode: ThemeMode) {
        settingsValue = settingsValue.copy(themeMode = mode)
    }

    override suspend fun setLanguage(language: com.create.core.common.settings.AppLanguage) {
        settingsValue = settingsValue.copy(language = language)
    }

    override suspend fun setGlobalInstructions(text: String) {
        settingsValue = settingsValue.copy(globalInstructions = text)
    }

    override suspend fun setFontScale(scale: Float) {
        settingsValue = settingsValue.copy(fontScale = scale)
    }
}

class DefaultChatRunnerTest {

    private fun newRunner(
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        port: ScriptedPort = successPort(),
        providers: FakeProviderRepository = FakeProviderRepository(
            providerList = listOf(provider("nvidia")),
            keys = mapOf("nvidia" to listOf(key("k1", "nvidia"))),
            secrets = mapOf("k1" to "s"),
        ),
    ): Pair<ChatRunner, ScriptedPort> {
        val engine = LlmFailoverEngine(
            portResolver = FakeResolver(mapOf("nvidia" to port)),
            providers = providers,
            catalog = FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm-5.3", 0), model("nvidia", "glm-4.7", 1)))),
            usage = FakeUsageRepository(),
            breaker = CircuitBreaker(FakeClock()),
            clock = FakeClock(),
        )
        return DefaultChatRunner(engine, settings, FakeCatalogRepository(mapOf("nvidia" to listOf(model("nvidia", "glm-5.3", 0), model("nvidia", "glm-4.7", 1)))), providers) to port
    }

    private fun successPort(): ScriptedPort = ScriptedPort().apply {
        scripts += { collector, _ ->
            collector.emit(LlmEvent.Token("ok"))
            collector.emit(LlmEvent.Completed(1, 1))
        }
    }

    private val history = listOf(
        Message(id = "m1", chatId = "c", role = MessageRole.USER, content = "hola", createdAt = 1),
    )

    @Test
    fun `modo auto elige el mejor modelo y compone el prompt del sistema`() = runTest {
        val (runner, port) = newRunner()

        val events = runner.stream("c", ChatMode.CHAT, history, providerId = null, modelId = null).toList()

        assertTrue(events.last() is LlmEvent.Completed)
        val request = port.requests.single()
        assertEquals("glm-5.3", request.modelId)
        val system = request.messages.first()
        assertTrue(system.content.contains("Eres Create"))
    }

    @Test
    fun `las instrucciones globales van al prompt del sistema`() = runTest {
        val settings = FakeSettingsRepository(AppSettings(globalInstructions = "Sé conciso."))
        val (runner, port) = newRunner(settings = settings)

        runner.stream("c", ChatMode.CHAT, history, providerId = null, modelId = null).toList()

        assertTrue(port.requests.single().messages.first().content.contains("Sé conciso."))
    }

    @Test
    fun `cada modo lleva su prompt y el modelo fijo respeta al usuario`() = runTest {
        val (runner, port) = newRunner()

        val events = runner.stream("c", ChatMode.CODE, history, providerId = "nvidia", modelId = "glm-4.7").toList()

        assertTrue(events.last() is LlmEvent.Completed)
        val request = port.requests.single()
        assertEquals("glm-4.7", request.modelId)
        assertTrue(request.messages.first().content.contains("Modo CODE"))
    }

    @Test
    fun `el historial se mapea a turns y las herramientas se marcan`() = runTest {
        val (runner, port) = newRunner()
        val withTool = history + Message(
            id = "t1", chatId = "c", role = MessageRole.TOOL, content = "{\"ok\":true}", createdAt = 2,
        )

        runner.stream("c", ChatMode.CHAT, withTool, providerId = null, modelId = "glm-5.3").toList()

        val turns = port.requests.single().messages
        assertEquals(3, turns.size)
        assertTrue(turns[2].content.startsWith("[herramienta]"))
    }
}
