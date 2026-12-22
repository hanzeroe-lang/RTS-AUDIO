package com.rtsaudio.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val RtsBackground = Color(0xFF1A1A1A)
val RtsCard = Color(0xFF222224)
val RtsCardElevated = Color(0xFF2A2A2E)
val RtsBlue = Color(0xFF1E6BFF)
val RtsBlueSoft = Color(0xFF3D82FF)
val RtsKnob = Color(0xFFC9C9CE)
val RtsText = Color(0xFFF5F5F7)
val RtsMuted = Color(0xFF8E8E93)
val RtsHairline = Color(0xFF2E2E33)
val RtsGreen = RtsBlue

private val RtsColors = darkColorScheme(
    primary = RtsBlue,
    onPrimary = Color.White,
    secondary = RtsBlue,
    onSecondary = Color.White,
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
