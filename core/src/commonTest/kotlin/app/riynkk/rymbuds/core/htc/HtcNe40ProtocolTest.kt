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
        // Verified from AuraIntelli LxSearchDeviceActivity: 0x02 = start, 0x01 = stop.
        assertContentEquals(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0A, 0x01, 0x01, 0x02),
            HtcNe40Protocol.searchDevice(true),
        )
        assertContentEquals(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0A, 0x01, 0x01, 0x01),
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
        assertEquals(TouchAction.VoiceAssistant, HtcNe40Protocol.touchActionFromCode(0x02))
        assertEquals(0x02, HtcNe40Protocol.codeFromTouchAction(TouchAction.VoiceAssistant))
        assertEquals(0x07, HtcNe40Protocol.codeFromTouchAction(TouchAction.PlayPause))

        val eqFrame = HtcNe40Protocol.parseFrame(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x02, 0x02, 0x02, 0x00, 0x03))
        assertNotNull(eqFrame)
        assertEquals(3, HtcNe40Protocol.parseEqPreset(eqFrame))

        val ancFrame = HtcNe40Protocol.parseFrame(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x03, 0x02, 0x02, 0x00, 0x00))
        assertNotNull(ancFrame)
        assertEquals(false, HtcNe40Protocol.parseAncSupport(ancFrame))

        val volFrame = HtcNe40Protocol.parseFrame(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x0B, 0x02, 0x02, 0x00, 0x0E))
        assertNotNull(volFrame)
        assertEquals(14, HtcNe40Protocol.parseVolume(volFrame))

        assertContentEquals(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x27, 0x01, 0x00),
            HtcNe40Protocol.getDouyinMode(),
        )
        assertContentEquals(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x31, 0x01, 0x01, 0x01),
            HtcNe40Protocol.setDouyinMode(true),
        )
        assertContentEquals(
            byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x31, 0x01, 0x01, 0x00),
            HtcNe40Protocol.setDouyinMode(false),
        )
        val douyinFrame = HtcNe40Protocol.parseFrame(byteArrayOf(0x88.toByte(), 0x88.toByte(), 0x27, 0x02, 0x02, 0x00, 0x01))
        assertNotNull(douyinFrame)
        assertEquals(true, HtcNe40Protocol.parseDouyinMode(douyinFrame))

        assertTrue(HtcNe40Protocol.parseAckOk(HtcNe40Protocol.Frame(0x0A, 0x02, byteArrayOf())))
        assertTrue(HtcNe40Protocol.parseAckOk(HtcNe40Protocol.Frame(0x0A, 0x02, byteArrayOf(0x00))))
        assertFalse(HtcNe40Protocol.parseAckOk(HtcNe40Protocol.Frame(0x0A, 0x02, byteArrayOf(0x01))))
    }

    @Test
    fun parsesWallpaperScreenInfoAndAcks() {
        // payload[1..2]=width(240=0x00F0), [3..4]=height(320=0x0140), [7..8]=mtu(200=0x00C8), [15]=rot(1 -> 90°)
        val payload = ByteArray(16)
        payload[1] = 0xF0.toByte(); payload[2] = 0x00
        payload[3] = 0x40; payload[4] = 0x01
        payload[7] = 0xC8.toByte(); payload[8] = 0x00
        payload[15] = 0x01
        val info = HtcNe40Protocol.parseWallpaperInfo(HtcNe40Protocol.Frame(0x18, 0x02, payload))
        assertNotNull(info)
        assertEquals(240, info.width)
        assertEquals(320, info.height)
        assertEquals(200, info.mtu)
        assertEquals(90, info.rotationDegrees)
        assertEquals(185, info.smallChunkPayload)

        assertEquals(true, HtcNe40Protocol.parseWallpaperInfoAck(HtcNe40Protocol.Frame(0x19, 0x02, byteArrayOf(0x02))))
        assertEquals(false, HtcNe40Protocol.parseWallpaperInfoAck(HtcNe40Protocol.Frame(0x19, 0x02, byteArrayOf(0x01))))

        val cont = HtcNe40Protocol.parseWallpaperBigPackAck(
            HtcNe40Protocol.Frame(0x1A, 0x02, byteArrayOf(0x00, 0x00, 0x00, 0x05, 0x00)),
        )
        assertNotNull(cont)
        assertTrue(cont.isContinue)
        assertFalse(cont.isComplete)
        assertEquals(5, cont.packetIndex)

        val done = HtcNe40Protocol.parseWallpaperBigPackAck(
            HtcNe40Protocol.Frame(0x1A, 0x02, byteArrayOf(0x00, 0x00, 0x01, 0x0A, 0x00)),
        )
        assertNotNull(done)
        assertTrue(done.isComplete)
        assertEquals(10, done.packetIndex)
    }

    @Test
    fun encodesWallpaperInfoDataChecksumAndRgb565Bmp() {
        val sample = byteArrayOf(0x01, 0x02, 0xFF.toByte())
        assertEquals(0x0102.toShort(), HtcNe40Protocol.calculateWallpaperChecksum(sample))

        val infoFrame = HtcNe40Protocol.encodeWallpaperInfo(totalSmallPackets = 42, totalSize = 8192, fileChecksum = 0x1234)
        assertContentEquals(
            byteArrayOf(
                0x88.toByte(), 0x88.toByte(), 0x19, 0x01, 0x0A,
                0x2A, 0x00,                   // totalSmallPackets = 42 (LE)
                0x00, 0x20, 0x00, 0x00,       // totalSize = 8192 (LE)
                0x00,                         // reserved
                0x34, 0x12,                   // checksum = 0x1234 (LE)
                0x01,                         // flag = 1
            ),
            infoFrame,
        )

        val chunk = byteArrayOf(0xAA.toByte(), 0xBB.toByte())
        val dataFrame = HtcNe40Protocol.encodeWallpaperData(
            packetIndex = 1,
            bytesSent = 2,
            progressPercent = 25,
            bigPackChecksum = 0x0165,
            chunk = chunk,
        )
        assertContentEquals(
            byteArrayOf(
                0x88.toByte(), 0x88.toByte(), 0x1A, 0x01, 0x0C,
                0x01, 0x00,                   // packetIndex = 1 (LE)
                0x02, 0x00, 0x00, 0x00,       // bytesSent = 2 (LE)
                0x19,                         // progress = 25%
                0x00,                         // reserved
                0x65, 0x01,                   // bigPackChecksum = 0x0165 (LE)
                0xAA.toByte(), 0xBB.toByte(), // chunk
            ),
            dataFrame,
        )

        // 2x1 BMP: pure red (0xFFFF0000 -> RGB565 0xF800 -> LE [0x00, 0xF8]), pure blue (0xFF0000FF -> 0x001F -> LE [0x1F, 0x00])
        val bmp = HtcNe40Protocol.encodeRgb565Bmp(intArrayOf(0xFFFF0000.toInt(), 0xFF0000FF.toInt()), 2, 1)
        assertEquals(74, bmp.size)
        assertEquals('B'.code.toByte(), bmp[0])
        assertEquals('M'.code.toByte(), bmp[1])
        assertEquals(70.toByte(), bmp[10])
        assertEquals(56.toByte(), bmp[14])
        assertEquals(16.toByte(), bmp[28])
        assertEquals(3.toByte(), bmp[30])
        assertEquals(0x00.toByte(), bmp[70])
        assertEquals(0xF8.toByte(), bmp[71])
        assertEquals(0x1F.toByte(), bmp[72])
        assertEquals(0x00.toByte(), bmp[73])
    }
}
