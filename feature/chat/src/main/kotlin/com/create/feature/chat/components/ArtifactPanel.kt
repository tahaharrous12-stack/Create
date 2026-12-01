package com.create.feature.chat.components

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.create.core.chat.Artifact
import com.create.core.chat.ArtifactKind
import com.create.core.chat.ArtifactRepository
import com.create.core.chat.ArtifactVersion
import com.create.core.ui.CodeBlock
import kotlinx.coroutines.flow.first

/**
 * Panel de artefactos con versiones. HTML se renderiza en una WebView tratada
 * como no confiable (javascript desactivado y onRenderProcessGone controlado;
 * el proceso :game dedicado llega con los motores).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtifactPanel(
    artifacts: List<Artifact>,
    artifactRepository: ArtifactRepository,
    onDismiss: () -> Unit,
) {
    var selected by remember(artifacts) { mutableStateOf(artifacts.firstOrNull()) }
    var versions by remember(selected?.id) { mutableStateOf<List<ArtifactVersion>>(emptyList()) }
    var selectedVersion by remember(selected?.id) { mutableStateOf<ArtifactVersion?>(null) }

    LaunchedEffect(selected?.id) {
        val id = selected?.id ?: return@LaunchedEffect
        versions = artifactRepository.versions(id).first()
        selectedVersion = versions.lastOrNull()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            if (artifacts.isEmpty()) {
                Text(
                    text = "Sin artefactos todavía",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
                return@ModalBottomSheet
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            ) {
                artifacts.take(8).forEach { artifact ->
                    FilterChip(
                        selected = artifact.id == selected?.id,
                        onClick = { selected = artifact },
                        label = { Text("${artifact.title} v${artifact.versionCount}") },
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
            if (versions.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                ) {
                    versions.forEach { version ->
                        FilterChip(
                            selected = version.version == selectedVersion?.version,
                            onClick = { selectedVersion = version },
                            label = { Text("v${version.version}") },
                            modifier = Modifier.padding(4.dp),
                        )
                    }
                }
            }
            val content = selectedVersion?.content.orEmpty()
            when (selected?.kind) {
                ArtifactKind.HTML -> HtmlPreview(html = content)
                ArtifactKind.CODE -> CodeBlock(language = selected?.language, code = content)
                else -> Text(
                    text = content,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun HtmlPreview(html: String, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(360.dp),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                        view.destroy()
                        return true
                    }
                }
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        },
    )
}
