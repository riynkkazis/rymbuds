package com.vivan.gt8.protocol

/**
 * Verified JieLi RCSP protocol builders & parsers captured from VIVAN Infinity GT8
 * (Bluetooth Classic RFCOMM channel 2).
 *
 * Frame format:
 *   FE DC BA | <flags> | <opcode> | <len 2B BE> | <sn> | <payload...> | EF
 */
object RcspProtocol {

    val HEADER = byteArrayOf(0xFE.toByte(), 0xDC.toByte(), 0xBA.toByte())
    const val END_BYTE: Byte = 0xEF.toByte()

    const val FLAG_CMD: Byte = 0xC0.toByte()
    const val FLAG_RESP: Byte = 0x00.toByte()
    const val FLAG_PUSH: Byte = 0x80.toByte()

    const val OP_SYSTEM_INFO: Byte = 0x07
    const val OP_NOISE_OR_EQ: Byte = 0x08
    const val OP_FIND_DEVICE: Byte = 0x19
    const val OP_SET_ADV_INFO: Byte = 0xC0.toByte()
    const val OP_GET_ADV_INFO: Byte = 0xC1.toByte()
    const val OP_PUSH_ADV_INFO: Byte = 0xC2.toByte()

    enum class NoiseMode(val code: Byte) {
        NORMAL(0x00),
        ANC(0x01),
        TRANSPARENCY(0x02)
    }

    enum class EarSide(val code: Byte) {
        LEFT(0x01),
        RIGHT(0x02)
    }

    enum class TapGesture(val code: Byte) {
        SINGLE(0x01),
        DOUBLE(0x02),
        TRIPLE(0x03)
    }

    enum class TouchAction(val code: Byte) {
        NONE(0x00),
        VOICE_ASSISTANT(0x02),
        PREVIOUS_TRACK(0x03),
        NEXT_TRACK(0x04),
        PLAY_PAUSE(0x05),
        VOLUME_UP(0x09),
        VOLUME_DOWN(0x0A),
        GAME_MODE(0x0B),
        CYCLE_ANC(0x0C)
    }

    val EQ_FREQUENCIES = listOf("31", "63", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")

    // Values verified directly from captured VIVAN Infinity GT8 traffic (TX 0x08 + RX 0x07)
    val CAPTURED_EQ_VALUES: Map<Byte, IntArray> = mapOf(
        0x09.toByte() to intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),            // Default / Flat
        0x01.toByte() to intArrayOf(0, 2, 3, -5, 0, 0, 3, 0, 3, 0),           // Classic (from 0x07)
        0x02.toByte() to intArrayOf(3, 1, 0, -2, -4, -4, -2, 0, 1, 2),        // Pop
        0x03.toByte() to intArrayOf(-2, 0, 2, 4, -2, -2, 0, 0, 4, 4),         // Rock
        0x04.toByte() to intArrayOf(0, 0, 0, 4, 4, 4, 0, 2, 3, 4),            // Jazz
        0x05.toByte() to intArrayOf(-2, 0, 0, 2, 2, 0, 0, 0, 4, 4),           // Country
        0x06.toByte() to intArrayOf(-3, 6, -3, 3, -2, 0, 4, 7, 9, 10),        // Blues
        0x07.toByte() to intArrayOf(0, 0, 0, 0, 0, 0, -6, -6, -6, -8),        // Classic 2
        0x08.toByte() to intArrayOf(0, 2, 3, -5, -3, 0, 0, 0, 4, 0)           // Classic / Harp (from 0x07)
    )

    fun buildFrame(opcode: Byte, sn: Byte, payload: ByteArray, flags: Byte = FLAG_CMD): ByteArray {
        val len = 1 + payload.size
        val out = ByteArray(3 + 1 + 1 + 2 + len + 1)
        out[0] = HEADER[0]
        out[1] = HEADER[1]
        out[2] = HEADER[2]
        out[3] = flags
        out[4] = opcode
        out[5] = ((len ushr 8) and 0xFF).toByte()
        out[6] = (len and 0xFF).toByte()
        out[7] = sn
        System.arraycopy(payload, 0, out, 8, payload.size)
        out[out.size - 1] = END_BYTE
        return out
    }

