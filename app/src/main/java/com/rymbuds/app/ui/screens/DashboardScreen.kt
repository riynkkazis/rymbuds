package com.rymbuds.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rymbuds.app.data.NoiseMode
import com.rymbuds.app.data.RymbudsState
import com.rymbuds.app.ui.components.HeroEarbudsView
import com.rymbuds.app.ui.theme.*
import com.rymbuds.app.viewmodel.RymbudsViewModel

@Composable
fun DashboardScreen(
    state: RymbudsState,
    vm: RymbudsViewModel,
    onOpenBluetoothTab: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "rymbuds",
                    color = TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "HTC NE40 Full Controller",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }

            FilterChip(
                selected = state.isDemoMode,
                onClick = { vm.toggleDemoMode() },
                label = { Text(if (state.isDemoMode) "DEMO ON" else "DEMO", fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CrimsonSoft,
                    selectedLabelColor = CrimsonGlow,
                    labelColor = TextSecondary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = state.isDemoMode,
                    selectedBorderColor = CrimsonPrimary,
                    borderColor = BorderSubtle
                )
            )
        }

        // Animated HTC NE40 Hero
        HeroEarbudsView(
            isConnected = state.isConnected,
            deviceName = state.connectedDeviceName,
            statusText = state.connectionStatusText
        )

        // Connect / Disconnect CTA
        Button(
            onClick = {
                if (state.isConnected) vm.disconnectDevice() else onOpenBluetoothTab()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (state.isConnected) SurfaceElevated else CrimsonPrimary
            )
        ) {
            Icon(
                imageVector = if (state.isConnected) Icons.Default.LinkOff else Icons.Default.Bluetooth,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (state.isConnected) "Putuskan Koneksi" else "Hubungkan HTC NE40",
                fontWeight = FontWeight.SemiBold
            )
        }

        // Battery Row (L / Case / R)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BatteryTile("KIRI (L)", state.batteryLeft, state.isConnected, Modifier.weight(1f))
            BatteryTile("CASE", state.batteryCase, state.isConnected, Modifier.weight(1f))
            BatteryTile("KANAN (R)", state.batteryRight, state.isConnected, Modifier.weight(1f))
        }

        // Noise Control Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Kontrol Kebisingan",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NoiseMode.entries.forEach { mode ->
                        val selected = state.noiseMode == mode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { vm.setNoiseMode(mode) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) CrimsonSoft else SurfaceElevated,
                            border = BorderStroke(1.dp, if (selected) CrimsonPrimary else Color.Transparent)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = when (mode) {
                                        NoiseMode.NORMAL -> Icons.Default.Hearing
                                        NoiseMode.NOISE_REDUCTION -> Icons.Default.NoiseAware
                                        NoiseMode.TRANSPARENCY -> Icons.Default.SpatialAudio
                                    },
                                    contentDescription = null,
                                    tint = if (selected) CrimsonGlow else TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = mode.label.split(" ").first(),
                                    color = if (selected) Color.White else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // Rotary Volume & Media Playback
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Volume Rotary & Media",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "${(state.volumeLevel * 100).toInt()}%",
                        color = CrimsonGlow,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Slider(
                    value = state.volumeLevel,
                    onValueChange = { vm.setVolume(it) },
                    colors = SliderDefaults.colors(
                        thumbColor = CrimsonGlow,
                        activeTrackColor = CrimsonPrimary,
                        inactiveTrackColor = SurfaceElevated
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaButton(Icons.Default.SkipPrevious) { vm.mediaPrevious() }
                    MediaButton(Icons.Default.PlayArrow, highlight = true) { vm.mediaPlayPause() }
                    MediaButton(Icons.Default.SkipNext) { vm.mediaNext() }
                }
            }
        }

        // Quick Toggles Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickToggleCard(
                title = "Game Mode",
                subtitle = if (state.gameModeEnabled) "Low-Latency ON" else "Standar",
                icon = Icons.Default.SportsEsports,
                active = state.gameModeEnabled,
                modifier = Modifier.weight(1f),
                onClick = { vm.toggleGameMode() }
            )
            QuickToggleCard(
                title = "Find Earbuds",
                subtitle = if (state.isPlayingFindBeep) "Bunyi Aktif" else "Lacak Beep",
                icon = Icons.Default.Radar,
                active = state.isPlayingFindBeep,
                modifier = Modifier.weight(1f),
                onClick = { vm.toggleFindBeep() }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun BatteryTile(label: String, level: Int, connected: Boolean, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (connected && level > 0) "$level%" else "--%",
                color = if (connected && level > 20) TextPrimary else if (connected) CrimsonGlow else TextSecondary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { if (connected) (level / 100f).coerceIn(0f, 1f) else 0f },
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(4.dp)
                    .clip(CircleShape),
                color = CrimsonPrimary,
                trackColor = SurfaceElevated
            )
        }
    }
}

@Composable
private fun MediaButton(icon: ImageVector, highlight: Boolean = false, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .size(if (highlight) 52.dp else 44.dp)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (highlight) CrimsonPrimary else SurfaceElevated
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = null, tint = Color.White)
        }
    }
}

@Composable
private fun QuickToggleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    active: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (active) CrimsonSoft else SurfaceCard,
        border = BorderStroke(1.dp, if (active) CrimsonPrimary else BorderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) CrimsonGlow else TextSecondary,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(text = title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(text = subtitle, color = if (active) CrimsonGlow else TextSecondary, fontSize = 11.sp)
            }
        }
    }
}
