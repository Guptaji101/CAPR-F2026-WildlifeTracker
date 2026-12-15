package com.wildtrack.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// The colours of the WildTrack website (public/css/style.css)
val Green900 = Color(0xFF14532D)
val Green700 = Color(0xFF1B6B45)
val Green600 = Color(0xFF1F7A4F)
val Green100 = Color(0xFFE3F1E8)
val Green50 = Color(0xFFF0F7F2)
val Ink = Color(0xFF1E293B)
val Muted = Color(0xFF56657A)
val Background = Color(0xFFF6F8F7)

private val WildTrackColors = lightColorScheme(
    primary = Green600,
    onPrimary = Color.White,
    primaryContainer = Green100,
    onPrimaryContainer = Green900,
    secondary = Green700,
    onSecondary = Color.White,
    secondaryContainer = Green100,
    onSecondaryContainer = Green900,
    background = Background,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Green50,
    onSurfaceVariant = Muted,
    surfaceContainer = Green50,
)

@Composable
fun WildTrackTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = WildTrackColors, content = content)
}
