package com.create.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.hilt.navigation.compose.hiltViewModel
import com.create.core.common.settings.AppSettings
import com.create.core.common.settings.AppLanguage
import com.create.core.common.settings.SettingsRepository
import com.create.core.designsystem.theme.CreateTheme
import com.create.app.navigation.CreateNavHost
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class MainViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
}

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private var healthyReported = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // Primer frame estable: el arranque cuenta como sano (modo seguro se desactiva).
            androidx.compose.runtime.LaunchedEffect(Unit) {
                if (!healthyReported) {
                    healthyReported = true
                    (application as com.create.app.CreateApplication).onStartupHealthy()
                }
            }
            val viewModel: MainViewModel = hiltViewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            // Idioma por app (AppCompat) según Ajustes → Personalización.
            LaunchedEffect(settings.language) {
                val locales = when (settings.language) {
                    AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
                    AppLanguage.EN -> LocaleListCompat.forLanguageTags("en")
                    AppLanguage.ES -> LocaleListCompat.forLanguageTags("es")
                }
                if (AppCompatDelegate.getApplicationLocales() != locales) {
                    AppCompatDelegate.setApplicationLocales(locales)
                }
            }

            CreateTheme(themeMode = settings.themeMode) {
                // La escala de fuente del usuario solo afecta al texto.
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, density.fontScale * settings.fontScale),
                ) {
                    CreateNavHost()
                }
            }
        }
    }
}
