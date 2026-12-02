package com.create.feature.apps

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.create.core.ai.ModelCatalogRepository
import com.create.core.model.ModelInfo
import com.create.core.chat.AppsRepository
import com.create.core.common.result.AppResult
import com.create.core.model.AppEntry
import com.create.core.model.BuildTarget
import com.create.core.model.Modality
import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class AppsViewModel @Inject constructor(
    private val apps: AppsRepository,
    private val providers: com.create.core.ai.ProviderKeyRepository,
    private val catalog: ModelCatalogRepository,
) : ViewModel() {

    data class UiState(
        val apps: List<AppEntry> = emptyList(),
        val models: List<ModelInfo> = emptyList(),
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var buildJob: Job? = null

    init {
        viewModelScope.launch {
            apps.observeApps().collect { list ->
                _state.update { it.copy(apps = list) }
            }
            refreshModels()
        }
    }

    private suspend fun refreshModels() {
        val models = providers.providers()
            .flatMap { provider -> catalog.models(provider.id, Modality.TEXT).filter { it.enabled } }
            .sortedBy { it.rank }
        _state.update { it.copy(models = models) }
    }

    fun openEntry(appId: String): String? = runCatching {
        kotlinx.coroutines.runBlocking { apps.openEntry(appId).getOrNull() }
    }.getOrNull()

    fun builds(appId: String) = apps.builds(appId)

    /** Selector de modelo por app: null = Auto (mejor modelo + salto). */
    fun setModelFor(app: AppEntry, modelId: String?) {
        viewModelScope.launch {
            apps.update(app.copy(modelId = modelId, autoMode = modelId == null))
        }
    }

    fun build(appId: String, target: BuildTarget, onLog: (String) -> Unit, onDone: () -> Unit) {
        buildJob?.cancel()
        buildJob = viewModelScope.launch {
            val result = apps.build(appId, target, onLog = onLog, isCancelled = { buildJob?.isCancelled == true })
            if (result is AppResult.Failure) {
                _state.update { it.copy(message = result.error.messageText) }
            }
            onDone()
        }
    }

    fun cancelBuild() {
        buildJob?.cancel()
    }

    fun revert(appId: String, buildId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            apps.revertTo(appId, buildId)
            onDone()
        }
    }

    /** Instala el APK con el instalador del sistema (FileProvider). */
    fun installApk(context: Context, artifactPath: String) {
        runCatching {
            val file = File(artifactPath)
            val uri = FileProvider.getUriForFile(context, "com.create.app.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /** Comparte/exporta el artefacto (nunca incluye claves ni keystores). */
    fun sharePath(context: Context, artifactPath: String) {
        runCatching {
            val file = File(artifactPath)
            val uri = FileProvider.getUriForFile(context, "com.create.app.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND)
                .setType("application/octet-stream")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(Intent.createChooser(intent, file.name))
        }
    }
}
