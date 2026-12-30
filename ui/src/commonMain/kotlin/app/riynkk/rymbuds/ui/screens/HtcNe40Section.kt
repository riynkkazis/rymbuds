package app.riynkk.rymbuds.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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

    val deviceVolume = extras.volume
    var sliderVol by remember(deviceVolume) { mutableFloatStateOf((deviceVolume ?: 0).toFloat()) }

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
            extras.wallpaperInfo ?: "Ketuk untuk membaca dari case",
            color = Hue.Teal,
        ) {
            change(Change.HtcNe40RefreshExtras)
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
