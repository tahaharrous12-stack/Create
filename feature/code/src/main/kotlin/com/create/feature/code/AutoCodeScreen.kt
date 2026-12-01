package com.create.feature.code

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.create.core.chat.AutoCodeEvent
import com.create.core.chat.AutoCodeLimits
import com.create.core.chat.AutoCodeRunner
import com.create.core.chat.AutoFinishReason
import com.create.core.chat.ProjectRepository
import com.create.core.common.result.AppResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class AutoCodeViewModel @Inject constructor(
    private val autoCode: AutoCodeRunner,
    private val projects: ProjectRepository,
) : ViewModel() {

    data class UiState(
        val projects: List<com.create.core.model.Project> = emptyList(),
        val selectedProjectId: String? = null,
        val goal: String = "",
        val autoApprove: Boolean = false,
        val running: Boolean = false,
        val step: Int = 0,
        val timeline: List<String> = emptyList(),
        val approval: AutoCodeEvent.ApprovalRequested? = null,
        val finished: AutoCodeEvent.Finished? = null,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var sessionJob: Job? = null

    init {
        viewModelScope.launch {
            val found = projects.observeAll().firstOrNull()
            if (found != null) {
                _state.update { it.copy(projects = found, selectedProjectId = found.firstOrNull()?.id) }
            }
        }
    }

    fun selectProject(id: String) = _state.update { it.copy(selectedProjectId = id) }

    fun setGoal(goal: String) = _state.update { it.copy(goal = goal) }

    fun setAutoApprove(enabled: Boolean) = _state.update { it.copy(autoApprove = enabled) }

    fun start() {
        val snapshot = _state.value
        val projectId = snapshot.selectedProjectId ?: return
        if (snapshot.running || snapshot.goal.isBlank()) return
        sessionJob = viewModelScope.launch {
            _state.update { it.copy(running = true, timeline = emptyList(), finished = null, step = 0) }
            autoCode.start(
                chatId = "auto-$projectId-${System.currentTimeMillis()}",
                projectId = projectId,
                goal = snapshot.goal,
                limits = AutoCodeLimits(),
                autoApprove = snapshot.autoApprove,
            ).collect { event ->
                when (event) {
                    is AutoCodeEvent.Thought -> _state.update {
                        it.copy(step = event.step, timeline = it.timeline + "— ${event.text.take(300)}")
                    }
                    is AutoCodeEvent.ToolUsed -> _state.update {
                        it.copy(timeline = it.timeline + "[${event.tool}] ${event.summary.take(300)}")
                    }
                    is AutoCodeEvent.ApprovalRequested -> _state.update { it.copy(approval = event) }
                    is AutoCodeEvent.Checkpoint -> _state.update {
                        it.copy(timeline = it.timeline + "✓ checkpoint paso ${event.step}")
                    }
                    is AutoCodeEvent.Finished -> _state.update { it.copy(finished = event, running = false) }
                    is AutoCodeEvent.Started -> _state.update {
                        it.copy(timeline = it.timeline + "workspace: ${event.workspacePath}")
                    }
                }
            }
        }
    }

    fun stop() {
        autoCode.stop()
        _state.update { it.copy(running = false) }
    }

    fun respondApproval(approved: Boolean) {
        autoCode.respondApproval(approved)
        _state.update { it.copy(approval = null) }
    }

    fun revertLastStep() {
        val step = _state.value.step
        if (step <= 0) return
        val result = autoCode.revertStep(step)
        if (result is AppResult.Failure) {
            _state.update { it.copy(error = result.error.messageText) }
        } else {
            _state.update { it.copy(timeline = it.timeline + "↩ revertido al checkpoint del paso $step") }
        }
    }

    fun revertSession() {
        val result = autoCode.revertSession()
        if (result is AppResult.Failure) {
            _state.update { it.copy(error = result.error.messageText) }
        } else {
            _state.update { it.copy(timeline = it.timeline + "↩ sesión revertida al estado inicial") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoCodeScreen(
    onBack: () -> Unit,
    viewModel: AutoCodeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var goal by remember(state.goal) { mutableStateOf(state.goal) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.autocode_title)) },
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.projects.isEmpty()) {
                Text(stringResource(R.string.autocode_needs_project), style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.projects.forEach { project ->
                    androidx.compose.material3.FilterChip(
                        selected = project.id == state.selectedProjectId,
                        onClick = { viewModel.selectProject(project.id) },
                        label = { Text(project.name) },
                    )
                }
            }
            Text(
                text = stringResource(
                    R.string.autocode_limits,
                    AutoCodeLimits().maxSteps,
                    AutoCodeLimits().maxTokens.toString(),
                    (AutoCodeLimits().deadlineMillis / 60_000).toInt(),
                    AutoCodeLimits().maxCostUsd?.toString() ?: "—",
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = state.autoApprove, onCheckedChange = viewModel::setAutoApprove)
                Text(stringResource(R.string.autocode_auto_approve), style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(
                value = goal,
                onValueChange = {
                    goal = it
                    viewModel.setGoal(it)
                },
                placeholder = { Text(stringResource(R.string.autocode_goal)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.running) {
                    Button(onClick = viewModel::stop) { Text(stringResource(R.string.autocode_stop)) }
                } else {
                    Button(onClick = viewModel::start) { Text(stringResource(R.string.autocode_start)) }
                }
                OutlinedButton(onClick = viewModel::revertLastStep) {
                    Text(stringResource(R.string.autocode_revert_step))
                }
                OutlinedButton(onClick = viewModel::revertSession) {
                    Text(stringResource(R.string.autocode_revert_session))
                }
            }
            if (state.running) {
                Text(
                    text = stringResource(R.string.autocode_running, state.step),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            state.finished?.let { finished ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Text(
                        text = stringResource(R.string.autocode_finished, finished.reason.name),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.timeline.size) { index ->
                    Text(
                        text = state.timeline[index],
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
    }

    state.approval?.let { approval ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.autocode_approve_title, approval.tool, approval.risk)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null)
                    Text(
                        text = "Esta herramienta puede ejecutar código, acceder a la red o destruir datos.",
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.respondApproval(true) }) {
                    Text(stringResource(R.string.autocode_approve))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.respondApproval(false) }) {
                    Text(stringResource(R.string.autocode_deny))
                }
            },
        )
    }
}
