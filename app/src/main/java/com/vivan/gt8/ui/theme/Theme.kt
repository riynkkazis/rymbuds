package com.vivan.gt8.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Galaxy Buds-inspired Light & Dark palette
val BudsBlue = Color(0xFF2B6EF2)
val BatteryGreen = Color(0xFF2EBA6E)
val BatteryAmber = Color(0xFFF5A623)
val BatteryRed = Color(0xFFE5484D)

private val LightColors = lightColorScheme(
    primary = Color(0xFF141519),
    onPrimary = Color.White,
    secondary = BudsBlue,
    background = Color(0xFFF2F3F6),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE9EBF0),
    onBackground = Color(0xFF141519),
    onSurface = Color(0xFF141519),
    onSurfaceVariant = Color(0xFF6B707B),
    outline = Color(0xFFD6DAE2)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF4F6FA),
    onPrimary = Color(0xFF101114),
    secondary = Color(0xFF4D88FF),
    background = Color(0xFF0A0B0D),
    surface = Color(0xFF16181C),
    surfaceVariant = Color(0xFF22252B),
    onBackground = Color(0xFFF4F6FA),
    onSurface = Color(0xFFF4F6FA),
    onSurfaceVariant = Color(0xFF8C929E),
    outline = Color(0xFF2E323A)
)

@Composable
fun VivanGt8Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
