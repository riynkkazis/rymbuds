package app.riynkk.rymbuds.core.htc

import app.riynkk.rymbuds.core.hex2
import app.riynkk.rymbuds.core.link.Connection
import app.riynkk.rymbuds.core.model.Battery
import app.riynkk.rymbuds.core.model.Buds
import app.riynkk.rymbuds.core.model.BudsState
import app.riynkk.rymbuds.core.model.Change
import app.riynkk.rymbuds.core.model.EarPrintState
import app.riynkk.rymbuds.core.model.Equalizer
import app.riynkk.rymbuds.core.model.HtcNe40Extras
import app.riynkk.rymbuds.core.model.Link
import app.riynkk.rymbuds.core.model.TouchControls
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * HTC NE40 BLE GATT driver targeting service 0xDF97 (write 0xDF98, notify 0xDF99).
 *
 * Exposes live L/R/Case battery, EQ presets, Left/Right touch gestures (single/double/triple),
 * and device ring/search control over the verified 0x88 0x88 BLE protocol.
 */
class HtcNe40Buds(
    private val name: String,
    private val scope: CoroutineScope,
    private val open: suspend () -> Connection,
    private val look: suspend () -> Pair<Boolean, Int?>,
    private val log: (String) -> Unit = {},
    private val onCustomEq: ((List<Double>?) -> Unit)? = null,
) : Buds {
    private val flow = MutableStateFlow(BudsState(name, name, Link.Connecting, canRing = true, htcNe40 = HtcNe40Extras()))
    override val state: StateFlow<BudsState> = flow

    private val sending = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var connection: Connection? = null
    private var runner: Job? = null
    @kotlin.concurrent.Volatile private var watching = true
    @kotlin.concurrent.Volatile private var ringingWanted = false
    @kotlin.concurrent.Volatile private var pendingRingStop = false
    @kotlin.concurrent.Volatile private var ancSupported: Boolean? = null
    @kotlin.concurrent.Volatile private var hardwareEqPreset: Int? = null
    @kotlin.concurrent.Volatile private var wallpaperScreen: HtcNe40Protocol.WallpaperScreenInfo? = null
    private var wallpaperJob: Job? = null
    private var wallpaperTimeoutJob: Job? = null
    private var wpBigPacks: List<ByteArray> = emptyList()
    private var wpTotalSize: Int = 0
    private var wpNextPackIndex: Int = 0
    private var wpPacketIndex: Int = 1
    private var wpBytesSent: Int = 0
    private var wpSmallChunkPayload: Int = 0
    @kotlin.concurrent.Volatile private var wpActive: Boolean = false

    fun start() {
        if (runner != null) return
        runner = scope.launch {
            var wait = 2_000L
            while (isActive) {
                flow.update { if (it.link == Link.Connected) it else it.copy(link = Link.Connecting) }
                try {
                    session()
                    wait = 2_000L
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log("HTC NE40 BLE session error: ${e.message}")
                    updateFromSystem()
                }
                connection?.close()
                connection = null
                withTimeoutOrNull(wait) { wake.receive() }
                wait = (wait * 2).coerceAtMost(20_000L)
            }
        }
    }

    private suspend fun session() {
        val link = withContext(Dispatchers.IO) { open() }
        connection = link
        log("HTC NE40 BLE connected on service 0xDF97")
        flow.update { it.copy(link = Link.Connected, canRing = true) }

        val reader = HtcNe40Protocol.FrameReader()
        val readJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(512)
            while (isActive) {
                val count = link.read(buffer)
                if (count < 0) break
                if (count > 0) {
                    for (frame in reader.feed(buffer, count)) {
                        handleFrame(frame)
                    }
                }
            }
        }

        try {
            requestInitialState()
            val pollJob = scope.launch {
                while (isActive) {
                    delay(30_000L)
                    if (watching) {
                        runCatching { send(HtcNe40Protocol.getBattery()) }
                    }
                }
            }
            try {
                readJob.join()
            } finally {
                pollJob.cancel()
            }
        } finally {
            readJob.cancel()
        }
    }

    private suspend fun requestInitialState() {
        // If a Find My Earbuds stop command failed while disconnected, flush it immediately on reconnect.
        if (pendingRingStop && !ringingWanted) {
            log("HTC NE40 flushing pending searchDevice stop on reconnect")
            send(HtcNe40Protocol.searchDevice(false))
            delay(120)
            send(HtcNe40Protocol.searchDevice(false))
            delay(80)
        }
        send(HtcNe40Protocol.getBattery())
        delay(80)
        send(HtcNe40Protocol.getDeviceStatus())
        delay(80)
        send(HtcNe40Protocol.getVolume())
        delay(80)
        send(HtcNe40Protocol.getEq())
        delay(80)
        send(HtcNe40Protocol.isSupportAnc())
        delay(80)
        if (ancSupported != false) {
            send(HtcNe40Protocol.getAnc())
            delay(80)
        }
        send(HtcNe40Protocol.getKeySetting())
        delay(80)
        send(HtcNe40Protocol.getWallPaperInfo())
        delay(80)
        send(HtcNe40Protocol.getDouyinMode())
    }

    private fun handleFrame(frame: HtcNe40Protocol.Frame) {
        val payloadHex = frame.payload.joinToString(" ") { it.hex2() }
        when (frame.command) {
            HtcNe40Protocol.CMD_BATTERY -> {
                val battery = HtcNe40Protocol.parseBattery(frame)
                if (battery != null) {
                    log("HTC NE40 battery: L=${battery.left} R=${battery.right} C=${battery.case} flags=0x${battery.flags.toByte().hex2()}")
                    flow.update { cur ->
                        cur.copy(
                            link = Link.Connected,
                            left = battery.left?.let { Battery(it) } ?: cur.left,
                            right = battery.right?.let { Battery(it) } ?: cur.right,
                            case = battery.case?.let { Battery(it) } ?: cur.case,
                        )
                    }
                }
            }
            HtcNe40Protocol.CMD_GET_EQ -> {
                log("HTC NE40 EQ response: $payloadHex")
                val presetId = HtcNe40Protocol.parseEqPreset(frame)
                if (presetId != null) {
                    hardwareEqPreset = presetId
                    val preset = HtcNe40Protocol.EQ_PRESETS.firstOrNull { it.id == presetId }
                        ?: HtcNe40Protocol.EQ_PRESETS.first()
                    flow.update { cur ->
                        cur.copy(
                            equalizer = Equalizer(
                                presetId = presetId,
                                presets = HtcNe40Protocol.EQ_PRESETS,
                                frequencies = HtcNe40Protocol.EQ_FREQUENCIES,
                                left = preset.gains,
                                custom = true,
                            ),
                        )
                    }
                }
            }
            HtcNe40Protocol.CMD_GET_KEY_SETTING -> {
                log("HTC NE40 key settings: $payloadHex")
                val actions = HtcNe40Protocol.parseKeySettings(frame)
                if (actions != null) {
                    flow.update { cur ->
                        cur.copy(
                            controls = TouchControls(
                                actions = actions,
                                available = HtcNe40Protocol.AVAILABLE_TOUCH_ACTIONS,
                            ),
                        )
                    }
                }
            }
            HtcNe40Protocol.CMD_SET_EQ -> {
                val ok = HtcNe40Protocol.parseAckOk(frame)
                log("HTC NE40 EQ set ack: $payloadHex (ok=$ok)")
                scope.launch {
                    delay(120)
                    runCatching { send(HtcNe40Protocol.getEq()) }
                }
            }
            HtcNe40Protocol.CMD_SET_KEY_SETTING -> {
                val ok = HtcNe40Protocol.parseAckOk(frame)
                log("HTC NE40 key set ack: $payloadHex (ok=$ok)")
                // Re-query firmware key table so UI reflects what the earbuds actually saved.
                scope.launch {
                    delay(120)
                    runCatching { send(HtcNe40Protocol.getKeySetting()) }
                }
            }
            HtcNe40Protocol.CMD_SEARCH_DEVICE -> {
                val ok = HtcNe40Protocol.parseAckOk(frame)
                log("HTC NE40 search ack: $payloadHex (ok=$ok)")
                if (ok && !ringingWanted) {
                    pendingRingStop = false
                }
            }
            HtcNe40Protocol.CMD_IS_SUPPORT_ANC -> {
                val supported = HtcNe40Protocol.parseAncSupport(frame)
                if (supported != null) {
                    ancSupported = supported
                    flow.update { cur -> cur.copy(htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(ancSupported = supported)) }
                }
                log("HTC NE40 ANC support: $payloadHex (supported=$supported)")
            }
            HtcNe40Protocol.CMD_GET_ANC -> log("HTC NE40 ANC state: $payloadHex")
            HtcNe40Protocol.CMD_GET_VOLUME -> {
                val vol = HtcNe40Protocol.parseVolume(frame)
                log("HTC NE40 volume: $payloadHex (parsed=$vol)")
                if (vol != null) {
                    flow.update { cur -> cur.copy(htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(volume = vol)) }
                }
            }
            HtcNe40Protocol.CMD_GET_DEVICE_STATUS -> log("HTC NE40 device status: $payloadHex")
            HtcNe40Protocol.CMD_GET_DOUYIN_MODE -> {
                val enabled = HtcNe40Protocol.parseDouyinMode(frame)
                log("HTC NE40 Douyin/TikTok mode: $payloadHex (enabled=$enabled)")
                if (enabled != null) {
                    flow.update { cur -> cur.copy(htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(douyinMode = enabled)) }
                }
            }
            HtcNe40Protocol.CMD_SET_DOUYIN_MODE -> {
                val ok = HtcNe40Protocol.parseAckOk(frame)
                log("HTC NE40 Douyin/TikTok set ack: $payloadHex (ok=$ok)")
                scope.launch {
                    delay(120)
                    runCatching { send(HtcNe40Protocol.getDouyinMode()) }
                }
            }
            HtcNe40Protocol.CMD_GET_WALLPAPER_INFO -> {
                log("HTC NE40 wallpaper info: $payloadHex")
                val screen = HtcNe40Protocol.parseWallpaperInfo(frame)
                if (screen != null) {
                    wallpaperScreen = screen
                    val summary = "${screen.width}×${screen.height} · MTU ${screen.mtu} · ${screen.rotationDegrees}°"
                    flow.update { cur ->
                        cur.copy(
                            htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(
                                wallpaperInfo = summary,
                                wallpaperWidth = screen.width,
                                wallpaperHeight = screen.height,
                                wallpaperMtu = screen.mtu,
                                wallpaperRotation = screen.rotationDegrees,
                            ),
                        )
                    }
                } else {
                    val info = payloadHex.ifBlank { "empty" }
                    flow.update { cur -> cur.copy(htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(wallpaperInfo = info)) }
                }
            }
            HtcNe40Protocol.CMD_WALLPAPER_INFO -> {
                log("HTC NE40 wallpaper info ack (0x19): $payloadHex")
                if (!wpActive) return
                cancelWallpaperTimeout()
                val ready = HtcNe40Protocol.parseWallpaperInfoAck(frame) == true
                if (ready) {
                    wallpaperJob?.cancel()
                    wallpaperJob = scope.launch {
                        delay(800L) // matches AuraIntelli lxWallpaper/a.g()
                        if (wpActive) sendNextWallpaperBigPack()
                    }
                } else {
                    finishWallpaperTransfer(progress = null, status = "Case menolak mulai upload (0x19: $payloadHex)")
                }
            }
            HtcNe40Protocol.CMD_WALLPAPER_BIG_PACK -> {
                log("HTC NE40 wallpaper pack ack (0x1A): $payloadHex")
                if (!wpActive) return
                cancelWallpaperTimeout()
                val ack = HtcNe40Protocol.parseWallpaperBigPackAck(frame)
                when {
                    ack == null -> finishWallpaperTransfer(progress = null, status = "Respons ACK 0x1A tidak valid")
                    ack.isContinue -> {
                        wallpaperJob?.cancel()
                        wallpaperJob = scope.launch {
                            if (wpActive) sendNextWallpaperBigPack()
                        }
                    }
                    ack.isComplete -> finishWallpaperTransfer(progress = 100, status = "Wallpaper berhasil diunggah")
                    else -> finishWallpaperTransfer(progress = null, status = "Upload gagal (kode 0x${ack.status.toByte().hex2()})")
                }
            }
            else -> log("HTC NE40 frame cmd=0x${frame.command.toByte().hex2()} dir=0x${frame.direction.toByte().hex2()} payload=$payloadHex")
        }
    }

    private suspend fun updateFromSystem() {
        val (connected, percent) = withContext(Dispatchers.IO) {
            runCatching { look() }.getOrDefault(false to null)
        }
        flow.update { cur ->
            cur.copy(
                link = if (connected) Link.Connected else Link.Lost,
                overall = percent?.let { Battery(it) } ?: cur.overall,
            )
        }
    }

    suspend fun send(bytes: ByteArray) {
        val link = connection ?: return
        sending.withLock {
            withContext(Dispatchers.IO) {
                link.write(bytes)
            }
        }
    }

    suspend fun setDeviceName(newName: String) = send(HtcNe40Protocol.updateDeviceName(newName))
    suspend fun setDeviceVolume(volume: Int) = send(HtcNe40Protocol.setVolume(volume))
    suspend fun factoryReset() = send(HtcNe40Protocol.resetFactory())

    override suspend fun ring(left: Boolean, right: Boolean) {
        val active = left || right
        ringingWanted = active
        pendingRingStop = !active
        log("HTC NE40 searchDevice ring=$active")

        if (connection == null) {
            log("HTC NE40 searchDevice deferred: BLE not connected (pendingRingStop=$pendingRingStop)")
            wake.trySend(Unit)
            return
        }

        val frame = HtcNe40Protocol.searchDevice(active)
        val attempts = if (active) 1 else 3
        var sent = false
        for (attempt in 1..attempts) {
            val result = runCatching { send(frame) }
            if (result.isSuccess) {
                sent = true
                if (active) break
                // For stop commands, wait briefly and send a confirming stop if still not acked.
                if (attempt < attempts) {
                    delay(150)
                    if (!pendingRingStop || ringingWanted) break
                }
            } else {
                log("HTC NE40 searchDevice attempt $attempt/$attempts failed: ${result.exceptionOrNull()?.message}")
                if (attempt < attempts) delay(150)
            }
        }
        if (!active && !sent) {
            pendingRingStop = true
            wake.trySend(Unit)
        }
    }

    override suspend fun refresh() {
        if (connection != null) {
            runCatching { requestInitialState() }
                .onFailure { updateFromSystem() }
        } else {
            updateFromSystem()
            wake.trySend(Unit)
        }
    }

    override suspend fun apply(change: Change) {
        when (change) {
            is Change.Preset -> {
                val preset = HtcNe40Protocol.EQ_PRESETS.firstOrNull { it.id == change.id } ?: return
                onCustomEq?.invoke(null)
                flow.update { cur ->
                    cur.copy(
                        equalizer = cur.equalizer?.copy(presetId = change.id, left = preset.gains, right = preset.gains),
                    )
                }
                hardwareEqPreset = change.id
                log("HTC NE40 set EQ preset=${change.id} (${preset.name})")
                runCatching { send(HtcNe40Protocol.setEqPreset(change.id)) }
                    .onFailure { log("HTC NE40 set EQ failed: ${it.message}") }
            }
            is Change.Bands -> {
                ensureFlatHardwareEq()
                flow.update { cur ->
                    val eq = cur.equalizer ?: return@update cur
                    cur.copy(equalizer = eq.copy(presetId = Equalizer.CUSTOM, left = change.left, right = change.right))
                }
                log("HTC NE40 custom EQ applied (${change.left.size} bands via phone audiofx, hardware preset -> Normal)")
                onCustomEq?.invoke(change.left)
            }
            is Change.EarPrintTry -> {
                ensureFlatHardwareEq()
                log("HTC NE40 EarPrint preview (${change.left.size} bands via phone audiofx, hardware preset -> Normal)")
                onCustomEq?.invoke(change.left)
            }
            is Change.EarPrintSave -> {
                ensureFlatHardwareEq()
                flow.update { cur ->
                    cur.copy(earPrint = EarPrintState(on = true, left = change.left, right = change.right, madeAt = change.madeAt))
                }
                log("HTC NE40 EarPrint saved & enabled (${change.left.size} bands via phone audiofx, hardware preset -> Normal)")
                onCustomEq?.invoke(change.left)
            }
            is Change.EarPrintOn -> {
                val ep = flow.value.earPrint ?: return
                flow.update { cur -> cur.copy(earPrint = ep.copy(on = change.on)) }
                if (change.on) {
                    ensureFlatHardwareEq()
                    onCustomEq?.invoke(ep.left)
                } else {
                    onCustomEq?.invoke(null)
                }
            }
            is Change.Touch -> {
                flow.update { cur ->
                    val current = cur.controls ?: return@update cur
                    cur.copy(controls = current.copy(actions = current.actions + ((change.ear to change.press) to change.action)))
                }
                log("HTC NE40 set touch ${change.ear} ${change.press} -> ${change.action}")
                runCatching { send(HtcNe40Protocol.setKeySetting(change.ear, change.press, change.action)) }
                    .onFailure {
                        log("HTC NE40 set touch failed: ${it.message}")
                        // Revert UI back to the hardware's saved key mapping.
                        runCatching { send(HtcNe40Protocol.getKeySetting()) }
                    }
            }
            is Change.HtcNe40Name -> {
                val trimmed = change.name.trim()
                if (trimmed.isEmpty()) return
                flow.update { cur -> cur.copy(name = trimmed) }
                log("HTC NE40 rename -> $trimmed")
                runCatching { setDeviceName(trimmed) }
                    .onFailure { log("HTC NE40 rename failed: ${it.message}") }
            }
            is Change.HtcNe40Volume -> {
                val level = change.level.coerceIn(0, 100)
                flow.update { cur -> cur.copy(htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(volume = level)) }
                log("HTC NE40 set volume -> $level")
                runCatching {
                    setDeviceVolume(level)
                    delay(120)
                    send(HtcNe40Protocol.getVolume())
                }.onFailure { log("HTC NE40 set volume failed: ${it.message}") }
            }
            is Change.HtcNe40SleepMusic -> {
                flow.update { cur -> cur.copy(htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(sleepMusic = change.on)) }
                log("HTC NE40 sleep music -> ${change.on}")
                runCatching {
                    send(if (change.on) HtcNe40Protocol.enterSleepMusic() else HtcNe40Protocol.exitSleepMusic())
                }.onFailure { log("HTC NE40 sleep music failed: ${it.message}") }
            }
            is Change.HtcNe40DouyinMode -> {
                flow.update { cur -> cur.copy(htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(douyinMode = change.on)) }
                log("HTC NE40 Douyin/TikTok mode -> ${change.on}")
                runCatching { send(HtcNe40Protocol.setDouyinMode(change.on)) }
                    .onFailure {
                        log("HTC NE40 Douyin/TikTok mode failed: ${it.message}")
                        runCatching { send(HtcNe40Protocol.getDouyinMode()) }
                    }
            }
            Change.HtcNe40FactoryReset -> {
                log("HTC NE40 factory reset requested")
                runCatching { factoryReset() }
                    .onFailure { log("HTC NE40 factory reset failed: ${it.message}") }
            }
            Change.HtcNe40RefreshExtras -> {
                log("HTC NE40 refreshing extras")
                runCatching {
                    send(HtcNe40Protocol.getVolume())
                    delay(80)
                    send(HtcNe40Protocol.getWallPaperInfo())
                }.onFailure { log("HTC NE40 refresh extras failed: ${it.message}") }
            }
            is Change.HtcNe40UploadWallpaper -> startWallpaperUpload(change.bmpBytes)
            Change.HtcNe40CancelWallpaper -> cancelWallpaperUpload()
            else -> {}
        }
    }

    private fun startWallpaperUpload(bmpBytes: ByteArray) {
        if (wpActive) {
            log("HTC NE40 wallpaper upload already in progress")
            return
        }
        val screen = wallpaperScreen
        if (connection == null) {
            finishWallpaperTransfer(progress = null, status = "HTC NE40 belum terhubung")
            return
        }
        if (screen == null) {
            finishWallpaperTransfer(progress = null, status = "Info layar belum terbaca; ketuk Info wallpaper dulu")
            scope.launch { runCatching { send(HtcNe40Protocol.getWallPaperInfo()) } }
            return
        }
        if (bmpBytes.isEmpty()) {
            finishWallpaperTransfer(progress = null, status = "Data gambar kosong")
            return
        }
        val chunkPayload = screen.smallChunkPayload
        val packs = HtcNe40Protocol.wallpaperBigPacks(bmpBytes)
        val totalSmall = HtcNe40Protocol.totalWallpaperSmallPackets(bmpBytes, chunkPayload)
        val crc = HtcNe40Protocol.calculateWallpaperChecksum(bmpBytes)

        wpBigPacks = packs
        wpTotalSize = bmpBytes.size
        wpNextPackIndex = 0
        wpPacketIndex = 1
        wpBytesSent = 0
        wpSmallChunkPayload = chunkPayload
        wpActive = true

        flow.update { cur ->
            cur.copy(
                htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(
                    wallpaperUploading = true,
                    wallpaperProgress = 0,
                    wallpaperStatus = "Menyiapkan upload (${packs.size} blok, $totalSmall paket)...",
                ),
            )
        }
        log("HTC NE40 start wallpaper upload: size=${bmpBytes.size}, packs=${packs.size}, small=$totalSmall, chunk=$chunkPayload, crc=0x${(crc.toInt() and 0xFFFF).toString(16)}")
        armWallpaperTimeout()
        wallpaperJob?.cancel()
        wallpaperJob = scope.launch {
            runCatching { send(HtcNe40Protocol.encodeWallpaperInfo(totalSmall, bmpBytes.size, crc)) }
                .onFailure {
                    log("HTC NE40 send 0x19 failed: ${it.message}")
                    finishWallpaperTransfer(progress = null, status = "Gagal kirim info wallpaper: ${it.message}")
                }
        }
    }

    private suspend fun sendNextWallpaperBigPack() {
        if (!wpActive) return
        if (wpNextPackIndex >= wpBigPacks.size) {
            log("HTC NE40 all big packs sent, awaiting final 0x1A ACK")
            armWallpaperTimeout()
            return
        }
        val pack = wpBigPacks[wpNextPackIndex]
        val packChecksum = HtcNe40Protocol.calculateWallpaperChecksum(pack)
        val chunkPayload = wpSmallChunkPayload
        var offset = 0
        while (offset < pack.size && wpActive) {
            val end = (offset + chunkPayload).coerceAtMost(pack.size)
            val chunk = pack.copyOfRange(offset, end)
            wpBytesSent += chunk.size
            val percent = ((wpBytesSent.toFloat() / wpTotalSize.toFloat()) * 100f).toInt().coerceIn(0, 99)
            val pktIdx = wpPacketIndex++
            val frame = HtcNe40Protocol.encodeWallpaperData(
                packetIndex = pktIdx,
                bytesSent = wpBytesSent,
                progressPercent = percent,
                bigPackChecksum = packChecksum,
                chunk = chunk,
            )
            val res = runCatching { send(frame) }
            if (res.isFailure) {
                log("HTC NE40 send 0x1A pkt=$pktIdx failed: ${res.exceptionOrNull()?.message}")
                finishWallpaperTransfer(progress = null, status = "Gagal kirim data wallpaper (pkt $pktIdx)")
                return
            }
            flow.update { cur ->
                cur.copy(
                    htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(
                        wallpaperUploading = true,
                        wallpaperProgress = percent,
                        wallpaperStatus = "Mengunggah wallpaper... $percent%",
                    ),
                )
            }
            offset = end
            if (offset < pack.size) delay(12L)
        }
        wpNextPackIndex++
        armWallpaperTimeout()
    }

    private fun armWallpaperTimeout() {
        wallpaperTimeoutJob?.cancel()
        wallpaperTimeoutJob = scope.launch {
            delay(10_000L) // matches AuraIntelli 10000ms timeout
            if (wpActive) {
                log("HTC NE40 wallpaper upload timed out waiting for case ACK")
                finishWallpaperTransfer(progress = null, status = "Timeout menunggu respons case (10 detik)")
            }
        }
    }

    private fun cancelWallpaperTimeout() {
        wallpaperTimeoutJob?.cancel()
        wallpaperTimeoutJob = null
    }

    private fun cancelWallpaperUpload() {
        if (!wpActive && wallpaperJob == null) return
        finishWallpaperTransfer(progress = null, status = "Upload dibatalkan")
    }

    private fun finishWallpaperTransfer(progress: Int?, status: String) {
        wpActive = false
        cancelWallpaperTimeout()
        wallpaperJob?.cancel()
        wallpaperJob = null
        wpBigPacks = emptyList()
        flow.update { cur ->
            cur.copy(
                htcNe40 = (cur.htcNe40 ?: HtcNe40Extras()).copy(
                    wallpaperUploading = false,
                    wallpaperProgress = progress,
                    wallpaperStatus = status,
                ),
            )
        }
    }

    /** Forces hardware EQ preset to Normal (0) once before applying phone-side EQ to prevent double-EQ. */
    private suspend fun ensureFlatHardwareEq() {
        if (hardwareEqPreset == 0) return
        hardwareEqPreset = 0
        runCatching { send(HtcNe40Protocol.setEqPreset(0)) }
            .onFailure { log("HTC NE40 auto-Normal EQ failed: ${it.message}") }
    }

    override fun watch(on: Boolean) {
        watching = on
        if (on) wake.trySend(Unit)
    }

    override fun close() {
        wpActive = false
        wallpaperTimeoutJob?.cancel()
        wallpaperTimeoutJob = null
        wallpaperJob?.cancel()
        wallpaperJob = null
        runner?.cancel()
        runner = null
        connection?.close()
        connection = null
        onCustomEq?.invoke(null)
    }
}
