package app.riynkk.rymbuds.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import app.riynkk.rymbuds.core.htc.HtcNe40Protocol
import kotlin.math.max

@Composable
actual fun rememberHtcNe40WallpaperPicker(
    targetWidth: Int,
    targetHeight: Int,
    rotationDegrees: Int,
    onPicked: (ByteArray) -> Unit,
    onError: (String) -> Unit,
): (() -> Unit)? {
    val context = LocalContext.current
    val currentWidth by rememberUpdatedState(targetWidth)
    val currentHeight by rememberUpdatedState(targetHeight)
    val currentRotation by rememberUpdatedState(rotationDegrees)
    val currentOnPicked by rememberUpdatedState(onPicked)
    val currentOnError by rememberUpdatedState(onError)

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val w = currentWidth
            val h = currentHeight
            require(w > 0 && h > 0) { "Resolusi layar case belum terbaca" }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: error("Gagal membaca gambar")

            val fitted = centerCropAndScale(decoded, w, h)
            val rotated = if (currentRotation != 0) {
                val matrix = Matrix().apply { postRotate(currentRotation.toFloat()) }
                Bitmap.createBitmap(fitted, 0, 0, fitted.width, fitted.height, matrix, true)
            } else {
                fitted
            }

            val rw = rotated.width
            val rh = rotated.height
            val pixels = IntArray(rw * rh)
            rotated.getPixels(pixels, 0, rw, 0, 0, rw, rh)
            if (rotated !== fitted) rotated.recycle()
            if (fitted !== decoded) fitted.recycle()
            decoded.recycle()

            HtcNe40Protocol.encodeRgb565Bmp(pixels, rw, rh)
        }.onSuccess { bmp ->
            currentOnPicked(bmp)
        }.onFailure { err ->
            currentOnError(err.message ?: "Gagal memproses gambar")
        }
    }

    return { launcher.launch("image/*") }
}

private fun centerCropAndScale(src: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
    val scale = max(targetWidth.toFloat() / src.width, targetHeight.toFloat() / src.height)
    val scaledW = (src.width * scale).toInt().coerceAtLeast(targetWidth)
    val scaledH = (src.height * scale).toInt().coerceAtLeast(targetHeight)
    val scaled = Bitmap.createScaledBitmap(src, scaledW, scaledH, true)
    val left = ((scaledW - targetWidth) / 2).coerceAtLeast(0)
    val top = ((scaledH - targetHeight) / 2).coerceAtLeast(0)
    val cropped = Bitmap.createBitmap(scaled, left, top, targetWidth, targetHeight)
    if (cropped !== scaled && scaled !== src) scaled.recycle()
    return cropped
}
