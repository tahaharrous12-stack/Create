package com.create.feature.chat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.create.core.ai.LlmEvent
import com.create.core.ai.ModelCatalogRepository
import com.create.core.model.ModelInfo
import com.create.core.ai.ProviderKeyRepository
import com.create.core.ai.UsageRepository
import com.create.core.chat.Artifact
import com.create.core.chat.ArtifactKind
import com.create.core.chat.ArtifactRepository
import com.create.core.ai.PromptRepository
import com.create.core.chat.AgentGateway
import com.create.core.chat.ChatRepository
import com.create.core.chat.ProjectRepository
import com.create.core.chat.TranscriptRepository
import com.create.core.common.result.CreateError
import com.create.core.common.time.CreateClock
import com.create.core.model.ChatMode
import com.create.core.model.Message
import com.create.core.model.MessageRole
import com.create.core.model.Modality
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ChatViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val chatRepository: ChatRepository,
    private val transcript: TranscriptRepository,
    private val artifacts: ArtifactRepository,
    private val projects: ProjectRepository,
    private val prompts: PromptRepository,
    private val runner: AgentGateway,
    private val providers: ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
    private val usage: UsageRepository,
    private val clock: CreateClock,
) : ViewModel() {

    data class UiState(
        val title: String = "",
        val messages: List<Message> = emptyList(),
        val streaming: Boolean = false,
        val streamingText: String? = null,
        val streamingTools: List<String> = emptyList(),
        val mode: ChatMode = ChatMode.CHAT,
        val providerId: String? = null,
        val modelId: String? = null,
        val models: List<ModelInfo> = emptyList(),
        val artifacts: List<Artifact> = emptyList(),
        val showModelSelector: Boolean = false,
        val error: CreateError? = null,
        val budgetWarning: LlmEvent.BudgetWarning? = null,
        val attachments: List<String> = emptyList(),
        val projectInstructions: String? = null,
        val agentDead: Boolean = false,
        val prompts: List<com.create.core.ai.PromptEntry> = emptyList(),
    ) {

        fun modelLabel(defaultLabel: String): String {
            val model = models.firstOrNull { it.id == modelId }
            return model?.displayName ?: modelId ?: defaultLabel
        }
    }

    private val chatId: String = savedStateHandle.get<String>("chatId").orEmpty()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Gasto de hoy (para Uso y coste y avisos). */
    val budget: StateFlow<com.create.core.ai.BudgetState?> = kotlinx.coroutines.flow.flow {
        emit(usage.budgetState())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var streamJob: Job? = null

    /** Identificador del chat para el drawer (resaltado del chat actual). */
    fun chatId(): String = chatId

    /** Accesor para el panel de artefactos (versiones bajo demanda). */
    fun artifactRepository(): ArtifactRepository = artifacts

    init {
        viewModelScope.launch {
            chatRepository.get(chatId)?.let { chat ->
                _state.update {
                    it.copy(title = chat.title, mode = chat.mode, providerId = chat.providerId, modelId = chat.modelId)
                }
                chat.projectId?.let { projectId ->
                    projects.get(projectId)?.instructions?.let { instructions ->
                        _state.update { it.copy(projectInstructions = instructions) }
                    }
                }
            }
        }
        viewModelScope.launch {
            transcript.messages(chatId).collect { messages -> _state.update { it.copy(messages = messages) } }
        }
        viewModelScope.launch {
            artifacts.artifacts(chatId).collect { list -> _state.update { it.copy(artifacts = list) } }
        }
        viewModelScope.launch {
            runner.connectionState.collect { connection ->
                _state.update { it.copy(agentDead = connection == com.create.core.chat.AgentConnectionState.DEAD) }
            }
        }
        viewModelScope.launch {
            runCatching { prompts.all() }.onSuccess { list -> _state.update { it.copy(prompts = list) } }
        }
        viewModelScope.launch { refreshModels() }
    }

    private suspend fun refreshModels() {
        val models = providers.providers()
            .flatMap { provider -> catalog.models(provider.id, Modality.TEXT).filter { it.enabled } }
            .sortedBy { it.rank }
        _state.update { it.copy(models = models) }
    }

    fun setMode(mode: ChatMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun openModelSelector() {
        viewModelScope.launch {
            refreshModels()
            _state.update { it.copy(showModelSelector = true) }
        }
    }

    fun closeModelSelector() {
        _state.update { it.copy(showModelSelector = false) }
    }

    fun selectModel(providerId: String?, modelId: String?) {
        _state.update { it.copy(providerId = providerId, modelId = modelId, showModelSelector = false) }
        viewModelScope.launch { chatRepository.setModel(chatId, providerId, modelId) }
    }

    fun addAttachment(name: String) {
        _state.update { it.copy(attachments = it.attachments + name) }
    }

    fun removeAttachment(name: String) {
        _state.update { it.copy(attachments = it.attachments - name) }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    fun dismissBudgetWarning() {
        _state.update { it.copy(budgetWarning = null) }
    }

    fun send(text: String) {
        val current = _state.value
        if (current.streaming) return
        if (text.isBlank() && current.attachments.isEmpty()) return
        val content = if (current.attachments.isEmpty()) {
            text
        } else {
            text + "\n\n" + current.attachments.joinToString("\n") { "[adjunto: $it]" }
        }
        viewModelScope.launch {
            transcript.append(
                Message(id = newId(), chatId = chatId, role = MessageRole.USER, content = content, createdAt = clock.nowMillis()),
            )
            _state.update { it.copy(attachments = emptyList()) }
            generate()
        }
    }

    /** STOP: cancela el stream local y avisa al proceso :agent. */
    fun stop() {
        streamJob?.cancel()
        runner.stop()
    }

    /** Reanudar tras la muerte del proceso agente. */
    fun resumeAgent() {
        runner.reconnect()
    }

    fun regenerate() {
        if (_state.value.streaming) return
        viewModelScope.launch { generate() }
    }

    fun editMessage(original: Message, newText: String) {
        if (_state.value.streaming) return
        viewModelScope.launch {
            transcript.append(
                original.copy(id = newId(), content = newText, editedFromId = original.id, createdAt = clock.nowMillis()),
            )
            generate()
        }
    }

    fun branchMessage(original: Message) {
        if (_state.value.streaming) return
        viewModelScope.launch {
            transcript.append(
                original.copy(id = newId(), branchOfId = original.id, createdAt = clock.nowMillis()),
            )
            generate()
        }
    }

    private suspend fun generate() {
        streamJob = viewModelScope.launch {
            _state.update { it.copy(streaming = true, streamingText = "", streamingTools = emptyList(), error = null) }
            val history = transcript.messages(chatId).first()
            val buffer = StringBuilder()
            val tools = mutableListOf<String>()
            var tokens: Pair<Long, Long>? = null
            var cancelled = false
            try {
                val snapshot = _state.value
                runner.stream(
                    chatId = chatId,
                    mode = snapshot.mode,
                    history = history,
                    providerId = snapshot.providerId,
                    modelId = snapshot.modelId,
                    projectInstructions = snapshot.projectInstructions,
                ).collect { event ->
                        when (event) {
                            is LlmEvent.Token -> {
                                buffer.append(event.delta)
                                _state.update { it.copy(streamingText = buffer.toString()) }
                            }
                            is LlmEvent.ToolCallStarted -> {
                                tools += event.name
                                _state.update { it.copy(streamingTools = tools.toList()) }
                            }
                            is LlmEvent.ToolCallDelta -> Unit
                            is LlmEvent.Completed -> tokens = (event.inputTokens ?: 0L) to (event.outputTokens ?: 0L)
                            is LlmEvent.BudgetWarning -> _state.update { it.copy(budgetWarning = event) }
                            is LlmEvent.Failed -> _state.update { it.copy(error = event.error) }
                        }
                    }
            } catch (cancellation: CancellationException) {
                cancelled = true
                if (buffer.isBlank()) throw cancellation
            } finally {
                val finalText = buffer.toString()
                if (finalText.isNotBlank() || tools.isNotEmpty()) {
                    val meta = buildMap {
                        if (tools.isNotEmpty()) put("tools", tools.joinToString(","))
                        tokens?.let { (input, output) ->
                            put("inputTokens", input.toString())
                            put("outputTokens", output.toString())
                        }
                        if (cancelled) put("cancelled", "1")
                    }
                    transcript.append(
                        Message(
                            id = newId(),
                            chatId = chatId,
                            role = MessageRole.ASSISTANT,
                            content = finalText,
                            createdAt = clock.nowMillis(),
                            meta = meta,
                        ),
                    )
                    saveArtifactsIfAny(finalText)
                }
                _state.update { it.copy(streaming = false, streamingText = null, streamingTools = emptyList()) }
            }
        }
    }

    /** Heurística del bloque C: HTML y código largo se guardan como artefactos versionados. */
    private suspend fun saveArtifactsIfAny(content: String) {
        extractCodeBlocks(content).forEach { block ->
            when {
                block.language?.lowercase() in setOf("html", "htm") ->
                    artifacts.save(chatId, "HTML", ArtifactKind.HTML, block.language, block.code)
                block.code.length > ARTIFACT_MIN_LENGTH ->
                    artifacts.save(chatId, "Código", ArtifactKind.CODE, block.language, block.code)
            }
        }
    }

    private fun newId(): String = java.util.UUID.randomUUID().toString()

    companion object {

        private const val ARTIFACT_MIN_LENGTH = 400

        fun extractCodeBlocks(markdown: String): List<CodeBlockInfo> {
            val blocks = mutableListOf<CodeBlockInfo>()
            var inCode = false
            var language: String? = null
            val buffer = StringBuilder()
            markdown.lines().forEach { line ->
                val isFence = line.trimStart().startsWith("```")
                when {
                    isFence && !inCode -> {
                        inCode = true
                        language = line.trimStart().removePrefix("```").trim().ifEmpty { null }
                    }
                    isFence && inCode -> {
                        blocks += CodeBlockInfo(language, buffer.toString().trimEnd('\n'))
                        buffer.setLength(0)
                        inCode = false
                    }
                    inCode -> buffer.appendLine(line)
                }
            }
            return blocks
        }
    }
}

data class CodeBlockInfo(val language: String?, val code: String)
