package app.riynkk.rymbuds.android

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import app.riynkk.rymbuds.core.BasicBuds
import app.riynkk.rymbuds.core.catalog.Catalog
import app.riynkk.rymbuds.core.catalog.Family
import app.riynkk.rymbuds.core.catalog.Support
import app.riynkk.rymbuds.core.htc.HtcNe40Buds
import app.riynkk.rymbuds.core.htc.HtcNe40Protocol
import app.riynkk.rymbuds.core.huawei.HuaweiBuds
import app.riynkk.rymbuds.core.link.Connection
import app.riynkk.rymbuds.core.link.Device
import app.riynkk.rymbuds.core.link.LinkException
import app.riynkk.rymbuds.core.model.Buds
import app.riynkk.rymbuds.core.soundcore.A3947
import app.riynkk.rymbuds.core.soundcore.SoundcoreBuds
import app.riynkk.rymbuds.ui.Platform
import app.riynkk.rymbuds.core.hex2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

/** Bluetooth on Android: the paired audio devices, and a socket to the earbuds' control service. */
private const val TAG = "Rymbuds"
private const val SOUNDCORE_PREFIX = "0cf12d31-fac3-4553-bd80-d6832e7"

@SuppressLint("MissingPermission")
class AndroidPlatform(
    private val context: Context,
    private val askMic: ((Boolean) -> Unit) -> Unit = { it(false) },
) : Platform {
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    override suspend fun paired(): List<Device> = runCatching {
        adapter?.bondedDevices.orEmpty()
            .filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO || Catalog.model(it.toDevice()).support != Support.Basic }
            .map { it.toDevice() }
    }.getOrDefault(emptyList())

    override suspend fun peek(device: Device): Pair<Boolean, Int?> {
        val bt = adapter?.getRemoteDevice(device.address) ?: return false to null
        return bt.connectedNow() to bt.batteryNow()
    }

    override fun open(device: Device, scope: CoroutineScope): Buds {
        val bt = adapter!!.getRemoteDevice(device.address)
        val model = Catalog.model(device)
        val buds = when (model.family) {
            Family.Soundcore -> model.soundcore?.let { soundcore ->
                app.riynkk.rymbuds.core.soundcore.generic.GenericSoundcoreBuds(
                    device.name.trim().removePrefix("soundcore").removePrefix("Soundcore").trim().ifEmpty { soundcore.name },
                    soundcore, scope, { soundcoreSocket(bt, soundcore.service) }, { note(it) },
                ).also { it.start() }
            } ?: SoundcoreBuds(device.name.removePrefix("soundcore ").trim(), scope, { socket(bt) }, { note(it) }).also { it.start() }
            Family.HtcNe40 -> HtcNe40Buds(
                device.name,
                scope,
                { bleGatt(bt, HtcNe40Protocol.SERVICE_UUID, HtcNe40Protocol.WRITE_UUID, HtcNe40Protocol.NOTIFY_UUID) { note(it) } },
                { bt.connectedNow() to bt.batteryNow() },
                { note(it) },
                onCustomEq = { gainsDb -> applyPhoneEqualizer(gainsDb) },
            ).also { it.start() }
            Family.Huawei -> HuaweiBuds(
                device.name, scope,
                // The serial-port service first; where it lands on the wrong channel, the usual ones by number.
                listOf({ serial(bt, null) }, { serial(bt, 1) }, { serial(bt, 16) }),
                { note(it) },
            ).also { it.start() }
            Family.Jieli -> app.riynkk.rymbuds.core.jieli.JieliBuds(device.name, scope, { serial(bt, null) }, { note(it) }).also { it.start() }
            Family.Samsung -> app.riynkk.rymbuds.core.samsung.SamsungModel.of(device.name)!!.let { model ->
                app.riynkk.rymbuds.core.samsung.SamsungBuds(device.name, model, scope, { socket(bt, model.service) }, { note(it) }).also { it.start() }
            }
            Family.Nothing -> app.riynkk.rymbuds.core.nothing.NothingBuds(device.name, scope, { socket(bt, app.riynkk.rymbuds.core.nothing.NothingBuds.SERVICE) }, { note(it) }).also { it.start() }
            Family.Melody -> app.riynkk.rymbuds.core.oneplus.MelodyBuds(
                device.name, scope,
                // HeyMelody's own channel, then the plain serial port some realme earbuds use.
                listOf({ socket(bt, app.riynkk.rymbuds.core.oneplus.Melody.SERVICE) }, { serial(bt, null) }),
                { note(it) },
            ).also { it.start() }
            Family.Basic -> BasicBuds(device.name, scope) { bt.connectedNow() to bt.batteryNow() }.also {
                it.start()
                if (device.name.contains("VIVAN Infinity GT2s", ignoreCase = true)) {
                    probeBasicSpp(device, bt, scope)
                }
            }
            Family.Sony -> app.riynkk.rymbuds.core.sony.SonyBuds(
                device.name, scope,
                listOf({ service(bt, app.riynkk.rymbuds.core.sony.Sony.SERVICE_V2) }, { service(bt, app.riynkk.rymbuds.core.sony.Sony.SERVICE_V1) }),
                { note(it) },
            ).also { it.start() }
            Family.None -> unknown(device, bt, scope)
        }
        return buds
    }

    /** The pair the app itself is showing: the widget and tile use its link, and the widget follows its state. */
    fun watchForWidget(buds: Buds, scope: CoroutineScope) {
        Remote.live = buds
        // Saving the snapshot and redrawing the widget are calls to the system, kept off the screen's thread.
        scope.launch(kotlinx.coroutines.Dispatchers.Default) {
            buds.state.collect { state ->
                if (state.isReady) {
                    Remote.remember(state)
                    BudsWidget.refresh(context)
                }
            }
        }
    }

    override fun bluetoothOn(): Boolean = adapter?.isEnabled == true

    override val hasBluetoothSettings: Boolean = true

    override val canFind: Boolean = true

    private var tone: android.media.AudioTrack? = null
    private var volumeBefore = -1
    private val audio get() = context.getSystemService(android.media.AudioManager::class.java)

    /** Plays the find sound as media, so it goes to the earbuds, louder while it plays and back after. */
    override val overApps: app.riynkk.rymbuds.ui.OverApps = object : app.riynkk.rymbuds.ui.OverApps {
        override fun allowed() = ConnectPopup.allowed(context)
        override fun ask() {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + context.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    override fun findSound(left: Boolean, right: Boolean) {
        if (!left && !right) {
            stopSound()
            steadyVolume(false)
            return
        }
        setVolume(0.85)
        playSound(app.riynkk.rymbuds.core.FindTone.samples(left, right), loop = true)
    }

    override fun playSound(samples: ShortArray, loop: Boolean) {
        stopSound()
        val track = android.media.AudioTrack.Builder()
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                android.media.AudioFormat.Builder()
                    .setSampleRate(app.riynkk.rymbuds.core.FindTone.RATE)
                    .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setTransferMode(android.media.AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        track.write(samples, 0, samples.size)
        if (loop) track.setLoopPoints(0, samples.size / 2, -1)
        track.play()
        tone = track
    }

    override fun stopSound() {
        tone?.let {
            runCatching { it.stop() }
            it.release()
        }
        tone = null
    }

    override fun notify(title: String, text: String) = BatteryJob.notifyLow(context, text)

    override fun watchBatteryInBackground() = BatteryJob.schedule(context)

    override fun rulesChanged() = Automations.plan(context)

    override fun askMicrophone(done: (Boolean) -> Unit) {
        if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) done(true)
        else askMic(done)
    }

    override fun listenToRoom(onLevel: (Double) -> Unit): (() -> Unit)? {
        if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        val rate = 16_000
        val size = maxOf(android.media.AudioRecord.getMinBufferSize(rate, android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT), rate / 5 * 2)
        // Voice recognition: the microphone's sound before the phone smooths it for calls.
        val record = runCatching {
            @Suppress("MissingPermission")
            android.media.AudioRecord(android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT, size)
        }.getOrNull()?.takeIf { it.state == android.media.AudioRecord.STATE_INITIALIZED } ?: return null
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val going = java.util.concurrent.atomic.AtomicBoolean(true)
        val worker = Thread({
            val noise = app.riynkk.rymbuds.core.earprint.RoomNoise()
            val chunk = ShortArray(rate / 10)
            runCatching { record.startRecording() }
            while (going.get()) {
                val got = record.read(chunk, 0, chunk.size)
                if (got > 0) {
                    val level = noise.level(chunk, got, rate)
                    main.post { if (going.get()) onLevel(level) }
                }
            }
            runCatching { record.stop() }
            record.release()
        }, "rymbuds-room")
        worker.start()
        return { going.set(false) }
    }

    override fun steadyVolume(on: Boolean) {
        // Full volume for the hearing check, as the beeps are made quiet on purpose; back to before afterwards.
        if (on) setVolume(1.0) else if (volumeBefore >= 0) {
            audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, volumeBefore, 0)
            volumeBefore = -1
        }
    }

    private fun setVolume(part: Double) {
        if (volumeBefore < 0) volumeBefore = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, (max * part).toInt(), 0)
    }

    override fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, "Share your sound").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun bluetoothSettings() {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Earbuds the app doesn't know by name. Many budget pairs (boAt, Noise, QCY, Ultima…) use a JieLi chip: if these
     * have a serial port, try JieLi's login once and remember the answer; otherwise, the basics the phone knows.
     */
    private fun unknown(device: Device, bt: BluetoothDevice, scope: CoroutineScope): Buds {
        val basic = { BasicBuds(device.name, scope) { bt.connectedNow() to bt.batteryNow() }.also { it.start() } }
        val key = "jieli_" + device.address
        val known = triedStore.getBooleanOrNull(key)
        val announcedServices = bt.uuids.orEmpty()
            .map { it.uuid.toString().lowercase() }
            .distinct()
            .sorted()
        val hasSerial = announcedServices.any { it.equals(app.riynkk.rymbuds.core.huawei.HuaweiBuds.SERIAL, true) }
        note("Unknown Bluetooth device '${device.name}': cached services=${announcedServices.ifEmpty { listOf("none") }.joinToString()}, SPP(00001101)=$hasSerial")
        return when {
            known == false || !hasSerial -> basic()
            known == true -> app.riynkk.rymbuds.core.jieli.JieliBuds(device.name, scope, { serial(bt, null) }, { note(it) }).also { it.start() }
            else -> app.riynkk.rymbuds.core.TryingBuds(
                scope,
                { verdict -> app.riynkk.rymbuds.core.jieli.JieliBuds(device.name, scope, { serial(bt, null) }, { note(it) }, verdict).also { it.start() } },
                basic,
                { works -> triedStore.putBoolean(key, works) },
            )
        }
    }

    /**
     * Passive read-only SPP diagnostic probe for devices on Family.Basic (such as VIVAN Infinity GT2s).
     * Logs cached services, system battery readout, and any bytes sent automatically on RFCOMM connect.
     */
    private fun probeBasicSpp(device: Device, bt: BluetoothDevice, scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            val services = bt.uuids.orEmpty()
                .map { it.uuid.toString().lowercase() }
                .distinct()
                .sorted()
            val hasSpp = services.any { it.equals(HuaweiBuds.SERIAL, true) }
            val sysBat = runCatching { bt.batteryNow() }.getOrNull()
            note("${device.name} probe: connected=${bt.connectedNow()}, sysBattery=${sysBat ?: "null"}, SPP(00001101)=$hasSpp, services=${services.ifEmpty { listOf("none") }.joinToString()}")
            if (!hasSpp) return@launch

            val socket = runCatching {
                bt.createRfcommSocketToServiceRecord(UUID.fromString(HuaweiBuds.SERIAL))
            }.getOrElse { e ->
                note("GT2s SPP probe create failed: ${e.message}")
                return@launch
            }
            try {
                socket.connect()
                val input = socket.inputStream
                val output = socket.outputStream
                val buf = ByteArray(256)

                fun drain(waitMs: Long): ByteArray {
                    val deadline = System.currentTimeMillis() + waitMs
                    val out = mutableListOf<Byte>()
                    while (System.currentTimeMillis() < deadline && out.size < 128) {
                        val avail = runCatching { input.available() }.getOrDefault(0)
                        if (avail > 0) {
                            val n = runCatching { input.read(buf, 0, minOf(avail, buf.size)) }.getOrDefault(-1)
                            if (n <= 0) break
                            for (i in 0 until n) out.add(buf[i])
                        } else {
                            Thread.sleep(40L)
                        }
                    }
                    return out.toByteArray()
                }

                fun logRx(tag: String, rx: ByteArray) {
                    if (rx.isEmpty()) {
                        note("GT2s SPP [$tag]: no reply")
                        return
                    }
                    val hex = rx.joinToString(" ") { it.hex2() }
                    val ascii = rx.map { b -> val c = b.toInt() and 0xFF; if (c in 32..126) c.toChar() else '.' }.joinToString("")
                    note("GT2s SPP [$tag] RX (${rx.size}B): $hex | \"$ascii\"")
                }

                note("GT2s SPP probe: RFCOMM connected; running passive + read-only active probes")
                logRx("passive", drain(800L))

                val probes: List<Pair<String, ByteArray>> = listOf(
                    "bluetrum-8888-bat" to byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x01, 0x01, 0x00),
                    "bluetrum-8888-status" to byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0E, 0x01, 0x00),
                    "jieli-rcsp-info" to byteArrayOf(
                        0xFE.toByte(), 0xDC.toByte(), 0xBA.toByte(), 0xC0.toByte(),
                        0x03, 0x00, 0x03, 0x01,
                        0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xEF.toByte(),
                    ),
                    "soundcore-info" to byteArrayOf(0x08, 0xEE.toByte(), 0x00, 0x00, 0x00, 0x01, 0x01, 0x0A, 0x00, 0x02),
                    "bes-aa55-bat" to byteArrayOf(0xAA.toByte(), 0x55, 0x00, 0x01, 0x00),
                    "at-ping" to "AT\r\n".encodeToByteArray(),
                    "at-batt" to "AT+BATT?\r\n".encodeToByteArray(),
                )

                for ((tag, payload) in probes) {
                    val txOk = runCatching {
                        output.write(payload)
                        output.flush()
                    }.onFailure { e ->
                        note("GT2s SPP [$tag] TX failed: ${e.message}")
                    }.isSuccess
                    if (!txOk) break
                    logRx(tag, drain(700L))
                }
                note("GT2s SPP probe done")
            } catch (e: IOException) {
                note("GT2s SPP probe connect/read failed: ${e.message}")
            } finally {
                runCatching { socket.close() }
            }
        }
    }

    private var phoneEq: android.media.audiofx.Equalizer? = null
    private var phoneDp: android.media.audiofx.DynamicsProcessing? = null
    private val phoneEqCutoffs = floatArrayOf(45f, 90f, 180f, 355f, 710f, 1400f, 2800f, 5600f, 11200f, 20000f)

    /**
     * Applies a 10-band custom/EarPrint curve via Android's DynamicsProcessing (API 28+)
     * with fallback to legacy Equalizer for earbuds (like HTC NE40) whose BLE protocol
     * only exposes fixed hardware presets.
     */
    private fun applyPhoneEqualizer(gainsDb: List<Double>?) {
        if (gainsDb == null) {
            runCatching {
                phoneDp?.enabled = false
                phoneDp?.release()
            }
            phoneDp = null
            runCatching {
                phoneEq?.enabled = false
                phoneEq?.release()
            }
            phoneEq = null
            return
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val dpResult = runCatching {
                val dp = phoneDp ?: android.media.audiofx.DynamicsProcessing(
                    0,
                    0,
                    android.media.audiofx.DynamicsProcessing.Config.Builder(
                        android.media.audiofx.DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        1,
                        false, 0,
                        false, 0,
                        true, phoneEqCutoffs.size,
                        false,
                    ).build(),
                ).also { phoneDp = it }

                for (b in phoneEqCutoffs.indices) {
                    val srcIdx = if (gainsDb.size == 1) 0 else ((b.toDouble() / maxOf(1, phoneEqCutoffs.size - 1)) * (gainsDb.size - 1)).toInt()
                    val gain = gainsDb[srcIdx].toFloat().coerceIn(-12f, 12f)
                    dp.setPostEqBandAllChannelsTo(
                        b,
                        android.media.audiofx.DynamicsProcessing.EqBand(true, phoneEqCutoffs[b], gain),
                    )
                }
                dp.enabled = true
                note("Phone EQ active via DynamicsProcessing (${phoneEqCutoffs.size} bands)")
            }
            if (dpResult.isSuccess) return
            note("Phone DynamicsProcessing unavailable: ${dpResult.exceptionOrNull()?.message}")
            runCatching { phoneDp?.release() }
            phoneDp = null
        }

        runCatching {
            val eq = phoneEq ?: android.media.audiofx.Equalizer(0, 0).also { phoneEq = it }
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            for (b in 0 until bands) {
                val srcIdx = if (gainsDb.size == 1) 0 else ((b.toDouble() / maxOf(1, bands - 1)) * (gainsDb.size - 1)).toInt()
                val targetMb = (gainsDb[srcIdx] * 100.0).toInt().coerceIn(minMb, maxMb)
                eq.setBandLevel(b.toShort(), targetMb.toShort())
            }
            eq.enabled = true
            note("Phone EQ active via Equalizer ($bands bands)")
        }.onFailure { e ->
            note("Phone EQ error: ${e.message}")
        }
    }

    private val bleAddressCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val triedStore by lazy { com.russhwolf.settings.Settings() }

    /** A link to the service with [uuid]. */
    private fun service(bt: BluetoothDevice, uuid: String): Connection {
        val socket = bt.createRfcommSocketToServiceRecord(UUID.fromString(uuid))
        try {
            socket.connect()
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw LinkException("Couldn't reach the earbuds: ${e.message}", busy = false)
        }
        return SocketConnection(socket)
    }


    /**
     * A BLE GATT control link (used by HTC NE40 service 0xDF97: write 0xDF98, notify 0xDF99).
     * Enables CCCD 0x2902 notifications on [notifyUuid] and streams incoming bytes into [Connection.read].
     */
    /**
     * Dual-mode earbuds like HTC NE40 advertise BLE control (0xFDB3 / 0xDF97) under a different
     * MAC address than their bonded Classic BR/EDR audio device. Scans briefly for a matching
     * BLE advertiser and caches its address; falls back to [classicDevice] if scanning isn't permitted.
     */
    private fun resolveBleDevice(
        classicDevice: BluetoothDevice,
        advServiceUuid: String,
        log: (String) -> Unit,
    ): BluetoothDevice {
        val btAdapter = adapter ?: return classicDevice
        val targetName = classicDevice.name?.trim().orEmpty()
        val shortToken = targetName.substringAfterLast(' ').takeIf { it.length >= 3 }

        fun matchesName(candidate: String): Boolean {
            if (candidate.isEmpty()) return false
            if (targetName.isNotEmpty() && candidate.equals(targetName, ignoreCase = true)) return true
            if (targetName.isNotEmpty() && candidate.contains(targetName, ignoreCase = true)) return true
            if (shortToken != null && candidate.contains(shortToken, ignoreCase = true)) return true
            return false
        }

        bleAddressCache[classicDevice.address]?.let { cached ->
            log("BLE using cached address=$cached for ${classicDevice.address}")
            return runCatching { btAdapter.getRemoteDevice(cached) }.getOrDefault(classicDevice)
        }

        // Check already-connected GATT devices first (a connected earbud may stop advertising).
        val manager = context.getSystemService(android.content.Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        val gattConnected = runCatching { manager?.getConnectedDevices(android.bluetooth.BluetoothProfile.GATT) }.getOrNull().orEmpty()
        gattConnected.firstOrNull { matchesName(it.name.orEmpty().trim()) || it.address == classicDevice.address }?.let { dev ->
            log("BLE reusing connected GATT device: addr=${dev.address} name=${dev.name}")
            if (dev.address != classicDevice.address) bleAddressCache[classicDevice.address] = dev.address
            return dev
        }

        val scanner = btAdapter.bluetoothLeScanner ?: run {
            log("BLE scanner unavailable; using classic addr=${classicDevice.address}")
            return classicDevice
        }
        val hasScan = android.os.Build.VERSION.SDK_INT < 31 ||
            context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasScan) {
            log("BLE BLUETOOTH_SCAN permission not granted; using classic addr=${classicDevice.address}")
            return classicDevice
        }

        val exactMatch = java.util.concurrent.atomic.AtomicReference<BluetoothDevice?>(null)
        val uuidOnlyMatch = java.util.concurrent.atomic.AtomicReference<BluetoothDevice?>(null)
        val mfgMatch = java.util.concurrent.atomic.AtomicReference<BluetoothDevice?>(null)
        val nameOnlyMatch = java.util.concurrent.atomic.AtomicReference<BluetoothDevice?>(null)
        val latch = java.util.concurrent.CountDownLatch(1)
        val totalPackets = java.util.concurrent.atomic.AtomicInteger(0)
        val namedPackets = java.util.concurrent.atomic.AtomicInteger(0)
        val loggedSamples = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val advParcel = android.os.ParcelUuid.fromString(advServiceUuid)
        val svcParcel = android.os.ParcelUuid.fromString(HtcNe40Protocol.SERVICE_UUID)
        val bluetrumMfgId = 0x0642

        val scanCb = object : android.bluetooth.le.ScanCallback() {
            override fun onScanResult(callbackType: Int, result: android.bluetooth.le.ScanResult) {
                val dev = result.device ?: return
                totalPackets.incrementAndGet()
                val rec = result.scanRecord
                val name = (rec?.deviceName ?: dev.name).orEmpty().trim()
                if (name.isNotEmpty()) namedPackets.incrementAndGet()

                val hasUuid = (rec?.serviceUuids?.any { it == advParcel || it == svcParcel } == true) ||
                    (rec?.serviceData?.keys?.any { it == advParcel || it == svcParcel } == true)
                val hasBluetrumMfg = rec?.getManufacturerSpecificData(bluetrumMfgId) != null
                val nameMatch = matchesName(name)

                if (hasUuid && nameMatch) {
                    log("BLE scan matched: addr=${dev.address} name=$name rssi=${result.rssi} (UUID+name)")
                    exactMatch.set(dev)
                    latch.countDown()
                } else if (hasUuid && uuidOnlyMatch.get() == null) {
                    log("BLE scan UUID match: addr=${dev.address} name='$name' rssi=${result.rssi}")
                    uuidOnlyMatch.set(dev)
                } else if (hasBluetrumMfg && mfgMatch.get() == null) {
                    log("BLE scan Bluetrum 0x0642 match: addr=${dev.address} name='$name' rssi=${result.rssi}")
                    mfgMatch.set(dev)
                } else if (nameMatch && nameOnlyMatch.get() == null) {
                    log("BLE scan name match: addr=${dev.address} name='$name' rssi=${result.rssi}")
                    nameOnlyMatch.set(dev)
                    latch.countDown()
                } else if ((name.isNotEmpty() || hasBluetrumMfg) && loggedSamples.size < 6 && loggedSamples.add(dev.address)) {
                    val uuids = rec?.serviceUuids?.joinToString { it.uuid.toString().substring(4, 8) }.orEmpty()
                    log("BLE seen: addr=${dev.address} name='$name' rssi=${result.rssi} uuids=[$uuids]")
                }
            }

            override fun onScanFailed(errorCode: Int) {
                log("BLE scan failed: errorCode=$errorCode")
                latch.countDown()
            }
        }

        val settings = android.bluetooth.le.ScanSettings.Builder()
            .setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        log("BLE scanning up to 6s for '$targetName' / $advServiceUuid ...")
        val started = runCatching { scanner.startScan(null, settings, scanCb) }.isSuccess
        if (!started) {
            log("BLE startScan failed; using classic addr=${classicDevice.address}")
            return classicDevice
        }
        try {
            latch.await(6, java.util.concurrent.TimeUnit.SECONDS)
        } finally {
            runCatching { scanner.stopScan(scanCb) }
        }
        val match = exactMatch.get() ?: nameOnlyMatch.get() ?: uuidOnlyMatch.get() ?: mfgMatch.get()
        if (match != null) {
            bleAddressCache[classicDevice.address] = match.address
            return match
        }
        log("BLE scan found no match (packets=${totalPackets.get()}, named=${namedPackets.get()}); falling back to classic addr=${classicDevice.address}")
        return classicDevice
    }

    private fun bleGatt(
        bt: BluetoothDevice,
        serviceUuid: String,
        writeUuid: String,
        notifyUuid: String,
        log: (String) -> Unit = {},
    ): Connection {
        val ready = java.util.concurrent.CountDownLatch(1)
        val queue = java.util.concurrent.LinkedBlockingQueue<ByteArray>()
        val closed = java.util.concurrent.atomic.AtomicBoolean(false)
        val stage = java.util.concurrent.atomic.AtomicReference("connectGatt")
        val error = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val gattRef = java.util.concurrent.atomic.AtomicReference<android.bluetooth.BluetoothGatt?>(null)
        val writeChar = java.util.concurrent.atomic.AtomicReference<android.bluetooth.BluetoothGattCharacteristic?>(null)

        val callback = object : android.bluetooth.BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: android.bluetooth.BluetoothGatt, status: Int, newState: Int) {
                log("BLE state: status=$status newState=$newState addr=${gatt.device.address}")
                if (newState == android.bluetooth.BluetoothProfile.STATE_CONNECTED && status == android.bluetooth.BluetoothGatt.GATT_SUCCESS) {
                    stage.set("discoverServices")
                    val started = gatt.discoverServices()
                    log("BLE discoverServices started=$started")
                    if (!started) {
                        error.set("BLE discoverServices() returned false")
                        ready.countDown()
                    }
                } else if (newState == android.bluetooth.BluetoothProfile.STATE_DISCONNECTED) {
                    closed.set(true)
                    if (ready.count > 0) {
                        error.set("BLE disconnected at ${stage.get()} (status=$status)")
                        ready.countDown()
                    }
                    queue.offer(ByteArray(0))
                }
            }

            override fun onServicesDiscovered(gatt: android.bluetooth.BluetoothGatt, status: Int) {
                val found = gatt.services.joinToString { it.uuid.toString().substring(4, 8) }
                log("BLE services discovered: status=$status [$found]")
                if (status != android.bluetooth.BluetoothGatt.GATT_SUCCESS) {
                    error.set("BLE service discovery failed (status=$status)")
                    ready.countDown()
                    return
                }
                val svc = gatt.getService(UUID.fromString(serviceUuid))
                val wc = svc?.getCharacteristic(UUID.fromString(writeUuid))
                val nc = svc?.getCharacteristic(UUID.fromString(notifyUuid))
                if (svc == null || wc == null || nc == null) {
                    error.set("BLE service $serviceUuid missing (found: $found)")
                    ready.countDown()
                    return
                }
                writeChar.set(wc)
                gatt.setCharacteristicNotification(nc, true)
                val cccd = nc.getDescriptor(UUID.fromString(HtcNe40Protocol.CCCD_UUID))
                if (cccd != null) {
                    stage.set("writeDescriptor(CCCD)")
                    val ok = if (android.os.Build.VERSION.SDK_INT >= 33) {
                        gatt.writeDescriptor(cccd, android.bluetooth.BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == android.bluetooth.BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = android.bluetooth.BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(cccd)
                    }
                    log("BLE CCCD write started=$ok")
                    if (!ok) {
                        error.set("BLE CCCD write failed to start")
                        ready.countDown()
                    }
                } else {
                    log("BLE no CCCD descriptor; proceeding")
                    ready.countDown()
                }
            }

            override fun onDescriptorWrite(gatt: android.bluetooth.BluetoothGatt, descriptor: android.bluetooth.BluetoothGattDescriptor, status: Int) {
                log("BLE CCCD write done: status=$status")
                if (status != android.bluetooth.BluetoothGatt.GATT_SUCCESS) {
                    error.set("BLE notification subscribe failed (status=$status)")
                }
                ready.countDown()
            }

            @Suppress("DEPRECATION")
            override fun onCharacteristicChanged(gatt: android.bluetooth.BluetoothGatt, characteristic: android.bluetooth.BluetoothGattCharacteristic) {
                val value = characteristic.value ?: return
                if (value.isNotEmpty()) queue.offer(value.copyOf())
            }

            override fun onCharacteristicChanged(
                gatt: android.bluetooth.BluetoothGatt,
                characteristic: android.bluetooth.BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                if (value.isNotEmpty()) queue.offer(value.copyOf())
            }
        }

        val target = resolveBleDevice(bt, HtcNe40Protocol.ADV_SERVICE_UUID, log)
        log("BLE connectGatt addr=${target.address} (classic=${bt.address}, type=${target.type}) name=${bt.name}")
        val opened = target.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            ?: throw LinkException("Couldn't open BLE GATT to ${bt.address}", busy = false)
        gattRef.set(opened)

        val timeoutSec = if (target.address == bt.address) 8L else 15L
        val ok = ready.await(timeoutSec, java.util.concurrent.TimeUnit.SECONDS)
        if (!ok || error.get() != null) {
            runCatching { gattRef.get()?.disconnect(); gattRef.get()?.close() }
            throw LinkException(error.get() ?: "BLE GATT handshake timed out at stage=${stage.get()}", busy = false)
        }

        return object : Connection {
            private var leftover: ByteArray? = null
            private var leftoverPos = 0

            override fun read(into: ByteArray): Int {
                while (true) {
                    val cur = leftover
                    if (cur != null && leftoverPos < cur.size) {
                        val n = minOf(into.size, cur.size - leftoverPos)
                        cur.copyInto(into, 0, leftoverPos, leftoverPos + n)
                        leftoverPos += n
                        if (leftoverPos >= cur.size) {
                            leftover = null
                            leftoverPos = 0
                        }
                        return n
                    }
                    if (closed.get() && queue.isEmpty()) return -1
                    val next = try {
                        queue.take()
                    } catch (_: InterruptedException) {
                        return -1
                    }
                    if (next.isEmpty() && closed.get()) return -1
                    leftover = next
                    leftoverPos = 0
                }
            }

            override fun write(bytes: ByteArray) {
                val g = gattRef.get() ?: throw LinkException("BLE GATT closed")
                val c = writeChar.get() ?: throw LinkException("BLE write characteristic missing")
                val type = if ((c.properties and android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                    android.bluetooth.BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                } else {
                    android.bluetooth.BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                }
                val started = if (android.os.Build.VERSION.SDK_INT >= 33) {
                    g.writeCharacteristic(c, bytes, type) == android.bluetooth.BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    c.value = bytes
                    c.writeType = type
                    @Suppress("DEPRECATION")
                    g.writeCharacteristic(c)
                }
                if (!started) throw LinkException("BLE write failed")
            }

            override fun close() {
                if (closed.compareAndSet(false, true)) {
                    queue.offer(ByteArray(0))
                    runCatching { gattRef.get()?.disconnect(); gattRef.get()?.close() }
                }
            }
        }
    }

    /** A serial-port link: by its service, or straight to a channel number where [channel] is given. */
    private fun serial(bt: BluetoothDevice, channel: Int?): Connection {
        val socket = if (channel == null) bt.createRfcommSocketToServiceRecord(UUID.fromString(app.riynkk.rymbuds.core.huawei.HuaweiBuds.SERIAL))
        else bt.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(bt, channel) as android.bluetooth.BluetoothSocket
        try {
            socket.connect()
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw LinkException("Couldn't reach the earbuds: ${e.message}", busy = false)
        }
        return object : Connection {
            override fun read(into: ByteArray): Int = try { socket.inputStream.read(into) } catch (e: IOException) { -1 }
            override fun write(bytes: ByteArray) { socket.outputStream.write(bytes); socket.outputStream.flush() }
            override fun close() { runCatching { socket.close() } }
        }
    }

    /**
     * A Soundcore model's control channel: its own service first, then, as OpenSCQ30 does, any Soundcore service the
     * earbuds announce, then the plain serial port.
     */
    private fun soundcoreSocket(bt: BluetoothDevice, service: String): Connection {
        val announced = bt.uuids.orEmpty().map { it.uuid.toString().lowercase() }.filter { it.startsWith(SOUNDCORE_PREFIX) }
        val tries = (listOf(service.lowercase()) + announced + app.riynkk.rymbuds.core.soundcore.generic.SoundcoreModel.SERIAL_PORT).distinct()
        var first: LinkException? = null
        for (uuid in tries) {
            try {
                return socket(bt, uuid)
            } catch (e: LinkException) {
                // The model's own service says best why it failed (most often another app holding it).
                if (first == null) first = e
            }
        }
        throw first ?: LinkException("Couldn't reach the earbuds")
    }

    /** The earbuds' control channel, by its service. */
    private fun socket(bt: BluetoothDevice, service: String = A3947.SERVICE): Connection {
        val socket = bt.createRfcommSocketToServiceRecord(UUID.fromString(service))
        try {
            socket.connect()
        } catch (e: IOException) {
            Log.w(TAG, "control channel: ${e.message}")
            runCatching { socket.close() }
            // Connected for sound but the control channel refused: another app on this phone, most often the brand's
            // own one, holds it, as only one may at a time.
            throw LinkException("Couldn't reach the earbuds: ${e.message}", busy = bt.connectedNow() || e.message?.contains("busy", true) == true)
        }
        return SocketConnection(socket)
    }

    private class SocketConnection(private val socket: BluetoothSocket) : Connection {
        private val input = socket.inputStream
        private val output = socket.outputStream

        override fun read(into: ByteArray): Int = try {
            input.read(into)
        } catch (_: IOException) {
            -1
        }

        override fun write(bytes: ByteArray) {
            try {
                output.write(bytes)
                output.flush()
            } catch (e: IOException) {
                throw LinkException("The earbuds stopped listening")
            }
        }

        override fun close() {
            runCatching { socket.close() }
        }
    }

    private fun BluetoothDevice.toDevice() = Device(name ?: address, address, connectedNow())

    /** Android knows whether a device is connected and its battery but only says so through calls it hides. */
    private fun BluetoothDevice.connectedNow(): Boolean =
        runCatching { javaClass.getMethod("isConnected").invoke(this) as Boolean }.getOrDefault(false)

    private fun BluetoothDevice.batteryNow(): Int? =
        runCatching { (javaClass.getMethod("getBatteryLevel").invoke(this) as Int).takeIf { it in 0..100 } }.getOrNull()
}

/** A line for the system log and for the app's own "Report a problem" log. */
private fun note(line: String) {
    Log.i(TAG, line)
    app.riynkk.rymbuds.core.Logbook.add(line)
}
