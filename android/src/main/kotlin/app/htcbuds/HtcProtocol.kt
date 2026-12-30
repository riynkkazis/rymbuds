package app.htcbuds

/**
 * Verified BLE GATT protocol constants and frame codec for HTC NE40 / Bluetrum 0x0642
 * (AuraIntelli 0x88 0x88 protocol).
 *
 * Frame layout:
 *   [0x88, 0x88, CMD, DIR, LEN, ...PAYLOAD]
 * DIR: 0x01 = App -> Earbuds, 0x02 = Earbuds -> App.
 */
object HtcProtocol {
    const val SERVICE_UUID = "0000df97-0000-1000-8000-00805f9b34fb"
    const val WRITE_UUID = "0000df98-0000-1000-8000-00805f9b34fb"
    const val NOTIFY_UUID = "0000df99-0000-1000-8000-00805f9b34fb"
    const val ADV_SERVICE_UUID = "0000fdb3-0000-1000-8000-00805f9b34fb"

    // AuraIntelli Ai01BleUuids TWS-LX profile: FDB3 service, FF17 write, FF18 notify.
    const val TWS_LX_WRITE_UUID = "0000ff17-0000-1000-8000-00805f9b34fb"
    const val TWS_LX_NOTIFY_UUID = "0000ff18-0000-1000-8000-00805f9b34fb"

    const val CCCD_UUID = "00002902-0000-1000-8000-00805f9b34fb"
    const val BLUETRUM_MFG_ID = 0x0642

    const val HEADER_0: Byte = 0x88.toByte()
    const val HEADER_1: Byte = 0x88.toByte()

    const val DIR_APP_TO_BUDS = 0x01
    const val DIR_BUDS_TO_APP = 0x02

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
    const val CMD_GET_DOUYIN_MODE = 0x27
    const val CMD_SET_DOUYIN_MODE = 0x31

    const val WALLPAPER_BIG_PACK_SIZE = 4096
    const val WALLPAPER_SUB_HEADER_SIZE = 10
    const val WALLPAPER_HEADER_OVERHEAD = 15
    const val WALLPAPER_INFO_READY_STATUS = 0x02
    const val WALLPAPER_PACK_ACK_CONTINUE = 0x00
    const val WALLPAPER_PACK_ACK_COMPLETE = 0x01

    enum class Ear(val label: String) { Left("Kiri (L)"), Right("Kanan (R)") }
    enum class Press(val label: String) {
        Single("Ketuk 1×"),
        Double("Ketuk 2×"),
        Triple("Ketuk 3×"),
        Long("Tekan Lama"),
    }

    enum class TouchAction(val code: Int, val label: String) {
        None(0x00, "Tidak ada"),
        Recall(0x01, "Panggil ulang"),
        VoiceAssistant(0x02, "Asisten suara"),
        PreviousSong(0x03, "Lagu sebelumnya"),
        NextSong(0x04, "Lagu berikutnya"),
        VolumeUp(0x05, "Volume +"),
        VolumeDown(0x06, "Volume −"),
        PlayPause(0x07, "Play / Pause"),
        GamingMode(0x08, "Mode Game"),
        ;

        companion object {
            fun fromCode(code: Int): TouchAction =
                entries.firstOrNull { it.code == (code and 0xFF) } ?: None
        }
    }

    data class EqPreset(val id: Int, val name: String)

    val EQ_PRESETS = listOf(
        EqPreset(0, "Normal"),
        EqPreset(1, "Rock"),
        EqPreset(2, "Pop"),
        EqPreset(3, "Classic"),
        EqPreset(4, "Jazz"),
    )

