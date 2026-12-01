package com.create.core.chat

import com.create.core.ai.LlmEvent
import com.create.core.model.ChatMode
import com.create.core.model.Message
import kotlinx.coroutines.flow.Flow

/**
 * Ejecuta una generación de IA sobre un chat (implementado en :agent con el
 * LlmFailoverEngine). El llamador persiste el mensaje del asistente.
 */
interface ChatRunner {

    fun stream(
        chatId: String,
        mode: ChatMode,
        history: List<Message>,
        providerId: String?,
        modelId: String?,
        projectInstructions: String? = null,
    ): Flow<LlmEvent>
}
