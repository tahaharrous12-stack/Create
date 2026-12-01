package com.create.feature.chat

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.create.core.model.Message
import com.create.core.ui.ToolCard
import com.create.feature.chat.components.AppDrawer
import com.create.feature.chat.components.ArtifactPanel
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import com.create.feature.chat.components.Composer
import com.create.feature.chat.components.MessageBubble
import com.create.feature.chat.components.ModelSelectorSheet
import kotlinx.coroutines.launch

/** Pantalla de chat estilo Claude: mensajes, compositor, drawer y artefactos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onNavigate: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onNewChat: (String) -> Unit,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var showArtifacts by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<Message?>(null) }
    var editText by remember { mutableStateOf("") }

    // Entrada por voz:RecognizerIntent con permiso RECORD_AUDIO en runtime.
    val voiceActivityLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) viewModel.send(spoken)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla ahora")
            }
            runCatching { voiceActivityLauncher.launch(intent) }
        }
    }
    fun launchVoice() {
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            }
            runCatching { voiceActivityLauncher.launch(intent) }
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(state.messages.size, state.streamingText) {
        val last = state.messages.size - 1
        if (last >= 0) listState.animateScrollToItem(last)
    }
    LaunchedEffect(state.error) {
        state.error?.let { error ->
            snackbarHostState.showSnackbar(error.messageText)
            viewModel.dismissError()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppDrawer(
                currentChatId = chatIdOf(viewModel),
                onNewChat = { chat -> onNewChat(chat.id) },
                onOpenChat = { id -> onNewChat(id) },
                onNavigate = {
                    scope.launch { drawerState.close() }
                    onNavigate(it)
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    onOpenSettings()
                },
            )
        },
    ) {
        val context = androidx.compose.ui.platform.LocalContext.current

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(state.title.ifBlank { "Create" }) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menú")
                        }
                    },
                    actions = {
                        IconButton(onClick = { showArtifacts = true }) {
                            Icon(Icons.Filled.Description, contentDescription = stringResource(R.string.artifacts))
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.nav_settings))
                        }
                    },
                )
            },
            bottomBar = {
                if (state.agentDead) {
                    androidx.compose.material3.Surface(tonalElevation = 4.dp) {
                    androidx.compose.material3.Surface(tonalElevation = 4.dp) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "El proceso del agente se cerró inesperadamente.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = viewModel::resumeAgent) { Text("Reanudar") }
                        }
                    }
                }
                Composer(
                    mode = state.mode,
                    modelLabel = state.modelLabel(stringResource(R.string.model_auto)),
                    attachments = state.attachments,
                    streaming = state.streaming,
                    promptSuggestions = state.prompts.map { it.title to it.body },
                    onSend = viewModel::send,
                    onStop = viewModel::stop,
                    onSetMode = viewModel::setMode,
                    onOpenModelSelector = viewModel::openModelSelector,
                    onAddAttachment = viewModel::addAttachment,
                    onRemoveAttachment = viewModel::removeAttachment,
                    onVoiceInput = { launchVoice() },
                )
            },
        ) { padding ->
            Box(modifier = Modifier.padding(padding).fillMaxSize()) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(state.messages.size) { index ->
                        val message = state.messages[index]
                        MessageBubble(
                            message = message,
                            onEdit = { original ->
                                editingMessage = original
                                editText = original.content
                            },
                            onBranch = viewModel::branchMessage,
                            onRegenerate = viewModel::regenerate,
                        )
                    }
                    if (state.streaming) {
                        item {
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                                state.streamingTools.forEach { tool ->
                                    ToolCard(toolName = tool, detail = "", modifier = Modifier.padding(vertical = 2.dp))
                                }
                                Text(
                                    text = state.streamingText.orEmpty() + "▍",
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showModelSelector) {
        ModelSelectorSheet(
            models = state.models,
            selectedProviderId = state.providerId,
            selectedModelId = state.modelId,
            onSelect = viewModel::selectModel,
            onDismiss = viewModel::closeModelSelector,
        )
    }

    if (showArtifacts) {
        ArtifactPanel(
            artifacts = state.artifacts,
            artifactRepository = viewModel.artifactRepository(),
            onDismiss = { showArtifacts = false },
        )
    }

    editingMessage?.let { original ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text(stringResource(R.string.edit_message)) },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.editMessage(original, editText)
                        editingMessage = null
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

private fun chatIdOf(viewModel: ChatViewModel): String = viewModel.chatId()
