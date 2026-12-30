package app.riynkk.rymbuds.ui.screens

import androidx.compose.runtime.Composable

@Composable
actual fun rememberHtcNe40WallpaperPicker(
    targetWidth: Int,
    targetHeight: Int,
    rotationDegrees: Int,
    onPicked: (ByteArray) -> Unit,
    onError: (String) -> Unit,
): (() -> Unit)? = null
