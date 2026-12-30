package app.htcbuds

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.ParcelUuid
import app.htcbuds.HtcProtocol.toHex
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ScannedDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val uuids: List<String>,
    val hasBluetrumMfg: Boolean,
)

data class HtcState(
    val status: String = "Terputus",
    val connected: Boolean = false,
    val scanning: Boolean = false,
    val deviceName: String = "HTC NE40",
    val deviceAddress: String = "",
    val activeService: String = "",
    val activeWriteUuid: String = "",
    val activeNotifyUuid: String = "",
    val leftBattery: Int? = null,
    val rightBattery: Int? = null,
    val caseBattery: Int? = null,
    val eqPreset: Int? = null,
    val ancSupported: Boolean? = null,
    val ancMode: Int? = null,
    val volume: Int? = null,
    val douyinMode: Boolean? = null,
    val sleepMusic: Boolean = false,
    val ringing: Boolean = false,
    val touchActions: Map<Pair<HtcProtocol.Ear, HtcProtocol.Press>, HtcProtocol.TouchAction> = emptyMap(),
    val wallpaperScreen: HtcProtocol.WallpaperScreenInfo? = null,
    val wallpaperProgress: Int? = null,
    val wallpaperStatus: String? = null,
    val discoveredDevices: List<ScannedDevice> = emptyList(),
)

