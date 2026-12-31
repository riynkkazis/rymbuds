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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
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
    var hexInput by remember { mutableStateOf("") }
    var targetChar by remember { mutableStateOf("DF98") }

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

        // Direct 1-Tap Connect to real HTC NE40 BLE Telemetry
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, if (state.bleGattConnected) CrimsonGlow else CrimsonPrimary)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (state.bleGattConnected)
                        "BLE Telemetri NE40: TERHUBUNG ✅"
                    else
                        "Koneksi BLE Telemetri HTC NE40",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "MAC BLE: 61:40:01:00:16:EF • Service 0xDF97 (baterai L/R/Case asli) & 6e40fc00",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Button(
                    onClick = {
                        onRequestBtPermission()
                        vm.connectKnownNe40Ble()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    Text("Hubungkan Baterai & Telemetri NE40 (BLE)")
                }
            }
        }

        // Decoded HTC NE40 Hardware Registers & WRITE Opcode Tester
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, if (state.hwRegistersSummary.isNotEmpty()) CrimsonPrimary else BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Register Hardware NE40",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    TextButton(onClick = { vm.readAllNe40Registers() }) {
                        Text("Refresh", color = CrimsonGlow, fontSize = 12.sp)
                    }
                }
                if (state.hwDeviceName.isNotBlank() || state.hwClassicMac.isNotBlank()) {
                    Text(
                        text = "Nama: ${state.hwDeviceName.ifBlank { "-" }} • MAC: ${state.hwClassicMac.ifBlank { "-" }}",
                        color = CrimsonGlow,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (state.hwTouchRawHex.isNotBlank()) {
                    Text(
                        text = "Touch Raw (0x05): ${state.hwTouchRawHex}",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                if (state.hwRegistersSummary.isEmpty()) {
                    Text(
                        text = "Hubungkan BLE NE40 lalu tekan Refresh untuk membaca semua register.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                } else {
                    state.hwRegistersSummary.forEach { row ->
                        Text(row, color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)
                Text(
                    text = "Uji Kirim WRITE (EQ 0x04 / Game 0x06 / Find 0x08)",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { vm.testWriteRegister(0x04, 0x02, 0x03) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                    ) { Text("EQ (OP 03)", fontSize = 10.sp) }
                    OutlinedButton(
                        onClick = { vm.testWriteRegister(0x06, 0x01, 0x03) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary)
                    ) { Text("Game ON", color = TextPrimary, fontSize = 10.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { vm.testWriteRegister(0x08, 0x01, 0x03) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary)
                    ) { Text("Find L", color = TextPrimary, fontSize = 10.sp) }
                    OutlinedButton(
                        onClick = { vm.testWriteRegister(0x08, 0x02, 0x03) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary)
                    ) { Text("Find R", color = TextPrimary, fontSize = 10.sp) }
                    OutlinedButton(
                        onClick = { vm.testWriteRegister(0x08, 0x00, 0x03) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) { Text("Stop", color = TextSecondary, fontSize = 10.sp) }
                }
            }
        }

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

        // Live BLE Hex Console (0xDF98 / 0xDF99 & 6e40fc20 / 6e40fc21)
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
                Text("Auto-Probe Perintah Case NE40 (1-Tap)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    text = "Mengirim query aman berheader 88-88 ke DF98 / FC20 untuk mencari balasan perintah EQ, Touch, Find, & Case.",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (state.isProbing) vm.stopAutoProbe()
                            else vm.startAutoProbe("DF98")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                    ) {
                        Text(if (state.isProbing) "Stop" else "Probe DF98", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            if (state.isProbing) vm.stopAutoProbe()
                            else vm.startAutoProbe("FC20")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary)
                    ) {
                        Text("Probe FC20", color = TextPrimary, fontSize = 12.sp)
                    }
                }
                if (state.nonBatteryLog.isNotEmpty()) {
                    Text(
                        text = "Balasan Non-Baterai (HIT): ${state.nonBatteryLog.size}",
                        color = CrimsonGlow,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    state.nonBatteryLog.takeLast(8).forEach { hit ->
                        Text(hit, color = TextPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("DF98", "FC20").forEach { ch ->
                        FilterChip(
                            selected = targetChar == ch,
                            onClick = { targetChar = ch },
                            label = { Text("TX $ch", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonSoft,
                                selectedLabelColor = CrimsonGlow
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { hexInput = it },
                        placeholder = { Text("88 88 01 02 ...", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CrimsonPrimary,
                            unfocusedBorderColor = BorderSubtle
                        )
                    )
                    Button(
                        onClick = { vm.sendHexCommand(targetChar, hexInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Kirim", fontSize = 12.sp)
                    }
                }
                if (state.blePacketLog.isEmpty()) {
                    Text("Belum ada paket hex diterima.", color = TextSecondary, fontSize = 11.sp)
                } else {
                    state.blePacketLog.takeLast(10).forEach { line ->
                        Text(
                            text = line,
                            color = if (line.startsWith("RX [DF99]")) CrimsonGlow else TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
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
                            if (state.isScanning) vm.stopBluetoothScan()
                            else {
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

                state.discoveredDevices.forEach { dev ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.connectDevice(dev) },
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceElevated,
                        border = BorderStroke(1.dp, if (dev.isLikelyNe40) CrimsonPrimary else BorderSubtle)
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
                                Text(dev.address, color = TextSecondary, fontSize = 11.sp)
                            }
                            if (dev.isLikelyNe40) {
                                Text("NE40", color = CrimsonGlow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                Icon(Icons.Default.BugReport, contentDescription = null, tint = CrimsonGlow, modifier = Modifier.size(28.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Report a Problem & Diagnostik", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Termasuk log paket hex BLE NE40 untuk pemetaan perintah lanjutan", color = TextSecondary, fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
