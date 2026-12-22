package com.rtsaudio.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val RtsBackground = Color(0xFF0B0B0C)
val RtsCard = Color(0xFF161618)
val RtsCardElevated = Color(0xFF1F1F22)
val RtsGreen = Color(0xFF34C759)
val RtsText = Color(0xFFF5F5F7)
val RtsMuted = Color(0xFF9A9AA0)
val RtsHairline = Color(0xFF2A2A2E)

private val RtsColors = darkColorScheme(
    primary = RtsGreen,
    onPrimary = Color.Black,
    secondary = RtsGreen,
    onSecondary = Color.Black,
    background = RtsBackground,
    onBackground = RtsText,
    surface = RtsCard,
    onSurface = RtsText,
    surfaceVariant = RtsCardElevated,
    onSurfaceVariant = RtsMuted,
    outline = RtsHairline,
)

@Composable
fun RtsAudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RtsColors,
        content = content,
    )
}
