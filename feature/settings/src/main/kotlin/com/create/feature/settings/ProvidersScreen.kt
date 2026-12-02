package com.create.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.create.core.ai.CatalogSynchronizer
import com.create.core.model.KeyHealth
import com.create.core.ai.ProviderHealth
import com.create.core.ai.ProviderKeyRepository
import com.create.core.ai.HealthRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.map
import com.create.core.model.Provider
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProviderWithKeysUi(val provider: Provider, val keys: List<KeyHealth>)

@HiltViewModel
class ProvidersViewModel @Inject constructor(
    private val providers: ProviderKeyRepository,
    private val health: HealthRepository,
    private val synchronizer: CatalogSynchronizer,
) : ViewModel() {

    data class UiState(
        val items: List<ProviderWithKeysUi> = emptyList(),
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            providers.ensureNvidiaPreset()
            refresh()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val snapshot = health.snapshot()
            _state.update {
                it.copy(items = snapshot.map { entry -> ProviderWithKeysUi(entry.provider, entry.keys.map { view -> view.health }) })
            }
        }
    }

    fun addKey(providerId: String, label: String, secret: String) {
        viewModelScope.launch {
            val result = providers.addKey(providerId, label, secret)
            onResult(result, "Clave añadida")
            refresh()
        }
    }

    fun removeKey(keyId: String) {
        viewModelScope.launch {
            providers.removeKey(keyId)
            refresh()
        }
    }

    fun syncCatalog(providerId: String) {
        viewModelScope.launch {
            onResult(synchronizer.refresh(providerId).map { count -> "Catálogo sincronizado: $count modelos" })
            refresh()
        }
    }

    private fun <T> onResult(result: AppResult<T>, successMessage: String = "") {
        when (result) {
            is AppResult.Success -> _state.update { it.copy(message = successMessage) }
            is AppResult.Failure -> _state.update { it.copy(message = result.error.messageText) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvidersScreen(
    onBack: () -> Unit,
    viewModel: ProvidersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }
    var addProviderId by remember { mutableStateOf("") }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.refresh()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_providers)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                val first = state.items.firstOrNull()
                if (first != null) {
                    addProviderId = first.provider.id
                    showAddDialog = true
                }
            }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.providers_add_key))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.items.size) { index ->
                val item = state.items[index]
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.provider.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = item.provider.baseUrl ?: item.provider.type.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { viewModel.syncCatalog(item.provider.id) }) {
                                Icon(Icons.Filled.Sync, contentDescription = stringResource(R.string.providers_sync))
                            }
                        }
                        if (item.keys.isEmpty()) {
                            Text(
                                text = stringResource(R.string.providers_no_keys),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        item.keys.forEach { key ->
                            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${key.label} · ${key.fingerprint}", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = key.status.name + (key.lastErrorCategory?.let { " ($it)" } ?: ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (key.status == com.create.core.model.KeyStatus.HEALTHY) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                    )
                                }
                                IconButton(onClick = { viewModel.removeKey(key.keyId) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), modifier = Modifier.padding(0.dp))
                                }
                            }
                        }
                        TextButton(onClick = {
                            addProviderId = item.provider.id
                            showAddDialog = true
                        }) { Text(stringResource(R.string.providers_add_key)) }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var label by remember { mutableStateOf("principal") }
        var secret by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(stringResource(R.string.providers_add_key)) },
            text = {
                Column {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text(stringResource(R.string.providers_key_label)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = { Text(stringResource(R.string.providers_key_secret)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.addKey(addProviderId, label, secret)
                        showAddDialog = false
                    },
                ) { Text(stringResource(R.string.add)) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
