package com.create.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Paleta provisional inspirada en Claude: fondos cálidos y acento terracota.
 * Se ampliará en el bloque C con la personalización de usuario (fuente y tema).
 */
internal val LightColorScheme = lightColorScheme(
    primary = Color(0xFFC05B3C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBCC),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Color(0xFF77574A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBCC),
    onSecondaryContainer = Color(0xFF2C1608),
    tertiary = Color(0xFF6C5D2F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5E1A7),
    onTertiaryContainer = Color(0xFF231A00),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFAF9F5),
    onBackground = Color(0xFF231916),
    surface = Color(0xFFFAF9F5),
    onSurface = Color(0xFF231916),
    surfaceVariant = Color(0xFFF4EDE7),
    onSurfaceVariant = Color(0xFF53433D),
    outline = Color(0xFF85736C),
    outlineVariant = Color(0xFFD8C2B9),
    inverseSurface = Color(0xFF392E2A),
    inverseOnSurface = Color(0xFFFFEDE6),
)

internal val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFD97757),
    onPrimary = Color(0xFF4A1504),
    primaryContainer = Color(0xFF6E341B),
    onPrimaryContainer = Color(0xFFFFDBCC),
    secondary = Color(0xFFE7BDB0),
    onSecondary = Color(0xFF442A1E),
    secondaryContainer = Color(0xFF5C4034),
    onSecondaryContainer = Color(0xFFFFDBCC),
    tertiary = Color(0xFFD8C58D),
    onTertiary = Color(0xFF3A2F05),
    tertiaryContainer = Color(0xFF52461A),
    onTertiaryContainer = Color(0xFFF5E1A7),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF262624),
    onBackground = Color(0xFFE8E2DA),
    surface = Color(0xFF262624),
    onSurface = Color(0xFFE8E2DA),
    surfaceVariant = Color(0xFF53433D),
    onSurfaceVariant = Color(0xFFD8C2B9),
    outline = Color(0xFFA08C84),
    outlineVariant = Color(0xFF53433D),
    inverseSurface = Color(0xFFE8E2DA),
    inverseOnSurface = Color(0xFF392E2A),
)
