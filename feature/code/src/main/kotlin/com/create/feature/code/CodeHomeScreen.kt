package com.create.feature.code

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.create.core.chat.ChatRepository
import com.create.core.chat.ProjectRepository
import com.create.core.model.ChatMode
import com.create.core.common.result.getOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class CodeHomeViewModel @Inject constructor(
    private val projectsRepository: ProjectRepository,
    private val chats: ChatRepository,
) : ViewModel() {

    private val _projects = MutableStateFlow<List<com.create.core.model.Project>>(emptyList())
    val projects: StateFlow<List<com.create.core.model.Project>> = _projects.asStateFlow()

    init {
        viewModelScope.launch {
            projectsRepository.observeAll().firstOrNull()?.let { found ->
                _projects.update { found }
            }
        }
    }

    /** Abre un chat de sesión Code enlazado al proyecto. */
    fun openCodeChat(projectId: String, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            val chat = chats.create(
                mode = ChatMode.CODE,
                projectId = projectId,
                title = "Code · ${_projects.value.firstOrNull { it.id == projectId }?.name ?: projectId}",
            ).getOrNull()
            if (chat != null) onOpened(chat.id)
        }
    }
}

/** Sección Code: sesión de código por proyecto (el chat usa modo CODE). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeHomeScreen(
    onOpenChat: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: CodeHomeViewModel = hiltViewModel(),
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.code_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(12.dp)) {
            if (projects.isEmpty()) {
                Text(stringResource(R.string.code_needs_project), style = MaterialTheme.typography.bodyMedium)
            }
            LazyColumn {
                items(projects.size) { index ->
                    val project = projects[index]
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { viewModel.openCodeChat(project.id, onOpenChat) },
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(project.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = stringResource(R.string.code_open_chat),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
