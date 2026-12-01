package com.create.feature.chat.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AppSettings
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dropdown
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.VideoCameraBack
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.create.core.chat.ChatRepository
import com.create.core.model.Chat
import com.create.core.model.ChatMode
import com.create.feature.chat.R
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class DrawerViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
) : ViewModel() {

    val query = MutableStateFlow("")

    val chats: StateFlow<List<Chat>> = combine(chatRepository.observeRecent(), query) { list, filter ->
        if (filter.isBlank()) list else list.filter { it.title.contains(filter, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun createChat(title: String, mode: ChatMode): Chat? =
        chatRepository.create(mode = mode, title = title).getOrNull()

    fun delete(chat: Chat) {
        viewModelScope.launch { chatRepository.delete(chat.id) }
    }
}

/** Drawer: Nuevo chat, historial con búsqueda, Proyectos, Apps y secciones Code/Auto. */
@Composable
fun AppDrawer(
    currentChatId: String,
    onNewChat: (Chat) -> Unit,
    onOpenChat: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: DrawerViewModel = hiltViewModel(),
) {
    val chats by viewModel.chats.collectAsState()
    val query by viewModel.query.collectAsState()

    ModalDrawerSheet {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "Create",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(12.dp),
            )
            DrawerItem(
                icon = Icons.Filled.Add,
                label = stringResource(R.string.new_chat),
                onClick = {
                    viewModel.onCreateChatSync { chat -> if (chat != null) onNewChat(chat) }
                },
            )
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = { Text(stringResource(R.string.search_history)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            )
            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                items(chats.size) { index ->
                    val chat = chats[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChat(chat.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chat.title,
                                style = if (chat.id == currentChatId) {
                                    MaterialTheme.typography.titleSmall
                                } else {
                                    MaterialTheme.typography.bodyMedium
                                },
                            )
                            Text(
                                text = chat.mode.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { viewModel.delete(chat) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            HorizontalDivider()
            DrawerItem(Icons.Filled.Web, stringResource(R.string.nav_projects)) { onNavigate("projects") }
            DrawerItem(Icons.Filled.PlayArrow, stringResource(R.string.nav_apps)) { onNavigate("apps") }
            DrawerItem(Icons.Filled.Code, stringResource(R.string.nav_code)) { onNavigate("code") }
            DrawerItem(Icons.Filled.SmartToy, stringResource(R.string.nav_auto_code)) { onNavigate("auto-code") }
            DrawerItem(Icons.Filled.Image, stringResource(R.string.nav_auto_image)) { onNavigate("auto-image") }
            DrawerItem(Icons.Filled.VideoCameraBack, stringResource(R.string.nav_auto_video)) { onNavigate("auto-video") }
            Spacer(modifier = Modifier.size(8.dp))
            DrawerItem(Icons.Filled.AppSettings, stringResource(R.string.nav_settings)) { onOpenSettings() }
        }
    }
}

private fun DrawerViewModel.onCreateChatSync(onCreated: (Chat?) -> Unit) {
    // Se llama desde composición; usar una corrutina del ViewModel.
    viewModelScope.launch { onCreated(createChatSuspend()) }
}

private suspend fun DrawerViewModel.createChatSuspend(): Chat? =
    createChat("Nuevo chat", ChatMode.CHAT)

@Composable
private fun DrawerItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.size(12.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}
