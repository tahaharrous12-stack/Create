package com.create.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.create.core.ai.ChatTurn
import com.create.core.ai.LlmEvent
import com.create.core.ai.LlmRequest
import com.create.core.ai.engine.LlmFailoverEngine
import com.create.core.ai.ModelCatalogRepository
import com.create.core.model.ModelInfo
import com.create.core.ai.ProviderKeyRepository
import com.create.core.model.Modality
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class CompareViewModel @Inject constructor(
    private val engine: LlmFailoverEngine,
    private val providers: ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
) : ViewModel() {

    data class UiState(
        val models: List<ModelInfo> = emptyList(),
        val leftModelId: String? = null,
        val rightModelId: String? = null,
        val leftText: String = "",
        val rightText: String = "",
        val leftTokens: Long = 0,
        val rightTokens: Long = 0,
        val running: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var jobs: List<Job> = emptyList()

    init {
        viewModelScope.launch {
            val models = providers.providers()
                .flatMap { catalog.models(it.id, Modality.TEXT).filter { m -> m.enabled } }
                .sortedBy { it.rank }
            _state.update { it.copy(models = models, leftModelId = models.getOrNull(0)?.id, rightModelId = models.getOrNull(1)?.id) }
        }
    }

    fun select(side: Side, modelId: String) {
        _state.update { state ->
            if (side == Side.LEFT) state.copy(leftModelId = modelId) else state.copy(rightModelId = modelId)
        }
    }

    fun compare(prompt: String) {
        val snapshot = _state.value
        if (snapshot.running || prompt.isBlank()) return
        jobs.forEach { it.cancel() }
        _state.update { it.copy(running = true, leftText = "", rightText = "", leftTokens = 0, rightTokens = 0) }
        jobs = listOf(Side.LEFT to snapshot.leftModelId, Side.RIGHT to snapshot.rightModelId).map { (side, modelId) ->
            viewModelScope.launch {
                val buffer = StringBuilder()
                engine.stream(
                    chatId = "compare-$side",
                    request = LlmRequest(
                        modelId = modelId ?: "",
                        messages = listOf(ChatTurn(ChatTurnRole(), prompt)),
                    ),
                    preferredModelId = modelId,
                ).collect { event ->
                    when (event) {
                        is LlmEvent.Token -> buffer.append(event.delta)
                        is LlmEvent.Completed -> {
                            val tokens = (event.inputTokens ?: 0) + (event.outputTokens ?: 0)
                            _state.update { s ->
                                if (side == Side.LEFT) s.copy(leftTokens = tokens) else s.copy(rightTokens = tokens)
                            }
                        }
                        else -> Unit
                    }
                    _state.update { s ->
                        if (side == Side.LEFT) s.copy(leftText = buffer.toString()) else s.copy(rightText = buffer.toString())
                    }
                }
                _state.update { it.copy(running = false) }
            }
        }
    }

    enum class Side { LEFT, RIGHT }

    private fun ChatTurnRole() = com.create.core.ai.Role.USER
}

/** Comparación lado a lado de dos modelos con el mismo prompt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(
    onBack: () -> Unit,
    viewModel: CompareViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var prompt by remember { mutableStateOf("Escribe una función Kotlin que invierta una cadena.") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Comparar modelos") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            OutlinedButton(onClick = { viewModel.compare(prompt) }, enabled = !state.running) {
                Text(if (state.running) "Comparando…" else "Comparar")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    ModelPicker(state.models, state.leftModelId) { viewModel.select(CompareViewModel.Side.LEFT, it) }
                }
                Column(modifier = Modifier.weight(1f)) {
                    ModelPicker(state.models, state.rightModelId) { viewModel.select(CompareViewModel.Side.RIGHT, it) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Card(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("A · ${state.leftTokens} tokens", style = MaterialTheme.typography.labelSmall)
                        Text(state.leftText.ifBlank { "—" }, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Card(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("B · ${state.rightTokens} tokens", style = MaterialTheme.typography.labelSmall)
                        Text(state.rightText.ifBlank { "—" }, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelPicker(models: List<ModelInfo>, selected: String?, onSelect: (String) -> Unit) {
    Column {
        models.take(4).forEach { model ->
            FilterChip(
                selected = selected == model.id,
                onClick = { onSelect(model.id) },
                label = { Text(model.displayName, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.padding(2.dp),
            )
        }
    }
}
