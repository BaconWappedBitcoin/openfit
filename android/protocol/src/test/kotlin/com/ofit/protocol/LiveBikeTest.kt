package com.ofit.protocol

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A real FTMS bike on the ride screen: what it sends, and what it reads. */
class LiveBikeTest {

    private val sent = mutableListOf<ByteArray>()
    private val bike = LiveBike(send = { sent += it }, maxWatts = 600)
    private fun ops() = sent.map { it[0].toInt() and 0xFF }
    private fun input(watts: Int, pedalling: Boolean = true) = SimulatedBike.Input(targetWatts = watts, pedalling = pedalling)

    @Test
    fun `control and start go first, then the target power`() {
        bike.step(0.1, input(150))
        assertEquals(listOf(0x00, 0x07, 0x05), ops())
        assertEquals(Ftms.setTargetPower(150).toList(), sent.last().toList())
    }

    @Test
    fun `the target is only re-sent when it changes enough, or every few seconds`() {
        bike.step(0.1, input(150))
        sent.clear()
        bike.step(0.1, input(153)) // a 3 W wobble: not worth a command
        assertTrue(sent.isEmpty())
        bike.step(0.1, input(160)) // 10 W: sent
        assertEquals(Ftms.setTargetPower(160).toList(), sent.single().toList())
        sent.clear()
        repeat(60) { bike.step(0.1, input(160)) } // 6 s at the same target: one refresh
        assertEquals(1, sent.size)
    }

    @Test
    fun `power is capped, and nothing is sent while the ride is paused`() {
        bike.step(0.1, input(2_000))
        assertEquals(Ftms.setTargetPower(600).toList(), sent.last().toList())
        sent.clear()
        repeat(100) { bike.step(0.1, input(200, pedalling = false)) }
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `readings come from the bike, merged across notifications, and stop eases it off`() {
        bike.onData(Ftms.BikeData(speedKph = 30.0, cadenceRpm = 90.0))
        bike.onData(Ftms.BikeData(powerWatts = 210)) // a notification without speed or cadence
        val r = bike.step(1.0, input(200))
        assertEquals(210, r.powerWatts)
        assertEquals(90, r.cadenceRpm)
        assertEquals(30.0, r.speedKph, 1e-9)
        assertEquals(30.0 / 3.6, r.distanceMeters, 1e-9)
        bike.stop()
        assertEquals(Ftms.stop().toList(), sent.last().toList())
    }
}
