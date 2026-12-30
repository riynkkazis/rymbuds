package app.riynkk.rymbuds.core.htc

import app.riynkk.rymbuds.core.hex2
import app.riynkk.rymbuds.core.link.Connection
import app.riynkk.rymbuds.core.model.Battery
import app.riynkk.rymbuds.core.model.Buds
import app.riynkk.rymbuds.core.model.BudsState
import app.riynkk.rymbuds.core.model.Change
import app.riynkk.rymbuds.core.model.Link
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
 * Replaces the earlier unverified JieLi RCSP RFCOMM/SPP probe: physical HTC NE40
 * hardware identifies as Bluetrum (0x0642) advertising 0xFDB3 and speaks the 0x88 0x88
 * framed BLE protocol documented in [HtcNe40Protocol].
 *
 * Live battery (L/R/Case) is decoded directly from CMD 0x01 notifications. Other raw
 * command frames (EQ, ANC, touch keys, volume, device name, search, factory reset,
 * wallpaper info) are exposed via helper methods and logged so payloads can be
 * verified safely before surfacing unconfirmed controls in the UI.
 */
class HtcNe40Buds(
    private val name: String,
    private val scope: CoroutineScope,
    private val open: suspend () -> Connection,
    private val look: suspend () -> Pair<Boolean, Int?>,
    private val log: (String) -> Unit = {},
) : Buds {
    private val flow = MutableStateFlow(BudsState(name, name, Link.Connecting))
    override val state: StateFlow<BudsState> = flow

    private val sending = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var connection: Connection? = null
    private var runner: Job? = null
    @kotlin.concurrent.Volatile private var watching = true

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
        flow.update { it.copy(link = Link.Connected) }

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
            // Query initial live telemetry (verified read-only commands)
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
        send(HtcNe40Protocol.getAnc())
        delay(80)
        send(HtcNe40Protocol.getKeySetting())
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
                } else {
                    log("HTC NE40 battery frame unexpected payload: $payloadHex")
                }
            }
            HtcNe40Protocol.CMD_GET_EQ -> log("HTC NE40 EQ response: $payloadHex")
            HtcNe40Protocol.CMD_IS_SUPPORT_ANC -> log("HTC NE40 ANC support: $payloadHex")
            HtcNe40Protocol.CMD_GET_ANC -> log("HTC NE40 ANC state: $payloadHex")
            HtcNe40Protocol.CMD_GET_KEY_SETTING -> log("HTC NE40 key settings: $payloadHex")
            HtcNe40Protocol.CMD_GET_VOLUME -> log("HTC NE40 volume: $payloadHex")
            HtcNe40Protocol.CMD_GET_DEVICE_STATUS -> log("HTC NE40 device status: $payloadHex")
            HtcNe40Protocol.CMD_GET_WALLPAPER_INFO -> log("HTC NE40 wallpaper info: $payloadHex")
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
    suspend fun sendRawEq(payload: ByteArray) = send(HtcNe40Protocol.setEq(payload))
    suspend fun sendRawAnc(payload: ByteArray) = send(HtcNe40Protocol.setAnc(payload))
    suspend fun sendRawKeySetting(payload: ByteArray) = send(HtcNe40Protocol.setKeySetting(payload))
    suspend fun sendRawSearch(payload: ByteArray) = send(HtcNe40Protocol.searchDevice(payload))
    suspend fun factoryReset() = send(HtcNe40Protocol.resetFactory())

    override suspend fun refresh() {
        if (connection != null) {
            runCatching { send(HtcNe40Protocol.getBattery()) }
                .onFailure { updateFromSystem() }
        } else {
            updateFromSystem()
            wake.trySend(Unit)
        }
    }

    override suspend fun apply(change: Change) {
        // EQ / ANC / touch payload enums are not yet confirmed on-device.
    }

    override fun watch(on: Boolean) {
        watching = on
        if (on) wake.trySend(Unit)
    }

    override fun close() {
        runner?.cancel()
        runner = null
        connection?.close()
        connection = null
    }
}
