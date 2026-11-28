package com.azlan.soundmark

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1C1C1E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8E8EA),
    onPrimaryContainer = Color(0xFF1C1C1E),
    secondary = Color(0xFF5B5B60),
    onSecondary = Color(0xFFFFFFFF),
    surface = Color(0xFFFAFAFA),
    onSurface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFF0F0F2),
    onSurfaceVariant = Color(0xFF606065),
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF1C1C1E),
    error = Color(0xFFC73A2E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF2F2F5),
    onPrimary = Color(0xFF1C1C1E),
    primaryContainer = Color(0xFF3A3A3D),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFB0B0B6),
    onSecondary = Color(0xFF1C1C1E),
    surface = Color(0xFF141416),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF232326),
    onSurfaceVariant = Color(0xFFB0B0B6),
    background = Color(0xFF141416),
    onBackground = Color(0xFFF5F5F7),
    error = Color(0xFFFF8A80)
)

@Composable
fun SoundmarkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
