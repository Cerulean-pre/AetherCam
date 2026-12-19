package com.aethercam.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgCanvas = Color(0xFFF3F6FB)
val BgCard = Color(0xFFFFFFFF)
val BgStage = Color(0xFFE8EEF5)
val BorderSubtle = Color(0xFFE2E8F0)
val TextPrimary = Color(0xFF18202C)
val TextMuted = Color(0xFF64748B)
val AccentLavender = Color(0xFF7C6EE6)
val AccentMint = Color(0xFF2EB086)
val AccentAmber = Color(0xFFF59E0B)
val AccentCoral = Color(0xFFE06D7E)
val AccentSky = Color(0xFF3B82F6)

private val AetherLightScheme = lightColorScheme(
    primary = AccentLavender,
    onPrimary = Color.White,
    secondary = AccentMint,
    onSecondary = Color.White,
    background = BgCanvas,
    onBackground = TextPrimary,
    surface = BgCard,
    onSurface = TextPrimary,
    surfaceVariant = BgStage,
    onSurfaceVariant = TextMuted,
    outline = BorderSubtle,
)

@Composable
fun AetherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AetherLightScheme,
        content = content,
    )
}
