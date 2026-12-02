package com.create.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Save
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.create.core.chat.FileNode
import com.create.core.chat.LineDiff
import com.create.core.chat.ProjectFileRepository
import com.create.core.common.result.AppResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class WorkspaceViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val projectFiles: ProjectFileRepository,
) : ViewModel() {

    val projectId: String = savedStateHandle.get<String>("projectId").orEmpty()

    data class UiState(
        val files: List<FileNode> = emptyList(),
        val message: String? = null,
        val openPath: String? = null,
        val originalContent: String = "",
        val editedContent: String = "",
        val showDiff: Boolean = false,
        val hasSaf: Boolean = true,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val result = projectFiles.listTree(projectId)
            when (result) {
                is AppResult.Success -> _state.update { it.copy(files = result.data, message = null) }
                is AppResult.Failure -> _state.update { it.copy(hasSaf = false, message = result.error.messageText) }
            }
            // Sincroniza SAF → mirror (por hash) al abrir el workspace.
            projectFiles.syncFromSaf(projectId)
        }
    }

    fun openFile(path: String) {
        viewModelScope.launch {
            val content = projectFiles.readFile(projectId, path)
            when (content) {
                is AppResult.Success -> _state.update {
                    it.copy(openPath = path, originalContent = content.data, editedContent = content.data, showDiff = false)
                }
                is AppResult.Failure -> _state.update { it.copy(message = content.error.messageText) }
            }
        }
    }

    fun editContent(content: String) {
        _state.update { it.copy(editedContent = content) }
    }

    fun toggleDiff() {
        _state.update { it.copy(showDiff = !it.showDiff) }
    }

    fun save() {
        val path = _state.value.openPath ?: return
        viewModelScope.launch {
            val result = projectFiles.writeFile(projectId, path, _state.value.editedContent)
            when (result) {
                is AppResult.Success -> _state.update {
                    it.copy(originalContent = it.editedContent, message = null, showDiff = false)
                }
                is AppResult.Failure -> _state.update { it.copy(message = result.error.messageText) }
            }
        }
    }

    fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    onBack: () -> Unit,
    viewModel: WorkspaceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.dismissMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.projects_files)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.projects_back))
                    }
                },
                actions = {
                    if (state.openPath != null) {
                        IconButton(onClick = viewModel::toggleDiff) {
                            Icon(Icons.Filled.CompareArrows, contentDescription = stringResource(R.string.projects_diff))
                        }
                        IconButton(onClick = viewModel::save) {
                            Icon(Icons.Filled.Save, contentDescription = stringResource(R.string.projects_save))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (!state.hasSaf) {
                Text(
                    text = stringResource(R.string.projects_no_saf),
                    modifier = Modifier.padding(16.dp),
                )
            } else if (state.openPath == null) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.files.size) { index ->
                        val node = state.files[index]
                        Text(
                            text = node.path,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.openFile(node.path) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            } else if (state.showDiff) {
                DiffView(
                    diff = LineDiff.diff(state.originalContent, state.editedContent),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    val openPath = state.openPath
                    Text(
                        text = openPath,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    OutlinedTextField(
                        value = state.editedContent,
                        onValueChange = viewModel::editContent,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            }
        }
    }
}

@Composable
private fun DiffView(diff: List<LineDiff.DiffLine>, modifier: Modifier = Modifier) {
    LazyColumn(modifier = modifier) {
        items(diff.size) { index ->
            val line = diff[index]
            val background = when (line.type) {
                LineDiff.Type.ADDED -> Color(0x2255AA55)
                LineDiff.Type.REMOVED -> Color(0x22CC5555)
                LineDiff.Type.CONTEXT -> Color.Transparent
            }
            Text(
                text = when (line.type) {
                    LineDiff.Type.ADDED -> "+ ${line.text}"
                    LineDiff.Type.REMOVED -> "- ${line.text}"
                    LineDiff.Type.CONTEXT -> "  ${line.text}"
                },
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(background)
                    .padding(horizontal = 12.dp, vertical = 1.dp),
            )
        }
    }
}
