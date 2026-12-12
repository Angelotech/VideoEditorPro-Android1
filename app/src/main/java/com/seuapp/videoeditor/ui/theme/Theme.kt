package com.seuapp.videoeditor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DarkBackground = Color(0xFF121212)
val DarkSurface = Color(0xFF1E1E1E)
val DarkSurfaceVariant = Color(0xFF2A2A2A)
val PureWhite = Color(0xFFFFFFFF)
val MutedGray = Color(0xFFA0A0A0)
val VibrantOrange = Color(0xFFFF6B00)

private val EditorColorScheme = darkColorScheme(
    primary = VibrantOrange,
    onPrimary = PureWhite,
    background = DarkBackground,
    onBackground = PureWhite,
    surface = DarkSurface,
    onSurface = PureWhite,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = MutedGray
)

@Composable
fun VideoEditorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EditorColorScheme,
        content = content
    )
}
