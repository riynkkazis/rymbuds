package com.rymbuds.app.data

enum class NoiseMode(val label: String, val subtitle: String) {
    NORMAL("Normal", "Audio standar seimbang"),
    NOISE_REDUCTION("Noise Reduction", "Redam suara bising sekitar"),
    TRANSPARENCY("Transparency", "Dengar suara lingkungan")
}

enum class EqPreset(val label: String, val gains: List<Float>) {
    NORMAL("Normal", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass Boost", listOf(7f, 5f, 1f, 0f, -1f)),
    POP("Pop", listOf(-1f, 3f, 5f, 3f, -1f)),
    ROCK("Rock", listOf(5f, 2f, -1f, 3f, 6f)),
    JAZZ("Jazz", listOf(3f, 2f, -2f, 2f, 4f)),
    CLASSICAL("Classical", listOf(4f, 2f, 0f, 2f, 5f)),
    VOCAL("Vocal", listOf(-2f, 1f, 6f, 4f, 0f)),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f))
}

enum class TouchAction(val label: String) {
    PLAY_PAUSE("Play / Pause"),
    NEXT_TRACK("Lagu Berikutnya"),
    PREV_TRACK("Lagu Sebelumnya"),
    VOLUME_UP("Volume Naik"),
    VOLUME_DOWN("Volume Turun"),
    NOISE_MODE("Ganti Mode Noise"),
    VOICE_ASSISTANT("Asisten Suara"),
    GAME_MODE("Toggle Game Mode"),
    NONE("Nonaktif")
}

enum class FindTarget(val label: String) {
    LEFT("Kiri (L)"),
    RIGHT("Kanan (R)"),
    BOTH("Keduanya")
}

enum class TranslateMode(val label: String) {
    FACE_TO_FACE("Face-to-Face"),
    MEETING("Multilingual Meeting")
}

data class ScannedBluetoothDevice(
    val name: String,
    val address: String,
    val rssi: Int = 0,
    val isBonded: Boolean = false,
    val isLikelyNe40: Boolean = false
)

data class BleCharacteristicInfo(
    val uuid: String,
    val properties: String
)

data class BleServiceInfo(
    val uuid: String,
    val characteristics: List<BleCharacteristicInfo>
)

data class TranslationEntry(
    val id: Long,
    val speakerLabel: String,
    val sourceLang: String,
    val targetLang: String,
    val sourceText: String,
    val translatedText: String
)

data class CaseSettings(
    val brightness: Float = 0.75f,
    val screenTimeoutSec: Int = 15,
    val language: String = "Bahasa Indonesia",
    val wallpaperUri: String? = null,
    val hapticFeedback: Boolean = true
)

data class TouchMapping(
    val leftSingleTap: TouchAction = TouchAction.PLAY_PAUSE,
    val rightSingleTap: TouchAction = TouchAction.PLAY_PAUSE,
    val leftDoubleTap: TouchAction = TouchAction.PREV_TRACK,
    val rightDoubleTap: TouchAction = TouchAction.NEXT_TRACK,
    val leftTripleTap: TouchAction = TouchAction.NOISE_MODE,
    val rightTripleTap: TouchAction = TouchAction.VOICE_ASSISTANT,
    val leftLongTap: TouchAction = TouchAction.NONE,
    val rightLongTap: TouchAction = TouchAction.NONE
)

data class RymbudsState(
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val isDemoMode: Boolean = false,
    val isScanning: Boolean = false,
    val connectedDeviceName: String = "HTC NE40",
    val connectedDeviceAddress: String = "",
    val connectionStatusText: String = "Belum terhubung",
    val batteryLeft: Int = 0,
    val batteryRight: Int = 0,
    val batteryCase: Int = 0,
    val codecLabel: String = "AAC / SBC",
    val firmwareVersion: String = "NE40 v2.4 (est.)",
    val noiseMode: NoiseMode = NoiseMode.NORMAL,
    val eqPreset: EqPreset = EqPreset.NORMAL,
    val htcEqPreset: EqPreset = EqPreset.NORMAL,
    val transparencyGain: Float = 0.7f,
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val bassBoostStrength: Float = 0.35f,
    val virtualizerStrength: Float = 0.25f,
    val gameModeEnabled: Boolean = false,
    val volumeLevel: Float = 0.65f,
    val isPlayingFindBeep: Boolean = false,
    val findTarget: FindTarget = FindTarget.BOTH,
    val touchMapping: TouchMapping = TouchMapping(),
    val caseSettings: CaseSettings = CaseSettings(),
    val translateMode: TranslateMode = TranslateMode.FACE_TO_FACE,
    val sourceLanguage: String = "id-ID",
    val targetLanguage: String = "en-US",
    val isListening: Boolean = false,
    val translationHistory: List<TranslationEntry> = emptyList(),
    val discoveredDevices: List<ScannedBluetoothDevice> = emptyList(),
    val gattServices: List<BleServiceInfo> = emptyList(),
    val classicUuids: List<String> = emptyList(),
    val sppPacketLog: List<String> = emptyList(),
    val blePacketLog: List<String> = emptyList(),
    val nonBatteryLog: List<String> = emptyList(),
    val isProbing: Boolean = false,
    val hwDeviceName: String = "",
    val hwClassicMac: String = "",
    val hwTouchRawHex: String = "",
    val hwEqRaw: String = "",
    val hwGameRaw: String = "",
    val hwFindRaw: String = "",
    val hwRegistersSummary: List<String> = emptyList(),
    val bleGattConnected: Boolean = false,
    val batterySourceNote: String = "Belum terbaca",
    val statusBanner: String? = null
)
