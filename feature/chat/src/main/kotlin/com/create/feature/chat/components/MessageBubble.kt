package com.create.feature.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.create.core.model.Message
import com.create.core.model.MessageKind
import com.create.core.model.MessageRole
import com.create.core.ui.MarkdownText
import com.create.feature.chat.R

/** Burbuja de mensaje con acciones: copiar, regenerar (asistente), editar y ramificar (usuario). */
@Composable
fun MessageBubble(
    message: Message,
    onEdit: (Message) -> Unit,
    onBranch: (Message) -> Unit,
    onRegenerate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isUser = message.role == MessageRole.USER
    val clipboard = LocalClipboardManager.current
    val bubbleShape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = if (isUser) 16.dp else 4.dp,
        bottomEnd = if (isUser) 4.dp else 16.dp,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            shape = bubbleShape,
            color = when {
                isUser -> MaterialTheme.colorScheme.primaryContainer
                message.meta["cancelled"] == "1" -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.widthIn(max = 340.dp),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (message.kind == MessageKind.TOOL_CALL || message.kind == MessageKind.TOOL_RESULT) {
                    com.create.core.ui.ToolCard(
                        toolName = message.meta["tool"] ?: "tool",
                        detail = message.content,
                    )
                } else {
                    if (isUser) {
                        Text(text = message.content, style = MaterialTheme.typography.bodyLarge)
                    } else {
                        MarkdownText(markdown = message.content)
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { clipboard.setText(AnnotatedString(message.content)) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy), modifier = Modifier.size(16.dp))
            }
            if (!isUser) {
                IconButton(onClick = onRegenerate, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.regenerate), modifier = Modifier.size(16.dp))
                }
            } else {
                IconButton(onClick = { onEdit(message) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit), modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { onBranch(message) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Splitscreen, contentDescription = stringResource(R.string.branch), modifier = Modifier.size(16.dp))
                }
            }
            if (message.meta["inputTokens"] != null) {
                Text(
                    text = "${message.meta["inputTokens"]}→${message.meta["outputTokens"]}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
