package com.create.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.create.core.ai.CatalogSynchronizer
import com.create.core.ai.ModelCatalogRepository
import com.create.core.model.ModelInfo
import com.create.core.ai.ProviderKeyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ModelsViewModel @Inject constructor(
    private val providers: ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
    private val synchronizer: CatalogSynchronizer,
) : ViewModel() {

    data class UiState(
        val providers: List<com.create.core.model.Provider> = emptyList(),
        val selectedProviderId: String? = null,
        val models: List<ModelInfo> = emptyList(),
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val list = providers.providers()
            val first = list.firstOrNull()?.id
            _state.update { it.copy(providers = list, selectedProviderId = first) }
            loadModels(first)
        }
    }

    fun selectProvider(providerId: String) {
        _state.update { it.copy(selectedProviderId = providerId) }
        viewModelScope.launch { loadModels(providerId) }
    }

    private suspend fun loadModels(providerId: String?) {
        val models = providerId?.let { catalog.models(it) }.orEmpty()
        _state.update { it.copy(models = models) }
    }

    fun refresh() {
        val providerId = _state.value.selectedProviderId ?: return
        viewModelScope.launch {
            val result = synchronizer.refresh(providerId)
            _state.update {
                it.copy(
                    message = when (result) {
                        is com.create.core.common.result.AppResult.Success -> "Catálogo: ${result.data} modelos"
                        is com.create.core.common.result.AppResult.Failure -> result.error.messageText
                    },
                )
            }
            loadModels(providerId)
        }
    }

    fun setRank(modelId: String, rank: Int) {
        val providerId = _state.value.selectedProviderId ?: return
        viewModelScope.launch {
            catalog.setRank(providerId, modelId, rank)
            loadModels(providerId)
        }
    }

    fun setEnabled(modelId: String, enabled: Boolean) {
        val providerId = _state.value.selectedProviderId ?: return
        viewModelScope.launch {
            catalog.setEnabled(providerId, modelId, enabled)
            loadModels(providerId)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    onBack: () -> Unit,
    onCompare: () -> Unit = {},
    viewModel: ModelsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var rankDialogModel by remember { mutableStateOf<ModelInfo?>(null) }
    var rankText by remember { mutableStateOf("") }

    androidx.compose.runtime.LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_models)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    TextButton(onClick = onCompare) { Text("Comparar") }
                    IconButton(onClick = viewModel::refresh) {
                        Icon(Icons.Filled.Sync, contentDescription = stringResource(R.string.refresh))
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
                items(state.providers.size) { index ->
                    val provider = state.providers[index]
                    FilterChip(
                        selected = provider.id == state.selectedProviderId,
                        onClick = { viewModel.selectProvider(provider.id) },
                        label = { Text(provider.name) },
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.models.size) { index ->
                    val model = state.models[index]
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(model.displayName, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "${model.providerId} · ${stringResource(R.string.models_rank)} ${model.rank} · " +
                                        "${model.contextTokens} ${stringResource(R.string.models_context)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = {
                                rankDialogModel = model
                                rankText = model.rank.toString()
                            }) { Text(stringResource(R.string.models_rank)) }
                            Switch(
                                checked = model.enabled,
                                onCheckedChange = { viewModel.setEnabled(model.id, it) },
                            )
                        }
                    }
                }
            }
        }
    }

    rankDialogModel?.let { model ->
        AlertDialog(
            onDismissRequest = { rankDialogModel = null },
            title = { Text(model.displayName) },
            text = {
                OutlinedTextField(
                    value = rankText,
                    onValueChange = { rankText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.models_rank)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setRank(model.id, rankText.toIntOrNull() ?: model.rank)
                        rankDialogModel = null
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { rankDialogModel = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
