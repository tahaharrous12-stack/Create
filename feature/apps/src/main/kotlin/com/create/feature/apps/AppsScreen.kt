package com.create.feature.apps

import android.content.Intent
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.create.core.chat.BuildRecordInfo
import com.create.core.model.AppEntry
import com.create.core.model.AppKind
import com.create.core.model.AppStatus
import com.create.core.model.BuildTarget
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun format(ts: Long): String =
    SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(ts))

/** Sección Apps: tarjetas con estado, abrir, compilar, historial, instalar y compartir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(
    onContinueWithAi: (AppEntry) -> Unit,
    onBack: () -> Unit,
    viewModel: AppsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedApp by remember { mutableStateOf<AppEntry?>(null) }
    var logsForBuild by remember { mutableStateOf<BuildRecordInfo?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.apps_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(12.dp)) {
            if (state.apps.isEmpty()) {
                Text(stringResource(R.string.apps_empty), style = MaterialTheme.typography.bodyMedium)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.apps.size) { index ->
                    val app = state.apps[index]
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedApp = app },
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${app.name} v${app.versionName}", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${app.kind} · ${statusLabel(app.status)} · ${format(app.updatedAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = {
                                if (app.kind == AppKind.HTML5) {
                                    viewModel.openEntry(app.id)?.let { path ->
                                        runCatching { context.startActivity(com.create.game.GameActivity.intent(context, path)) }
                                    }
                                } else {
                                    selectedApp = app
                                }
                            }) { Text(stringResource(R.string.apps_open)) }
                        }
                    }
                }
            }
        }
    }

    selectedApp?.let { app ->
        var logs by remember(app.id) { mutableStateOf<List<String>>(emptyList()) }
        var building by remember(app.id) { mutableStateOf(false) }
        var builds by remember(app.id) { mutableStateOf(viewModel.builds(app.id)) }
        var target by remember { mutableStateOf(BuildTarget.WEB_HTML5) }

        AlertDialog(
            onDismissRequest = { selectedApp = null },
            title = { Text("${app.name} v${app.versionName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = {
                            if (app.kind == AppKind.HTML5) {
                                viewModel.openEntry(app.id)?.let { path ->
                                    runCatching { context.startActivity(com.create.game.GameActivity.intent(context, path)) }
                                }
                            }
                        }) { Text(stringResource(R.string.apps_open)) }
                        TextButton(onClick = {
                            selectedApp = null
                            onContinueWithAi(app)
                        }) { Text(stringResource(R.string.apps_continue_ai)) }
                    }

                    Text(stringResource(R.string.apps_build_target), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(BuildTarget.WEB_HTML5, BuildTarget.APK_DEBUG, BuildTarget.APK_RELEASE, BuildTarget.AAB).forEach { t ->
                            FilterChip(
                                selected = target == t,
                                onClick = { target = t },
                                label = { Text(t.name, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    // Selector de modelo propio de la app (Auto = mejor modelo + salto).
                    Text(stringResource(R.string.apps_model), style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = app.modelId == null,
                            onClick = { viewModel.setModelFor(app, null) },
                            label = { Text(stringResource(R.string.apps_model_auto), style = MaterialTheme.typography.labelSmall) },
                        )
                        state.models.take(4).forEach { model ->
                            FilterChip(
                                selected = app.modelId == model.id,
                                onClick = { viewModel.setModelFor(app, model.id) },
                                label = { Text(model.displayName, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                building = true
                                logs = emptyList()
                                viewModel.build(app.id, target, onLog = { line -> logs = logs + line }, onDone = {
                                    building = false
                                    builds = viewModel.builds(app.id)
                                })
                            },
                            enabled = !building,
                        ) { Text(stringResource(R.string.apps_build)) }
                        if (building) {
                            OutlinedButton(onClick = viewModel::cancelBuild) {
                                Text(stringResource(R.string.apps_cancel_build))
                            }
                        }
                    }
                    if (building) {
                        Text(stringResource(R.string.apps_building), style = MaterialTheme.typography.labelLarge)
                    }
                    logs.takeLast(6).forEach { line ->
                        Text(line, style = MaterialTheme.typography.labelSmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    }

                    Text(stringResource(R.string.apps_history), style = MaterialTheme.typography.labelLarge)
                    if (builds.isEmpty()) {
                        Text("—", style = MaterialTheme.typography.labelSmall)
                    }
                    builds.take(5).forEach { build ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val summary = buildString {
                                append("${build.target} · ${build.status} · ${format(build.startedAt)}")
                                build.sha256?.let { append(" · sha256:${it.take(8)}…") }
                                build.sizeBytes?.let { append(" · ${it / 1000} KB") }
                            }
                            Text(text = summary, style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                build.artifactPath?.let { path ->
                                    if (File(path).extension == "apk") {
                                        TextButton(onClick = {
                                            viewModel.installApk(context, path)
                                        }) { Text(stringResource(R.string.apps_install)) }
                                    }
                                    TextButton(onClick = {
                                        viewModel.sharePath(context, path)
                                    }) { Text(stringResource(R.string.apps_share)) }
                                }
                                TextButton(onClick = {
                                    viewModel.revert(app.id, build.id, onDone = { builds = viewModel.builds(app.id) })
                                }) { Text(stringResource(R.string.apps_revert)) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedApp = null }) { Text(stringResource(R.string.close)) }
            },
        )
    }
}

private fun statusLabel(status: AppStatus): String = when (status) {
    AppStatus.CREATING -> "EN CREACIÓN"
    AppStatus.BUILDING -> "COMPILANDO"
    AppStatus.READY -> "LISTO"
    AppStatus.ERROR -> "ERROR"
}
