package com.vivan.gt8.protocol

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import com.vivan.gt8.protocol.RcspProtocol.EarSide
import com.vivan.gt8.protocol.RcspProtocol.NoiseMode
import com.vivan.gt8.protocol.RcspProtocol.TapGesture
import com.vivan.gt8.protocol.RcspProtocol.TouchAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Hook for JieLi RCSP 16-byte challenge/response handshake.
 * Observed on VIVAN Infinity GT8 right after opening RFCOMM ch=2:
 *   00 <16B random> <-> 01 <16B response> -> 02 70 61 73 73 ("pass")
 */
interface RcspAuthenticator {
    suspend fun authenticate(input: InputStream, output: OutputStream): Boolean
}

/** Placeholder authenticator so the project builds cleanly out of the box. */
class NoOpAuthenticator : RcspAuthenticator {
    override suspend fun authenticate(input: InputStream, output: OutputStream): Boolean = true
}

data class BudsUiState(
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val previewMode: Boolean = false,
    val deviceName: String = "VIVAN Infinity GT8",
    val leftBattery: Int? = null,
    val rightBattery: Int? = null,
    val noiseMode: NoiseMode = NoiseMode.NORMAL,
    val gameMode: Boolean = false,
    val findPlaying: Boolean = false,
    val eqPresetId: Byte = 0x09,
    val eqBands: List<Int> = List(10) { 0 },
    val touchMap: Map<Pair<EarSide, TapGesture>, TouchAction> = mapOf(
        (EarSide.LEFT to TapGesture.SINGLE) to TouchAction.VOLUME_DOWN,
        (EarSide.RIGHT to TapGesture.SINGLE) to TouchAction.VOLUME_UP,
        (EarSide.LEFT to TapGesture.DOUBLE) to TouchAction.PLAY_PAUSE,
        (EarSide.RIGHT to TapGesture.DOUBLE) to TouchAction.PLAY_PAUSE,
        (EarSide.LEFT to TapGesture.TRIPLE) to TouchAction.PREVIOUS_TRACK,
        (EarSide.RIGHT to TapGesture.TRIPLE) to TouchAction.NEXT_TRACK,
    )
) {
    /** True when the animated earbuds case should open and float the earbuds. */
    val isCaseOpen: Boolean get() = connected || previewMode
}

