package com.create.agent.net

import com.create.core.ai.ChatTurn
import com.create.core.ai.LlmEvent
import com.create.core.ai.LlmRequest
import com.create.core.ai.Role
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

class AnthropicAdapterTest {

    private lateinit var server: MockWebServer
    private lateinit var adapter: AnthropicAdapter

    private val request = LlmRequest(modelId = "claude-x", messages = listOf(ChatTurn(Role.USER, "hola")))

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = AnthropicAdapter(OkHttpClient(), server.url("/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `stream parsea text_delta y usage`() = runTest {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "event: message_start\n" +
                        "data: {\"type\":\"message_start\",\"message\":{\"usage\":{\"input_tokens\":7}}}\n" +
                        "\n" +
                        "event: content_block_delta\n" +
                        "data: {\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"text_delta\",\"text\":\"Hola\"}}\n" +
                        "\n" +
                        "event: message_delta\n" +
                        "data: {\"type\":\"message_delta\",\"usage\":{\"output_tokens\":3}}\n" +
                        "\n" +
                        "event: message_stop\n" +
                        "data: {\"type\":\"message_stop\"}\n" +
                        "\n",
                ),
        )

        val events = adapter.stream(request, "test-key").toList()

        assertEquals(
            listOf(LlmEvent.Token("Hola"), LlmEvent.Completed(7, 3)),
            events,
        )
        val recorded = server.takeRequest()
        assertEquals("test-key", recorded.getHeader("x-api-key"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"max_tokens\":4096"))
        assertTrue(body.contains("\"stream\":true"))
    }

    @Test
    fun `error de autenticacion en stream se clasifica AUTH`() = runTest {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "event: error\n" +
                        "data: {\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"bad key\"}}\n" +
                        "\n",
                ),
        )
        val error = runCatching { adapter.stream(request, "k").toList() }.exceptionOrNull()
        assertTrue(error is com.create.core.common.result.CreateError.Auth)
    }
}
