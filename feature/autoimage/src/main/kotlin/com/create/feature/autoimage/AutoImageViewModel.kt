package com.create.feature.autoimage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.create.core.ai.GeneratedImageFile
import com.create.core.ai.ImageGenerationService
import com.create.core.common.result.AppResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class AutoImageViewModel @Inject constructor(
    private val imageService: ImageGenerationService,
) : ViewModel() {

    data class UiState(
        val projectId: String = "general",
        val supported: Boolean = true,
        val running: Boolean = false,
        val enhance: Boolean = false,
        val error: String? = null,
        val gallery: List<GeneratedImageFile> = emptyList(),
        val lastPrompt: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.update { it.copy(supported = imageService.hasImageSupport()) }
        }
    }

    fun setProject(projectId: String?) {
        val id = projectId ?: "general"
        _state.update { it.copy(projectId = id, gallery = imageService.gallery(id)) }
    }

    fun setEnhance(enabled: Boolean) {
        _state.update { it.copy(enhance = enabled) }
    }

    fun generate(prompt: String) {
        val snapshot = _state.value
        if (snapshot.running || prompt.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(running = true, error = null) }
            val result = imageService.generate(
                projectId = snapshot.projectId,
                prompt = prompt,
                count = 1,
                enhancePrompt = snapshot.enhance,
            )
            when (result) {
                is AppResult.Success -> _state.update {
                    it.copy(
                        running = false,
                        gallery = imageService.gallery(snapshot.projectId),
                        lastPrompt = prompt,
                    )
                }
                is AppResult.Failure -> _state.update {
                    it.copy(running = false, error = result.error.messageText)
                }
            }
        }
    }

    /** Variaciones: re-genera partiendo del último prompt usado. */
    fun generateVariations(prompt: String) {
        val base = _state.value.lastPrompt ?: prompt
        val snapshot = _state.value
        if (snapshot.running) return
        viewModelScope.launch {
            _state.update { it.copy(running = true, error = null) }
            val result = imageService.generate(
                projectId = snapshot.projectId,
                prompt = prompt.ifBlank { base },
                count = 1,
                enhancePrompt = snapshot.enhance,
                variationOf = base,
            )
            when (result) {
                is AppResult.Success -> _state.update {
                    it.copy(running = false, gallery = imageService.gallery(snapshot.projectId))
                }
                is AppResult.Failure -> _state.update {
                    it.copy(running = false, error = result.error.messageText)
                }
            }
        }
    }
}
