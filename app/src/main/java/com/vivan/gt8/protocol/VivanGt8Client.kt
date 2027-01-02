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

class NoOpAuthenticator : RcspAuthenticator {
    override suspend fun authenticate(input: InputStream, output: OutputStream): Boolean = true
}

data class BudsUiState(
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val statusDetail: String? = null,
    val errorMessage: String? = null,
    val deviceName: String = "VIVAN Infinity GT8",
    val deviceAddress: String? = null,
    val bluetoothOff: Boolean = false,
    val leftBattery: Int? = null,
    val rightBattery: Int? = null,
    val caseBattery: Int? = null,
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
)

class VivanGt8Client(
    private val context: Context,
    private val authenticator: RcspAuthenticator = NoOpAuthenticator()
) {
    companion object {
        private const val TAG = "VivanGt8Client"
        const val TARGET_NAME = "VIVAN Infinity GT8"
        private const val DIRECT_RFCOMM_CHANNEL = 2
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

    @SuppressLint("MissingPermission")
    fun isBluetoothEnabled(): Boolean {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        return manager.adapter?.isEnabled == true
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<Pair<String, String>> {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = manager.adapter ?: return emptyList()
        return runCatching {
            adapter.bondedDevices
                .map { (it.name ?: it.address) to it.address }
                .sortedWith(compareByDescending<Pair<String, String>> { it.first.contains("GT8", ignoreCase = true) }
                    .thenByDescending { it.first.contains("VIVAN", ignoreCase = true) }
                    .thenBy { it.first })
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun connectPairedDevice(preferredAddress: String? = null) {
        if (_state.value.connecting || _state.value.connected) return

        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = manager.adapter
        if (adapter == null || !adapter.isEnabled) {
            _state.update {
                it.copy(
                    bluetoothOff = true,
                    errorMessage = "Bluetooth sedang mati — aktifkan untuk menghubungkan.",
                    connecting = false
                )
            }
            return
        }
        _state.update { it.copy(bluetoothOff = false) }

        val bonded = runCatching { adapter.bondedDevices.toList() }.getOrDefault(emptyList())
        val target: BluetoothDevice? = when {
            preferredAddress != null -> bonded.firstOrNull { it.address == preferredAddress }
            else -> bonded.firstOrNull { it.name?.contains("GT8", ignoreCase = true) == true }
                ?: bonded.firstOrNull { it.name?.contains("VIVAN", ignoreCase = true) == true }
        }

        if (target == null) {
            _state.update {
                it.copy(
                    connecting = false,
                    errorMessage = "Pasangkan VIVAN Infinity GT8 di pengaturan Bluetooth terlebih dahulu."
                )
            }
            return
        }

        scope.launch {
            _state.update {
                it.copy(
                    connecting = true,
                    errorMessage = null,
                    statusDetail = "Opening RFCOMM channel…",
                    deviceName = target.name ?: TARGET_NAME,
                    deviceAddress = target.address
                )
            }

            val rfcomm = openRfcommSocket(target)
            if (rfcomm == null) {
                _state.update {
                    it.copy(
                        connecting = false,
                        connected = false,
                        statusDetail = null,
                        errorMessage = "Could not open RFCOMM connection to ${target.name ?: TARGET_NAME}."
                    )
                }
                return@launch
            }

            try {
                socket = rfcomm
                output = rfcomm.outputStream
                _state.update { it.copy(statusDetail = "Authenticating…") }

                val ok = authenticator.authenticate(rfcomm.inputStream, rfcomm.outputStream)
                if (!ok) {
                    error("JieLi RCSP authentication failed")
                }

                _state.update {
                    it.copy(
                        connected = true,
                        connecting = false,
                        statusDetail = "Active",
                        errorMessage = null
                    )
                }
                startReader(rfcomm.inputStream)
                sendRaw(RcspProtocol.queryAdvInfo(nextSn()))
            } catch (err: Throwable) {
                Log.e(TAG, "Connection failed", err)
                disconnect(error = err.message ?: "Connection failed")
            }
        }
    }

    /**
     * Tries standard SPP UUID first, then falls back directly to RFCOMM channel 2
     * (the exact channel observed in btsnoop_hci.log for VIVAN Infinity GT8).
     */
    @SuppressLint("MissingPermission")
    private fun openRfcommSocket(device: BluetoothDevice): BluetoothSocket? {
        runCatching {
            val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
            s.connect()
            return s
        }.onFailure {
            Log.w(TAG, "SPP UUID connect failed, trying direct channel $DIRECT_RFCOMM_CHANNEL")
        }

        return runCatching {
            val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            val s = method.invoke(device, DIRECT_RFCOMM_CHANNEL) as BluetoothSocket
            s.connect()
            s
        }.onFailure {
            Log.e(TAG, "Direct RFCOMM channel $DIRECT_RFCOMM_CHANNEL failed", it)
        }.getOrNull()
    }

    fun disconnect(error: String? = null) {
        readJob?.cancel()
        readJob = null
        runCatching { socket?.close() }
        socket = null
        output = null
        _state.update {
            it.copy(
                connected = false,
                connecting = false,
                statusDetail = null,
                errorMessage = error
            )
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun refreshBattery() {
        sendRaw(RcspProtocol.queryAdvInfo(nextSn()))
    }

    fun setNoiseMode(mode: NoiseMode) {
        if (!_state.value.connected) {
            _state.update { it.copy(errorMessage = "Not connected to earbuds") }
            return
        }
        _state.update { it.copy(noiseMode = mode) }
        sendRaw(RcspProtocol.setNoiseMode(nextSn(), mode))
    }

    fun setGameMode(enabled: Boolean) {
        if (!_state.value.connected) {
            _state.update { it.copy(errorMessage = "Not connected to earbuds") }
            return
        }
        _state.update { it.copy(gameMode = enabled) }
        sendRaw(RcspProtocol.setGameMode(nextSn(), enabled))
    }

    fun setFindEarbuds(playing: Boolean) {
        if (!_state.value.connected) {
            _state.update { it.copy(errorMessage = "Not connected to earbuds") }
            return
        }
        _state.update { it.copy(findPlaying = playing) }
        sendRaw(RcspProtocol.setFindEarbuds(nextSn(), playing))
    }

    fun setTouchControl(side: EarSide, gesture: TapGesture, action: TouchAction) {
        if (!_state.value.connected) {
            _state.update { it.copy(errorMessage = "Not connected to earbuds") }
            return
        }
        _state.update { it.copy(touchMap = it.touchMap + ((side to gesture) to action)) }
        sendRaw(RcspProtocol.setTouchControl(nextSn(), side, gesture, action))
    }

    fun setEqPreset(presetId: Byte, bands: IntArray) {
        if (!_state.value.connected) {
            _state.update { it.copy(errorMessage = "Not connected to earbuds") }
            return
        }
        _state.update { it.copy(eqPresetId = presetId, eqBands = bands.toList()) }
        sendRaw(RcspProtocol.setEq(nextSn(), presetId, bands))
    }

    fun setEqBand(index: Int, value: Int) {
        if (!_state.value.connected) {
            _state.update { it.copy(errorMessage = "Not connected to earbuds") }
            return
        }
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
                _state.update { it.copy(errorMessage = "Send failed: ${err.message}") }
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
        val bytes = stream.toByteArray()
        var idx = 0
        while (idx <= bytes.size - 8) {
            if (bytes[idx] == RcspProtocol.HEADER[0] &&
                bytes[idx + 1] == RcspProtocol.HEADER[1] &&
                bytes[idx + 2] == RcspProtocol.HEADER[2]
            ) {
                val len = ((bytes[idx + 5].toInt() and 0xFF) shl 8) or (bytes[idx + 6].toInt() and 0xFF)
                val frameEnd = idx + 7 + len + 1
                if (frameEnd <= bytes.size) {
                    handleFrame(bytes.copyOfRange(idx, frameEnd))
                    idx = frameEnd
                    continue
                } else {
                    break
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
                rightBattery = battery.right ?: it.rightBattery,
                caseBattery = battery.caseBattery
            )
        }
    }
}
