package com.create.agent.net

import com.create.core.ai.ChatTurn
import com.create.core.ai.LlmEvent
import com.create.core.ai.LlmRequest
import com.create.core.ai.Role
import com.create.core.common.result.AppResult
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiAdapterTest {

    private lateinit var server: MockWebServer
    private lateinit var adapter: GeminiAdapter

    private val request = LlmRequest(modelId = "gemini-x", messages = listOf(ChatTurn(Role.USER, "hola")))

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = GeminiAdapter(OkHttpClient(), server.url("/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `stream parsea partes de texto y usageMetadata`() = runTest {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hola\"}],\"role\":\"model\"}}],\"usageMetadata\":{\"promptTokenCount\":4,\"candidatesTokenCount\":1}}\n" +
                        "\n" +
                        "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\" mundo\"}],\"role\":\"model\"}}],\"usageMetadata\":{\"promptTokenCount\":4,\"candidatesTokenCount\":3}}\n" +
                        "\n",
                ),
        )

        val events = adapter.stream(request, "test-key").toList()

        assertEquals(
            listOf(LlmEvent.Token("Hola"), LlmEvent.Token(" mundo"), LlmEvent.Completed(4, 3)),
            events,
        )
        val recorded = server.takeRequest()
        assertEquals("test-key", recorded.getHeader("x-goog-api-key"))
        assertTrue(recorded.path.contains(":streamGenerateContent"))
    }

    @Test
    fun `listModels filtra por generateContent y quita el prefijo models`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                "{\"models\":[" +
                    "{\"name\":\"models/gemini-flash\",\"displayName\":\"Gemini Flash\",\"inputTokenLimit\":1000000,\"supportedGenerationMethods\":[\"generateContent\"]}," +
                    "{\"name\":\"models/gemini-embed\",\"displayName\":\"Embed\",\"supportedGenerationMethods\":[\"embedContent\"]}" +
                    "]}",
            ),
        )
        val result = adapter.listModels("test-key")
        assertTrue(result is AppResult.Success)
        assertEquals(listOf("gemini-flash"), (result as AppResult.Success).data.map { it.id })
    }
}
