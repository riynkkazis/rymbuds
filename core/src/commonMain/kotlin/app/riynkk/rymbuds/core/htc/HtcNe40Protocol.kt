package app.riynkk.rymbuds.core.htc

import app.riynkk.rymbuds.core.model.Ear
import app.riynkk.rymbuds.core.model.EqPreset
import app.riynkk.rymbuds.core.model.Press
import app.riynkk.rymbuds.core.model.TouchAction

/**
 * Verified BLE GATT protocol constants and frame codec for the HTC NE40
 * (Bluetrum 0x0642 / advertising service 0xFDB3 / control service 0xDF97).
 *
 * Frame layout:
 *   [0x88, 0x88, CMD, DIR, LEN, ...PAYLOAD]
 * where DIR is 0x01 for App -> Earbuds and 0x02 for Earbuds -> App.
 *
 * Verified live responses on hardware (30 Dec 2026):
 *   CMD 0x01 (Battery):    00 3D 64 2E  -> L=61%, R=100%, C=46%
 *                          00 38 64 1D  -> L=56%, R=100%, C=29%
 *   CMD 0x02 (EQ):         00 03        -> status=0x00, preset=3
 *   CMD 0x03 (ANC supp.):  00 00        -> status=0x00, supported=false
 *   CMD 0x05 (Keys):       00 07 07 08 FF 07 04 08 FF
 *                          -> status=0x00, L[single,double,triple,long], R[single,double,triple,long]
 *   CMD 0x0B (Volume):     00 0E        -> status=0x00, volume=14
 *   CMD 0x0E (Status):     00 01 <6-byte classic MAC>
 */
object HtcNe40Protocol {
    const val SERVICE_UUID = "0000df97-0000-1000-8000-00805f9b34fb"
    const val WRITE_UUID = "0000df98-0000-1000-8000-00805f9b34fb"
    const val NOTIFY_UUID = "0000df99-0000-1000-8000-00805f9b34fb"
    const val ADV_SERVICE_UUID = "0000fdb3-0000-1000-8000-00805f9b34fb"
    const val CCCD_UUID = "00002902-0000-1000-8000-00805f9b34fb"

    const val HEADER_0: Byte = 0x88.toByte()
    const val HEADER_1: Byte = 0x88.toByte()

    const val DIR_APP_TO_BUDS = 0x01
    const val DIR_BUDS_TO_APP = 0x02

    // Command opcodes from com.wq.ai.awaken.view.temp.BleManager
    const val CMD_BATTERY = 0x01
    const val CMD_GET_EQ = 0x02
    const val CMD_IS_SUPPORT_ANC = 0x03
    const val CMD_GET_ANC = 0x04
    const val CMD_GET_KEY_SETTING = 0x05
    const val CMD_SET_EQ = 0x06
    const val CMD_SET_ANC = 0x07
    const val CMD_SET_KEY_SETTING = 0x08
    const val CMD_UPDATE_DEVICE_NAME = 0x09
    const val CMD_SEARCH_DEVICE = 0x0A
    const val CMD_GET_VOLUME = 0x0B
    const val CMD_SET_VOLUME = 0x0C
    const val CMD_SD_MODEL_STATUS = 0x0D
    const val CMD_GET_DEVICE_STATUS = 0x0E
    const val CMD_DEVICE_CONNECT_STATUS = 0x0F
    const val CMD_RESET_FACTORY = 0x12
    const val CMD_ENTER_SLEEP_MUSIC = 0x13
    const val CMD_EXIT_SLEEP_MUSIC = 0x14
    const val CMD_GET_WALLPAPER_INFO = 0x18
    const val CMD_WALLPAPER_INFO = 0x19
    const val CMD_WALLPAPER_BIG_PACK = 0x1A
    // Verified from AuraIntelli Lb41 (Bluetrum/Lanxun):
    const val CMD_GET_DOUYIN_MODE = 0x27
    const val CMD_SET_DOUYIN_MODE = 0x31

