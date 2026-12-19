package com.aethercam.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CamBlack = Color(0xFF000000)
val CamOverlayDark = Color.Black.copy(alpha = 0.45f)
val CamPillDark = Color(0xFF1F1F1F)
val CamSurfaceDark = Color(0xFF141414)
val CamOutlineDark = Color(0xFF2E2E2E)
val CamAccentYellow = Color(0xFFFFD60A)
val CamRecordRed = Color(0xFFFF3B30)
val CamTextPrimary = Color(0xFFFFFFFF)
val CamTextMuted = Color(0xFFA0A0A5)

private val AetherDarkColors = darkColorScheme(
    primary = CamAccentYellow,
    onPrimary = CamBlack,
    secondary = Color.White,
    onSecondary = CamBlack,
    background = CamBlack,
    onBackground = CamTextPrimary,
    surface = CamSurfaceDark,
    onSurface = CamTextPrimary,
    surfaceVariant = CamPillDark,
    onSurfaceVariant = CamTextMuted,
    outline = CamOutlineDark,
)

@Composable
fun AetherCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AetherDarkColors,
        content = content,
    )
}