class VivanGt8Client(
    private val context: Context,
    private val authenticator: RcspAuthenticator = NoOpAuthenticator()
) {
    companion object {
        private const val TAG = "VivanGt8Client"
        const val TARGET_NAME = "VIVAN Infinity GT8"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(BudsUiState())
    val state: StateFlow<BudsUiState> = _state.asStateFlow()

    private var socket: BluetoothSocket? = null
    private var output: OutputStream? = null
    private var readJob: Job? = null
    private var snCounter = 0

    private fun nextSn(): Byte = (snCounter++ and 0xFF).toByte()

    fun togglePreviewMode() {
        _state.update {
            val next = !it.previewMode
            it.copy(
                previewMode = next,
                leftBattery = if (next && it.leftBattery == null) 40 else it.leftBattery,
                rightBattery = if (next && it.rightBattery == null) 50 else it.rightBattery
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun connectPairedDevice() {
        if (_state.value.connecting || _state.value.connected) return
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter = manager.adapter ?: return
        val target: BluetoothDevice = adapter.bondedDevices
            .firstOrNull { it.name?.contains("VIVAN", ignoreCase = true) == true }
            ?: return

        scope.launch {
            _state.update { it.copy(connecting = true, deviceName = target.name ?: TARGET_NAME) }
            runCatching {
                val rfcomm = target.createRfcommSocketToServiceRecord(SPP_UUID)
                rfcomm.connect()
                socket = rfcomm
                output = rfcomm.outputStream
                val ok = authenticator.authenticate(rfcomm.inputStream, rfcomm.outputStream)
                if (!ok) error("JieLi RCSP authentication failed")

                _state.update { it.copy(connected = true, connecting = false) }
                startReader(rfcomm.inputStream)
                sendRaw(RcspProtocol.queryAdvInfo(nextSn()))
            }.onFailure { err ->
                Log.e(TAG, "RFCOMM connect failed", err)
                disconnect()
            }
        }
    }

    fun disconnect() {
        readJob?.cancel()
        readJob = null
        runCatching { socket?.close() }
        socket = null
        output = null
        _state.update { it.copy(connected = false, connecting = false) }
    }

    fun setNoiseMode(mode: NoiseMode) {
        _state.update { it.copy(noiseMode = mode) }
        sendRaw(RcspProtocol.setNoiseMode(nextSn(), mode))
    }

    fun setGameMode(enabled: Boolean) {
        _state.update { it.copy(gameMode = enabled) }
        sendRaw(RcspProtocol.setGameMode(nextSn(), enabled))
    }

    fun setFindEarbuds(playing: Boolean) {
        _state.update { it.copy(findPlaying = playing) }
        sendRaw(RcspProtocol.setFindEarbuds(nextSn(), playing))
    }

    fun setTouchControl(side: EarSide, gesture: TapGesture, action: TouchAction) {
        _state.update {
            it.copy(touchMap = it.touchMap + ((side to gesture) to action))
        }
        sendRaw(RcspProtocol.setTouchControl(nextSn(), side, gesture, action))
    }

    fun setEqPreset(presetId: Byte, bands: IntArray) {
        _state.update { it.copy(eqPresetId = presetId, eqBands = bands.toList()) }
        sendRaw(RcspProtocol.setEq(nextSn(), presetId, bands))
    }

    fun setEqBand(index: Int, value: Int) {
        val updated = _state.value.eqBands.toMutableList()
        updated[index] = value.coerceIn(-12, 12)
        _state.update { it.copy(eqPresetId = 0x09, eqBands = updated) }
        sendRaw(RcspProtocol.setEq(nextSn(), 0x09, updated.toIntArray()))
    }

    private fun sendRaw(bytes: ByteArray) {
        val out = output ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    out.write(bytes)
                    out.flush()
                }
            }.onFailure { err ->
                Log.w(TAG, "Write failed: ${err.message}")
            }
        }
    }

    private fun startReader(input: InputStream) {
        readJob?.cancel()
        readJob = scope.launch {
            val buffer = ByteArray(512)
            val stream = ByteArrayOutputStream()
            while (true) {
                val read = runCatching { input.read(buffer) }.getOrDefault(-1)
                if (read <= 0) {
                    disconnect()
                    break
                }
                stream.write(buffer, 0, read)
                drainFrames(stream)
            }
        }
    }

    private fun drainFrames(stream: ByteArrayOutputStream) {
        var bytes = stream.toByteArray()
        var idx = 0
        while (idx <= bytes.size - 8) {
            if (bytes[idx] == RcspProtocol.HEADER[0] &&
                bytes[idx + 1] == RcspProtocol.HEADER[1] &&
                bytes[idx + 2] == RcspProtocol.HEADER[2]
            ) {
                val len = ((bytes[idx + 5].toInt() and 0xFF) shl 8) or (bytes[idx + 6].toInt() and 0xFF)
                val frameEnd = idx + 7 + len + 1
                if (frameEnd <= bytes.size) {
                    val frame = bytes.copyOfRange(idx, frameEnd)
                    handleFrame(frame)
                    idx = frameEnd
                    continue
                } else {
                    break // Wait for remaining bytes
                }
            }
            idx++
        }
        stream.reset()
        if (idx < bytes.size) {
            stream.write(bytes, idx, bytes.size - idx)
        }
    }

    private fun handleFrame(frame: ByteArray) {
        val battery = RcspProtocol.parseBatteryFromFrame(frame) ?: return
        _state.update {
            it.copy(
                leftBattery = battery.left ?: it.leftBattery,
                rightBattery = battery.right ?: it.rightBattery
            )
        }
    }
}
