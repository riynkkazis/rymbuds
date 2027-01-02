package com.blazify.buds.core.jieli

import kotlin.test.Test
import kotlin.test.assertEquals

/** Messages as recorded between an Ultima Boom Sleek and its maker's app. */
class RcspTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()
    private fun ByteArray.text() = joinToString(" ") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    @Test
    fun choosingRockIsTheSameMessageTheAppSends() {
        val rock = Rcsp(Rcsp.COMMAND, 0x08, hex("36 ff 0c 04 01 00 00 00 00 00 00 00 00 00 00"))
        assertEquals("fe dc ba c0 08 00 0f 36 ff 0c 04 01 00 00 00 00 00 00 00 00 00 00 ef", Rcsp.encode(rock).text())
    }

    @Test
    fun readsAnswersAndNewsSplitAcrossReads() {
        val bytes = hex("fe dc ba 00 08 00 02 00 36 ef fe dc ba 80 09 00 0f 07 ff 0c 04 01 fe 00 02 04 fe fe 00 00 04 04 ef")
        val reader = Rcsp.Reader()
        val first = reader.feed(bytes.copyOfRange(0, 12), 12)
        val rest = reader.feed(bytes.copyOfRange(12, bytes.size), bytes.size - 12)
        assertEquals(1, first.size)
        assertEquals(true, first[0].isAnswer)
        assertEquals(1, rest.size)
        assertEquals(0x09, rest[0].opcode)
        assertEquals(true, rest[0].isNews)
    }

    @Test
    fun vivanGt8NoiseControlPacketsMatchCapture() {
        val normal = Rcsp(Rcsp.COMMAND, 0x08, hex("01 ff 0a 0d 00 00 00 00 00 00 00 00 00"))
        assertEquals("fe dc ba c0 08 00 0d 01 ff 0a 0d 00 00 00 00 00 00 00 00 00 ef", Rcsp.encode(normal).text())

        val anc = Rcsp(Rcsp.COMMAND, 0x08, hex("02 ff 0a 0d 01 40 00 40 00 40 00 40 00"))
        assertEquals("fe dc ba c0 08 00 0d 02 ff 0a 0d 01 40 00 40 00 40 00 40 00 ef", Rcsp.encode(anc).text())

        val transparency = Rcsp(Rcsp.COMMAND, 0x08, hex("03 ff 0a 0d 02 40 00 40 00 40 00 40 00"))
        assertEquals("fe dc ba c0 08 00 0d 03 ff 0a 0d 02 40 00 40 00 40 00 40 00 ef", Rcsp.encode(transparency).text())
    }

    @Test
    fun vivanGt8GameAndFindPacketsMatchCapture() {
        val gameOff = Rcsp(Rcsp.COMMAND, 0xC0, hex("04 02 05 01"))
        val gameOn = Rcsp(Rcsp.COMMAND, 0xC0, hex("05 02 05 02"))
        assertEquals("fe dc ba c0 c0 00 04 04 02 05 01 ef", Rcsp.encode(gameOff).text())
        assertEquals("fe dc ba c0 c0 00 04 05 02 05 02 ef", Rcsp.encode(gameOn).text())

        val findStop = Rcsp(Rcsp.COMMAND, 0x19, hex("06 01 00 00 00 00 01"))
        val findPlay = Rcsp(Rcsp.COMMAND, 0x19, hex("07 01 01 00 00 00 01"))
        assertEquals("fe dc ba c0 19 00 07 06 01 00 00 00 00 01 ef", Rcsp.encode(findStop).text())
        assertEquals("fe dc ba c0 19 00 07 07 01 01 00 00 00 01 ef", Rcsp.encode(findPlay).text())
    }

    @Test
    fun vivanGt8TripleTapAndBatteryQueryMatchCapture() {
        val tripleRightAnc = Rcsp(Rcsp.COMMAND, 0xC0, hex("08 04 02 02 03 0c"))
        assertEquals("fe dc ba c0 c0 00 06 08 04 02 02 03 0c ef", Rcsp.encode(tripleRightAnc).text())

        val batteryQuery = Rcsp(Rcsp.COMMAND, 0xC1, hex("09 ff ff ff ff"))
        assertEquals("fe dc ba c0 c1 00 05 09 ff ff ff ff ef", Rcsp.encode(batteryQuery).text())
    }
}
