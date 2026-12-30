package app.riynkk.rymbuds.ui.screens

import androidx.compose.runtime.Composable

/**
 * Launches a platform image picker, crops/scales the selected image to [targetWidth] x [targetHeight],
 * applies [rotationDegrees], encodes it to AuraIntelli's RGB565 BMP format, and invokes [onPicked].
 * Returns null on platforms without a local image picker.
 */
@Composable
expect fun rememberHtcNe40WallpaperPicker(
    targetWidth: Int,
    targetHeight: Int,
    rotationDegrees: Int,
    onPicked: (ByteArray) -> Unit,
    onError: (String) -> Unit,
): (() -> Unit)?
