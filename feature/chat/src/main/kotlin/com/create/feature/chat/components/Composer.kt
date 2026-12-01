package com.create.feature.chat.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.create.core.model.ChatMode
import com.create.feature.chat.R

/** Compositor inferior: texto, adjuntos, voz, comandos "/", modos y modelo. */
@Composable
fun Composer(
    mode: ChatMode,
    modelLabel: String,
    attachments: List<String>,
    streaming: Boolean,
    promptSuggestions: List<Pair<String, String>>,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onSetMode: (ChatMode) -> Unit,
    onOpenModelSelector: () -> Unit,
    onAddAttachment: (String) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onVoiceInput: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val showSuggestions = text.startsWith("/") && !text.contains(' ')

    Surface(tonalElevation = 2.dp) {
        Column(modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
            if (showSuggestions) {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    promptSuggestions
                        .filter { it.first.startsWith(text.removePrefix("/"), ignoreCase = true) }
                        .take(4)
                        .forEach { (title, body) ->
                            Text(
                                text = "/$title — $body",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        text = body
                                        onVoiceInput(body)
                                    }
                                    .padding(6.dp),
                            )
                        }
                }
            }
            if (attachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    attachments.forEach { attachment ->
                        InputChip(
                            selected = false,
                            onClick = {},
                            label = { Text(attachment, style = MaterialTheme.typography.labelSmall) },
                            trailingIcon = {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .padding(2.dp),
                                )
                            },
                            modifier = Modifier.padding(0.dp),
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.Bottom) {
                IconButton(onClick = { onAddAttachment("archivo-${attachments.size + 1}") }) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.attach))
                }
                IconButton(onClick = { onVoiceInput("") }) {
                    Icon(Icons.Filled.Mic, contentDescription = "Voz")
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.composer_hint)) },
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp),
                    maxLines = 5,
                )
                if (streaming) {
                    IconButton(onClick = onStop) {
                        Icon(
                            Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.stop),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            onSend(text)
                            text = ""
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.send))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModeChip(ChatMode.CHAT, mode, onSetMode, stringResource(R.string.mode_chat))
                ModeChip(ChatMode.CODE, mode, onSetMode, stringResource(R.string.mode_code))
                ModeChip(ChatMode.AUTO_CODE, mode, onSetMode, stringResource(R.string.mode_auto_code))
                ModeChip(ChatMode.AUTO_IMAGE, mode, onSetMode, stringResource(R.string.mode_auto_image))
                ModeChip(ChatMode.AUTO_VIDEO, mode, onSetMode, stringResource(R.string.mode_auto_video))
                AssistChip(onClick = onOpenModelSelector, label = { Text(modelLabel) })
            }
        }
    }
}

@Composable
private fun ModeChip(
    value: ChatMode,
    selected: ChatMode,
    onSetMode: (ChatMode) -> Unit,
    label: String,
) {
    FilterChip(
        selected = value == selected,
        onClick = { onSetMode(value) },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
    )
}