@SuppressLint("MissingPermission")
class HtcBleManager(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(HtcState())
    val state: StateFlow<HtcState> = _state

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs

    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter = btManager?.adapter
    private val frameReader = HtcProtocol.FrameReader()
    private val writeMutex = Mutex()
    @Volatile private var pendingWrite: CompletableDeferred<Int>? = null
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private var activeScanCb: ScanCallback? = null
    private var scanJob: Job? = null
    private var refreshedOnce = false
    private var wallpaperJob: Job? = null
    private var wpBigPacks: List<ByteArray> = emptyList()
    private var wpTotalSize = 0
    private var wpNextPackIndex = 0
    private var wpPacketIndex = 1
    private var wpBytesSent = 0
    private var wpSmallChunkPayload = 0
    @Volatile private var wpActive = false

    fun log(msg: String) {
        val line = "${timeFmt.format(Date())} $msg"
        _logs.update { (it + line).takeLast(300) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun startScan(autoConnectBest: Boolean = false) {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            log("BLE scanner tidak tersedia (Bluetooth mati?)")
            return
        }
        stopScan()
        val foundMap = ConcurrentHashMap<String, ScannedDevice>()
        _state.update { it.copy(scanning = true, status = "Memindai BLE...", discoveredDevices = emptyList()) }
        log("Scan BLE dimulai (8 detik)...")

        val advUuid = ParcelUuid.fromString(HtcProtocol.ADV_SERVICE_UUID)
        val svcUuid = ParcelUuid.fromString(HtcProtocol.SERVICE_UUID)

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val rec = result.scanRecord
                val name = (rec?.deviceName ?: dev.name).orEmpty().trim()
                val uuids = buildSet {
                    rec?.serviceUuids?.forEach { add(it.uuid.toString().substring(4, 8).lowercase()) }
                    rec?.serviceData?.keys?.forEach { add(it.uuid.toString().substring(4, 8).lowercase()) }
                }.toList()
                val hasUuid = (rec?.serviceUuids?.any { it == advUuid || it == svcUuid } == true) ||
                    (rec?.serviceData?.keys?.any { it == advUuid || it == svcUuid } == true)
                val hasBluetrum = rec?.getManufacturerSpecificData(HtcProtocol.BLUETRUM_MFG_ID) != null
                val nameLooksHtc = name.contains("HTC", true) ||
                    name.contains("NE40", true) ||
                    name.contains("ZW-BLE", true)

                if (hasUuid || hasBluetrum || nameLooksHtc || name.isNotEmpty()) {
                    val entry = ScannedDevice(
                        address = dev.address,
                        name = name.ifEmpty { "(tanpa nama)" },
                        rssi = result.rssi,
                        uuids = uuids,
                        hasBluetrumMfg = hasBluetrum,
                    )
                    val isNew = foundMap.put(dev.address, entry) == null
                    if (isNew && (hasUuid || hasBluetrum || nameLooksHtc)) {
                        log("Ditemukan: ${entry.name} (${entry.address}) rssi=${entry.rssi} uuids=${entry.uuids} mfg0642=$hasBluetrum")
                    }
                    _state.update {
                        it.copy(
                            discoveredDevices = foundMap.values.sortedWith(
                                compareByDescending<ScannedDevice> { d ->
                                    (if (d.hasBluetrumMfg) 4 else 0) +
                                        (if ("df97" in d.uuids || "fdb3" in d.uuids) 3 else 0) +
                                        (if (d.name.contains("NE40", true) || d.name.contains("ZW-BLE", true)) 2 else 0)
                                }.thenByDescending { d -> d.rssi }
                            )
                        )
                    }
                }
            }

            override fun onScanFailed(errorCode: Int) {
                log("Scan BLE gagal: errorCode=$errorCode")
                _state.update { it.copy(scanning = false, status = "Scan gagal ($errorCode)") }
            }
        }

        activeScanCb = cb
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        val ok = runCatching { scanner.startScan(null, settings, cb) }.isSuccess
        if (!ok) {
            log("startScan() gagal dijalankan")
            _state.update { it.copy(scanning = false, status = "startScan gagal") }
            return
        }

        scanJob = scope.launch {
            var elapsed = 0L
            while (elapsed < 8_000L) {
                delay(500L)
                elapsed += 500L
                if (autoConnectBest && elapsed >= 1_500L) {
                    val quickMatch = _state.value.discoveredDevices.firstOrNull {
                        it.hasBluetrumMfg && ("df97" in it.uuids || "fdb3" in it.uuids)
                    }
                    if (quickMatch != null) {
                        stopScan()
                        log("Auto-connect ke ${quickMatch.name} (${quickMatch.address})")
                        connect(quickMatch.address, quickMatch.name)
                        return@launch
                    }
                }
            }
            stopScan()
            val list = _state.value.discoveredDevices
            log("Scan selesai. ${list.size} perangkat terlihat.")
            if (autoConnectBest && list.isNotEmpty() && !_state.value.connected) {
                val best = list.firstOrNull {
                    it.hasBluetrumMfg || "df97" in it.uuids || "fdb3" in it.uuids || it.name.contains("NE40", true)
                }
                if (best != null) {
                    connect(best.address, best.name)
                }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        activeScanCb?.let { cb ->
            runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) }
        }
        activeScanCb = null
        _state.update { if (it.scanning) it.copy(scanning = false) else it }
    }

    fun connect(address: String, label: String = "HTC NE40") {
        stopScan()
        disconnect()
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
        if (device == null) {
            log("Alamat Bluetooth tidak valid: $address")
            return
        }
        refreshedOnce = false
        _state.update {
            it.copy(
                status = "Menghubungkan ke $label...",
                deviceName = label,
                deviceAddress = address,
                activeService = "",
                activeWriteUuid = "",
                activeNotifyUuid = "",
            )
        }
        log("connectGatt -> $address (type=${device.type}, name=${device.name})")
        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        wpActive = false
        wallpaperJob?.cancel()
        writeChar = null
        notifyChar = null
        runCatching {
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
        _state.update {
            it.copy(
                connected = false,
                status = "Terputus",
                activeService = "",
                activeWriteUuid = "",
                activeNotifyUuid = "",
            )
        }
    }

    fun refreshGattCache() {
        val g = gatt ?: return
        val ok = runCatching {
            val m = g.javaClass.getMethod("refresh")
            m.invoke(g) as? Boolean ?: false
        }.getOrDefault(false)
        log("gatt.refresh() = $ok; discoverServices()...")
        g.discoverServices()
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            log("GATT state: status=$status newState=$newState addr=${gatt.device.address}")
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _state.update { it.copy(status = "Mencari service GATT...") }
                gatt.requestMtu(247)
                val started = gatt.discoverServices()
                log("discoverServices started=$started")
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                writeChar = null
                notifyChar = null
                pendingWrite?.complete(BluetoothGatt.GATT_FAILURE)
                pendingWrite = null
                _state.update { it.copy(connected = false, status = "Terputus (status=$status)") }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            log("MTU changed: mtu=$mtu status=$status")
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (gatt !== this@HtcBleManager.gatt) {
                log("Abaikan hasil discovery dari koneksi GATT lama.")
                return
            }
            log("onServicesDiscovered: status=$status count=${gatt.services.size}")
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _state.update { it.copy(status = "Gagal discoverServices ($status)") }
                return
            }

            // Dump EVERY service & characteristic for instant debugging
            for (svc in gatt.services) {
                val shortSvc = shortUuid(svc.uuid)
                log("SVC $shortSvc (${svc.uuid})")
                for (ch in svc.characteristics) {
                    val props = propsString(ch.properties)
                    val descs = ch.descriptors.joinToString { shortUuid(it.uuid) }
                    log("  CHR ${shortUuid(ch.uuid)} [$props] descs=[$descs]")
                }
            }

            val df97 = gatt.getService(UUID.fromString(HtcProtocol.SERVICE_UUID))
            val df98 = df97?.getCharacteristic(UUID.fromString(HtcProtocol.WRITE_UUID))
            val df99 = df97?.getCharacteristic(UUID.fromString(HtcProtocol.NOTIFY_UUID))

            // AuraIntelli's Ai01BleUuids has a second, explicit TWS-LX profile:
            // service FDB3, write FF17, notification FF18. Do not select the
            // first writable characteristic: on HTC NE40 that would select FF16.
            val fdb3 = gatt.getService(UUID.fromString(HtcProtocol.ADV_SERVICE_UUID))
            val ff17 = fdb3?.getCharacteristic(UUID.fromString(HtcProtocol.TWS_LX_WRITE_UUID))
            val ff18 = fdb3?.getCharacteristic(UUID.fromString(HtcProtocol.TWS_LX_NOTIFY_UUID))

            var chosenSvcUuid = ""
            var chosenWrite: BluetoothGattCharacteristic? = null
            var chosenNotify: BluetoothGattCharacteristic? = null

            if (df97 != null && df98 != null && df99 != null &&
                (df98.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0 &&
                (df99.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or
                    BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0
            ) {
                chosenSvcUuid = shortUuid(df97.uuid)
                chosenWrite = df98
                chosenNotify = df99
                log("Menggunakan profil AuraIntelli standar: SVC DF97, write DF98, notify DF99")
            } else if (fdb3 != null && ff17 != null && ff18 != null &&
                (ff17.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0 &&
                (ff18.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or
                    BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0
            ) {
                chosenSvcUuid = shortUuid(fdb3.uuid)
                chosenWrite = ff17
                chosenNotify = ff18
                log("Menggunakan profil AuraIntelli TWS-LX: SVC FDB3, write FF17, notify FF18 (FF16 diabaikan)")
            } else {
                // Retry once after clearing stale GATT cache, then fail closed.
                // AuraIntelli only declares DF97/DF98/DF99 and FDB3/FF17/FF18.
                if (!refreshedOnce) {
                    refreshedOnce = true
                    log("Profil GATT AuraIntelli belum lengkap; mencoba gatt.refresh() sekali...")
                    val refreshed = runCatching {
                        gatt.javaClass.getMethod("refresh").invoke(gatt) as? Boolean ?: false
                    }.getOrDefault(false)
                    log("gatt.refresh() = $refreshed")
                    if (refreshed) {
                        scope.launch {
                            delay(500)
                            gatt.discoverServices()
                        }
                        return
                    }
                }
                val fdb3Chars = fdb3?.characteristics?.joinToString { shortUuid(it.uuid) } ?: "tidak ada"
                log("Profil BLE resmi tidak cocok. DF97=${df97 != null}; FDB3 chars=[$fdb3Chars]. FF16 tidak digunakan sebagai fallback.")
                _state.update { it.copy(status = "Profil BLE AuraIntelli tidak cocok (butuh DF97/98/99 atau FDB3/FF17/18)") }
                return
            }

            if (chosenWrite == null || chosenNotify == null) {
                log("Tidak ada pasangan characteristic WRITE+NOTIFY resmi yang cocok ditemukan!")
                _state.update { it.copy(status = "Characteristic BLE resmi tidak ditemukan") }
                return
            }

            writeChar = chosenWrite
            notifyChar = chosenNotify
            _state.update {
                it.copy(
                    activeService = chosenSvcUuid,
                    activeWriteUuid = shortUuid(chosenWrite.uuid),
                    activeNotifyUuid = shortUuid(chosenNotify.uuid),
                )
            }

            val localNotifyEnabled = gatt.setCharacteristicNotification(chosenNotify, true)
            log("Local notification enable (${shortUuid(chosenNotify.uuid)})=$localNotifyEnabled")
            if (!localNotifyEnabled) {
                log("Gagal mengaktifkan notifikasi lokal; koneksi tidak ditandai siap.")
                _state.update { it.copy(connected = false, status = "Gagal mengaktifkan notifikasi BLE") }
                return
            }

            val cccd = chosenNotify.getDescriptor(UUID.fromString(HtcProtocol.CCCD_UUID))
            if (cccd != null) {
                val enableVal = if ((chosenNotify.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                } else {
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                }
                val ok = if (Build.VERSION.SDK_INT >= 33) {
                    gatt.writeDescriptor(cccd, enableVal) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = enableVal
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(cccd)
                }
                log("Subscribe CCCD (${shortUuid(chosenNotify.uuid)}) started=$ok value=${enableVal.joinToString(" ") { "%02X".format(it) }}")
                if (!ok) {
                    log("Android menolak antrean CCCD; tidak mengirim query protokol.")
                    _state.update { it.copy(connected = false, status = "Gagal mengaktifkan CCCD BLE") }
                }
            } else {
                log("Tidak ada CCCD descriptor pada notify characteristic; tidak dapat memastikan subscription.")
                _state.update { it.copy(connected = false, status = "Descriptor CCCD tidak ditemukan") }
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (gatt !== this@HtcBleManager.gatt) {
                log("Abaikan callback CCCD dari koneksi GATT lama.")
                return
            }
            if (descriptor.uuid != UUID.fromString(HtcProtocol.CCCD_UUID) ||
                descriptor.characteristic.uuid != UUID.fromString(HtcProtocol.TWS_LX_NOTIFY_UUID) &&
                descriptor.characteristic.uuid != UUID.fromString(HtcProtocol.NOTIFY_UUID)
            ) {
                log("Abaikan callback descriptor non-CCCD/notify: ${descriptor.uuid}")
                return
            }
            log("CCCD write done: status=$status characteristic=${shortUuid(descriptor.characteristic.uuid)}")
            if (status == BluetoothGatt.GATT_SUCCESS) {
                log("Subscription BLE aktif; mulai query read-only.")
                markReadyAndQuery()
            } else {
                log("Subscription CCCD gagal (status=$status); query dihentikan.")
                _state.update { it.copy(connected = false, status = "Subscription notifikasi gagal ($status)") }
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (gatt !== this@HtcBleManager.gatt) return
            pendingWrite?.complete(status)
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (gatt !== this@HtcBleManager.gatt) {
                log("Abaikan notifikasi dari koneksi GATT lama.")
                return
            }
            if (characteristic.uuid != notifyChar?.uuid) {
                log("Abaikan notifikasi characteristic tak terpilih: ${shortUuid(characteristic.uuid)}")
                return
            }
            val value = characteristic.value ?: return
            log("NOTIFY callback: ${shortUuid(characteristic.uuid)} len=${value.size}")
            handleIncoming(value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (gatt !== this@HtcBleManager.gatt) {
                log("Abaikan notifikasi dari koneksi GATT lama.")
                return
            }
            if (characteristic.uuid != notifyChar?.uuid) {
                log("Abaikan notifikasi characteristic tak terpilih: ${shortUuid(characteristic.uuid)}")
                return
            }
            log("NOTIFY callback: ${shortUuid(characteristic.uuid)} len=${value.size}")
            handleIncoming(value)
        }
    }

    private fun markReadyAndQuery() {
        _state.update { it.copy(connected = true, status = "Terhubung (${it.activeService})") }
        scope.launch {
            delay(150)
            refreshAll()
        }
    }

    private fun handleIncoming(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        log("RX: ${bytes.toHex()}")
        for (frame in frameReader.feed(bytes)) {
            handleFrame(frame)
        }
    }

    private fun handleFrame(frame: HtcProtocol.Frame) {
        when (frame.command) {
            HtcProtocol.CMD_BATTERY -> HtcProtocol.parseBattery(frame)?.let { b ->
                _state.update { it.copy(leftBattery = b.left, rightBattery = b.right, caseBattery = b.case) }
                log("Baterai: L=${b.left}% R=${b.right}% Case=${b.case}%")
            }
            HtcProtocol.CMD_GET_EQ -> HtcProtocol.parseEqPreset(frame)?.let { id ->
                _state.update { it.copy(eqPreset = id) }
                log("EQ preset = $id")
            }
            HtcProtocol.CMD_IS_SUPPORT_ANC -> HtcProtocol.parseAncSupport(frame)?.let { sup ->
                _state.update { it.copy(ancSupported = sup) }
                log("ANC supported = $sup")
            }
            HtcProtocol.CMD_GET_ANC -> HtcProtocol.parseAncState(frame)?.let { mode ->
                _state.update { it.copy(ancMode = mode) }
                log("ANC mode = $mode")
            }
            HtcProtocol.CMD_GET_VOLUME -> HtcProtocol.parseVolume(frame)?.let { vol ->
                _state.update { it.copy(volume = vol) }
                log("Volume = $vol")
            }
            HtcProtocol.CMD_GET_KEY_SETTING -> HtcProtocol.parseKeySettings(frame)?.let { map ->
                _state.update { it.copy(touchActions = map) }
                log("Touch settings diterima (${map.size} slot)")
            }
            HtcProtocol.CMD_GET_DOUYIN_MODE -> HtcProtocol.parseDouyinMode(frame)?.let { en ->
                _state.update { it.copy(douyinMode = en) }
                log("Mode Douyin/TikTok = $en")
            }
            HtcProtocol.CMD_GET_WALLPAPER_INFO -> HtcProtocol.parseWallpaperInfo(frame)?.let { info ->
                _state.update { it.copy(wallpaperScreen = info) }
                log("Layar casing: ${info.width}x${info.height} mtu=${info.mtu} rot=${info.rotationDegrees}°")
            }
            HtcProtocol.CMD_WALLPAPER_INFO -> {
                val ready = HtcProtocol.parseWallpaperInfoAck(frame) == true
                if (ready && wpActive) {
                    log("Casing siap menerima wallpaper, mengirim data...")
                    wallpaperJob?.cancel()
                    wallpaperJob = scope.launch { sendNextWallpaperPack() }
                } else if (wpActive) {
                    wpActive = false
                    _state.update { it.copy(wallpaperProgress = null, wallpaperStatus = "Casing menolak upload wallpaper") }
                }
            }
            HtcProtocol.CMD_WALLPAPER_BIG_PACK -> {
                val ack = HtcProtocol.parseWallpaperBigPackAck(frame)
                when {
                    ack == null -> {
                        wpActive = false
                        _state.update { it.copy(wallpaperProgress = null, wallpaperStatus = "ACK 0x1A tidak valid") }
                    }
                    ack.isContinue && wpActive -> {
                        wallpaperJob?.cancel()
                        wallpaperJob = scope.launch { sendNextWallpaperPack() }
                    }
                    ack.isComplete -> {
                        wpActive = false
                        _state.update { it.copy(wallpaperProgress = 100, wallpaperStatus = "Wallpaper berhasil diunggah") }
                        log("Upload wallpaper selesai!")
                    }
                    else -> {
                        wpActive = false
                        _state.update { it.copy(wallpaperProgress = null, wallpaperStatus = "Gagal (kode 0x${"%02X".format(ack.status)})") }
                    }
                }
            }
            HtcProtocol.CMD_SET_EQ -> if (HtcProtocol.parseAckOk(frame)) scope.launch { send(HtcProtocol.getEq()) }
            HtcProtocol.CMD_SET_KEY_SETTING -> if (HtcProtocol.parseAckOk(frame)) scope.launch { send(HtcProtocol.getKeySetting()) }
            HtcProtocol.CMD_SET_VOLUME -> if (HtcProtocol.parseAckOk(frame)) scope.launch { send(HtcProtocol.getVolume()) }
            HtcProtocol.CMD_SET_DOUYIN_MODE -> if (HtcProtocol.parseAckOk(frame)) scope.launch { send(HtcProtocol.getDouyinMode()) }
            HtcProtocol.CMD_SET_ANC -> if (HtcProtocol.parseAckOk(frame)) scope.launch { send(HtcProtocol.getAnc()) }
            else -> log("Frame CMD=0x${"%02X".format(frame.command)} DIR=0x${"%02X".format(frame.direction)} PAYLOAD=${frame.payload.toHex()}")
        }
    }

    /**
     * Serialize ATT writes until Android reports onCharacteristicWrite.
     * A successful writeCharacteristic() return only means the request was
     * queued by Android; it does not mean the peripheral accepted the write.
     */
    suspend fun send(bytes: ByteArray): Boolean = writeMutex.withLock {
        val g = gatt ?: return@withLock false
        val c = writeChar ?: return@withLock false
        val completion = CompletableDeferred<Int>()
        pendingWrite = completion
        val supportsWrite = (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
        val supportsWriteNoResponse = (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
        val writeType = when {
            // AuraIntelli calls writeCharacteristic() without overriding its
            // default type, so FF17 uses WRITE_TYPE_DEFAULT when it supports WRITE.
            supportsWrite -> BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            supportsWriteNoResponse -> BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            else -> {
                if (pendingWrite === completion) pendingWrite = null
                log("TX (REJECTED): ${bytes.toHex()} — characteristic tidak memiliki properti WRITE")
                return@withLock false
            }
        }
        val started = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, bytes, writeType) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            c.value = bytes
            c.writeType = writeType
            @Suppress("DEPRECATION")
            g.writeCharacteristic(c)
        }
        if (!started) {
            if (pendingWrite === completion) pendingWrite = null
            log("TX (REJECTED): ${bytes.toHex()} — Android tidak menerima antrean GATT")
            return@withLock false
        }

        val status = withTimeoutOrNull(4_000L) { completion.await() }
        if (pendingWrite === completion) pendingWrite = null
        when (status) {
            BluetoothGatt.GATT_SUCCESS -> {
                log("TX (OK): ${bytes.toHex()} callback=GATT_SUCCESS")
                true
            }
            null -> {
                log("TX (TIMEOUT): ${bytes.toHex()} — callback onCharacteristicWrite tidak diterima; koneksi GATT ditutup agar callback terlambat tidak salah mengonfirmasi transaksi berikutnya")
                if (gatt === g) {
                    writeChar = null
                    notifyChar = null
                    gatt = null
                    _state.update { it.copy(connected = false, status = "GATT timeout; sambungkan ulang perangkat") }
                    runCatching { g.disconnect(); g.close() }
                }
                false
            }
            else -> {
                log("TX (FAIL): ${bytes.toHex()} callbackStatus=$status")
                false
            }
        }
    }

    fun sendRawHex(hex: String) {
        val bytes = HtcProtocol.parseHex(hex)
        if (bytes == null) {
            log("Format HEX tidak valid: $hex")
            return
        }
        scope.launch { send(bytes) }
    }

    fun refreshAll() {
        scope.launch {
            send(HtcProtocol.getBattery()); delay(80)
            send(HtcProtocol.getDeviceStatus()); delay(80)
            send(HtcProtocol.getVolume()); delay(80)
            send(HtcProtocol.getEq()); delay(80)
            send(HtcProtocol.isSupportAnc()); delay(80)
            if (_state.value.ancSupported != false) {
                send(HtcProtocol.getAnc()); delay(80)
            }
            send(HtcProtocol.getKeySetting()); delay(80)
            send(HtcProtocol.getWallPaperInfo()); delay(80)
            send(HtcProtocol.getDouyinMode())
        }
    }

    fun setEqPreset(id: Int) {
        _state.update { it.copy(eqPreset = id) }
        scope.launch { send(HtcProtocol.setEqPreset(id)) }
    }

    fun setVolume(vol: Int) {
        val v = vol.coerceIn(0, 100)
        _state.update { it.copy(volume = v) }
        scope.launch { send(HtcProtocol.setVolume(v)) }
    }

    fun setRing(ring: Boolean) {
        _state.update { it.copy(ringing = ring) }
        scope.launch { send(HtcProtocol.searchDevice(ring)) }
    }

    fun setDouyinMode(enabled: Boolean) {
        _state.update { it.copy(douyinMode = enabled) }
        scope.launch { send(HtcProtocol.setDouyinMode(enabled)) }
    }

    fun setSleepMusic(enabled: Boolean) {
        _state.update { it.copy(sleepMusic = enabled) }
        scope.launch {
            send(if (enabled) HtcProtocol.enterSleepMusic() else HtcProtocol.exitSleepMusic())
        }
    }

    fun setAncMode(mode: Int) {
        _state.update { it.copy(ancMode = mode) }
        scope.launch { send(HtcProtocol.setAncMode(mode)) }
    }

    fun setTouchAction(ear: HtcProtocol.Ear, press: HtcProtocol.Press, action: HtcProtocol.TouchAction) {
        _state.update { it.copy(touchActions = it.touchActions + ((ear to press) to action)) }
        scope.launch { send(HtcProtocol.setKeySetting(ear, press, action)) }
    }

    fun renameDevice(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        _state.update { it.copy(deviceName = trimmed) }
        scope.launch { send(HtcProtocol.updateDeviceName(trimmed)) }
    }

    fun factoryReset() {
        scope.launch { send(HtcProtocol.resetFactory()) }
    }

    fun queryWallpaperInfo() {
        scope.launch { send(HtcProtocol.getWallPaperInfo()) }
    }

    fun uploadWallpaper(bitmap: Bitmap) {
        val info = _state.value.wallpaperScreen
        if (info == null) {
            _state.update { it.copy(wallpaperStatus = "Info layar belum terbaca. Tekan 'Cek Info Layar' dulu.") }
            return
        }
        scope.launch(Dispatchers.IO) {
            val scaled = Bitmap.createScaledBitmap(bitmap, info.width, info.height, true)
            val pixels = IntArray(info.width * info.height)
            scaled.getPixels(pixels, 0, info.width, 0, 0, info.width, info.height)
            val bmpBytes = HtcProtocol.encodeRgb565Bmp(pixels, info.width, info.height)
            val chunkPayload = info.smallChunkPayload
            val packs = HtcProtocol.wallpaperBigPacks(bmpBytes)
            val totalPackets = HtcProtocol.totalWallpaperSmallPackets(bmpBytes, chunkPayload)
            val checksum = HtcProtocol.calculateWallpaperChecksum(bmpBytes)

            wpBigPacks = packs
            wpTotalSize = bmpBytes.size
            wpNextPackIndex = 0
            wpPacketIndex = 1
            wpBytesSent = 0
            wpSmallChunkPayload = chunkPayload
            wpActive = true

            withContext(Dispatchers.Main) {
                _state.update { it.copy(wallpaperProgress = 0, wallpaperStatus = "Mengirim info wallpaper (${bmpBytes.size} byte)...") }
            }
            send(HtcProtocol.encodeWallpaperInfo(totalPackets, bmpBytes.size, checksum))
        }
    }

    private suspend fun sendNextWallpaperPack() {
        if (!wpActive || wpNextPackIndex >= wpBigPacks.size) return
        val pack = wpBigPacks[wpNextPackIndex++]
        val checksum = HtcProtocol.calculateWallpaperChecksum(pack)
        var offset = 0
        while (offset < pack.size && wpActive) {
            val end = (offset + wpSmallChunkPayload).coerceAtMost(pack.size)
            val chunk = pack.copyOfRange(offset, end)
            wpBytesSent += chunk.size
            val pct = ((wpBytesSent * 100L) / wpTotalSize.coerceAtLeast(1)).toInt().coerceIn(0, 99)
            send(HtcProtocol.encodeWallpaperData(wpPacketIndex++, wpBytesSent, pct, checksum, chunk))
            _state.update { it.copy(wallpaperProgress = pct, wallpaperStatus = "Mengunggah... $pct%") }
            offset = end
            delay(20)
        }
    }

    private fun shortUuid(uuid: UUID): String {
        val s = uuid.toString().lowercase()
        return if (s.startsWith("0000") && s.endsWith("-0000-1000-8000-00805f9b34fb")) {
            s.substring(4, 8)
        } else {
            s
        }
    }

    private fun propsString(props: Int): String = buildList {
        if ((props and BluetoothGattCharacteristic.PROPERTY_READ) != 0) add("R")
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) add("W")
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) add("WNR")
        if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) add("N")
        if ((props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) add("I")
    }.joinToString(",")
}
