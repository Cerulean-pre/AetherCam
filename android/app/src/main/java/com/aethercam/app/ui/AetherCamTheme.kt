package com.aethercam.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AetherBackground = Color(0xFFFAF8F5)
val AetherSurface = Color(0xFFF0ECE6)
val AetherSurfaceElevated = Color(0xFFFFFFFF)
val AetherInk = Color(0xFF1E242B)
val AetherMutedInk = Color(0xFF5E6670)
val AetherAccent = Color(0xFFC96A3B)
val AetherSecondary = Color(0xFF3B7A75)
val AetherOutline = Color(0xFFDCD5CB)

private val AetherLightColors = lightColorScheme(
    primary = AetherAccent,
    onPrimary = Color.White,
    secondary = AetherSecondary,
    onSecondary = Color.White,
    background = AetherBackground,
    onBackground = AetherInk,
    surface = AetherSurface,
    onSurface = AetherInk,
    surfaceVariant = AetherSurface,
    onSurfaceVariant = AetherMutedInk,
    outline = AetherOutline,
)

@Composable
fun AetherCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AetherLightColors,
        content = content,
    )
}
