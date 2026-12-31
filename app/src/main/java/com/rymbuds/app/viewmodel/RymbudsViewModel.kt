package com.rymbuds.app.viewmodel

import android.app.Application
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rymbuds.app.audio.RymAudioEngine
import com.rymbuds.app.audio.RymTranslator
import com.rymbuds.app.bluetooth.HtcBluetoothManager
import com.rymbuds.app.data.*
import com.rymbuds.app.diagnostics.ProblemLogRecorder
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class RymbudsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = RymbudsPreferences(application)
    private val btManager = HtcBluetoothManager(application)
    private val audioEngine = RymAudioEngine(application)

    private val _state = MutableStateFlow(
        RymbudsState(
            noiseMode = prefs.loadNoiseMode(),
            eqPreset = prefs.loadEqPreset(),
            eqBandsDb = prefs.loadEqBands(),
            bassBoostStrength = prefs.loadBassBoost(),
            virtualizerStrength = prefs.loadVirtualizer(),
            gameModeEnabled = prefs.loadGameMode(),
            volumeLevel = audioEngine.getNormalizedVolume(),
            touchMapping = prefs.loadTouchMapping(),
            caseSettings = prefs.loadCaseSettings()
        )
    )
    val state: StateFlow<RymbudsState> = _state.asStateFlow()

    val translator = RymTranslator(
        context = application,
        onResult = { spokenText -> handleSpokenTranslation(spokenText) },
        onListeningChanged = { listening ->
            _state.update { it.copy(isListening = listening) }
        }
    )

    init {
        ProblemLogRecorder.installCrashHandler(application)
        ProblemLogRecorder.info("App", "rymbuds dimulai")
        btManager.registerReceiver()
        audioEngine.applyEqualizerBands(_state.value.eqBandsDb)
        audioEngine.applyBassBoost(_state.value.bassBoostStrength)
        audioEngine.applyVirtualizer(_state.value.virtualizerStrength)

        viewModelScope.launch {
            btManager.devices.collect { list ->
                _state.update { it.copy(discoveredDevices = list) }
            }
        }
        viewModelScope.launch {
            btManager.isScanning.collect { scanning ->
                _state.update { it.copy(isScanning = scanning) }
            }
        }
        viewModelScope.launch {
            btManager.gattServices.collect { services ->
                _state.update { it.copy(gattServices = services) }
            }
        }
        viewModelScope.launch {
            btManager.classicUuids.collect { uuids ->
                _state.update { it.copy(classicUuids = uuids) }
            }
        }
        viewModelScope.launch {
            btManager.sppPacketLog.collect { lines ->
                _state.update { it.copy(sppPacketLog = lines) }
            }
        }
        viewModelScope.launch {
            btManager.blePacketLog.collect { lines ->
                _state.update { it.copy(blePacketLog = lines) }
            }
        }
        viewModelScope.launch {
            btManager.nonBatteryLog.collect { lines ->
                _state.update { it.copy(nonBatteryLog = lines) }
            }
        }
        viewModelScope.launch {
            btManager.hwDeviceName.collect { v -> _state.update { it.copy(hwDeviceName = v) } }
        }
        viewModelScope.launch {
            btManager.hwClassicMac.collect { v -> _state.update { it.copy(hwClassicMac = v) } }
        }
        viewModelScope.launch {
            btManager.hwTouchRawHex.collect { v -> _state.update { it.copy(hwTouchRawHex = v) } }
        }
        viewModelScope.launch {
            btManager.hwEqRaw.collect { v -> _state.update { it.copy(hwEqRaw = v) } }
        }
        viewModelScope.launch {
            btManager.hwGameRaw.collect { v -> _state.update { it.copy(hwGameRaw = v) } }
        }
        viewModelScope.launch {
            btManager.hwFindRaw.collect { v -> _state.update { it.copy(hwFindRaw = v) } }
        }
        viewModelScope.launch {
            btManager.hwRegistersSummary.collect { map ->
                val list = map.entries.map { (k, v) -> "CMD 0x%02X => %s".format(k, v) }
                _state.update { it.copy(hwRegistersSummary = list) }
            }
        }
        viewModelScope.launch {
            btManager.isProbing.collect { probing ->
                _state.update { it.copy(isProbing = probing) }
            }
        }
        viewModelScope.launch {
            btManager.bleGattConnected.collect { connected ->
                _state.update { it.copy(bleGattConnected = connected) }
            }
        }
        viewModelScope.launch {
            btManager.ne40Battery.collect { bat ->
                if (bat != null && !_state.value.isDemoMode) {
                    _state.update {
                        it.copy(
                            isConnected = true,
                            batteryLeft = bat.left,
                            batteryRight = bat.right,
                            batteryCase = bat.caseLevel,
                            batterySourceNote = "HTC NE40 BLE (0xDF99)"
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            btManager.connectedDevice.collect { dev ->
                if (!_state.value.isDemoMode) {
                    _state.update {
                        if (dev != null) {
                            it.copy(
                                isConnected = true,
                                isConnecting = false,
                                connectedDeviceName = dev.name,
                                connectedDeviceAddress = dev.address,
                                connectionStatusText = "Terhubung",
                                batteryLeft = it.batteryLeft,
                                batteryRight = it.batteryRight,
                                batteryCase = it.batteryCase,
                                batterySourceNote = if (it.batteryLeft > 0) "Sistem Android" else "Belum tersedia dari perangkat" 
                            )
                        } else {
                            it.copy(
                                isConnected = false,
                                isConnecting = false,
                                connectionStatusText = "Belum terhubung",
                                batteryLeft = 0,
                                batteryRight = 0,
                                batteryCase = 0
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            btManager.batteryLevel.collect { level ->
                if (level != null && !_state.value.isDemoMode) {
                    _state.update {
                        it.copy(batteryLeft = level, batteryRight = level)
                    }
                }
            }
        }
        viewModelScope.launch {
            btManager.logMessage.collect { msg ->
                if (msg != null) {
                    ProblemLogRecorder.info("Bluetooth", msg)
                    _state.update { it.copy(statusBanner = msg) }
                }
            }
        }
    }

    fun onPermissionsGranted() {
        btManager.refreshBondedAndCheckConnected()
    }

    fun toggleDemoMode() {
        val next = !_state.value.isDemoMode
        _state.update {
            if (next) {
                it.copy(
                    isDemoMode = true,
                    isConnected = true,
                    connectedDeviceName = "HTC NE40",
                    connectedDeviceAddress = "AA:BB:CC:NE:40:01",
                    connectionStatusText = "Terhubung (Mode Demo)",
                    batteryLeft = 94,
                    batteryRight = 91,
                    batteryCase = 82,
                    statusBanner = "Mode Demo aktif — semua animasi & kontrol siap diuji"
                )
            } else {
                it.copy(
                    isDemoMode = false,
                    isConnected = false,
                    connectedDeviceAddress = "",
                    connectionStatusText = "Belum terhubung",
                    batteryLeft = 0,
                    batteryRight = 0,
                    batteryCase = 0,
                    statusBanner = "Mode Demo dimatikan"
                )
            }
        }
    }

    fun startBluetoothScan() = btManager.startScan()
    fun refreshClassicUuids() = btManager.refreshClassicUuids()
    fun probeSppChannel() = btManager.probeSppChannel()
    fun connectKnownNe40Ble() = btManager.connectKnownNe40Ble()
    fun sendHexCommand(targetChar: String, hexString: String) = btManager.sendHexCommand(targetChar, hexString)
    fun startAutoProbe(targetChar: String) = btManager.startAutoProbe(targetChar)
    fun stopAutoProbe() = btManager.stopAutoProbe()
    fun readAllNe40Registers() = btManager.readAllNe40Registers()
    fun testWriteRegister(cmd: Int, value: Int, opcode: Int) = btManager.testWriteRegister(cmd, value, opcode)
    fun stopBluetoothScan() = btManager.stopScan()
    fun connectDevice(device: ScannedBluetoothDevice) {
        _state.update { it.copy(isConnecting = true, statusBanner = "Menghubungkan ke ${device.name}...") }
        btManager.connectGatt(device.address)
    }

    fun disconnectDevice() {
        if (_state.value.isDemoMode) {
            toggleDemoMode()
        } else {
            btManager.disconnect()
        }
    }

    fun setNoiseMode(mode: NoiseMode) {
        prefs.saveNoiseMode(mode)
        when (mode) {
            NoiseMode.NORMAL -> {
                audioEngine.stopAndroidTransparency()
                audioEngine.applyAndroidNoiseReductionProfile(false, _state.value.eqBandsDb)
                _state.update { it.copy(noiseMode = mode, statusBanner = "Mode Normal aktif") }
            }
            NoiseMode.NOISE_REDUCTION -> {
                audioEngine.stopAndroidTransparency()
                audioEngine.applyAndroidNoiseReductionProfile(true, _state.value.eqBandsDb)
                _state.update {
                    it.copy(noiseMode = mode, statusBanner = "Noise Reduction (profil fokus Android) aktif")
                }
            }
            NoiseMode.TRANSPARENCY -> {
                audioEngine.applyAndroidNoiseReductionProfile(false, _state.value.eqBandsDb)
                val ok = audioEngine.startAndroidTransparency(_state.value.transparencyGain)
                if (ok) {
                    _state.update {
                        it.copy(noiseMode = mode, statusBanner = "Transparency (Mic HP → NE40) aktif")
                    }
                } else {
                    _state.update {
                        it.copy(
                            noiseMode = NoiseMode.NORMAL,
                            statusBanner = "Hubungkan HTC NE40 dulu agar Transparency tidak feedback ke speaker HP"
                        )
                    }
                }
            }
        }
    }

    fun setTransparencyGain(gain: Float) {
        val clamped = gain.coerceIn(0.1f, 1.0f)
        _state.update { it.copy(transparencyGain = clamped) }
        if (_state.value.noiseMode == NoiseMode.TRANSPARENCY) {
            audioEngine.startAndroidTransparency(clamped)
        }
    }

    fun setHtcEqPreset(preset: EqPreset) {
        prefs.saveEqPreset(preset)
        prefs.saveEqBands(preset.gains)
        audioEngine.applyEqualizerBands(preset.gains)
        _state.update {
            it.copy(
                htcEqPreset = preset,
                eqPreset = preset,
                eqBandsDb = preset.gains,
                statusBanner = "EQ HTC NE40 & Android: ${preset.label}"
            )
        }
    }

    fun setEqPreset(preset: EqPreset) {
        prefs.saveEqPreset(preset)
        prefs.saveEqBands(preset.gains)
        audioEngine.applyEqualizerBands(preset.gains)
        _state.update {
            it.copy(eqPreset = preset, eqBandsDb = preset.gains, statusBanner = "EQ: ${preset.label}")
        }
    }

    fun setEqBand(index: Int, db: Float) {
        val updated = _state.value.eqBandsDb.toMutableList().apply { this[index] = db }
        prefs.saveEqPreset(EqPreset.CUSTOM)
        prefs.saveEqBands(updated)
        audioEngine.applyEqualizerBands(updated)
        _state.update { it.copy(eqPreset = EqPreset.CUSTOM, eqBandsDb = updated) }
    }

    fun setBassBoost(value: Float) {
        prefs.saveBassBoost(value)
        audioEngine.applyBassBoost(value)
        _state.update { it.copy(bassBoostStrength = value) }
    }

    fun setVirtualizer(value: Float) {
        prefs.saveVirtualizer(value)
        audioEngine.applyVirtualizer(value)
        _state.update { it.copy(virtualizerStrength = value) }
    }

    fun toggleGameMode() {
        val next = !_state.value.gameModeEnabled
        prefs.saveGameMode(next)
        val curTouch = _state.value.touchMapping
        val updatedTouch = if (next) {
            curTouch.copy(rightLongTap = TouchAction.GAME_MODE)
        } else {
            if (curTouch.rightLongTap == TouchAction.GAME_MODE) {
                curTouch.copy(rightLongTap = TouchAction.NONE)
            } else curTouch
        }
        prefs.saveTouchMapping(updatedTouch)
        _state.update {
            it.copy(
                gameModeEnabled = next,
                touchMapping = updatedTouch,
                statusBanner = if (next)
                    "Game Mode ON (Long Tap R → Toggle Game Mode)"
                else
                    "Game Mode OFF (Long Tap R kembali Nonaktif)"
            )
        }
    }

    fun setVolume(fraction: Float) {
        audioEngine.setNormalizedVolume(fraction)
        _state.update { it.copy(volumeLevel = fraction.coerceIn(0f, 1f)) }
    }

    fun mediaPlayPause() = audioEngine.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun mediaNext() = audioEngine.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    fun mediaPrevious() = audioEngine.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    fun setFindTarget(target: FindTarget) {
        _state.update { it.copy(findTarget = target) }
        if (_state.value.isPlayingFindBeep) {
            val started = audioEngine.startFindBeep(target)
            if (!started) {
                _state.update {
                    it.copy(
                        isPlayingFindBeep = false,
                        statusBanner = "Hubungkan audio Bluetooth HTC NE40 dulu agar tidak bunyi di speaker HP"
                    )
                }
            }
        }
    }

    fun toggleFindBeep() {
        val next = !_state.value.isPlayingFindBeep
        if (next) {
            val started = audioEngine.startFindBeep(_state.value.findTarget)
            if (started) {
                val route = audioEngine.getActiveOutputRouteLabel()
                _state.update {
                    it.copy(
                        isPlayingFindBeep = true,
                        statusBanner = "Beep Find Earbuds aktif di $route"
                    )
                }
            } else {
                ProblemLogRecorder.warn("Audio", "Find Earbuds dibatalkan: output BT A2DP belum aktif")
                _state.update {
                    it.copy(
                        isPlayingFindBeep = false,
                        statusBanner = "Headset Bluetooth belum aktif! Beep dibatalkan agar tidak bunyi di speaker HP."
                    )
                }
            }
        } else {
            audioEngine.stopFindBeep()
            _state.update { it.copy(isPlayingFindBeep = false) }
        }
    }

    fun updateTouchMapping(mapping: TouchMapping) {
        prefs.saveTouchMapping(mapping)
        val hasGameGesture = listOf(
            mapping.leftSingleTap, mapping.rightSingleTap,
            mapping.leftDoubleTap, mapping.rightDoubleTap,
            mapping.leftTripleTap, mapping.rightTripleTap,
            mapping.leftLongTap, mapping.rightLongTap
        ).any { it == TouchAction.GAME_MODE }
        prefs.saveGameMode(hasGameGesture)
        _state.update {
            it.copy(
                touchMapping = mapping,
                gameModeEnabled = hasGameGesture,
                statusBanner = if (hasGameGesture)
                    "Touch Control disimpan (Game Mode disinkronkan ON)"
                else
                    "Touch Control disimpan (Game Mode disinkronkan OFF)"
            )
        }
    }

    fun updateCaseSettings(settings: CaseSettings) {
        prefs.saveCaseSettings(settings)
        _state.update { it.copy(caseSettings = settings) }
    }

    fun setTranslateMode(mode: TranslateMode) {
        _state.update { it.copy(translateMode = mode) }
    }

    fun setLanguages(source: String, target: String) {
        _state.update { it.copy(sourceLanguage = source, targetLanguage = target) }
    }

    fun swapLanguages() {
        val cur = _state.value
        _state.update { it.copy(sourceLanguage = cur.targetLanguage, targetLanguage = cur.sourceLanguage) }
    }

    fun startVoiceTranslation() {
        translator.startListening(_state.value.sourceLanguage)
    }

    fun stopVoiceTranslation() {
        translator.stopListening()
    }

    private fun handleSpokenTranslation(text: String) {
        val cur = _state.value
        val output = "[Terjemahan → ${cur.targetLanguage}] $text"
        val entry = TranslationEntry(
            id = System.currentTimeMillis(),
            speakerLabel = if (cur.translateMode == TranslateMode.FACE_TO_FACE) "Anda" else "Peserta",
            sourceLang = cur.sourceLanguage,
            targetLang = cur.targetLanguage,
            sourceText = text,
            translatedText = output
        )
        translator.speak(text, cur.targetLanguage)
        _state.update {
            it.copy(translationHistory = listOf(entry) + it.translationHistory.take(24))
        }
    }

    fun getGithubRepo(): String = prefs.loadGithubRepo()
    fun saveGithubRepo(slug: String) = prefs.saveGithubRepo(slug)

    fun clearBanner() {
        _state.update { it.copy(statusBanner = null) }
    }

    override fun onCleared() {
        btManager.unregisterReceiver()
        audioEngine.release()
        translator.release()
        super.onCleared()
    }
}
