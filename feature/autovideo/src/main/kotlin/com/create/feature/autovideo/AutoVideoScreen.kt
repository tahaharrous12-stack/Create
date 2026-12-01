package com.create.feature.autovideo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.create.core.ai.VideoJobState

/** Auto Video: jobs asíncronos con WorkManager; failover solo antes de crear. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoVideoScreen(
    projectId: String?,
    onBack: () -> Unit,
    viewModel: AutoVideoViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var prompt by rememberSaveable { mutableStateOf("") }

    androidx.compose.runtime.LaunchedEffect(projectId) {
        viewModel.setProject(projectId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.autovideo_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refreshAll) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.autovideo_refresh))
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
            if (!state.supported) {
                Card {
                    Text(
                        text = stringResource(R.string.autovideo_no_support),
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                placeholder = { Text(stringResource(R.string.autovideo_prompt)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            Button(
                onClick = { viewModel.create(prompt) },
                enabled = !state.running && prompt.isNotBlank() && state.supported,
            ) { Text(stringResource(R.string.autovideo_create)) }
            state.message?.let { message ->
                Text(message, style = MaterialTheme.typography.bodySmall)
            }
            Text(stringResource(R.string.autovideo_jobs), style = MaterialTheme.typography.titleSmall)
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.jobs.size) { index ->
                    val job = state.jobs[index]
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(job.prompt.take(120), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${job.state}${job.progressPercent?.let { " · $it%" } ?: ""}" +
                                    (job.errorText?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = when (job.state) {
                                    VideoJobState.DONE -> MaterialTheme.colorScheme.primary
                                    VideoJobState.ERROR -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            if (job.state == VideoJobState.DONE && job.resultPath == null) {
                                OutlinedButton(onClick = { viewModel.download(job.jobId) }) {
                                    Text(stringResource(R.string.autovideo_download))
                                }
                            }
                            job.resultPath?.let { path ->
                                Text(
                                    text = stringResource(R.string.autovideo_downloaded, path),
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
}
