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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import com.create.core.chat.ToolchainInfo
import com.create.core.chat.ToolchainsRepository
import com.create.core.common.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ToolchainsViewModel @Inject constructor(
    private val toolchains: ToolchainsRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    data class UiState(
        val installed: List<ToolchainInfo> = emptyList(),
        val usageMb: Long = 0,
        val updates: List<com.create.core.chat.ToolchainUpdateInfo> = emptyList(),
        val message: String? = null,
        val confirmDeleteId: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    val settings = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.create.core.common.settings.AppSettings())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val settingsNow = settingsRepository.settings
            kotlinx.coroutines.delay(0)
            _state.update {
                it.copy(
                    installed = toolchains.installed(),
                    usageMb = toolchains.diskUsageBytes() / 1_000_000,
                )
            }
        }
    }

    fun checkUpdates() {
        _state.update { it.copy(updates = toolchains.checkUpdates(), message = null) }
    }

    fun update(packageId: String) {
        viewModelScope.launch {
            val detail = toolchains.installOrUpdate(packageId)
            _state.update { it.copy(message = detail) }
            refresh()
        }
    }

    fun requestDelete(packageId: String) {
        _state.update { it.copy(confirmDeleteId = packageId) }
    }

    fun confirmDelete() {
        val id = _state.value.confirmDeleteId ?: return
        viewModelScope.launch {
            toolchains.delete(id)
            _state.update { it.copy(confirmDeleteId = null, message = "Eliminado $id") }
            refresh()
        }
    }

    fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }

    fun cancelDelete() {
        _state.update { it.copy(confirmDeleteId = null) }
    }

    fun setAutoUpdate(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoUpdateToolchains(enabled) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolchainsScreen(
    onBack: () -> Unit,
    viewModel: ToolchainsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_engines)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::checkUpdates) {
                        Icon(Icons.Filled.Sync, contentDescription = stringResource(R.string.refresh))
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(12.dp)) {
            Text(
                text = "Uso de disco: ${state.usageMb} MB",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = settings.autoUpdateToolchains,
                    onCheckedChange = { viewModel.setAutoUpdate(it) },
                )
                Text(
                    text = "Actualizar toolchains automáticamente (la IA lo aprueba)",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (state.updates.isNotEmpty()) {
                Text("Actualizaciones disponibles:", style = MaterialTheme.typography.titleSmall)
            }
            state.updates.forEach { update ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${update.packageId}: ${update.currentVersion ?: "no instalado"} → ${update.newVersion}")
                        }
                        TextButton(onClick = { viewModel.update(update.packageId) }) { Text("Actualizar") }
                    }
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                items(state.installed.size) { index ->
                    val info = state.installed[index]
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${info.id} ${info.version}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${info.sizeBytes / 1_000_000} MB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { viewModel.requestDelete(info.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                            }
                        }
                    }
                }
            }
        }
    }

    state.message?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissMessage,
            title = { Text("Motores") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissMessage) { Text("OK") }
            },
        )
    }

    state.confirmDeleteId?.let { id ->
        AlertDialog(
            onDismissRequest = viewModel::cancelDelete,
            title = { Text("Eliminar $id") },
            text = { Text("Se liberará su espacio. Podrás reinstalarlo cuando se necesite.") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelDelete) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
