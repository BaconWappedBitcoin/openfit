package com.ofit.protocol

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FtmsBroadcastTest {
    private fun u16(b: ByteArray, at: Int) = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)

    @Test
    fun `feature word claims what the frame carries and no target settings`() {
        val f = FtmsBroadcast.featureBytes()
        assertEquals(8, f.size)
        // bits 0, 2, 3, 10, 12 = 0x140D
        assertArrayEquals(byteArrayOf(0x0D, 0x14, 0, 0, 0, 0, 0, 0), f)
    }

    @Test
    fun `frame encodes speed distance incline heart rate and time`() {
        val b = FtmsBroadcast.treadmillData(
            FtmsBroadcast.Telemetry(
                speedKph = 8.5, averageSpeedKph = 7.25, inclinePercent = 2.5,
                distanceMeters = 1234, elapsedSeconds = 600, heartRateBpm = 142,
            ),
        )
        assertEquals(16, b.size)
        assertEquals(0x050E, u16(b, 0)) // flags: bits 1, 2, 3, 8, 10
        assertEquals(850, u16(b, 2))
        assertEquals(725, u16(b, 4))
        assertEquals(1234, (b[6].toInt() and 0xFF) or ((b[7].toInt() and 0xFF) shl 8) or ((b[8].toInt() and 0xFF) shl 16))
        assertEquals(25, u16(b, 9))
        assertEquals(14, u16(b, 11)) // atan(2.5 %) = 1.43 degrees
        assertEquals(142, b[13].toInt() and 0xFF)
        assertEquals(600, u16(b, 14))
    }

    @Test
    fun `decline is negative and missing values are zero`() {
        val b = FtmsBroadcast.treadmillData(FtmsBroadcast.Telemetry(null, null, -3.0, null, null, null))
        assertEquals(-30, u16(b, 9).toShort().toInt())
        assertEquals(0, u16(b, 2))
        assertEquals(0, b[13].toInt())
    }

    @Test
    fun `out of range values are clamped`() {
        val b = FtmsBroadcast.treadmillData(FtmsBroadcast.Telemetry(900.0, 0.0, 99999.0, 99_999_999, 999_999, 999))
        assertEquals(0xFFFF, u16(b, 2))
        assertEquals(32767, u16(b, 9))
        assertEquals(255, b[13].toInt() and 0xFF)
        assertEquals(0xFFFF, u16(b, 14))
    }
}
