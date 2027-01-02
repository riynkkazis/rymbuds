package com.vivan.gt8.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgCanvas = Color(0xFFF6F7FB)
val SurfaceCard = Color(0xFFFFFFFF)
val InkPrimary = Color(0xFF111216)
val InkSecondary = Color(0xFF6E717C)
val AccentTeal = Color(0xFF00B894)
val PillInactive = Color(0xFFEEEFF4)

private val LightColors = lightColorScheme(
    primary = InkPrimary,
    onPrimary = Color.White,
    secondary = AccentTeal,
    background = BgCanvas,
    surface = SurfaceCard,
    onBackground = InkPrimary,
    onSurface = InkPrimary,
    onSurfaceVariant = InkSecondary,
)

@Composable
fun VivanGt8Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
