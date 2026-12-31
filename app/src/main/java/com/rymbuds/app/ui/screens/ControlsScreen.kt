package com.rymbuds.app.ui.screens

import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rymbuds.app.data.RymbudsState
import com.rymbuds.app.data.TouchAction
import com.rymbuds.app.ui.theme.*
import com.rymbuds.app.viewmodel.RymbudsViewModel

@Composable
fun ControlsScreen(state: RymbudsState, vm: RymbudsViewModel) {
    val context = LocalContext.current
    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            vm.updateCaseSettings(state.caseSettings.copy(wallpaperUri = uri.toString()))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Touch & Smart Case",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        // Touch Control Customization
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Kustomisasi Gestur Sentuh",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                TouchRow("Double-Tap Kiri (L)", state.touchMapping.leftDoubleTap) {
                    vm.updateTouchMapping(state.touchMapping.copy(leftDoubleTap = it))
                }
                TouchRow("Double-Tap Kanan (R)", state.touchMapping.rightDoubleTap) {
                    vm.updateTouchMapping(state.touchMapping.copy(rightDoubleTap = it))
                }
                TouchRow("Triple-Tap Kiri (L)", state.touchMapping.leftTripleTap) {
                    vm.updateTouchMapping(state.touchMapping.copy(leftTripleTap = it))
                }
                TouchRow("Triple-Tap Kanan (R)", state.touchMapping.rightTripleTap) {
                    vm.updateTouchMapping(state.touchMapping.copy(rightTripleTap = it))
                }
                TouchRow("Long-Press Kiri (L)", state.touchMapping.leftLongPress) {
                    vm.updateTouchMapping(state.touchMapping.copy(leftLongPress = it))
                }
                TouchRow("Long-Press Kanan (R)", state.touchMapping.rightLongPress) {
                    vm.updateTouchMapping(state.touchMapping.copy(rightLongPress = it))
                }
            }
        }

        // Smart Charging Case Display Settings
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Layar Smart Charging Case",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Kecerahan Layar Case", color = TextSecondary, fontSize = 13.sp)
                    Text(
                        "${(state.caseSettings.brightness * 100).toInt()}%",
                        color = CrimsonGlow,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Slider(
                    value = state.caseSettings.brightness,
                    onValueChange = {
                        vm.updateCaseSettings(state.caseSettings.copy(brightness = it))
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = CrimsonGlow,
                        activeTrackColor = CrimsonPrimary,
                        inactiveTrackColor = SurfaceElevated
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Screen Timeout", color = TextSecondary, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10, 15, 30, 60).forEach { sec ->
                            val selected = state.caseSettings.screenTimeoutSec == sec
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    vm.updateCaseSettings(state.caseSettings.copy(screenTimeoutSec = sec))
                                },
                                label = { Text("${sec}s", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonSoft,
                                    selectedLabelColor = CrimsonGlow
                                )
                            )
                        }
                    }
                }

                Button(
                    onClick = { wallpaperPicker.launch("image/*") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated)
                ) {
                    Icon(Icons.Default.Wallpaper, contentDescription = null, tint = CrimsonGlow)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.caseSettings.wallpaperUri != null)
                            "Wallpaper Case Dipilih (Ganti)" else "Pilih Wallpaper Smart Case"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Haptic Knob Feedback", color = TextPrimary, fontSize = 13.sp)
                    Switch(
                        checked = state.caseSettings.hapticFeedback,
                        onCheckedChange = {
                            vm.updateCaseSettings(state.caseSettings.copy(hapticFeedback = it))
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CrimsonGlow,
                            checkedTrackColor = CrimsonSoft
                        )
                    )
                }
            }
        }

        // Remote Camera Shutter Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Remote Camera Shutter", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Buka kamera & jepret menggunakan layar case / tombol earbud", color = TextSecondary, fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun TouchRow(
    gestureLabel: String,
    current: TouchAction,
    onSelect: (TouchAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = gestureLabel, color = TextPrimary, fontSize = 13.sp)
            Text(text = current.label, color = CrimsonGlow, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            TouchAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    onClick = {
                        onSelect(action)
                        expanded = false
                    }
                )
            }
        }
    }
}
