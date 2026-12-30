package app.htcbuds

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var ble: HtcBleManager? = null

    private val askPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allOk = results.values.all { it }
        if (allOk) {
            ble?.startScan(autoConnectBest = true)
        } else {
            ble?.log("Sebagian izin Bluetooth ditolak.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val scope = rememberCoroutineScope()
            val manager = remember { HtcBleManager(applicationContext, scope).also { ble = it } }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF14B8A6),
                    secondary = Color(0xFF2DD4BF),
                    background = Color(0xFF0F172A),
                    surface = Color(0xFF1E293B),
                )
            ) {
                HtcBudsApp(
                    ble = manager,
                    onRequestScan = {
                        if (hasBlePermissions()) {
                            manager.startScan(autoConnectBest = true)
                        } else {
                            requestBlePermissions()
                        }
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        ble?.disconnect()
        super.onDestroy()
    }

    private fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private fun hasBlePermissions(): Boolean = requiredPermissions().all {
        checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestBlePermissions() {
        askPermissions.launch(requiredPermissions())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HtcBudsApp(
    ble: HtcBleManager,
    onRequestScan: () -> Unit,
) {
    val state by ble.state.collectAsState()
    val logs by ble.logs.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Beranda", "Sentuh", "Layar", "BLE Log")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.deviceName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            text = if (state.connected) {
                                "Terhubung · SVC ${state.activeService} (${state.activeWriteUuid}/${state.activeNotifyUuid})"
                            } else {
                                state.status
                            },
                            fontSize = 12.sp,
                            color = if (state.connected) Color(0xFF2DD4BF) else Color(0xFF94A3B8),
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { idx, label ->
                    NavigationBarItem(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        icon = { Text(label.take(1), fontWeight = FontWeight.Bold) },
                        label = { Text(label) },
                    )
                }
            }
        }
    ) { padding ->
        when (tab) {
            0 -> HomeTab(state, ble, onRequestScan, Modifier.padding(padding))
            1 -> TouchTab(state, ble, Modifier.padding(padding))
            2 -> CaseScreenTab(state, ble, Modifier.padding(padding))
            else -> BleLogTab(state, logs, ble, onRequestScan, Modifier.padding(padding))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeTab(
    state: HtcState,
    ble: HtcBleManager,
    onRequestScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRename by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf(state.deviceName) }
    var volumeDraft by remember(state.volume) {
        mutableFloatStateOf((state.volume ?: 0).toFloat())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Connection quick actions
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onRequestScan,
                    modifier = Modifier.weight(1f),
                    enabled = !state.scanning,
                ) {
                    Text(if (state.scanning) "Memindai..." else "Scan BLE")
                }
                if (state.connected) {
                    OutlinedButton(onClick = { ble.refreshAll() }) { Text("Refresh") }
                    OutlinedButton(onClick = { ble.disconnect() }) { Text("Putus") }
                }
            }
        }

        // Battery row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BatteryTile("Kiri (L)", state.leftBattery, Modifier.weight(1f))
            BatteryTile("Kanan (R)", state.rightBattery, Modifier.weight(1f))
            BatteryTile("Case", state.caseBattery, Modifier.weight(1f))
        }

        // Volume
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Volume Earbuds: ${state.volume?.toString() ?: "-"}", fontWeight = FontWeight.SemiBold)
                Slider(
                    value = volumeDraft,
                    onValueChange = { volumeDraft = it },
                    onValueChangeFinished = { ble.setVolume(volumeDraft.toInt()) },
                    valueRange = 0f..100f,
                    enabled = state.connected,
                )
            }
        }

        // EQ Presets
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Preset EQ", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HtcProtocol.EQ_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = state.eqPreset == preset.id,
                            onClick = { ble.setEqPreset(preset.id) },
                            enabled = state.connected,
                            label = { Text(preset.name) },
                        )
                    }
                }
            }
        }

        // AuraIntelli toggles
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Fitur AuraIntelli", fontWeight = FontWeight.SemiBold)
                ToggleRow("Cari Earbuds (Dering)", state.ringing, state.connected) { ble.setRing(it) }
                ToggleRow("Mode Douyin / TikTok", state.douyinMode == true, state.connected) { ble.setDouyinMode(it) }
                ToggleRow("Mode Sleep Music", state.sleepMusic, state.connected) { ble.setSleepMusic(it) }
                if (state.ancSupported == true) {
                    Text("Mode ANC", fontSize = 13.sp, color = Color(0xFF94A3B8))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Normal", 1 to "ANC", 2 to "Transparan").forEach { (mode, label) ->
                            FilterChip(
                                selected = state.ancMode == mode,
                                onClick = { ble.setAncMode(mode) },
                                enabled = state.connected,
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }

        // Rename & Factory Reset
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { renameInput = state.deviceName; showRename = true },
                enabled = state.connected,
                modifier = Modifier.weight(1f),
            ) {
                Text("Ganti Nama")
            }
            OutlinedButton(
                onClick = { showReset = true },
                enabled = state.connected,
                modifier = Modifier.weight(1f),
            ) {
                Text("Reset Pabrik")
            }
        }
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Ganti Nama Earbuds") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    label = { Text("Nama baru") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ble.renameDevice(renameInput)
                    showRename = false
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Batal") }
            }
        )
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text("Reset Pabrik?") },
            text = { Text("Perintah 0x12 akan dikirim ke earbuds untuk reset ke pengaturan pabrik.") },
            confirmButton = {
                TextButton(onClick = {
                    ble.factoryReset()
                    showReset = false
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun BatteryTile(label: String, level: Int?, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 12.sp, color = Color(0xFF94A3B8))
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (level != null) "$level%" else "-",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TouchTab(
    state: HtcState,
    ble: HtcBleManager,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HtcProtocol.Ear.entries.forEach { ear ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(ear.label, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    HtcProtocol.Press.entries.forEach { press ->
                        val current = state.touchActions[ear to press]
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${press.label}: ${current?.label ?: "-"}",
                                fontSize = 13.sp,
                                color = Color(0xFFCBD5E1),
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                HtcProtocol.AVAILABLE_TOUCH_ACTIONS.forEach { action ->
                                    FilterChip(
                                        selected = current == action,
                                        onClick = { ble.setTouchAction(ear, press, action) },
                                        enabled = state.connected,
                                        label = { Text(action.label, fontSize = 12.sp) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaseScreenTab(
    state: HtcState,
    ble: HtcBleManager,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()?.let { bmp ->
            ble.uploadWallpaper(bmp)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Wallpaper Layar Casing", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                val info = state.wallpaperScreen
                Text(
                    text = if (info != null) {
                        "Ukuran layar: ${info.width}×${info.height} · MTU: ${info.mtu} · Rotasi: ${info.rotationDegrees}°"
                    } else {
                        "Info layar belum terbaca."
                    },
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { ble.queryWallpaperInfo() }, enabled = state.connected) {
                        Text("Cek Info Layar")
                    }
                    Button(
                        onClick = { picker.launch("image/*") },
                        enabled = state.connected && info != null,
                    ) {
                        Text("Pilih Gambar")
                    }
                }
                state.wallpaperProgress?.let { pct ->
                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                }
                state.wallpaperStatus?.let { status ->
                    Text(status, fontSize = 13.sp, color = Color(0xFF2DD4BF))
                }
            }
        }
    }
}

@Composable
private fun BleLogTab(
    state: HtcState,
    logs: List<String>,
    ble: HtcBleManager,
    onRequestScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    var rawHex by remember { mutableStateOf("88 88 01 01 00") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onRequestScan, enabled = !state.scanning) {
                Text(if (state.scanning) "Scan..." else "Scan")
            }
            OutlinedButton(onClick = { ble.refreshGattCache() }, enabled = state.connected) {
                Text("Refresh GATT")
            }
            OutlinedButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("HTC BLE Log", logs.joinToString("\n")))
                Toast.makeText(ctx, "Log disalin", Toast.LENGTH_SHORT).show()
            }) {
                Text("Salin")
            }
            OutlinedButton(onClick = { ble.clearLogs() }) {
                Text("Hapus")
            }
        }

        if (state.discoveredDevices.isNotEmpty()) {
            Text("Perangkat BLE (ketuk untuk hubungkan):", fontSize = 12.sp, color = Color(0xFF94A3B8))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(Color(0xFF1E293B), RoundedCornerShape(8.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(state.discoveredDevices, key = { it.address }) { dev ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { ble.connect(dev.address, dev.name) }
                            .background(Color(0xFF0F172A), RoundedCornerShape(6.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(
                                "${dev.address} · uuids=${dev.uuids} · mfg0642=${dev.hasBluetrumMfg}",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8),
                            )
                        }
                        Text("${dev.rssi} dBm", fontSize = 12.sp, color = Color(0xFF2DD4BF))
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = rawHex,
                onValueChange = { rawHex = it },
                singleLine = true,
                label = { Text("Kirim frame HEX") },
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { ble.sendRawHex(rawHex) }, enabled = state.connected) {
                Text("Kirim")
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF020617), RoundedCornerShape(8.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(logs) { line ->
                Text(line, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color(0xFFE2E8F0))
            }
        }
    }
}