    /** FE DC BA C0 08 00 0D <sn> FF 0A 0D <mode> <8 bytes> EF */
    fun setNoiseMode(sn: Byte, mode: NoiseMode): ByteArray {
        val tail = if (mode == NoiseMode.NORMAL) {
            byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
        } else {
            byteArrayOf(0x40, 0x00, 0x40, 0x00, 0x40, 0x00, 0x40, 0x00)
        }
        val payload = byteArrayOf(0xFF.toByte(), 0x0A, 0x0D, mode.code) + tail
        return buildFrame(OP_NOISE_OR_EQ, sn, payload)
    }

    /** FE DC BA C0 C0 00 04 <sn> 02 05 <01=OFF, 02=ON> EF */
    fun setGameMode(sn: Byte, enabled: Boolean): ByteArray {
        val state: Byte = if (enabled) 0x02 else 0x01
        return buildFrame(OP_SET_ADV_INFO, sn, byteArrayOf(0x02, 0x05, state))
    }

    /** FE DC BA C0 19 00 07 <sn> 01 <00=Stop, 01=Play> 00 00 00 01 EF */
    fun setFindEarbuds(sn: Byte, playing: Boolean): ByteArray {
        val state: Byte = if (playing) 0x01 else 0x00
        return buildFrame(OP_FIND_DEVICE, sn, byteArrayOf(0x01, state, 0x00, 0x00, 0x00, 0x01))
    }

    /** FE DC BA C0 C0 00 06 <sn> 04 02 <side> <gesture> <action> EF */
    fun setTouchControl(sn: Byte, side: EarSide, gesture: TapGesture, action: TouchAction): ByteArray {
        return buildFrame(
            OP_SET_ADV_INFO,
            sn,
            byteArrayOf(0x04, 0x02, side.code, gesture.code, action.code)
        )
    }

    /** FE DC BA C0 08 00 0F <sn> FF 0C 04 <preset> <10 signed int8> EF */
    fun setEq(sn: Byte, presetId: Byte, bands: IntArray): ByteArray {
        require(bands.size == 10) { "EQ requires exactly 10 bands" }
        val payload = ByteArray(14)
        payload[0] = 0xFF.toByte()
        payload[1] = 0x0C
        payload[2] = 0x04
        payload[3] = presetId
        for (i in 0 until 10) {
            payload[4 + i] = bands[i].coerceIn(-12, 12).toByte()
        }
        return buildFrame(OP_NOISE_OR_EQ, sn, payload)
    }

    /** FE DC BA C0 C1 00 05 <sn> FF FF FF FF EF */
    fun queryAdvInfo(sn: Byte): ByteArray =
        buildFrame(
            OP_GET_ADV_INFO,
            sn,
            byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
        )

    data class BatteryState(val left: Int?, val right: Int?, val caseBattery: Int?)

    /**
     * Parses L / R / Case battery from either:
     * - 0xC1 response containing TLV `04 00 <L> <R> <Case>`
     * - 0xC2 periodic push ending in `<L> <R> <Case> <checksum> EF`
     *
     * Note: <Case> is 0x00 when earbuds are out of the charging case and 1..100 when reported.
     */
    fun parseBatteryFromFrame(frame: ByteArray): BatteryState? {
        if (frame.size < 10) return null
        if (frame[0] != HEADER[0] || frame[1] != HEADER[1] || frame[2] != HEADER[2]) return null
        val opcode = frame[4]

        return when (opcode) {
            OP_GET_ADV_INFO -> {
                for (i in 8 until frame.size - 4) {
                    if (frame[i] == 0x04.toByte() && frame[i + 1] == 0x00.toByte()) {
                        val l = frame[i + 2].toInt() and 0x7F
                        val r = frame[i + 3].toInt() and 0x7F
                        val c = frame[i + 4].toInt() and 0x7F
                        return BatteryState(
                            left = l.takeIf { it in 1..100 },
                            right = r.takeIf { it in 1..100 },
                            caseBattery = c.takeIf { it in 1..100 }
                        )
                    }
                }
                null
            }

            OP_PUSH_ADV_INFO -> {
                if (frame.size >= 27) {
                    val l = frame[frame.size - 5].toInt() and 0x7F
                    val r = frame[frame.size - 4].toInt() and 0x7F
                    val c = frame[frame.size - 3].toInt() and 0x7F
                    BatteryState(
                        left = l.takeIf { it in 1..100 },
                        right = r.takeIf { it in 1..100 },
                        caseBattery = c.takeIf { it in 1..100 }
                    )
                } else null
            }

            else -> null
        }
    }
}
