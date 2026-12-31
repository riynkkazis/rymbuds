package com.rymbuds.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF0D0D0F)
val SurfaceCard = Color(0xFF17171B)
val SurfaceElevated = Color(0xFF212127)
val CrimsonPrimary = Color(0xFFE53935)
val CrimsonGlow = Color(0xFFFF1744)
val CrimsonSoft = Color(0x33E53935)
val BorderSubtle = Color(0xFF2A2A32)
val TextPrimary = Color(0xFFF5F5F7)
val TextSecondary = Color(0xFF9C9CA6)

private val RymbudsColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color.White,
    secondary = CrimsonGlow,
    background = ObsidianBg,
    surface = SurfaceCard,
    surfaceVariant = SurfaceElevated,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle
)

@Composable
fun RymbudsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RymbudsColorScheme,
        content = content
    )
}
