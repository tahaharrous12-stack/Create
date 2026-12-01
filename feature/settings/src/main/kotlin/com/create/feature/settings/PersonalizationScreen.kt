package com.create.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.create.core.common.settings.AppSettings
import com.create.core.common.settings.AppLanguage
import com.create.core.common.settings.SettingsRepository
import com.create.core.common.settings.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class PersonalizationViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { settingsRepository.setThemeMode(mode) }

    fun setLanguage(language: AppLanguage) = viewModelScope.launch { settingsRepository.setLanguage(language) }

    fun setFontScale(scale: Float) = viewModelScope.launch { settingsRepository.setFontScale(scale) }

    fun setInstructions(text: String, onSaved: () -> Unit) = viewModelScope.launch {
        settingsRepository.setGlobalInstructions(text)
        onSaved()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalizationScreen(
    onBack: () -> Unit,
    viewModel: PersonalizationViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var instructions by remember(settings.globalInstructions) { mutableStateOf(settings.globalInstructions) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_personalization)) },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(stringResource(R.string.personalization_theme), style = MaterialTheme.typography.titleMedium)
            ThemeOption(ThemeMode.SYSTEM, settings.themeMode, viewModel, stringResource(R.string.theme_system))
            ThemeOption(ThemeMode.LIGHT, settings.themeMode, viewModel, stringResource(R.string.theme_light))
            ThemeOption(ThemeMode.DARK, settings.themeMode, viewModel, stringResource(R.string.theme_dark))
            ThemeOption(ThemeMode.DYNAMIC_LIGHT, settings.themeMode, viewModel, stringResource(R.string.theme_dynamic_light))
            ThemeOption(ThemeMode.DYNAMIC_DARK, settings.themeMode, viewModel, stringResource(R.string.theme_dynamic_dark))

            Text(
                text = stringResource(R.string.personalization_language),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
            LanguageOption(AppLanguage.SYSTEM, settings.language, viewModel, stringResource(R.string.language_system))
            LanguageOption(AppLanguage.EN, settings.language, viewModel, stringResource(R.string.language_en))
            LanguageOption(AppLanguage.ES, settings.language, viewModel, stringResource(R.string.language_es))

            Text(
                text = stringResource(R.string.personalization_font) + " (${(settings.fontScale * 100).toInt()}%)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
            Slider(
                value = settings.fontScale,
                onValueChange = { viewModel.setFontScale(it) },
                valueRange = 0.8f..1.6f,
            )

            Text(
                text = stringResource(R.string.personalization_instructions),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
            OutlinedTextField(
                value = instructions,
                onValueChange = { instructions = it },
                placeholder = { Text(stringResource(R.string.personalization_instructions_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                minLines = 4,
            )
            TextButton(onClick = {
                viewModel.setInstructions(instructions) {
                }
            }) { Text(stringResource(R.string.save)) }
        }
    }
}

@Composable
private fun ThemeOption(value: ThemeMode, selected: ThemeMode, viewModel: PersonalizationViewModel, label: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        RadioButton(selected = value == selected, onClick = { viewModel.setTheme(value) })
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun LanguageOption(value: AppLanguage, selected: AppLanguage, viewModel: PersonalizationViewModel, label: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        RadioButton(selected = value == selected, onClick = { viewModel.setLanguage(value) })
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 14.dp))
    }
}
