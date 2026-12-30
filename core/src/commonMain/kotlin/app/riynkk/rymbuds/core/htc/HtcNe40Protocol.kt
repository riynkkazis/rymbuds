package app.riynkk.rymbuds.core.htc

/**
 * Verified BLE GATT protocol constants and frame codec for the HTC NE40
 * (Bluetrum 0x0642 / advertising service 0xFDB3 / control service 0xDF97).
 *
 * Frame layout:
 *   [0x88, 0x88, CMD, DIR, LEN, ...PAYLOAD]
 * where DIR is 0x01 for App -> Earbuds and 0x02 for Earbuds -> App.
 *
 * Verified live battery notification from 0xDF99:
 *   88 88 01 02 04 00 3D 64 2E
 *   -> status=0x00, left=61% (0x3D), right=100% (0x64), case=46% (0x2E)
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
    fun setEq(payload: ByteArray): ByteArray = encode(CMD_SET_EQ, payload)
    fun setAnc(payload: ByteArray): ByteArray = encode(CMD_SET_ANC, payload)
    fun setKeySetting(payload: ByteArray): ByteArray = encode(CMD_SET_KEY_SETTING, payload)
    fun updateDeviceName(name: String): ByteArray = encode(CMD_UPDATE_DEVICE_NAME, name.encodeToByteArray())
    fun searchDevice(payload: ByteArray): ByteArray = encode(CMD_SEARCH_DEVICE, payload)
    fun getVolume(): ByteArray = encode(CMD_GET_VOLUME)
    fun setVolume(value: Int): ByteArray = encode(CMD_SET_VOLUME, byteArrayOf(value.coerceIn(0, 100).toByte()))
    fun getDeviceStatus(): ByteArray = encode(CMD_GET_DEVICE_STATUS)
    fun resetFactory(): ByteArray = encode(CMD_RESET_FACTORY)
    fun enterSleepMusic(): ByteArray = encode(CMD_ENTER_SLEEP_MUSIC)
    fun exitSleepMusic(): ByteArray = encode(CMD_EXIT_SLEEP_MUSIC)
    fun getWallPaperInfo(): ByteArray = encode(CMD_GET_WALLPAPER_INFO)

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
