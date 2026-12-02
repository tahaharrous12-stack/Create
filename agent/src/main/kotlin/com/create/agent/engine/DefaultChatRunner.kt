package com.create.agent.engine

import com.create.core.ai.ChatTurn
import com.create.core.ai.LlmEvent
import com.create.core.ai.engine.LlmFailoverEngine
import com.create.core.ai.LlmRequest
import com.create.core.ai.ModelCatalogRepository
import com.create.core.ai.ProviderKeyRepository
import com.create.core.chat.ChatRunner
import com.create.core.common.settings.SettingsRepository
import com.create.core.model.ChatMode
import com.create.core.model.Message
import com.create.core.model.MessageRole
import com.create.core.model.Modality
import javax.inject.Inject
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/**
 * Puente entre la UI del chat y el motor de failover: compone el prompt del
 * sistema (instrucciones globales + modo) y elige "Auto" (mejor modelo) cuando
 * no hay modelo fijo.
 */
class DefaultChatRunner @Inject constructor(
    private val engine: LlmFailoverEngine,
    private val settings: SettingsRepository,
    private val catalog: ModelCatalogRepository,
    private val providers: ProviderKeyRepository,
) : ChatRunner {

    override fun stream(
        chatId: String,
        mode: ChatMode,
        history: List<Message>,
        providerId: String?,
        modelId: String?,
        projectInstructions: String?,
    ) = flow {
        val instructions = settings.settings.first().globalInstructions
        val combined = listOfNotNull(
            instructions.takeIf { it.isNotBlank() }?.let { "Instrucciones del usuario:\n$it" },
            projectInstructions?.takeIf { it.isNotBlank() }?.let { "Instrucciones del proyecto:\n$it" },
        ).joinToString("\n\n")
        val request = LlmRequest(
            modelId = modelId ?: bestModelId(providerId) ?: "",
            messages = buildMessages(mode, combined, history),
        )
        emitAll(engine.stream(chatId, request, preferredProviderId = providerId, preferredModelId = request.modelId))
    }

    private suspend fun bestModelId(providerId: String?): String? {
        val providers = providers.providers()
        val ordered = if (providerId != null) {
            providers.filter { it.id == providerId } + providers.filter { it.id != providerId }
        } else {
            providers
        }
        for (provider in ordered) {
            val best = catalog.models(provider.id, Modality.TEXT).firstOrNull { it.enabled }
            if (best != null) return best.id
        }
        return null
    }

    internal fun buildMessages(mode: ChatMode, extraInstructions: String, history: List<Message>): List<ChatTurn> {
        val system = buildString {
            append(BASE_PROMPT)
            modePromptFor(mode)?.let { prompt ->
                append("\n\n")
                append(prompt)
            }
            if (extraInstructions.isNotBlank()) {
                append("\n\n")
                append(extraInstructions)
            }
        }
        return buildList {
            add(ChatTurn(MessageRole.SYSTEM.asRole(), system))
            history.forEach { message ->
                add(
                    ChatTurn(
                        role = message.role.asRole(),
                        content = if (message.role == MessageRole.TOOL) "[herramienta] ${message.content}" else message.content,
                    ),
                )
            }
        }
    }

    private fun MessageRole.asRole(): com.create.core.ai.Role = when (this) {
        MessageRole.SYSTEM -> com.create.core.ai.Role.SYSTEM
        MessageRole.USER -> com.create.core.ai.Role.USER
        MessageRole.ASSISTANT -> com.create.core.ai.Role.ASSISTANT
        MessageRole.TOOL -> com.create.core.ai.Role.TOOL
    }

    companion object {

        private const val BASE_PROMPT =
            "Eres Create, un estudio de IA en Android que ayuda a crear código, juegos, apps, imágenes y vídeo. " +
                "Responde en el idioma del usuario y usa bloques de código cercados con el lenguaje."

        internal fun modePromptFor(mode: ChatMode): String? = when (mode) {
            ChatMode.CHAT -> null
            ChatMode.CODE ->
                "Modo CODE: escribe código completo y ejecutable, con el archivo y la ruta sugerida. " +
                    "Explica brevemente los cambios."
            ChatMode.AUTO_CODE ->
                "Modo AUTO CODE: actúa como agente autónomo. Planifica pasos cortos, ejecútalos en orden " +
                    "y verifica el resultado antes de continuar."
            ChatMode.AUTO_IMAGE ->
                "Modo AUTO IMAGE: ayuda a describir y mejorar prompts de imagen; sé concreto en sujeto, " +
                    "estilo, composición y texto."
            ChatMode.AUTO_VIDEO ->
                "Modo AUTO VIDEO: ayuda a preparar jobs de vídeo; define escenas, duración y prompt final."
        }
    }
}
