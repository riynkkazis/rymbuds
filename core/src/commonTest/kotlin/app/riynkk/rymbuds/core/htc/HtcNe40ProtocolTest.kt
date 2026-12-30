package app.riynkk.rymbuds.core.htc

import app.riynkk.rymbuds.core.model.Ear
import app.riynkk.rymbuds.core.model.Press
import app.riynkk.rymbuds.core.model.TouchAction
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HtcNe40ProtocolTest {
    @Test
    fun encodesStandardReadCommands() {
        assertContentEquals(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x01, 0x01, 0x00), HtcNe40Protocol.getBattery())
        assertContentEquals(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x02, 0x01, 0x00), HtcNe40Protocol.getEq())
        assertContentEquals(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x03, 0x01, 0x00), HtcNe40Protocol.isSupportAnc())
        assertContentEquals(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x04, 0x01, 0x00), HtcNe40Protocol.getAnc())
        assertContentEquals(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x05, 0x01, 0x00), HtcNe40Protocol.getKeySetting())
        assertContentEquals(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0B, 0x01, 0x00), HtcNe40Protocol.getVolume())
        assertContentEquals(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0E, 0x01, 0x00), HtcNe40Protocol.getDeviceStatus())
        assertContentEquals(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x12, 0x01, 0x00), HtcNe40Protocol.resetFactory())
        assertContentEquals(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x18, 0x01, 0x00), HtcNe40Protocol.getWallPaperInfo())
    }

    @Test
    fun encodesSetVolumeAndUpdateName() {
        assertContentEquals(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0C, 0x01, 0x01, 0x10),
            HtcNe40Protocol.setVolume(16),
        )
        assertContentEquals(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x09, 0x01, 0x04, 'N'.code.toByte(), 'E'.code.toByte(), '4'.code.toByte(), '0'.code.toByte()),
            HtcNe40Protocol.updateDeviceName("NE40"),
        )
    }

    @Test
    fun decodesVerifiedLiveBatteryPacket() {
        val raw = byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x01, 0x02, 0x04, 0x00, 0x3D, 0x64, 0x2E)
        val frame = HtcNe40Protocol.parseFrame(raw)
        assertNotNull(frame)
        assertEquals(HtcNe40Protocol.CMD_BATTERY, frame.command)
        assertEquals(HtcNe40Protocol.DIR_BUDS_TO_APP, frame.direction)

        val battery = HtcNe40Protocol.parseBattery(frame)
        assertNotNull(battery)
        assertEquals(0x00, battery.flags)
        assertEquals(61, battery.left)
        assertEquals(100, battery.right)
        assertEquals(46, battery.case)
    }

    @Test
    fun frameReaderHandlesFragmentedChunksAndNoise() {
        val reader = HtcNe40Protocol.FrameReader()
        val first = reader.feed(byteArrayOf(0xFF.toByte(), 0x88.toByte(), 0x88.toByte(), 0x01, 0x02))
        assertEquals(0, first.size)

        val second = reader.feed(byteArrayOf(0x04, 0x00, 0x3D, 0x64, 0x2E))
        assertEquals(1, second.size)
        val battery = HtcNe40Protocol.parseBattery(second[0])
        assertNotNull(battery)
        assertEquals(61, battery.left)
        assertEquals(100, battery.right)
        assertEquals(46, battery.case)
        assertNull(HtcNe40Protocol.parseBattery(HtcNe40Protocol.Frame(0x02, 0x02, byteArrayOf(0, 1, 2, 3))))
    }

    @Test
    fun encodesSearchDeviceStartAndStop() {
        assertContentEquals(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0A, 0x01, 0x01, 0x01),
            HtcNe40Protocol.searchDevice(true),
        )
        assertContentEquals(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0A, 0x01, 0x01, 0x00),
            HtcNe40Protocol.searchDevice(false),
        )
    }

    @Test
    fun parsesVerifiedLiveKeysEqAncAndAck() {
        val keysFrame = HtcNe40Protocol.parseFrame(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x05, 0x02, 0x09, 0x00, 0x07, 0x07, 0x08, 0xFF.toByte(), 0x07, 0x04, 0x08, 0xFF.toByte()),
        )
        assertNotNull(keysFrame)
        val keys = HtcNe40Protocol.parseKeySettings(keysFrame)
        assertNotNull(keys)
        assertEquals(TouchAction.PlayPause, keys[Ear.Left to Press.Single])
        assertEquals(TouchAction.PlayPause, keys[Ear.Left to Press.Double])
        assertEquals(TouchAction.GamingMode, keys[Ear.Left to Press.Triple])
        assertNull(keys[Ear.Left to Press.Long])
        assertEquals(TouchAction.NextSong, keys[Ear.Right to Press.Double])

        val eqFrame = HtcNe40Protocol.parseFrame(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x02, 0x02, 0x02, 0x00, 0x03))
        assertNotNull(eqFrame)
        assertEquals(3, HtcNe40Protocol.parseEqPreset(eqFrame))

        val ancFrame = HtcNe40Protocol.parseFrame(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x03, 0x02, 0x02, 0x00, 0x00))
        assertNotNull(ancFrame)
        assertEquals(false, HtcNe40Protocol.parseAncSupport(ancFrame))

        val volFrame = HtcNe40Protocol.parseFrame(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0B, 0x02, 0x02, 0x00, 0x0E))
        assertNotNull(volFrame)
        assertEquals(14, HtcNe40Protocol.parseVolume(volFrame))

        assertTrue(HtcNe40Protocol.parseAckOk(HtcNe40Protocol.Frame(0x0A, 0x02, byteArrayOf())))
        assertTrue(HtcNe40Protocol.parseAckOk(HtcNe40Protocol.Frame(0x0A, 0x02, byteArrayOf(0x00))))
        assertFalse(HtcNe40Protocol.parseAckOk(HtcNe40Protocol.Frame(0x0A, 0x02, byteArrayOf(0x01))))
    }
}
