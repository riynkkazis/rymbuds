package com.rymbuds.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rymbuds.app.data.FindTarget
import com.rymbuds.app.data.RymbudsState
import com.rymbuds.app.ui.theme.*
import com.rymbuds.app.viewmodel.RymbudsViewModel

@Composable
fun SettingsScreen(
    state: RymbudsState,
    vm: RymbudsViewModel,
    onRequestBtPermission: () -> Unit,
    onOpenReportProblem: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Bluetooth & Perangkat",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        // Find My Earbuds Radar Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, if (state.isPlayingFindBeep) CrimsonPrimary else BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Radar, contentDescription = null, tint = CrimsonGlow)
                    Text("Find My Earbuds", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FindTarget.entries.forEach { target ->
                        val selected = state.findTarget == target
                        FilterChip(
                            selected = selected,
                            onClick = { vm.setFindTarget(target) },
                            label = { Text(target.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonSoft,
                                selectedLabelColor = CrimsonGlow
                            )
                        )
                    }
                }
                Button(
                    onClick = { vm.toggleFindBeep() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isPlayingFindBeep) CrimsonGlow else CrimsonPrimary
                    )
                ) {
                    Text(if (state.isPlayingFindBeep) "Hentikan Bunyi Pelacak" else "Bunyikan Earbuds")
                }
            }
        }

        // Bluetooth Scanner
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pindai Perangkat", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Button(
                        onClick = {
                            if (state.isScanning) {
                                vm.stopBluetoothScan()
                            } else {
                                onRequestBtPermission()
                                vm.startBluetoothScan()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.BluetoothSearching, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.isScanning) "Stop" else "Scan")
                    }
                }

                if (state.discoveredDevices.isEmpty()) {
                    Text(
                        text = "Belum ada perangkat terdeteksi. Pastikan HTC NE40 terbuka dan Bluetooth aktif.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    state.discoveredDevices.forEach { dev ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { vm.connectDevice(dev) },
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (dev.isLikelyNe40) CrimsonPrimary else BorderSubtle
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Default.Headphones,
                                    contentDescription = null,
                                    tint = if (dev.isLikelyNe40) CrimsonGlow else TextSecondary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(
                                        "${dev.address}${if (dev.isBonded) " • Paired" else ""}",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                if (dev.isLikelyNe40) {
                                    Text("NE40", color = CrimsonGlow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Report a Problem Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenReportProblem() },
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, CrimsonPrimary)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BugReport,
                    contentDescription = null,
                    tint = CrimsonGlow,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Report a Problem & Diagnostik",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Pindai masalah, lihat crash log, salin laporan, atau kirim langsung ke GitHub Issue",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Device Specs & Info
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Info Perangkat", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                InfoRow("Model", "HTC NE40 Smart TWS")
                InfoRow("Driver", "13mm Hi-Fi")
                InfoRow("Codec", state.codecLabel)
                InfoRow("Ketahanan Air", "IPX5 Splash & Sweat")
                InfoRow("Kapasitas Case", "400 mAh (~48 jam total)")
                InfoRow("Firmware", state.firmwareVersion)
                InfoRow("MAC Address", state.connectedDeviceAddress.ifBlank { "-" })
            }
        }

        // Classic BT / SDP UUID Inspector & SPP Probe
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Classic BT / SDP Inspector & SPP", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { vm.refreshClassicUuids() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary)
                    ) {
                        Text("Baca UUID", color = TextPrimary, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { vm.probeSppChannel() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                    ) {
                        Text("Probe SPP", fontSize = 12.sp)
                    }
                }
                if (state.classicUuids.isEmpty()) {
                    Text(
                        text = "Belum ada UUID Classic BT terbaca. Hubungkan HTC NE40 lalu tap 'Baca UUID'.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                } else {
                    state.classicUuids.forEach { uuid ->
                        Text(uuid, color = CrimsonGlow, fontSize = 10.sp)
                    }
                }
                if (state.sppPacketLog.isNotEmpty()) {
                    Text("Log Probe SPP:", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    state.sppPacketLog.forEach { line ->
                        Text(line, color = TextSecondary, fontSize = 10.sp)
                    }
                }
            }
        }

        // BLE GATT Inspector
        if (state.gattServices.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("BLE / GATT Inspector", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    state.gattServices.forEach { svc ->
                        Text(svc.uuid, color = CrimsonGlow, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        svc.characteristics.forEach { ch ->
                            Text(
                                "  └ ${ch.uuid} [${ch.properties}]",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = TextSecondary, fontSize = 13.sp)
        Text(value, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
