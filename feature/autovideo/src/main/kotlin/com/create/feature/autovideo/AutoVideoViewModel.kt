package com.create.feature.autovideo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.create.core.ai.VideoJobInfo
import com.create.core.ai.VideoJobService
import com.create.core.ai.VideoJobState
import com.create.core.common.result.AppResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class AutoVideoViewModel @Inject constructor(
    private val videoService: VideoJobService,
) : ViewModel() {

    data class UiState(
        val projectId: String = "general",
        val supported: Boolean = true,
        val running: Boolean = false,
        val message: String? = null,
        val jobs: List<VideoJobInfo> = emptyList(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.update { it.copy(supported = true) }
        }
    }

    fun setProject(projectId: String?) {
        val id = projectId ?: "general"
        _state.update { it.copy(projectId = id, jobs = videoService.jobs(id)) }
    }

    fun create(prompt: String) {
        val snapshot = _state.value
        if (snapshot.running || prompt.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(running = true, message = null) }
            val result = videoService.create(snapshot.projectId, prompt)
            when (result) {
                is AppResult.Success -> {
                    videoService.schedulePolling(result.data)
                    _state.update {
                        it.copy(running = false, jobs = videoService.jobs(snapshot.projectId), message = null)
                    }
                }
                is AppResult.Failure -> _state.update {
                    it.copy(running = false, message = result.error.messageText)
                }
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _state.update { it.copy(message = null) }
            videoService.jobs(_state.value.projectId).forEach { job ->
                if (job.state == VideoJobState.PENDING || job.state == VideoJobState.RUNNING) {
                    runCatching { videoService.refresh(job.jobId) }
                }
            }
            _state.update { it.copy(jobs = videoService.jobs(_state.value.projectId)) }
        }
    }

    fun download(jobId: String) {
        viewModelScope.launch {
            val result = videoService.download(jobId)
            when (result) {
                is AppResult.Success -> _state.update {
                    it.copy(jobs = videoService.jobs(_state.value.projectId))
                }
                is AppResult.Failure -> _state.update {
                    it.copy(message = result.error.messageText)
                }
            }
        }
    }
}
