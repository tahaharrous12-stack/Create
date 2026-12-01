package com.create.agent.service

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.create.core.chat.AgentProtocol
import com.create.core.chat.ChatRunner
import com.create.core.common.coroutines.ApplicationScope
import com.create.core.model.ChatMode
import com.create.core.model.Message
import com.create.core.model.MessageKind
import com.create.core.model.MessageRole
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Servicio del proceso :agent. Recibe peticiones de chat por Messenger y
 * reenvía los eventos del stream a la UI. Si el proceso muere (OOM o fallo
 * nativo), la UI lo detecta con DeathRecipient y ofrece reanudar.
 */
@AndroidEntryPoint
class AgentService : Service() {

    @Inject lateinit var runner: ChatRunner

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    private var streamJob: Job? = null

    private inner class IncomingHandler : Handler(Looper.getMainLooper()) {

        override fun handleMessage(msg: Message) {
            val replyTo = msg.replyTo
            when (msg.what) {
                AgentProtocol.MSG_RUN -> {
                    val data = msg.data
                    val requestId = data.getString(AgentProtocol.KEY_REQUEST_ID).orEmpty()
                    streamJob?.cancel()
                    streamJob = scope.launch {
                        runCatching {
                            runner.stream(
                                chatId = data.getString(AgentProtocol.KEY_CHAT_ID).orEmpty(),
                                mode = ChatMode.valueOf(
                                    data.getString(AgentProtocol.KEY_MODE) ?: ChatMode.CHAT.name,
                                ),
                                history = decodeHistory(data.getString(AgentProtocol.KEY_HISTORY) ?: "[]"),
                                providerId = data.getString(AgentProtocol.KEY_PROVIDER_ID),
                                modelId = data.getString(AgentProtocol.KEY_MODEL_ID),
                                projectInstructions = data.getString(AgentProtocol.KEY_PROJECT_INSTRUCTIONS),
                            ).collect { event ->
                                replyTo?.send(eventToMessage(requestId, event))
                            }
                        }.onFailure { throwable ->
                            replyTo?.send(
                                failedMessage(requestId, throwable.message ?: "Fallo en el agente"),
                            )
                        }
                    }
                }
                AgentProtocol.MSG_STOP -> {
                    streamJob?.cancel()
                }
                else -> super.handleMessage(msg)
            }
        }
    }

    private val messenger = Messenger(IncomingHandler())

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        streamJob?.cancel()
        super.onDestroy()
    }

    private fun eventToMessage(requestId: String, event: com.create.core.ai.LlmEvent): Message {
        val bundle = Bundle().apply {
            putString(AgentProtocol.KEY_REQUEST_ID, requestId)
            when (event) {
                is com.create.core.ai.LlmEvent.Token -> {
                    putString(AgentProtocol.KEY_EVENT_TYPE, AgentProtocol.EVENT_TOKEN)
                    putString(AgentProtocol.KEY_DELTA, event.delta)
                }
                is com.create.core.ai.LlmEvent.Completed -> {
                    putString(AgentProtocol.KEY_EVENT_TYPE, AgentProtocol.EVENT_COMPLETED)
                    event.inputTokens?.let { putLong(AgentProtocol.KEY_INPUT_TOKENS, it) }
                    event.outputTokens?.let { putLong(AgentProtocol.KEY_OUTPUT_TOKENS, it) }
                }
                is com.create.core.ai.LlmEvent.Failed -> {
                    putString(AgentProtocol.KEY_EVENT_TYPE, AgentProtocol.EVENT_FAILED)
                    putString(AgentProtocol.KEY_ERROR, event.error.messageText)
                }
                else -> putString(AgentProtocol.KEY_EVENT_TYPE, "ignored")
            }
        }
        return Message.obtain(null, AgentProtocol.MSG_EVENT).apply { this.data = bundle }
    }

    private fun failedMessage(requestId: String, text: String): Message {
        val bundle = Bundle().apply {
            putString(AgentProtocol.KEY_REQUEST_ID, requestId)
            putString(AgentProtocol.KEY_EVENT_TYPE, AgentProtocol.EVENT_FAILED)
            putString(AgentProtocol.KEY_ERROR, text)
        }
        return Message.obtain(null, AgentProtocol.MSG_EVENT).apply { this.data = bundle }
    }

    companion object {

        internal fun encodeHistory(history: List<Message>): String {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            return json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(HistoryRecord.serializer()),
                history.map { HistoryRecord(it.role.name, it.content) },
            )
        }

        internal fun decodeHistory(text: String): List<Message> {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            return runCatching {
                json.decodeFromString(
                    kotlinx.serialization.builtins.ListSerializer(HistoryRecord.serializer()),
                    text,
                )
            }.getOrDefault(emptyList()).map { record ->
                Message(
                    id = java.util.UUID.randomUUID().toString(),
                    chatId = "",
                    role = runCatching { MessageRole.valueOf(record.role) }.getOrDefault(MessageRole.USER),
                    content = record.content,
                    createdAt = 0,
                    kind = MessageKind.TEXT,
                )
            }
        }
    }
}

@kotlinx.serialization.Serializable
internal data class HistoryRecord(val role: String, val content: String)
