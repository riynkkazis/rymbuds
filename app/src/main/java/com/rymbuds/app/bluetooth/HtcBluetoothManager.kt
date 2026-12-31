package com.rymbuds.app.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.ParcelUuid
import com.rymbuds.app.data.BleCharacteristicInfo
import com.rymbuds.app.data.BleServiceInfo
import com.rymbuds.app.data.ScannedBluetoothDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class Ne40Battery(
    val left: Int,
    val right: Int,
    val caseLevel: Int,
    val statusFlag: Int
)

@SuppressLint("MissingPermission")
class HtcBluetoothManager(private val context: Context) {

    companion object {
        // Real HTC NE40 BLE MAC discovered via nRF Connect
        const val KNOWN_NE40_BLE_MAC = "61:40:01:00:16:EF"

        // CCCD descriptor for enabling BLE notifications
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        // Service 0xDF97 (Primary HTC NE40 Telemetry & Battery: 88-88-01-02-04-XX-L-R-C)
        val DF97_SERVICE_UUID: UUID = UUID.fromString("0000df97-0000-1000-8000-00805f9b34fb")
        val DF98_TX_CHAR_UUID: UUID = UUID.fromString("0000df98-0000-1000-8000-00805f9b34fb")
        val DF99_RX_CHAR_UUID: UUID = UUID.fromString("0000df99-0000-1000-8000-00805f9b34fb")

        // Service 6e40fc00-... (Nordic-style UART vendor control channel)
        val UART_SERVICE_UUID: UUID = UUID.fromString("6e40fc00-b5a3-f393-e0a9-e50e24dcca9e")
        val UART_TX_CHAR_UUID: UUID = UUID.fromString("6e40fc20-b5a3-f393-e0a9-e50e24dcca9e")
        val UART_RX_CHAR_UUID: UUID = UUID.fromString("6e40fc21-b5a3-f393-e0a9-e50e24dcca9e")

        // Standard Battery & SPP
        val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_CHAR_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _devices = MutableStateFlow<List<ScannedBluetoothDevice>>(emptyList())
    val devices: StateFlow<List<ScannedBluetoothDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _gattServices = MutableStateFlow<List<BleServiceInfo>>(emptyList())
    val gattServices: StateFlow<List<BleServiceInfo>> = _gattServices.asStateFlow()

    private val _classicUuids = MutableStateFlow<List<String>>(emptyList())
    val classicUuids: StateFlow<List<String>> = _classicUuids.asStateFlow()

    private val _sppPacketLog = MutableStateFlow<List<String>>(emptyList())
    val sppPacketLog: StateFlow<List<String>> = _sppPacketLog.asStateFlow()

    private val _blePacketLog = MutableStateFlow<List<String>>(emptyList())
    private val _nonBatteryLog = MutableStateFlow<List<String>>(emptyList())
    val nonBatteryLog: StateFlow<List<String>> = _nonBatteryLog.asStateFlow()
    private val _isProbing = MutableStateFlow(false)
    val isProbing: StateFlow<Boolean> = _isProbing.asStateFlow()
    private var probeJob: Job? = null
    private var lastTxHex: String = ""
    val blePacketLog: StateFlow<List<String>> = _blePacketLog.asStateFlow()

    private val _connectedDevice = MutableStateFlow<ScannedBluetoothDevice?>(null)
    val connectedDevice: StateFlow<ScannedBluetoothDevice?> = _connectedDevice.asStateFlow()

    private val _bleGattConnected = MutableStateFlow(false)
    val bleGattConnected: StateFlow<Boolean> = _bleGattConnected.asStateFlow()

    private val _ne40Battery = MutableStateFlow<Ne40Battery?>(null)
    private val _hwDeviceName = MutableStateFlow("")
    val hwDeviceName: StateFlow<String> = _hwDeviceName.asStateFlow()
    private val _hwClassicMac = MutableStateFlow("")
    val hwClassicMac: StateFlow<String> = _hwClassicMac.asStateFlow()
    private val _hwTouchRawHex = MutableStateFlow("")
    val hwTouchRawHex: StateFlow<String> = _hwTouchRawHex.asStateFlow()
    private val _hwEqRaw = MutableStateFlow("")
    val hwEqRaw: StateFlow<String> = _hwEqRaw.asStateFlow()
    private val _hwGameRaw = MutableStateFlow("")
    val hwGameRaw: StateFlow<String> = _hwGameRaw.asStateFlow()
    private val _hwFindRaw = MutableStateFlow("")
    val hwFindRaw: StateFlow<String> = _hwFindRaw.asStateFlow()
    private val _hwRegistersSummary = MutableStateFlow<Map<Int, String>>(emptyMap())
    val hwRegistersSummary: StateFlow<Map<Int, String>> = _hwRegistersSummary.asStateFlow()
    val ne40Battery: StateFlow<Ne40Battery?> = _ne40Battery.asStateFlow()

    private val _batteryLevel = MutableStateFlow<Int?>(null)
    val batteryLevel: StateFlow<Int?> = _batteryLevel.asStateFlow()

    private val _logMessage = MutableStateFlow<String?>(null)
    val logMessage: StateFlow<String?> = _logMessage.asStateFlow()

    private var activeGatt: BluetoothGatt? = null
    private var gattConnectingAddress: String? = null
    private var gattConnectedAddress: String? = null
    private var receiverRegistered = false
    private var autoConnectTriggered = false

    // Queue for sequential CCCD notification enabling
    private val notifyQueue = ArrayDeque<BluetoothGattCharacteristic>()
    private val foundMap = LinkedHashMap<String, ScannedBluetoothDevice>()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val addr = device.address
            val name = runCatching { device.name }.getOrNull()
                ?: result.scanRecord?.deviceName
                ?: if (addr.equals(KNOWN_NE40_BLE_MAC, ignoreCase = true)) "HTC NE40 NAME" else return
            if (name.isBlank()) return

            val likelyNe40 = addr.equals(KNOWN_NE40_BLE_MAC, ignoreCase = true) ||
                name.contains("NE40", ignoreCase = true) ||
                name.contains("HTC", ignoreCase = true)

            foundMap[addr] = ScannedBluetoothDevice(
                name = name,
                address = addr,
                rssi = result.rssi,
                isBonded = device.bondState == BluetoothDevice.BOND_BONDED,
                isLikelyNe40 = likelyNe40
            )
            emitSortedDevices()

            // Auto-connect immediately to HTC NE40 BLE endpoint when found!
            if (likelyNe40 && !autoConnectTriggered && gattConnectedAddress == null &&
                (addr.equals(KNOWN_NE40_BLE_MAC, true) || name.contains("NE40", true))
            ) {
                autoConnectTriggered = true
                stopScan()
                connectGattDevice(device, name)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            _logMessage.value = "BLE scan gagal (kode: $errorCode)"
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val device = gatt.device
            val name = runCatching { device.name }.getOrNull() ?: "HTC NE40"
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    gattConnectingAddress = null
                    gattConnectedAddress = device.address
                    _bleGattConnected.value = true
                    _connectedDevice.value = ScannedBluetoothDevice(
                        name = name,
                        address = device.address,
                        isBonded = device.bondState == BluetoothDevice.BOND_BONDED,
                        isLikelyNe40 = true
                    )
                    appendBleLog("GATT CONNECTED: $name (${device.address})")
                    _logMessage.value = "BLE terhubung ke $name"
                    gatt.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    gattConnectingAddress = null
                    gattConnectedAddress = null
                    _bleGattConnected.value = false
                    _gattServices.value = emptyList()
                    notifyQueue.clear()
                    appendBleLog("GATT DISCONNECTED (status=$status)")
                    if (isDeviceConnectedReflection(device)) {
                        _logMessage.value = "BLE terputus, audio Classic BT tetap aktif"
                    } else {
                        _logMessage.value = if (status == 147 || status == 133) {
                            "BLE timeout (status=$status). Pastikan tutup/layar case HTC NE40 terbuka & menyala!"
                        } else {
                            "Koneksi BLE terputus (status=$status)"
                        }
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val list = gatt.services.map { service ->
                val chars = service.characteristics.map { ch ->
                    BleCharacteristicInfo(
                        uuid = ch.uuid.toString(),
                        properties = decodeProperties(ch.properties)
                    )
                }
                BleServiceInfo(service.uuid.toString(), chars)
            }
            _gattServices.value = list
            appendBleLog("Ditemukan ${list.size} GATT service")

            // Queue BOTH real HTC NE40 notify characteristics sequentially!
            notifyQueue.clear()
            gatt.getService(DF97_SERVICE_UUID)?.getCharacteristic(DF99_RX_CHAR_UUID)?.let {
                notifyQueue.addLast(it)
            }
            gatt.getService(UART_SERVICE_UUID)?.getCharacteristic(UART_RX_CHAR_UUID)?.let {
                notifyQueue.addLast(it)
            }
            processNextNotification(gatt)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            val shortUuid = descriptor.characteristic.uuid.toString().take(8)
            appendBleLog("NOTIFY ON [$shortUuid] (status=$status)")
            processNextNotification(gatt)
        }

        // Android 13+ (API 33+)
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleIncomingPacket(characteristic.uuid, value)
        }

        // Legacy (< API 33)
        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            val value = characteristic.value ?: return
            handleIncomingPacket(characteristic.uuid, value)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val value = characteristic.value ?: return
                handleIncomingPacket(characteristic.uuid, value)
            }
        }
    }

    private fun processNextNotification(gatt: BluetoothGatt) {
        val nextChar = notifyQueue.removeFirstOrNull()
        if (nextChar == null) {
            // Both notify channels are ready -> auto-query real hardware state!
            readAllNe40Registers()
            return
        }
        gatt.setCharacteristicNotification(nextChar, true)
        val cccd = nextChar.getDescriptor(CCCD_UUID)
        if (cccd != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            }
        } else {
            processNextNotification(gatt)
        }
    }

    private fun handleIncomingPacket(uuid: UUID, bytes: ByteArray) {
        val hex = bytes.joinToString("-") { "%02X".format(it) }
        val tag = when (uuid) {
            DF99_RX_CHAR_UUID -> "DF99"
            UART_RX_CHAR_UUID -> "FC21"
            else -> uuid.toString().take(8)
        }
        val isBatteryHeartbeat = uuid == DF99_RX_CHAR_UUID &&
            bytes.size >= 9 &&
            (bytes[0].toInt() and 0xFF) == 0x88 &&
            (bytes[1].toInt() and 0xFF) == 0x88 &&
            (bytes[2].toInt() and 0xFF) == 0x01 &&
            (bytes[3].toInt() and 0xFF) == 0x02 &&
            (bytes[4].toInt() and 0xFF) == 0x04

        if (!isBatteryHeartbeat) {
            val hit = "HIT [$tag] after TX($lastTxHex) => $hex"
            _nonBatteryLog.value = (_nonBatteryLog.value + hit).takeLast(30)
            appendBleLog(hit)
        } else {
            appendBleLog("RX [$tag]: $hex")
        }

        // Real HTC NE40 Battery Telemetry Frame:
        // Header: 88 88 01 02 04 <status> <LEFT> <RIGHT> <CASE>
        // Confirmed on hardware: 88-88-01-02-04-00-4C-51-2E => L=76%, R=81%, Case=46%
        if (uuid == DF99_RX_CHAR_UUID &&
            bytes.size >= 9 &&
            (bytes[0].toInt() and 0xFF) == 0x88 &&
            (bytes[1].toInt() and 0xFF) == 0x88 &&
            (bytes[2].toInt() and 0xFF) == 0x01 &&
            (bytes[3].toInt() and 0xFF) == 0x02 &&
            (bytes[4].toInt() and 0xFF) == 0x04
        ) {
            val flag = bytes[5].toInt() and 0xFF
            val left = (bytes[6].toInt() and 0xFF).coerceIn(0, 100)
            val right = (bytes[7].toInt() and 0xFF).coerceIn(0, 100)
            val caseLevel = (bytes[8].toInt() and 0xFF).coerceIn(0, 100)
            _ne40Battery.value = Ne40Battery(left, right, caseLevel, flag)
            _logMessage.value = "Baterai NE40: L $left% | Case $caseLevel% | R $right%"
        } else if (uuid == DF99_RX_CHAR_UUID &&
            bytes.size >= 5 &&
            (bytes[0].toInt() and 0xFF) == 0x88 &&
            (bytes[1].toInt() and 0xFF) == 0x88 &&
            (bytes[3].toInt() and 0xFF) == 0x02
        ) {
            val cmd = bytes[2].toInt() and 0xFF
            val payloadHex = bytes.drop(5).joinToString("-") { "%02X".format(it) }
            val updatedMap = _hwRegistersSummary.value.toMutableMap()
            updatedMap[cmd] = payloadHex
            _hwRegistersSummary.value = updatedMap.toSortedMap()

            when (cmd) {
                0x04 -> _hwEqRaw.value = payloadHex
                0x05 -> _hwTouchRawHex.value = payloadHex
                0x06 -> _hwGameRaw.value = payloadHex
                0x08 -> _hwFindRaw.value = payloadHex
                0x0E -> {
                    if (bytes.size >= 13) {
                        val mac = bytes.slice(7..12).joinToString(":") { "%02X".format(it) }
                        _hwClassicMac.value = mac
                    }
                }
                0x10 -> {
                    if (bytes.size > 6) {
                        val nameBytes = bytes.slice(6 until bytes.size).toByteArray()
                        val ascii = runCatching { String(nameBytes, Charsets.US_ASCII).trim() }.getOrDefault("")
                        if (ascii.isNotBlank()) _hwDeviceName.value = ascii
                    }
                }
            }
        }
    }

    fun sendHexCommand(targetChar: String, hexString: String) {
        val gatt = activeGatt
        if (gatt == null || gattConnectedAddress == null) {
            _logMessage.value = "BLE HTC NE40 belum terhubung"
            return
        }
        val clean = hexString.replace(Regex("[^0-9A-Fa-f]"), "")
        if (clean.isEmpty() || clean.length % 2 != 0) {
            _logMessage.value = "Format hex tidak valid (contoh: 88 88 01 02)"
            return
        }
        val bytes = ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val (serviceUuid, charUuid) = if (targetChar == "DF98") {
            DF97_SERVICE_UUID to DF98_TX_CHAR_UUID
        } else {
            UART_SERVICE_UUID to UART_TX_CHAR_UUID
        }
        val ch = gatt.getService(serviceUuid)?.getCharacteristic(charUuid)
        if (ch == null) {
            _logMessage.value = "Characteristic $targetChar tidak ditemukan"
            return
        }
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(ch, bytes, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) ==
                BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            ch.value = bytes
            @Suppress("DEPRECATION")
            ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(ch)
        }
        val formatted = bytes.joinToString("-") { "%02X".format(it) }
        lastTxHex = "$targetChar:$formatted"
        appendBleLog("TX [$targetChar] (${if (ok) "OK" else "FAIL"}): $formatted")
    }

    private fun appendBleLog(line: String) {
        _blePacketLog.value = (_blePacketLog.value + line).takeLast(30)
    }

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    if (state == BluetoothAdapter.STATE_ON) {
                        _logMessage.value = "Bluetooth aktif kembali"
                        refreshBondedAndCheckConnected()
                    } else if (state == BluetoothAdapter.STATE_OFF) {
                        _connectedDevice.value = null
                        _bleGattConnected.value = false
                        _gattServices.value = emptyList()
                        gattConnectingAddress = null
                        gattConnectedAddress = null
                        autoConnectTriggered = false
                        _logMessage.value = "Bluetooth dimatikan"
                    }
                }
                BluetoothDevice.ACTION_UUID -> {
                    val parcels = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID, ParcelUuid::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID)?.filterIsInstance<ParcelUuid>()?.toTypedArray()
                    }
                    if (parcels != null && parcels.isNotEmpty()) {
                        val list = parcels.map { it.uuid.toString() }.distinct().sorted()
                        _classicUuids.value = list
                    }
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    device?.let {
                        val name = runCatching { it.name }.getOrNull() ?: "Bluetooth Device"
                        if (name.contains("NE40", true) || name.contains("HTC", true)) {
                            _connectedDevice.value = ScannedBluetoothDevice(
                                name = name,
                                address = it.address,
                                isBonded = true,
                                isLikelyNe40 = true
                            )
                            _batteryLevel.value = readReflectionBattery(it) ?: _batteryLevel.value
                            loadCachedUuids(it)
                            _logMessage.value = "$name terhubung"
                        }
                    }
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (device?.address == _connectedDevice.value?.address && !_bleGattConnected.value) {
                        _connectedDevice.value = null
                        _logMessage.value = "Headset terputus"
                    }
                }
                "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED" -> {
                    val level = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
                    if (level in 0..100 && _ne40Battery.value == null) {
                        _batteryLevel.value = level
                    }
                }
            }
        }
    }

    fun registerReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_UUID)
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(btReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    fun unregisterReceiver() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(btReceiver) }
        receiverRegistered = false
        stopScan()
        activeGatt?.close()
        activeGatt = null
        gattConnectingAddress = null
        gattConnectedAddress = null
        ioScope.cancel()
    }

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    fun refreshBondedAndCheckConnected() {
        val btAdapter = adapter ?: return
        if (!btAdapter.isEnabled) return
        // Always include the known HTC NE40 BLE endpoint at the top for 1-tap connect
        foundMap.putIfAbsent(
            KNOWN_NE40_BLE_MAC,
            ScannedBluetoothDevice(
                name = "HTC NE40 NAME (BLE)",
                address = KNOWN_NE40_BLE_MAC,
                isBonded = false,
                isLikelyNe40 = true
            )
        )
        val bonded = runCatching { btAdapter.bondedDevices }.getOrNull().orEmpty()
        bonded.forEach { dev ->
            val name = runCatching { dev.name }.getOrNull() ?: return@forEach
            val likely = name.contains("NE40", true) || name.contains("HTC", true)
            foundMap[dev.address] = ScannedBluetoothDevice(
                name = name,
                address = dev.address,
                isBonded = true,
                isLikelyNe40 = likely
            )
            if (likely && isDeviceConnectedReflection(dev)) {
                _connectedDevice.value = foundMap[dev.address]
                _batteryLevel.value = readReflectionBattery(dev) ?: _batteryLevel.value
                loadCachedUuids(dev)
            }
        }
        emitSortedDevices()
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            _logMessage.value = "Bluetooth belum aktif"
            return
        }
        autoConnectTriggered = false
        refreshBondedAndCheckConnected()
        runCatching {
            scanner.startScan(scanCallback)
            _isScanning.value = true
        }.onFailure {
            _isScanning.value = false
            _logMessage.value = "Izin scan Bluetooth diperlukan"
        }
    }

    fun stopScan() {
        if (!_isScanning.value) return
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        _isScanning.value = false
    }

    fun connectKnownNe40Ble() {
        if (!isBluetoothEnabled()) {
            _logMessage.value = "Nyalakan Bluetooth terlebih dahulu"
            return
        }
        if (gattConnectedAddress != null) {
            _logMessage.value = "BLE HTC NE40 sudah terhubung!"
            return
        }
        // Reset stuck connecting state if retrying
        gattConnectingAddress = null
        activeGatt?.close()
        activeGatt = null

        val scanner = adapter?.bluetoothLeScanner
        if (scanner != null) {
            autoConnectTriggered = false
            appendBleLog("SCAN-FIRST: mencari HTC NE40 NAME...")
            _logMessage.value = "Mencari sinyal BLE HTC NE40 (pastikan layar case menyala)..."
            startScan()
            // Fallback ke MAC langsung setelah 5 detik jika belum tertangkap scan
            ioScope.launch {
                delay(5000)
                if (!autoConnectTriggered && gattConnectedAddress == null && gattConnectingAddress == null) {
                    stopScan()
                    appendBleLog("Scan 5s belum melihat iklan BLE; mencoba MAC $KNOWN_NE40_BLE_MAC...")
                    connectGatt(KNOWN_NE40_BLE_MAC)
                }
            }
        } else {
            connectGatt(KNOWN_NE40_BLE_MAC)
        }
    }

    private fun connectGattDevice(device: BluetoothDevice, devName: String) {
        val address = device.address
        if (gattConnectingAddress == address || gattConnectedAddress == address) {
            _logMessage.value = "Sudah dalam proses / terhubung ke $address"
            return
        }
        activeGatt?.close()
        gattConnectingAddress = address
        activeGatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        appendBleLog("CONNECTING (ScanObj) to $devName ($address)")
        _logMessage.value = "Menghubungkan BLE ke $devName..."
    }

    fun connectGatt(address: String) {
        if (!isBluetoothEnabled()) {
            _logMessage.value = "Nyalakan Bluetooth terlebih dahulu"
            return
        }
        if (gattConnectingAddress == address || gattConnectedAddress == address) {
            _logMessage.value = "Sudah dalam proses / terhubung ke $address"
            return
        }
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull() ?: return
        val devName = runCatching { device.name }.getOrNull()
            ?: if (address.equals(KNOWN_NE40_BLE_MAC, true)) "HTC NE40 NAME" else address
        stopScan()

        activeGatt?.close()
        gattConnectingAddress = address
        val transport = if (address.equals(KNOWN_NE40_BLE_MAC, true)) {
            BluetoothDevice.TRANSPORT_LE
        } else {
            BluetoothDevice.TRANSPORT_AUTO
        }
        activeGatt = device.connectGatt(context, false, gattCallback, transport)
        appendBleLog("CONNECTING to $devName ($address)")
        _logMessage.value = "Menghubungkan BLE ke $devName..."
    }



    fun readAllNe40Registers() {
        if (activeGatt == null || gattConnectedAddress == null) return
        ioScope.launch {
            val readCmds = listOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x08, 0x09, 0x0B, 0x0E, 0x10)
            for (cmd in readCmds) {
                sendHexCommand("DF98", "88 88 %02X 01 00".format(cmd))
                delay(180)
            }
            _logMessage.value = "Register hardware HTC NE40 diperbarui"
        }
    }

    fun testWriteRegister(cmd: Int, value: Int, opcode: Int) {
        val hex = "88 88 %02X %02X 01 %02X".format(cmd, opcode, value)
        sendHexCommand("DF98", hex)
        ioScope.launch {
            delay(250)
            // Read back immediately to verify if firmware accepted the write!
            sendHexCommand("DF98", "88 88 %02X 01 00".format(cmd))
        }
    }

    fun startAutoProbe(targetChar: String) {
        if (activeGatt == null || gattConnectedAddress == null) {
            _logMessage.value = "Hubungkan BLE HTC NE40 terlebih dahulu!"
            return
        }
        stopAutoProbe()
        _isProbing.value = true
        probeJob = ioScope.launch {
            try {
                _logMessage.value = "Memulai Auto-Probe perintah $targetChar..."
                val headerCandidates = listOf(
                    // Common safe query patterns with confirmed 88 88 header
                    "88 88 01 01 00",
                    "88 88 01 02 00",
                    "88 88 01 03 00",
                    "88 88 02 01 00",
                    "88 88 03 01 00",
                    "88 88 04 01 00",
                    "88 88 05 01 00",
                    "88 88 06 01 00",
                    "88 88 07 01 00",
                    "88 88 08 01 00",
                    "88 88 09 01 00",
                    "88 88 0A 01 00",
                    "88 88 0B 01 00",
                    "88 88 0C 01 00",
                    "88 88 0D 01 00",
                    "88 88 0E 01 00",
                    "88 88 0F 01 00",
                    "88 88 10 01 00",
                    // Also test alternate query framing (header 88 88 01 <cmd> 01 00)
                    "88 88 01 04 01 00",
                    "88 88 01 05 01 00",
                    "88 88 01 06 01 00",
                    "88 88 01 07 01 00",
                    "88 88 01 08 01 00"
                )
                for (cmd in headerCandidates) {
                    if (!_isProbing.value) break
                    sendHexCommand(targetChar, cmd)
                    delay(260)
                }
                _logMessage.value = "Auto-Probe $targetChar selesai! Cek hasil HIT / Report a Problem."
            } finally {
                _isProbing.value = false
            }
        }
    }

    fun stopAutoProbe() {
        _isProbing.value = false
        probeJob?.cancel()
        probeJob = null
    }

    fun refreshClassicUuids() {
        val addr = _connectedDevice.value?.address ?: return
        val device = runCatching { adapter?.getRemoteDevice(addr) }.getOrNull() ?: return
        loadCachedUuids(device)
        runCatching { device.fetchUuidsWithSdp() }
    }

    fun probeSppChannel() {
        val addr = _connectedDevice.value?.address ?: return
        val device = runCatching { adapter?.getRemoteDevice(addr) }.getOrNull() ?: return
        ioScope.launch {
            _sppPacketLog.value = (_sppPacketLog.value + "Mencoba RFCOMM SPP ke $addr...").takeLast(12)
            val socket = runCatching { device.createRfcommSocketToServiceRecord(SPP_UUID) }.getOrNull() ?: return@launch
            try {
                socket.connect()
                _sppPacketLog.value = (_sppPacketLog.value + "SPP terhubung!").takeLast(12)
            } catch (e: Exception) {
                _sppPacketLog.value = (_sppPacketLog.value + "SPP error: ${e.message}").takeLast(12)
            } finally {
                runCatching { socket.close() }
            }
        }
    }

    private fun loadCachedUuids(device: BluetoothDevice) {
        val cached = runCatching { device.uuids }.getOrNull()?.map { it.uuid.toString() }?.distinct()?.sorted()
        if (!cached.isNullOrEmpty()) _classicUuids.value = cached
    }

    fun disconnect() {
        activeGatt?.disconnect()
        activeGatt?.close()
        activeGatt = null
        gattConnectingAddress = null
        gattConnectedAddress = null
        _bleGattConnected.value = false
        _connectedDevice.value = null
        _gattServices.value = emptyList()
        _ne40Battery.value = null
        autoConnectTriggered = false
        _logMessage.value = "Koneksi diputus"
    }

    private fun emitSortedDevices() {
        _devices.value = foundMap.values.sortedWith(
            compareByDescending<ScannedBluetoothDevice> { it.address.equals(KNOWN_NE40_BLE_MAC, true) }
                .thenByDescending { it.isLikelyNe40 }
                .thenByDescending { it.isBonded }
                .thenByDescending { it.rssi }
        )
    }

    private fun isDeviceConnectedReflection(device: BluetoothDevice): Boolean {
        return runCatching {
            val method = device.javaClass.getMethod("isConnected")
            method.invoke(device) as? Boolean ?: false
        }.getOrDefault(false)
    }

    private fun readReflectionBattery(device: BluetoothDevice): Int? {
        return runCatching {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val level = method.invoke(device) as? Int ?: -1
            if (level in 0..100) level else null
        }.getOrNull()
    }

    private fun decodeProperties(props: Int): String {
        val parts = mutableListOf<String>()
        if (props and BluetoothGattCharacteristic.PROPERTY_READ != 0) parts += "READ"
        if (props and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) parts += "WRITE"
        if (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) parts += "WRITE_NR"
        if (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) parts += "NOTIFY"
        if (props and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) parts += "INDICATE"
        return parts.ifEmpty { listOf("NONE") }.joinToString(" | ")
    }
}
