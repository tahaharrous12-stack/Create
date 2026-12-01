package com.create.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.create.core.ai.UsageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class UsageViewModel @Inject constructor(
    private val usage: UsageRepository,
) : ViewModel() {

    data class UiState(
        val spentTodayUsd: Double = 0.0,
        val dailyLimitUsd: Double? = null,
        val entries: List<com.create.core.model.UsageEntry> = emptyList(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val budget = usage.budgetState()
            val recent = usage.recentUsage(50)
            _state.update { it.copy(spentTodayUsd = budget.spentTodayUsd, dailyLimitUsd = budget.dailyLimitUsd, entries = recent) }
        }
    }

    fun setDailyLimit(limit: Double?) {
        viewModelScope.launch {
            usage.setDailyBudgetUsd(limit)
            refresh()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(
    onBack: () -> Unit,
    viewModel: UsageViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var limitText by remember(state.dailyLimitUsd) { mutableStateOf(state.dailyLimitUsd?.toString().orEmpty()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_usage)) },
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
                .padding(16.dp),
        ) {
            Text(
                text = "${stringResource(R.string.usage_spent_today)}: $%.2f".format(state.spentTodayUsd),
                style = MaterialTheme.typography.headlineSmall,
            )
            OutlinedTextField(
                value = limitText,
                onValueChange = { limitText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text(stringResource(R.string.usage_limit)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                singleLine = true,
            )
            TextButton(onClick = { viewModel.setDailyLimit(limitText.toDoubleOrNull()) }) {
                Text(stringResource(R.string.save))
            }
            Text(
                text = stringResource(R.string.usage_recent),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 12.dp),
            )
            if (state.entries.isEmpty()) {
                Text(stringResource(R.string.usage_no_entries), style = MaterialTheme.typography.bodySmall)
            }
            LazyColumn {
                items(state.entries.size) { index ->
                    val entry = state.entries[index]
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(modifier = Modifier.padding(10.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${entry.providerId ?: "—"} · ${entry.modelId ?: "—"}", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "${entry.inputTokens} in / ${entry.outputTokens} out",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(text = "$%.4f".format(entry.costUsd), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
