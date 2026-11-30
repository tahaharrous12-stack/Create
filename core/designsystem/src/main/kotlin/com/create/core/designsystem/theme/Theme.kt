package com.create.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Modo de tema elegido en Ajustes → Personalización (bloque C).
 * SYSTEM sigue al sistema; DYNAMIC_* usa Material You en Android 12+.
 */
enum class ThemeMode {
    LIGHT,
    DARK,
    DYNAMIC_LIGHT,
    DYNAMIC_DARK,
    SYSTEM,
}

@Composable
fun CreateTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.LIGHT, ThemeMode.DYNAMIC_LIGHT -> false
        ThemeMode.DARK, ThemeMode.DYNAMIC_DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val dynamic = themeMode == ThemeMode.DYNAMIC_LIGHT || themeMode == ThemeMode.DYNAMIC_DARK
    val context = LocalContext.current
    val colorScheme = when {
        dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CreateTypography,
        shapes = CreateShapes,
        content = content,
    )
}