    val AVAILABLE_TOUCH_ACTIONS = listOf(
        TouchAction.PlayPause,
        TouchAction.PreviousSong,
        TouchAction.NextSong,
        TouchAction.VolumeUp,
        TouchAction.VolumeDown,
        TouchAction.VoiceAssistant,
        TouchAction.GamingMode,
        TouchAction.None,
    )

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
    )

    data class BatteryStatus(
        val flags: Int,
        val left: Int?,
        val right: Int?,
        val case: Int?,
    )

    data class WallpaperScreenInfo(
        val width: Int,
        val height: Int,
        val mtu: Int,
        val rotationDegrees: Int,
    ) {
        val smallChunkPayload: Int get() = (mtu - WALLPAPER_HEADER_OVERHEAD).coerceIn(20, 240)
    }

    data class WallpaperPackAck(
        val status: Int,
        val packetIndex: Int,
    ) {
        val isContinue: Boolean get() = status == WALLPAPER_PACK_ACK_CONTINUE
        val isComplete: Boolean get() = status == WALLPAPER_PACK_ACK_COMPLETE
    }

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
    fun setAncMode(mode: Int): ByteArray = encode(CMD_SET_ANC, byteArrayOf(mode.toByte()))
    fun setKeySetting(ear: Ear, press: Press, action: TouchAction): ByteArray =
        encode(CMD_SET_KEY_SETTING, byteArrayOf(keySlotId(ear, press).toByte(), action.code.toByte()))
    fun updateDeviceName(name: String): ByteArray = encode(CMD_UPDATE_DEVICE_NAME, name.encodeToByteArray())
    fun searchDevice(ring: Boolean): ByteArray = encode(CMD_SEARCH_DEVICE, byteArrayOf(if (ring) 0x02 else 0x01))
    fun getVolume(): ByteArray = encode(CMD_GET_VOLUME)
    fun setVolume(value: Int): ByteArray = encode(CMD_SET_VOLUME, byteArrayOf(value.coerceIn(0, 100).toByte()))
    fun getDeviceStatus(): ByteArray = encode(CMD_GET_DEVICE_STATUS)
    fun resetFactory(): ByteArray = encode(CMD_RESET_FACTORY)
    fun enterSleepMusic(): ByteArray = encode(CMD_ENTER_SLEEP_MUSIC)
    fun exitSleepMusic(): ByteArray = encode(CMD_EXIT_SLEEP_MUSIC)
    fun getWallPaperInfo(): ByteArray = encode(CMD_GET_WALLPAPER_INFO)
    fun getDouyinMode(): ByteArray = encode(CMD_GET_DOUYIN_MODE)
    fun setDouyinMode(enabled: Boolean): ByteArray = encode(CMD_SET_DOUYIN_MODE, byteArrayOf(if (enabled) 0x01 else 0x00))

    fun parseAckOk(frame: Frame): Boolean =
        frame.payload.isEmpty() || (frame.payload[0].toInt() and 0xFF) == 0

    fun parseBattery(frame: Frame): BatteryStatus? {
        if (frame.command != CMD_BATTERY || frame.payload.size < 4) return null
        val flags = frame.payload[0].toInt() and 0xFF
        val left = (frame.payload[1].toInt() and 0xFF).takeIf { it in 0..100 }
        val right = (frame.payload[2].toInt() and 0xFF).takeIf { it in 0..100 }
        val case = (frame.payload[3].toInt() and 0xFF).takeIf { it in 0..100 }
        return BatteryStatus(flags, left, right, case)
    }

    fun parseEqPreset(frame: Frame): Int? {
        if (frame.command != CMD_GET_EQ || frame.payload.size < 2) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        return frame.payload[1].toInt() and 0xFF
    }

    fun parseAncSupport(frame: Frame): Boolean? {
        if (frame.command != CMD_IS_SUPPORT_ANC || frame.payload.size < 2) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        return (frame.payload[1].toInt() and 0xFF) != 0
    }

    fun parseAncState(frame: Frame): Int? {
        if (frame.command != CMD_GET_ANC || frame.payload.size < 2) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        return frame.payload[1].toInt() and 0xFF
    }

    fun parseVolume(frame: Frame): Int? {
        if (frame.command != CMD_GET_VOLUME || frame.payload.size < 2) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        return (frame.payload[1].toInt() and 0xFF).coerceIn(0, 100)
    }

    fun parseDouyinMode(frame: Frame): Boolean? {
        if (frame.command != CMD_GET_DOUYIN_MODE || frame.payload.size < 2) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        return (frame.payload[1].toInt() and 0xFF) != 0
    }

    fun parseKeySettings(frame: Frame): Map<Pair<Ear, Press>, TouchAction>? {
        if (frame.command != CMD_GET_KEY_SETTING || frame.payload.size < 9) return null
        if ((frame.payload[0].toInt() and 0xFF) != 0) return null
        val p = frame.payload
        return buildMap {
            put(Ear.Left to Press.Single, TouchAction.fromCode(p[1].toInt()))
            put(Ear.Left to Press.Double, TouchAction.fromCode(p[2].toInt()))
            put(Ear.Left to Press.Triple, TouchAction.fromCode(p[3].toInt()))
            if ((p[4].toInt() and 0xFF) != 0xFF) put(Ear.Left to Press.Long, TouchAction.fromCode(p[4].toInt()))
            put(Ear.Right to Press.Single, TouchAction.fromCode(p[5].toInt()))
            put(Ear.Right to Press.Double, TouchAction.fromCode(p[6].toInt()))
            put(Ear.Right to Press.Triple, TouchAction.fromCode(p[7].toInt()))
            if ((p[8].toInt() and 0xFF) != 0xFF) put(Ear.Right to Press.Long, TouchAction.fromCode(p[8].toInt()))
        }
    }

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

    fun calculateWallpaperChecksum(data: ByteArray): Short {
        var sum = 0
        for (b in data) sum += b.toInt() and 0xFF
        return (sum and 0xFFFF).toShort()
    }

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

    fun totalWallpaperSmallPackets(bmpBytes: ByteArray, smallChunkPayload: Int): Int {
        require(smallChunkPayload > 0)
        var total = 0
        for (pack in wallpaperBigPacks(bmpBytes)) {
            total += (pack.size + smallChunkPayload - 1) / smallChunkPayload
        }
        return total
    }

    fun encodeWallpaperInfo(totalSmallPackets: Int, totalSize: Int, fileChecksum: Short): ByteArray {
        val payload = ByteArray(10)
        writeU16Le(payload, 0, totalSmallPackets)
        writeI32Le(payload, 2, totalSize)
        payload[6] = 0x00
        writeU16Le(payload, 7, fileChecksum.toInt() and 0xFFFF)
        payload[9] = 0x01
        return encode(CMD_WALLPAPER_INFO, payload)
    }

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

    fun parseWallpaperInfoAck(frame: Frame): Boolean? {
        if (frame.command != CMD_WALLPAPER_INFO || frame.payload.isEmpty()) return null
        return (frame.payload[0].toInt() and 0xFF) == WALLPAPER_INFO_READY_STATUS
    }

    fun parseWallpaperBigPackAck(frame: Frame): WallpaperPackAck? {
        if (frame.command != CMD_WALLPAPER_BIG_PACK || frame.payload.size < 5) return null
        return WallpaperPackAck(
            status = frame.payload[2].toInt() and 0xFF,
            packetIndex = readU16Le(frame.payload, 3),
        )
    }

    fun encodeRgb565Bmp(argbPixels: IntArray, width: Int, height: Int): ByteArray {
        require(width > 0 && height > 0)
        require(argbPixels.size >= width * height)
        val pixelDataSize = width * height * 2
        val totalSize = 14 + 56 + pixelDataSize
        val out = ByteArray(totalSize)

        out[0] = 0x42
        out[1] = 0x4D
        writeI32Le(out, 2, totalSize)
        out[10] = 0x46

        writeI32Le(out, 14, 56)
        writeI32Le(out, 18, width)
        writeI32Le(out, 22, height)
        out[26] = 1
        out[28] = 16
        out[30] = 3
        out[38] = 0xE0.toByte()
        out[39] = 0x01
        out[42] = 0x02
        out[43] = 0x03
        out[54] = 0x00
        out[55] = 0xF8.toByte()
        out[58] = 0xE0.toByte()
        out[59] = 0x07
        out[62] = 0x1F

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

    fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it) }

    fun parseHex(input: String): ByteArray? {
        val clean = input.replace(Regex("[^0-9a-fA-F]"), "")
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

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
