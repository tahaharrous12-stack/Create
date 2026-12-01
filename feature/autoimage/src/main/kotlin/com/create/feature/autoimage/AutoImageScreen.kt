package com.create.feature.autoimage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.create.core.ai.GeneratedImageFile

/** Auto Image: genera con el mejor modelo de imagen, salta si falla; galería por proyecto. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoImageScreen(
    projectId: String?,
    onBack: () -> Unit,
    viewModel: AutoImageViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var prompt by rememberSaveable { mutableStateOf("") }

    androidx.compose.runtime.LaunchedEffect(projectId) {
        viewModel.setProject(projectId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.autoimage_title)) },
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
            if (!state.supported) {
                Card {
                    Text(
                        text = stringResource(R.string.autoimage_no_support),
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                placeholder = { Text(stringResource(R.string.autoimage_prompt)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = state.enhance, onCheckedChange = viewModel::setEnhance)
                Text(stringResource(R.string.autoimage_enhance), style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.generate(prompt) },
                    enabled = !state.running && prompt.isNotBlank() && state.supported,
                ) { Text(stringResource(R.string.autoimage_generate)) }
                OutlinedButton(
                    onClick = { viewModel.generateVariations(prompt) },
                    enabled = !state.running && state.gallery.isNotEmpty(),
                ) { Text(stringResource(R.string.autoimage_variations)) }
            }
            if (state.running) {
                Text(stringResource(R.string.autoimage_running), style = MaterialTheme.typography.labelLarge)
            }
            state.error?.let { error ->
                Text(
                    text = stringResource(R.string.autoimage_error, error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(stringResource(R.string.autoimage_gallery), style = MaterialTheme.typography.titleSmall)
            LazyVerticalGrid(columns = GridCells.Adaptive(120.dp), modifier = Modifier.fillMaxSize()) {
                items(state.gallery.size) { index ->
                    val image = state.gallery[index]
                    Card(modifier = Modifier.padding(4.dp)) {
                        Box(modifier = Modifier.aspectRatio(1f)) {
                            AsyncImage(
                                model = java.io.File(image.path),
                                contentDescription = image.prompt.take(60),
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}
