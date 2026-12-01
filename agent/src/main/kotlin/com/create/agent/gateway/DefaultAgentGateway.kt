package com.create.agent.gateway

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.create.core.ai.LlmEvent
import com.create.core.chat.AgentConnectionState
import com.create.core.chat.AgentGateway
import com.create.core.chat.AgentLinkState
import com.create.core.chat.AgentProtocol
import com.create.core.chat.ChatRunner
import com.create.core.common.result.CreateError
import com.create.core.model.ChatMode
import com.create.core.model.Message
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Gateway real hacia el proceso :agent:
 * - Enlaza AgentService con DeathRecipient; binderDied → DEAD (la UI muestra
 *   "Reanudar") y el stream en curso falla de forma limpia.
 * - Si el enlace no está disponible en 3 s (o el bind falla, p. ej. en pruebas
 *   JVM), degrada a ejecución local: la app nunca queda bloqueada.
 */
@Singleton
class DefaultAgentGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localRunner: ChatRunner,
) : AgentGateway, ServiceConnection {

    private val link = AgentLinkState()
    private val bound = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val incoming = MutableSharedFlow<Message>(extraBufferCapacity = 256)
    private val activeFinish = AtomicReference<CompletableDeferred<Boolean>?>(null)
    private var remote: Messenger? = null
    private var deathRecipient: IBinder.DeathRecipient? = null
    private val handler = Handler(Looper.getMainLooper())

    override val connectionState: Flow<AgentConnectionState> = link.state

    private fun serviceIntent(): Intent = Intent().setClassName(
        context.packageName,
        "com.create.agent.service.AgentService",
    )

    private fun tryBind(): Boolean {
        if (bound.value) return true
        link.onConnecting()
        val ok = runCatching { context.bindService(serviceIntent(), this, Context.BIND_AUTO_CREATE) }
            .getOrDefault(false)
        if (!ok) link.onDisconnected()
        return ok
    }

    override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
        remote = Messenger(service)
        deathRecipient = IBinder.DeathRecipient {
            handler.post { onAgentProcessDied() }
        }
        runCatching { service?.linkToDeath(deathRecipient!!, 0) }
        bound.value = true
        link.onConnected()
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        bound.value = false
        remote = null
        link.onDisconnected()
    }

    override fun onBindingDied(name: ComponentName?) {
        onAgentProcessDied()
    }

    private fun onAgentProcessDied() {
        bound.value = false
        remote = null
        activeFinish.getAndSet(null)?.complete(false)
        link.onBinderDied()
    }

    override fun reconnect() {
        link.onReconnect()
        runCatching { context.unbindService(this) }
        bound.value = false
        remote = null
        tryBind()
    }

    override fun stream(
        chatId: String,
        mode: ChatMode,
        history: List<Message>,
        providerId: String?,
        modelId: String?,
        projectInstructions: String?,
    ): Flow<LlmEvent> = flow {
        val connected = tryBind()
        val ready = connected && withTimeoutOrNull(3_000) {
            while (!bound.value) kotlinx.coroutines.yield()
            true
        } ?: false

        if (!ready) {
            // Degradación controlada: el agente corre en el proceso local.
            localRunner.stream(chatId, mode, history, providerId, modelId, projectInstructions)
                .collect { emit(it) }
            return@flow
        }

        val requestId = java.util.UUID.randomUUID().toString()
        val finishSignal = CompletableDeferred<Boolean>()
        activeFinish.set(finishSignal)
        var terminalEmitted = false

        val uiMessenger = Messenger(object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                if (msg.what == AgentProtocol.MSG_EVENT) incoming.tryEmit(msg)
            }
        })

        val bundle = Bundle().apply {
            putString(AgentProtocol.KEY_REQUEST_ID, requestId)
            putString(AgentProtocol.KEY_CHAT_ID, chatId)
            putString(AgentProtocol.KEY_MODE, mode.name)
            putString(AgentProtocol.KEY_PROVIDER_ID, providerId)
            putString(AgentProtocol.KEY_MODEL_ID, modelId)
            putString(AgentProtocol.KEY_PROJECT_INSTRUCTIONS, projectInstructions)
            putString(AgentProtocol.KEY_HISTORY, com.create.agent.service.AgentService.encodeHistory(history))
        }
        val sent = runCatching {
            remote?.send(Message.obtain(null, AgentProtocol.MSG_RUN).apply { data = bundle; replyTo = uiMessenger })
        }.getOrDefault(false)

        if (!sent) {
            activeFinish.set(null)
            link.onBinderDied()
            emit(LlmEvent.Failed(CreateError.Bad(detail = "Agente no disponible; pulsa Reanudar")))
            return@flow
        }

        val collector = launch {
            incoming.collect { message ->
                val data: Bundle = message.data
                if (data.getString(AgentProtocol.KEY_REQUEST_ID) != requestId) return@collect
                when (data.getString(AgentProtocol.KEY_EVENT_TYPE)) {
                    AgentProtocol.EVENT_TOKEN ->
                        emit(LlmEvent.Token(data.getString(AgentProtocol.KEY_DELTA).orEmpty()))

                    AgentProtocol.EVENT_COMPLETED -> {
                        terminalEmitted = true
                        finishSignal.complete(true)
                        emit(
                            LlmEvent.Completed(
                                inputTokens = if (data.containsKey(AgentProtocol.KEY_INPUT_TOKENS)) {
                                    data.getLong(AgentProtocol.KEY_INPUT_TOKENS)
                                } else {
                                    null
                                },
                                outputTokens = if (data.containsKey(AgentProtocol.KEY_OUTPUT_TOKENS)) {
                                    data.getLong(AgentProtocol.KEY_OUTPUT_TOKENS)
                                } else {
                                    null
                                },
                            ),
                        )
                    }

                    AgentProtocol.EVENT_FAILED -> {
                        terminalEmitted = true
                        finishSignal.complete(true)
                        emit(LlmEvent.Failed(CreateError.Bad(detail = data.getString(AgentProtocol.KEY_ERROR))))
                    }
                }
            }
        }

        val completedOk = runCatching { finishSignal.await() }.getOrDefault(false)
        collector.cancel()
        activeFinish.set(null)
        if (!completedOk && !terminalEmitted) {
            emit(LlmEvent.Failed(CreateError.Bad(detail = "El proceso del agente murió; pulsa Reanudar")))
        }
    }

    override fun stop() {
        runCatching {
            remote?.send(Message.obtain(null, AgentProtocol.MSG_STOP))
        }
    }
}
