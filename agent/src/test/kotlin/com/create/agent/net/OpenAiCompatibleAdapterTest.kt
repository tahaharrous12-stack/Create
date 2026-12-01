package com.create.agent.net

import com.create.core.ai.ChatTurn
import com.create.core.ai.LlmEvent
import com.create.core.ai.LlmRequest
import com.create.core.ai.Role
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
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

class OpenAiCompatibleAdapterTest {

    private lateinit var server: MockWebServer
    private lateinit var adapter: OpenAiCompatibleAdapter

    private val request = LlmRequest(modelId = "z-ai/glm-5.3", messages = listOf(ChatTurn(Role.USER, "hola")))

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = OpenAiCompatibleAdapter(OkHttpClient(), server.url("/v1").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `stream emite tokens, usage y completo`() = runTest {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"choices\":[{\"delta\":{\"content\":\"Hol\"}}]}\n" +
                        "\n" +
                        "data: {\"choices\":[{\"delta\":{\"content\":\"a\"}}],\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":2}}\n" +
                        "\n" +
                        "data: [DONE]\n" +
                        "\n",
                ),
        )

        val events = adapter.stream(request, "test-key").toList()

        assertEquals(
            listOf(LlmEvent.Token("Hol"), LlmEvent.Token("a"), LlmEvent.Completed(5, 2)),
            events,
        )
        val recorded = server.takeRequest()
        assertEquals("Bearer test-key", recorded.getHeader("Authorization"))
        val sentBody = recorded.body.readUtf8()
        assertTrue(sentBody.contains("\"model\":\"z-ai/glm-5.3\""))
        assertTrue(sentBody.contains("\"stream\":true"))
    }

    @Test
    fun `429 con Retry-After se clasifica RATE_LIMIT con segundos`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setHeader("Retry-After", "30")
                .setBody("{\"error\":{\"message\":\"rate limit exceeded\"}}"),
        )
        val error = runCatching { adapter.stream(request, "k").toList() }.exceptionOrNull()
        assertTrue(error is CreateError.RateLimit)
        assertEquals(30L, (error as CreateError.RateLimit).retryAfterSeconds)
    }

    @Test
    fun `401 se clasifica AUTH`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(401).setBody("{\"error\":{\"message\":\"invalid api key\"}}"),
        )
        val error = runCatching { adapter.stream(request, "k").toList() }.exceptionOrNull()
        assertTrue(error is CreateError.Auth)
    }

    @Test
    fun `500 se clasifica SERVER`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("{}"))
        val error = runCatching { adapter.stream(request, "k").toList() }.exceptionOrNull()
        assertTrue(error is CreateError.Server)
    }

    @Test
    fun `error de contexto 400 se clasifica CONTEXT`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                "{\"error\":{\"message\":\"This model's maximum context length is 8192 tokens\"}}",
            ),
        )
        val error = runCatching { adapter.stream(request, "k").toList() }.exceptionOrNull()
        assertTrue(error is CreateError.ContextWindow)
    }

    @Test
    fun `listModels lee los ids del proveedor`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                "{\"object\":\"list\",\"data\":[{\"id\":\"z-ai/glm-5.3\"},{\"id\":\"qwen/qwen3-coder-480b-a35b-instruct\"}]}",
            ),
        )
        val result = adapter.listModels("test-key")
        assertTrue(result is AppResult.Success)
        assertEquals(
            listOf("z-ai/glm-5.3", "qwen/qwen3-coder-480b-a35b-instruct"),
            (result as AppResult.Success).data.map { it.id },
        )
        assertEquals("Bearer test-key", server.takeRequest().getHeader("Authorization"))
    }
}
