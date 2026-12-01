package com.create.core.chat

import com.create.core.ai.LlmEvent
import com.create.core.model.ChatMode
import com.create.core.model.Message
import kotlinx.coroutines.flow.Flow

/** Estado del proceso agente visto desde la UI. */
enum class AgentConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DEAD,
}

/**
 * Protocolo del messenger entre :app y el proceso :agent.
 * Los códigos y claves son compartidos por el servicio (en :agent) y el
 * gateway (en :core:chat) sin dependencia directa entre módulos.
 */
object AgentProtocol {

    const val MSG_RUN = 1
    const val MSG_STOP = 2
    const val MSG_EVENT = 3

    const val KEY_REQUEST_ID = "requestId"
    const val KEY_CHAT_ID = "chatId"
    const val KEY_MODE = "mode"
    const val KEY_PROVIDER_ID = "providerId"
    const val KEY_MODEL_ID = "modelId"
    const val KEY_PROJECT_INSTRUCTIONS = "projectInstructions"
    const val KEY_HISTORY = "history"
    const val KEY_EVENT_TYPE = "eventType"
    const val KEY_DELTA = "delta"
    const val KEY_ERROR = "error"
    const val KEY_INPUT_TOKENS = "inputTokens"
    const val KEY_OUTPUT_TOKENS = "outputTokens"

    const val EVENT_TOKEN = "token"
    const val EVENT_COMPLETED = "completed"
    const val EVENT_FAILED = "failed"
}

/**
 * Máquina de estados del enlace con el proceso agente (pura, testeable):
 * binderDied → DEAD (la UI ofrece Reanudar); reconnect → CONNECTING → CONNECTED.
 */
class AgentLinkState(
    initial: AgentConnectionState = AgentConnectionState.IDLE,
) {

    private val _state = kotlinx.coroutines.flow.MutableStateFlow(initial)
    val state: kotlinx.coroutines.flow.StateFlow<AgentConnectionState> = _state

    fun onConnecting() {
        _state.value = AgentConnectionState.CONNECTING
    }

    fun onConnected() {
        _state.value = AgentConnectionState.CONNECTED
    }

    fun onDisconnected() {
        if (_state.value == AgentConnectionState.CONNECTED) {
            _state.value = AgentConnectionState.RECONNECTING
        }
    }

    /** El proceso murió: la UI debe ofrecer reanudar. */
    fun onBinderDied() {
        _state.value = AgentConnectionState.DEAD
    }

    fun onReconnect() {
        if (_state.value == AgentConnectionState.DEAD || _state.value == AgentConnectionState.RECONNECTING) {
            _state.value = AgentConnectionState.CONNECTING
        }
    }
}

/**
 * Gateway hacia el agente. La implementación real enlaza el servicio del
 * proceso :agent (con DeathRecipient) y, si el enlace no está disponible,
 * degrada a ejecución local para que la app nunca quede bloqueada.
 */
interface AgentGateway {

    val connectionState: Flow<AgentConnectionState>

    fun stream(
        chatId: String,
        mode: ChatMode,
        history: List<Message>,
        providerId: String?,
        modelId: String?,
        projectInstructions: String?,
    ): Flow<LlmEvent>

    fun stop()

    fun reconnect()
}