    // Verified wallpaper transfer constants from AuraIntelli lxWallpaper/a + BleManager
    const val WALLPAPER_BIG_PACK_SIZE = 4096
    const val WALLPAPER_SUB_HEADER_SIZE = 10
    const val WALLPAPER_HEADER_OVERHEAD = 15 // 5-byte frame header + 10-byte 0x1A sub-header
    const val WALLPAPER_INFO_READY_STATUS = 0x02
    const val WALLPAPER_PACK_ACK_CONTINUE = 0x00
    const val WALLPAPER_PACK_ACK_COMPLETE = 0x01

    val EQ_FREQUENCIES = listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    val EQ_PRESETS: List<EqPreset> = listOf(
        EqPreset(0, "Normal", listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)),
        EqPreset(1, "Rock", listOf(4.0, 3.0, 2.0, 0.0, -1.0, 0.0, 2.0, 3.0, 4.0, 4.0)),
        EqPreset(2, "Pop", listOf(-1.0, 0.0, 2.0, 3.0, 4.0, 3.0, 1.0, 0.0, -1.0, -1.0)),
        EqPreset(3, "Classic", listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, -1.0, -2.0, -2.0, -3.0)),
        EqPreset(4, "Jazz", listOf(3.0, 2.0, 1.0, 1.0, -1.0, -1.0, 0.0, 1.0, 2.0, 3.0)),
    )

    val AVAILABLE_TOUCH_ACTIONS: List<TouchAction> = listOf(
        TouchAction.PlayPause,
        TouchAction.PreviousSong,
        TouchAction.NextSong,
        TouchAction.VolumeUp,
        TouchAction.VolumeDown,
        TouchAction.VoiceAssistant,
        TouchAction.GamingMode,
        TouchAction.None,
    )

    /**
     * Verified Bluetrum / AuraIntelli key function ID mapping from LxKeySettingActivity.initView():
     *   0=None, 1=Recall/Redial, 2=VoiceAssistant, 3=PreviousSong, 4=NextSong,
     *   5=VolumeUp, 6=VolumeDown, 7=PlayPause, 8=GamingMode, 0xFF=Unsupported.
     * Live hardware CMD 0x05 returned: 00 07 07 08 FF 07 04 08 FF.
     */
    fun touchActionFromCode(code: Int): TouchAction = when (code and 0xFF) {
        0x00, 0xFF -> TouchAction.None
        0x01 -> TouchAction.None // Recall / Redial (no dedicated TouchAction enum yet)
        0x02 -> TouchAction.VoiceAssistant
        0x03 -> TouchAction.PreviousSong
        0x04 -> TouchAction.NextSong
        0x05 -> TouchAction.VolumeUp
        0x06 -> TouchAction.VolumeDown
        0x07 -> TouchAction.PlayPause
        0x08 -> TouchAction.GamingMode
        else -> TouchAction.None
    }

    fun codeFromTouchAction(action: TouchAction): Int = when (action) {
        TouchAction.None -> 0x00
        TouchAction.VoiceAssistant -> 0x02
        TouchAction.PlayPause -> 0x07
        TouchAction.PreviousSong -> 0x03
        TouchAction.NextSong -> 0x04
        TouchAction.VolumeUp -> 0x05
        TouchAction.VolumeDown -> 0x06
        TouchAction.GamingMode -> 0x08
        TouchAction.ListeningMode -> 0x00
    }

    /**
     * Key slot index for CMD 0x08 (88 88 08 01 02 <keyId> <funcId>).
     * Verified 0-based on live HTC NE40 hardware log (30 Dec 2026):
     *   sending keyId=1 modified payload[2] (Left Double), keyId=2 modified payload[3] (Left Triple),
     *   keyId=5 modified payload[6] (Right Double), keyId=6 modified payload[7] (Right Triple).
     */
    fun keySlotId(ear: Ear, press: Press): Int = when (ear) {
        Ear.Left -> when (press) {
            Press.Single -> 0x00
            Press.Double -> 0x01
            Press.Triple -> 0x02
            Press.Long -> 0x03
        }
        Ear.Right -> when (press) {
            Press.Single -> 0x04
            Press.Double -> 0x05
            Press.Triple -> 0x06
            Press.Long -> 0x07
        }
    }

    data class Frame(
        val command: Int,
        val direction: Int,
        val payload: ByteArray,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Frame) return false
            return command == other.command &&
                direction == other.direction &&
                payload.contentEquals(other.payload)
        }

        override fun hashCode(): Int {
            var result = command
            result = 31 * result + direction
            result = 31 * result + payload.contentHashCode()
            return result
        }
    }

    data class BatteryStatus(
        val flags: Int,
        val left: Int?,
        val right: Int?,
        val case: Int?,
    )

    fun encode(command: Int, payload: ByteArray = ByteArray(0), direction: Int = DIR_APP_TO_BUDS): ByteArray {
        require(payload.size in 0..255) { "Payload length ${payload.size} exceeds 1-byte LEN field" }
        val out = ByteArray(5 + payload.size)
        out[0] = HEADER_0
        out[1] = HEADER_1
        out[2] = command.toByte()
        out[3] = direction.toByte()
        out[4] = payload.size.toByte()
        payload.copyInto(out, destinationOffset = 5)
        return out
    }

    fun getBattery(): ByteArray = encode(CMD_BATTERY)
    fun getEq(): ByteArray = encode(CMD_GET_EQ)
    fun isSupportAnc(): ByteArray = encode(CMD_IS_SUPPORT_ANC)
    fun getAnc(): ByteArray = encode(CMD_GET_ANC)
    fun getKeySetting(): ByteArray = encode(CMD_GET_KEY_SETTING)
    fun setEqPreset(presetId: Int): ByteArray = encode(CMD_SET_EQ, byteArrayOf(presetId.toByte()))
    fun setEq(payload: ByteArray): ByteArray = encode(CMD_SET_EQ, payload)
    fun setAnc(payload: ByteArray): ByteArray = encode(CMD_SET_ANC, payload)
    fun setKeySetting(ear: Ear, press: Press, action: TouchAction): ByteArray =
        encode(CMD_SET_KEY_SETTING, byteArrayOf(keySlotId(ear, press).toByte(), codeFromTouchAction(action).toByte()))
    fun setKeySetting(payload: ByteArray): ByteArray = encode(CMD_SET_KEY_SETTING, payload)
    fun updateDeviceName(name: String): ByteArray = encode(CMD_UPDATE_DEVICE_NAME, name.encodeToByteArray())
    /** Verified from AuraIntelli LxSearchDeviceActivity: 0x02 = START ringing, 0x01 = STOP ringing. */
    fun searchDevice(ring: Boolean): ByteArray = encode(CMD_SEARCH_DEVICE, byteArrayOf(if (ring) 0x02 else 0x01))
    fun searchDevice(payload: ByteArray): ByteArray = encode(CMD_SEARCH_DEVICE, payload)
    fun getVolume(): ByteArray = encode(CMD_GET_VOLUME)
    fun setVolume(value: Int): ByteArray = encode(CMD_SET_VOLUME, byteArrayOf(value.coerceIn(0, 100).toByte()))
    fun getDeviceStatus(): ByteArray = encode(CMD_GET_DEVICE_STATUS)
    fun resetFactory(): ByteArray = encode(CMD_RESET_FACTORY)
    fun enterSleepMusic(): ByteArray = encode(CMD_ENTER_SLEEP_MUSIC)
    fun exitSleepMusic(): ByteArray = encode(CMD_EXIT_SLEEP_MUSIC)
    fun getWallPaperInfo(): ByteArray = encode(CMD_GET_WALLPAPER_INFO)
    fun getDouyinMode(): ByteArray = encode(CMD_GET_DOUYIN_MODE)
    fun setDouyinMode(enabled: Boolean): ByteArray = encode(CMD_SET_DOUYIN_MODE, byteArrayOf(if (enabled) 0x01 else 0x00))

    fun parseFrame(bytes: ByteArray): Frame? {
        if (bytes.size < 5) return null
        if (bytes[0] != HEADER_0 || bytes[1] != HEADER_1) return null
        val cmd = bytes[2].toInt() and 0xFF
        val dir = bytes[3].toInt() and 0xFF
        val len = bytes[4].toInt() and 0xFF
        if (bytes.size < 5 + len) return null
        val payload = bytes.copyOfRange(5, 5 + len)
        return Frame(cmd, dir, payload)
    }

    /**
     * Parses a CMD_BATTERY (0x01) response frame payload.
     * Verified layout: [flags, leftPercent, rightPercent, casePercent]
     */
    fun parseBattery(frame: Frame): BatteryStatus? {
        if (frame.command != CMD_BATTERY || frame.payload.size < 4) return null
        val flags = frame.payload[0].toInt() and 0xFF
        val left = (frame.payload[1].toInt() and 0xFF).takeIf { it in 0..100 }
        val right = (frame.payload[2].toInt() and 0xFF).takeIf { it in 0..100 }
        val case = (frame.payload[3].toInt() and 0xFF).takeIf { it in 0..100 }
        return BatteryStatus(flags, left, right, case)
    }

    /** Returns true if a command ACK payload is empty or starts with status 0x00. */
    fun parseAckOk(frame: Frame): Boolean =
        frame.payload.isEmpty() || (frame.payload[0].toInt() and 0xFF) == 0

    /** Parses a CMD_GET_DOUYIN_MODE (0x27) response payload: [status, mode]. */
    fun parseDouyinMode(frame: Frame): Boolean? {
        if (frame.command != CMD_GET_DOUYIN_MODE || frame.payload.size < 2) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        return (frame.payload[1].toInt() and 0xFF) != 0
    }

    /** Parses a CMD_GET_VOLUME (0x0B) response payload: [status, volume]. */
    fun parseVolume(frame: Frame): Int? {
        if (frame.command != CMD_GET_VOLUME || frame.payload.size < 2) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        return (frame.payload[1].toInt() and 0xFF).coerceIn(0, 100)
    }

    /** Parses a CMD_IS_SUPPORT_ANC (0x03) response payload: [status, supported]. */
    fun parseAncSupport(frame: Frame): Boolean? {
        if (frame.command != CMD_IS_SUPPORT_ANC || frame.payload.size < 2) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        return (frame.payload[1].toInt() and 0xFF) != 0
    }

    /** Parses a CMD_GET_EQ (0x02) response payload: [status, presetId]. */
    fun parseEqPreset(frame: Frame): Int? {
        if (frame.command != CMD_GET_EQ || frame.payload.size < 2) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        return frame.payload[1].toInt() and 0xFF
    }

    /** Parses a CMD_GET_KEY_SETTING (0x05) payload: [status, L1, L2, L3, L4, R1, R2, R3, R4]. */
    fun parseKeySettings(frame: Frame): Map<Pair<Ear, Press>, TouchAction>? {
        if (frame.command != CMD_GET_KEY_SETTING || frame.payload.size < 9) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        val p = frame.payload
        return buildMap {
            put(Ear.Left to Press.Single, touchActionFromCode(p[1].toInt()))
            put(Ear.Left to Press.Double, touchActionFromCode(p[2].toInt()))
            put(Ear.Left to Press.Triple, touchActionFromCode(p[3].toInt()))
            if ((p[4].toInt() and 0xFF) != 0xFF) put(Ear.Left to Press.Long, touchActionFromCode(p[4].toInt()))
            put(Ear.Right to Press.Single, touchActionFromCode(p[5].toInt()))
            put(Ear.Right to Press.Double, touchActionFromCode(p[6].toInt()))
            put(Ear.Right to Press.Triple, touchActionFromCode(p[7].toInt()))
            if ((p[8].toInt() and 0xFF) != 0xFF) put(Ear.Right to Press.Long, touchActionFromCode(p[8].toInt()))
        }
    }

    /** Screen parameters returned by CMD_GET_WALLPAPER_INFO (0x18). */
    data class WallpaperScreenInfo(
        val width: Int,
        val height: Int,
        val mtu: Int,
        val rotationDegrees: Int,
    ) {
        /** Max image payload bytes per CMD 0x1A small packet (matches AuraIntelli `mtu - 15`). */
        val smallChunkPayload: Int get() = (mtu - WALLPAPER_HEADER_OVERHEAD).coerceIn(20, 240)
    }

    /** Big-pack ACK returned by CMD_WALLPAPER_BIG_PACK (0x1A). */
    data class WallpaperPackAck(
        val status: Int,
        val packetIndex: Int,
    ) {
        val isContinue: Boolean get() = status == WALLPAPER_PACK_ACK_CONTINUE
        val isComplete: Boolean get() = status == WALLPAPER_PACK_ACK_COMPLETE
    }

    private fun readU16Le(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun writeU16Le(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun writeI32Le(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        out[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        out[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    /**
     * Parses CMD_GET_WALLPAPER_INFO (0x18) response.
     * In the full frame (`[88 88 18 02 LEN ...payload]`), AuraIntelli reads:
     *   width LE  @ frame[6..7]   -> payload[1..2]
     *   height LE @ frame[8..9]   -> payload[3..4]
     *   mtu LE    @ frame[12..13] -> payload[7..8]
     *   rotation  @ frame[20]     -> payload[15] (1=90°, 2=180°, 3=270°, else 0°)
     */
    fun parseWallpaperInfo(frame: Frame): WallpaperScreenInfo? {
        if (frame.command != CMD_GET_WALLPAPER_INFO || frame.payload.size < 16) return null
        val p = frame.payload
        val width = readU16Le(p, 1)
        val height = readU16Le(p, 3)
        val mtu = readU16Le(p, 7)
        if (width <= 0 || height <= 0 || mtu <= WALLPAPER_HEADER_OVERHEAD) return null
        val rotation = when (p[15].toInt() and 0xFF) {
            1 -> 90
            2 -> 180
            3 -> 270
            else -> 0
        }
        return WallpaperScreenInfo(width = width, height = height, mtu = mtu, rotationDegrees = rotation)
    }

    /** 16-bit unsigned byte sum modulo 0x10000 (matches AuraIntelli `lxWallpaper/a.calculateChecksum`). */
    fun calculateWallpaperChecksum(data: ByteArray): Short {
        var sum = 0
        for (b in data) {
            sum += b.toInt() and 0xFF
        }
        return (sum and 0xFFFF).toShort()
    }

    /** Splits BMP bytes into 4096-byte big packs. */
    fun wallpaperBigPacks(bmpBytes: ByteArray): List<ByteArray> {
        if (bmpBytes.isEmpty()) return emptyList()
        val packs = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < bmpBytes.size) {
            val end = (offset + WALLPAPER_BIG_PACK_SIZE).coerceAtMost(bmpBytes.size)
            packs.add(bmpBytes.copyOfRange(offset, end))
            offset = end
        }
        return packs
    }

    /** Counts total CMD 0x1A small packets across all 4096-byte big packs. */
    fun totalWallpaperSmallPackets(bmpBytes: ByteArray, smallChunkPayload: Int): Int {
        require(smallChunkPayload > 0) { "smallChunkPayload must be > 0" }
        var total = 0
        for (pack in wallpaperBigPacks(bmpBytes)) {
            total += (pack.size + smallChunkPayload - 1) / smallChunkPayload
        }
        return total
    }

    /**
     * Encodes CMD_WALLPAPER_INFO (0x19) — matches AuraIntelli `BleManager.sendWallPaperInfo`.
     * Payload (10 bytes, LITTLE_ENDIAN):
     *   [0..1] totalSmallPackets (u16 LE)
     *   [2..5] totalSizeBytes    (i32 LE)
     *   [6]    0x00
     *   [7..8] fileChecksum      (u16 LE, 16-bit byte sum)
     *   [9]    0x01
     */
    fun encodeWallpaperInfo(totalSmallPackets: Int, totalSize: Int, fileChecksum: Short): ByteArray {
        val payload = ByteArray(10)
        writeU16Le(payload, 0, totalSmallPackets)
        writeI32Le(payload, 2, totalSize)
        payload[6] = 0x00
        writeU16Le(payload, 7, fileChecksum.toInt() and 0xFFFF)
        payload[9] = 0x01
        return encode(CMD_WALLPAPER_INFO, payload)
    }

    /**
     * Encodes CMD_WALLPAPER_BIG_PACK (0x1A) — matches AuraIntelli `BleManager.sendWallPaperData`.
     * Payload (10 + chunk.size bytes, LITTLE_ENDIAN):
     *   [0..1] packetIndex     (u16 LE, 1-based)
     *   [2..5] bytesSent       (i32 LE, cumulative bytes including this chunk)
     *   [6]    progressPercent (0..100)
     *   [7]    0x00
     *   [8..9] bigPackChecksum (u16 LE, 16-bit byte sum of current 4096-byte big pack)
     *   [10..] chunk
     */
    fun encodeWallpaperData(
        packetIndex: Int,
        bytesSent: Int,
        progressPercent: Int,
        bigPackChecksum: Short,
        chunk: ByteArray,
    ): ByteArray {
        val payload = ByteArray(WALLPAPER_SUB_HEADER_SIZE + chunk.size)
        writeU16Le(payload, 0, packetIndex)
        writeI32Le(payload, 2, bytesSent)
        payload[6] = progressPercent.coerceIn(0, 100).toByte()
        payload[7] = 0x00
        writeU16Le(payload, 8, bigPackChecksum.toInt() and 0xFFFF)
        chunk.copyInto(payload, destinationOffset = WALLPAPER_SUB_HEADER_SIZE)
        return encode(CMD_WALLPAPER_BIG_PACK, payload)
    }

    /**
     * Parses CMD_WALLPAPER_INFO (0x19) response (`frame[5]` == `payload[0]`).
     * Returns true when device replies 0x02 (ready to accept 0x1A chunks).
     */
    fun parseWallpaperInfoAck(frame: Frame): Boolean? {
        if (frame.command != CMD_WALLPAPER_INFO || frame.payload.isEmpty()) return null
        return (frame.payload[0].toInt() and 0xFF) == WALLPAPER_INFO_READY_STATUS
    }

    /**
     * Parses CMD_WALLPAPER_BIG_PACK (0x1A) response.
     * In the full frame, AuraIntelli reads status @ frame[7] (`payload[2]`)
     * and echoed packetIndex LE @ frame[8..9] (`payload[3..4]`).
     * status 0x00 = send next big pack, 0x01 = transfer complete.
     */
    fun parseWallpaperBigPackAck(frame: Frame): WallpaperPackAck? {
        if (frame.command != CMD_WALLPAPER_BIG_PACK || frame.payload.size < 5) return null
        val status = frame.payload[2].toInt() and 0xFF
        val packetIndex = readU16Le(frame.payload, 3)
        return WallpaperPackAck(status = status, packetIndex = packetIndex)
    }

    /**
     * Encodes ARGB pixels into AuraIntelli's exact RGB565 BMP format (`BITMAPV3INFOHEADER` / BI_BITFIELDS,
     * 14-byte file header + 56-byte info header + bottom-to-top little-endian RGB565 pixel rows).
     */
    fun encodeRgb565Bmp(argbPixels: IntArray, width: Int, height: Int): ByteArray {
        require(width > 0 && height > 0) { "Invalid image dimensions ${width}x${height}" }
        require(argbPixels.size >= width * height) { "Pixel array too small for ${width}x${height}" }

        val pixelDataSize = width * height * 2
        val totalSize = 14 + 56 + pixelDataSize
        val out = ByteArray(totalSize)

        // 14-byte BMP file header (addBMPImageHeader)
        out[0] = 0x42 // 'B'
        out[1] = 0x4D // 'M'
        writeI32Le(out, 2, totalSize)
        // [6..9] reserved = 0
        out[10] = 0x46 // 70 = 14 + 56 pixel data offset

        // 56-byte BMP info header (addBMPImageInfosHeader)
        writeI32Le(out, 14, 56)         // biSize = 56
        writeI32Le(out, 18, width)      // biWidth
        writeI32Le(out, 22, height)     // biHeight
        out[26] = 1                     // biPlanes = 1
        out[28] = 16                    // biBitCount = 16 (RGB565)
        out[30] = 3                     // biCompression = BI_BITFIELDS
        out[38] = 0xE0.toByte()         // biXPelsPerMeter (matches AuraIntelli)
        out[39] = 0x01
        out[42] = 0x02                  // biYPelsPerMeter (matches AuraIntelli)
        out[43] = 0x03
        // Red mask 0x0000F800
        out[54] = 0x00
        out[55] = 0xF8.toByte()
        // Green mask 0x000007E0
        out[58] = 0xE0.toByte()
        out[59] = 0x07
        // Blue mask 0x0000001F
        out[62] = 0x1F
        // Alpha mask = 0

        // Bottom-to-top RGB565 LE pixel data (addBMP_RGB_5652)
        var dst = 70
        for (row in height - 1 downTo 0) {
            val rowOffset = row * width
            for (col in 0 until width) {
                val pixel = argbPixels[rowOffset + col]
                val r = (pixel ushr 16) and 0xFF
                val g = (pixel ushr 8) and 0xFF
                val b = pixel and 0xFF
                val rgb565 = ((r ushr 3) shl 11) or ((g ushr 2) shl 5) or (b ushr 3)
                out[dst] = (rgb565 and 0xFF).toByte()
                out[dst + 1] = ((rgb565 ushr 8) and 0xFF).toByte()
                dst += 2
            }
        }
        return out
    }

    /**
     * Incremental frame reader for BLE notify chunks (handles fragmentation and coalesced frames).
     */
    class FrameReader {
        private var buffer = ByteArray(0)

        fun feed(chunk: ByteArray, length: Int = chunk.size): List<Frame> {
            if (length <= 0) return emptyList()
            val next = ByteArray(buffer.size + length)
            buffer.copyInto(next, 0)
            chunk.copyInto(next, buffer.size, 0, length)
            buffer = next

            val frames = mutableListOf<Frame>()
            var offset = 0
            while (offset + 5 <= buffer.size) {
                if (buffer[offset] != HEADER_0 || buffer[offset + 1] != HEADER_1) {
                    offset++
                    continue
                }
                val len = buffer[offset + 4].toInt() and 0xFF
                val frameEnd = offset + 5 + len
                if (frameEnd > buffer.size) break
                val cmd = buffer[offset + 2].toInt() and 0xFF
                val dir = buffer[offset + 3].toInt() and 0xFF
                val payload = buffer.copyOfRange(offset + 5, frameEnd)
                frames.add(Frame(cmd, dir, payload))
                offset = frameEnd
            }
            if (offset > 0) {
                buffer = if (offset >= buffer.size) ByteArray(0) else buffer.copyOfRange(offset, buffer.size)
            }
            return frames
        }
    }
}
