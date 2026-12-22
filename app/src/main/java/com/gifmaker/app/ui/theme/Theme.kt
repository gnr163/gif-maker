package com.gifmaker.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val StudioBackground = Color(0xFF0F1117)
val StudioSurface = Color(0xFF171B26)
val StudioSurfaceVariant = Color(0xFF212636)
val StudioPrimary = Color(0xFF7C6FF7)
val StudioPrimaryContainer = Color(0xFF2C2758)
val StudioAccent = Color(0xFF00E5A0)
val StudioTextPrimary = Color(0xFFF3F5FA)
val StudioTextSecondary = Color(0xFF9AA3B8)
val StudioBorder = Color(0xFF2B3245)
val StudioError = Color(0xFFFF6B6B)

private val DarkStudioColorScheme = darkColorScheme(
    primary = StudioPrimary,
    onPrimary = Color.White,
    primaryContainer = StudioPrimaryContainer,
    onPrimaryContainer = Color(0xFFE0DCFF),
    secondary = StudioAccent,
    onSecondary = Color(0xFF06261B),
    background = StudioBackground,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = StudioTextSecondary,
    outline = StudioBorder,
    error = StudioError,
    onError = Color.White
)

@Composable
fun GifMakerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkStudioColorScheme,
        content = content
    )
}
