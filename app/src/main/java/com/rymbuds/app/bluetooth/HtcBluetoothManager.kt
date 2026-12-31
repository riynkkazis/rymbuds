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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

@SuppressLint("MissingPermission")
class HtcBluetoothManager(private val context: Context) {

    companion object {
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

    private val _connectedDevice = MutableStateFlow<ScannedBluetoothDevice?>(null)
    val connectedDevice: StateFlow<ScannedBluetoothDevice?> = _connectedDevice.asStateFlow()

    private val _batteryLevel = MutableStateFlow<Int?>(null)
    val batteryLevel: StateFlow<Int?> = _batteryLevel.asStateFlow()

    private val _logMessage = MutableStateFlow<String?>(null)
    val logMessage: StateFlow<String?> = _logMessage.asStateFlow()

    private var activeGatt: BluetoothGatt? = null
    private var gattConnectingAddress: String? = null
    private var gattConnectedAddress: String? = null
    private var receiverRegistered = false

    private val foundMap = LinkedHashMap<String, ScannedBluetoothDevice>()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = runCatching { device.name }.getOrNull() ?: return
            if (name.isBlank()) return
            val likelyNe40 = name.contains("NE40", ignoreCase = true) ||
                name.contains("HTC", ignoreCase = true)
            foundMap[device.address] = ScannedBluetoothDevice(
                name = name,
                address = device.address,
                rssi = result.rssi,
                isBonded = device.bondState == BluetoothDevice.BOND_BONDED,
                isLikelyNe40 = likelyNe40
            )
            emitSortedDevices()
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
                    _connectedDevice.value = ScannedBluetoothDevice(
                        name = name,
                        address = device.address,
                        isBonded = device.bondState == BluetoothDevice.BOND_BONDED,
                        isLikelyNe40 = name.contains("NE40", true) || name.contains("HTC", true)
                    )
                    _batteryLevel.value = readReflectionBattery(device) ?: _batteryLevel.value
                    _logMessage.value = "Terhubung via GATT ke $name (status=$status)"
                    gatt.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    gattConnectingAddress = null
                    gattConnectedAddress = null
                    _gattServices.value = emptyList()
                    if (isDeviceConnectedReflection(device)) {
                        _logMessage.value = "GATT terputus (status=$status), audio Classic BT $name tetap aktif"
                    } else {
                        _connectedDevice.value = null
                        _logMessage.value = "Koneksi GATT terputus (status=$status)"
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

            val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                ?.getCharacteristic(BATTERY_LEVEL_CHAR_UUID)
            if (batteryChar != null) {
                gatt.readCharacteristic(batteryChar)
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS &&
                characteristic.uuid == BATTERY_LEVEL_CHAR_UUID
            ) {
                val value = characteristic.getIntValue(BluetoothGattCharacteristic.FORMAT_UINT8, 0)
                if (value in 0..100) {
                    _batteryLevel.value = value
                }
            }
        }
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
                        _gattServices.value = emptyList()
                        gattConnectingAddress = null
                        gattConnectedAddress = null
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
                        _logMessage.value = "Ditemukan ${list.size} UUID Classic BT/SDP"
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
                            runCatching { it.fetchUuidsWithSdp() }
                            _logMessage.value = "$name terhubung (Classic BT)"
                        }
                    }
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (device?.address == _connectedDevice.value?.address) {
                        _connectedDevice.value = null
                        gattConnectedAddress = null
                        gattConnectingAddress = null
                        _logMessage.value = "Headset terputus"
                    }
                }
                "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED" -> {
                    val level = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
                    if (level in 0..100 && device?.address == _connectedDevice.value?.address) {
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
                runCatching { dev.fetchUuidsWithSdp() }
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

    fun connectGatt(address: String) {
        if (!isBluetoothEnabled()) {
            _logMessage.value = "Nyalakan Bluetooth terlebih dahulu"
            return
        }
        if (gattConnectingAddress == address || gattConnectedAddress == address) {
            _logMessage.value = "Sudah dalam proses / terhubung ke perangkat ini"
            return
        }
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull() ?: return
        val devName = runCatching { device.name }.getOrNull() ?: address
        stopScan()

        loadCachedUuids(device)
        runCatching { device.fetchUuidsWithSdp() }

        if (isDeviceConnectedReflection(device)) {
            _connectedDevice.value = ScannedBluetoothDevice(
                name = devName,
                address = device.address,
                isBonded = device.bondState == BluetoothDevice.BOND_BONDED,
                isLikelyNe40 = devName.contains("NE40", true) || devName.contains("HTC", true)
            )
            _batteryLevel.value = readReflectionBattery(device) ?: _batteryLevel.value
        }

        activeGatt?.close()
        gattConnectingAddress = address
        // Gunakan TRANSPORT_AUTO untuk TWS dual-mode (Classic + BLE)
        activeGatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_AUTO)
        _logMessage.value = "Menghubungkan ke $devName (AUTO + SDP)..."
    }

    fun refreshClassicUuids() {
        val addr = _connectedDevice.value?.address ?: return
        val device = runCatching { adapter?.getRemoteDevice(addr) }.getOrNull() ?: return
        loadCachedUuids(device)
        val ok = runCatching { device.fetchUuidsWithSdp() }.getOrDefault(false)
        _logMessage.value = if (ok) "Memindai UUID Classic BT/SDP..." else "Gagal memulai SDP scan"
    }

    fun probeSppChannel() {
        val addr = _connectedDevice.value?.address
        if (addr.isNullOrBlank()) {
            _logMessage.value = "Belum ada perangkat terhubung untuk probe SPP"
            return
        }
        val device = runCatching { adapter?.getRemoteDevice(addr) }.getOrNull() ?: return
        ioScope.launch {
            appendSppLog("Mencoba RFCOMM SPP ke $addr...")
            val socket = runCatching {
                device.createRfcommSocketToServiceRecord(SPP_UUID)
            }.getOrNull()
            if (socket == null) {
                appendSppLog("Gagal membuat socket SPP")
                return@launch
            }
            try {
                socket.connect()
                appendSppLog("SPP terhubung! Menunggu data awal (3 detik)...")
                val input = socket.inputStream
                val buf = ByteArray(128)
                val end = System.currentTimeMillis() + 3000
                while (System.currentTimeMillis() < end) {
                    if (input.available() > 0) {
                        val n = input.read(buf)
                        if (n > 0) {
                            val hex = buf.take(n).joinToString(" ") { "%02X".format(it) }
                            appendSppLog("RX ($n B): $hex")
                        }
                    }
                    Thread.sleep(150)
                }
                appendSppLog("Probe selesai.")
            } catch (e: Exception) {
                appendSppLog("SPP error: ${e.message}")
            } finally {
                runCatching { socket.close() }
            }
        }
    }

    private fun appendSppLog(line: String) {
        _sppPacketLog.value = (_sppPacketLog.value + line).takeLast(12)
        _logMessage.value = line
    }

    private fun loadCachedUuids(device: BluetoothDevice) {
        val cached = runCatching { device.uuids }.getOrNull()?.map { it.uuid.toString() }?.distinct()?.sorted()
        if (!cached.isNullOrEmpty()) {
            _classicUuids.value = cached
        }
    }

    fun disconnect() {
        activeGatt?.disconnect()
        activeGatt?.close()
        activeGatt = null
        gattConnectingAddress = null
        gattConnectedAddress = null
        _connectedDevice.value = null
        _gattServices.value = emptyList()
        _classicUuids.value = emptyList()
        _logMessage.value = "Koneksi diputus"
    }

    private fun emitSortedDevices() {
        _devices.value = foundMap.values.sortedWith(
            compareByDescending<ScannedBluetoothDevice> { it.isLikelyNe40 }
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
