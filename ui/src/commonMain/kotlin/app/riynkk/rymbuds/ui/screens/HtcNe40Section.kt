package app.riynkk.rymbuds.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.riynkk.rymbuds.core.model.BudsState
import app.riynkk.rymbuds.core.model.Change
import app.riynkk.rymbuds.ui.blocks.Hint
import app.riynkk.rymbuds.ui.blocks.Hue
import app.riynkk.rymbuds.ui.blocks.LinkRow
import app.riynkk.rymbuds.ui.blocks.Panel
import app.riynkk.rymbuds.ui.blocks.SectionTitle
import app.riynkk.rymbuds.ui.blocks.SwitchRow
import app.riynkk.rymbuds.ui.icons.BudsIcons
import kotlin.math.roundToInt

/** Native vendor controls shown exclusively when an HTC NE40 is connected. */
@Composable
fun HtcNe40Section(state: BudsState, change: (Change) -> Unit) {
    val extras = state.htcNe40 ?: return

    var showRename by remember { mutableStateOf(false) }
    var draftName by remember(state.name) { mutableStateOf(state.name) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var localWallpaperError by remember { mutableStateOf<String?>(null) }

    val deviceVolume = extras.volume
    var sliderVol by remember(deviceVolume) { mutableFloatStateOf((deviceVolume ?: 0).toFloat()) }

    val screenW = extras.wallpaperWidth ?: 0
    val screenH = extras.wallpaperHeight ?: 0
    val screenReady = screenW > 0 && screenH > 0 && (extras.wallpaperMtu ?: 0) > 15

    val pickWallpaper = rememberHtcNe40WallpaperPicker(
        targetWidth = screenW,
        targetHeight = screenH,
        rotationDegrees = extras.wallpaperRotation,
        onPicked = { bmpBytes ->
            localWallpaperError = null
            change(Change.HtcNe40UploadWallpaper(bmpBytes))
        },
        onError = { message ->
            localWallpaperError = message
        },
    )

    Panel {
        SectionTitle("HTC NE40")
        Hint(
            if (extras.ancSupported == false) "ANC aktif tidak didukung oleh hardware HTC NE40."
            else "Kontrol khusus HTC NE40 melalui BLE (0xDF97).",
            Modifier.padding(bottom = 6.dp),
        )

        if (deviceVolume != null) {
            SectionTitle("Volume earbuds: ${sliderVol.roundToInt()}")
            Slider(
                value = sliderVol,
                onValueChange = { sliderVol = it },
                onValueChangeFinished = { change(Change.HtcNe40Volume(sliderVol.roundToInt())) },
                valueRange = 0f..(if (deviceVolume > 16) 100f else 16f),
                steps = if (deviceVolume > 16) 0 else 15,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
        }

        SwitchRow(
            BudsIcons.Game,
            "Mode TikTok / Douyin",
            extras.douyinMode == true,
            { change(Change.HtcNe40DouyinMode(it)) },
            detail = "Kontrol scroll video (CMD 0x27 / 0x31 dari AuraIntelli)",
            color = Hue.Purple,
        )

        SwitchRow(
            BudsIcons.Moon,
            "Sleep music",
            extras.sleepMusic,
            { change(Change.HtcNe40SleepMusic(it)) },
            detail = "Kirim perintah enter/exit sleep music ke NE40",
            color = Hue.Indigo,
        )

        LinkRow(
            BudsIcons.Bluetooth,
            "Ganti nama perangkat",
            state.name,
            color = Hue.Blue,
        ) {
            draftName = state.name
            showRename = true
        }

        LinkRow(
            BudsIcons.Info,
            "Info wallpaper case",
            extras.wallpaperInfo ?: "Ketuk untuk membaca resolusi layar case (CMD 0x18)",
            color = Hue.Teal,
        ) {
            localWallpaperError = null
            change(Change.HtcNe40RefreshExtras)
        }

        if (pickWallpaper != null) {
            if (extras.wallpaperUploading) {
                val progress = (extras.wallpaperProgress ?: 0).coerceIn(0, 100)
                SectionTitle("Mengunggah wallpaper: $progress%")
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                )
                TextButton(
                    onClick = { change(Change.HtcNe40CancelWallpaper) },
                    modifier = Modifier.padding(bottom = 4.dp),
                ) {
                    Text("Batalkan upload")
                }
            } else {
                LinkRow(
                    BudsIcons.Info,
                    "Upload wallpaper case",
                    if (screenReady) "Pilih gambar (${screenW}×${screenH}, RGB565 BMP · CMD 0x19/0x1A)"
                    else "Baca info layar case terlebih dahulu (CMD 0x18)",
                    color = Hue.Green,
                ) {
                    localWallpaperError = null
                    if (screenReady) {
                        pickWallpaper()
                    } else {
                        change(Change.HtcNe40RefreshExtras)
                    }
                }
            }

            val statusText = localWallpaperError ?: extras.wallpaperStatus
            if (!statusText.isNullOrBlank()) {
                Hint(statusText, Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            }
        }

        LinkRow(
            BudsIcons.Power,
            "Factory reset",
            "Reset pengaturan HTC NE40 ke bawaan pabrik",
            color = Hue.Red,
        ) {
            showResetConfirm = true
        }
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Ganti nama HTC NE40") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    label = { Text("Nama Bluetooth") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = draftName.trim()
                        if (trimmed.isNotEmpty()) change(Change.HtcNe40Name(trimmed))
                        showRename = false
                    },
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Batal") }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Factory reset HTC NE40?") },
            text = { Text("Tindakan ini mengirim perintah reset pabrik (CMD 0x12) langsung ke earbuds.") },
            confirmButton = {
                Button(
                    onClick = {
                        change(Change.HtcNe40FactoryReset)
                        showResetConfirm = false
                    },
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Batal") }
            },
        )
    }
}
