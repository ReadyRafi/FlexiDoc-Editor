package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = Slate50,             // Crisp white text/accent in Dark Mode
    secondary = Slate300,
    tertiary = Slate200,
    background = Slate900,         // Deep slate black
    surface = Slate800,            // Slate dark block
    surfaceVariant = Slate700,
    onPrimary = Slate900,
    onSecondary = Slate900,
    onBackground = Slate50,
    onSurface = Slate50,
    outline = Slate500,
    outlineVariant = Slate600,
    primaryContainer = Slate800,
    onPrimaryContainer = Slate100,
    error = AccentRed,
    errorContainer = Slate800,
    onError = AccentRedContainer
)

private val LightColorScheme = lightColorScheme(
    primary = Slate900,            // Deep ink black primary
    secondary = Slate600,          // Muted dark slate
    tertiary = Slate700,
    background = Slate50,          // Soft off-white clean background
    surface = Slate100,            // Pure white/soft gray surfaces
    surfaceVariant = Slate200,     // Hover or outline guides
    onPrimary = Slate50,
    onSecondary = Slate50,
    onBackground = Slate900,
    onSurface = Slate900,
    outline = Slate300,
    outlineVariant = Slate200,
    primaryContainer = Slate100,
    onPrimaryContainer = Slate800,
    error = AccentRed,
    errorContainer = AccentRedContainer,
    onError = Slate900
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Set to false to showcase our hand-crafted slate aesthetic
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
