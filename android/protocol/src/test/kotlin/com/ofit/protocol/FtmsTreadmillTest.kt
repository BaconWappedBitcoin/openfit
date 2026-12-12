package com.ofit.protocol

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** FTMS treadmills (issue #1): Treadmill Data, the speed range, and the workout sink's safety. */
class FtmsTreadmillTest {

    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    // ---- Treadmill Data (0x2ACD) ----

    @Test
    fun `speed, distance, incline and elapsed time are read from their flags`() {
        // Flags 0x040C: bit 2 distance, bit 3 inclination + ramp angle, bit 10 elapsed time; bit 0
        // clear, so the instantaneous speed comes first.
        val data = Ftms.parseTreadmillData(
            bytes(
                0x0C, 0x04,
                0xF4, 0x01, // 5.00 km/h
                0xE8, 0x03, 0x00, // 1000 m
                0x32, 0x00, // 5.0 %
                0x1D, 0x00, // ramp 2.9 deg
                0x3C, 0x00, // 60 s
            ),
        )
        assertNotNull(data)
        assertEquals(5.0, data!!.speedKph!!, 1e-9)
        assertEquals(1000, data.distanceMeters)
        assertEquals(5.0, data.inclinationPercent!!, 1e-9)
        assertEquals(2.9, data.rampAngleDegree!!, 1e-9)
        assertEquals(60, data.elapsedSeconds)
        assertNull(data.heartRateBpm)
    }

    @Test
    fun `a negative incline, energy and heart rate are read, and fields in between skipped`() {
        // Flags 0x01F8: bits 3 (incline), 4 (elevation), 5 and 6 (pace), 7 (energy), 8 (heart rate).
        val data = Ftms.parseTreadmillData(
            bytes(
                0xF8, 0x01,
                0x20, 0x03, // 8.00 km/h
                0xEC, 0xFF, 0x00, 0x00, // -2.0 %, ramp 0
                0x01, 0x00, 0x02, 0x00, // elevation gains
                0x05, 0x06, // paces
                0x2A, 0x00, 0x00, 0x00, 0x00, // 42 kcal
                0x8C, // 140 bpm
            ),
        )
        assertEquals(8.0, data!!.speedKph!!, 1e-9)
        assertEquals(-2.0, data.inclinationPercent!!, 1e-9)
        assertEquals(42, data.totalKcal)
        assertEquals(140, data.heartRateBpm)
    }

    @Test
    fun `a reading shorter than its flags promise is refused`() {
        assertNull(Ftms.parseTreadmillData(bytes(0x0C, 0x04, 0xF4, 0x01, 0xE8)))
        assertNull(Ftms.parseTreadmillData(bytes(0x00)))
    }

    @Test
    fun `the supported speed range is read in hundredths of a km per hour`() {
        val range = Ftms.parseSpeedRange(bytes(0x64, 0x00, 0xA0, 0x05, 0x0A, 0x00))!!
        assertEquals(1.0, range.min, 1e-9)
        assertEquals(14.4, range.max, 1e-9)
        assertEquals(0.1, range.step, 1e-9)
        assertNull(Ftms.parseSpeedRange(bytes(0x64, 0x00)))
    }

    // ---- The workout sink ----

    /** A treadmill that records every command and answers as told. */
    private class FakeTreadmill(var refuse: Set<Int> = emptySet(), var silent: Boolean = false) : FtmsControl {
        val sent = mutableListOf<ByteArray>()
        override suspend fun send(payload: ByteArray): Ftms.Response {
            sent += payload
            if (silent) error("no answer")
            val op = payload[0].toInt() and 0xFF
            return Ftms.Response(op, if (op in refuse) Ftms.Response.Result.NOT_PERMITTED else Ftms.Response.Result.SUCCESS)
        }
        fun ops() = sent.map { it[0].toInt() and 0xFF }
    }

    private val limits = SafetyLimits(maxSpeedKph = 12.0, maxInclinePercent = 10.0, machineMinSpeedKph = 1.0, machineMaxSpeedKph = 16.0)

    private fun sink(fake: FakeTreadmill, readiness: MachineReadiness = MachineReadiness.ARMED) =
        FtmsWorkoutSink(fake, { limits }, { readiness })

    @Test
    fun `a start sends start, then speed and incline, and a step back to 0 % levels the deck`() = runBlocking {
        val fake = FakeTreadmill()
        val s = sink(fake)
        assertTrue(s.startWorkout(5.0, 3.0))
        assertEquals(listOf(0x07, 0x02, 0x03), fake.ops())
        assertTrue(s.applyStep(6.0, 0.0))
        // Incline 0 is sent, not skipped (the fork skipped it, which left the deck up).
        assertEquals(listOf(0x07, 0x02, 0x03, 0x02, 0x03), fake.ops())
        assertEquals(Ftms.setTargetInclination(0.0).toList(), fake.sent.last().toList())
    }

    @Test
    fun `nothing is written when the limits refuse, or the machine is not armed`() = runBlocking {
        val fake = FakeTreadmill()
        assertFalse(sink(fake).startWorkout(13.0, 0.0)) // above the 12 km/h ceiling
        assertFalse(sink(fake).startWorkout(5.0, 11.0)) // above the 10 % ceiling
        assertFalse(sink(fake).startWorkout(Double.NaN, 0.0))
        assertFalse(sink(fake, MachineReadiness.READ_ONLY).startWorkout(5.0, 0.0))
        assertTrue(fake.sent.isEmpty())
        val s = sink(fake)
        assertTrue(s.startWorkout(5.0, 0.0))
        val before = fake.sent.size
        assertFalse(s.applyStep(20.0, 0.0))
        assertEquals(before, fake.sent.size)
        assertNotNull(s.lastRefusal)
    }

    @Test
    fun `a start on a machine not yet armed takes control first, and is refused if control is refused`() = runBlocking {
        val fake = FakeTreadmill()
        var readiness = MachineReadiness.READ_ONLY
        val s = FtmsWorkoutSink(fake, { limits }, { readiness }, arm = {
            fake.send(Ftms.requestControl()).accepted.also { if (it) readiness = MachineReadiness.ARMED }
        })
        assertTrue(s.startWorkout(5.0, 0.0))
        assertEquals(listOf(0x00, 0x07, 0x02, 0x03), fake.ops())

        val refusing = FakeTreadmill(refuse = setOf(0x00))
        var r2 = MachineReadiness.READ_ONLY
        val s2 = FtmsWorkoutSink(refusing, { limits }, { r2 }, arm = {
            refusing.send(Ftms.requestControl()).accepted.also { if (it) r2 = MachineReadiness.ARMED }
        })
        assertFalse(s2.startWorkout(5.0, 0.0))
        assertEquals(listOf(0x00), refusing.ops()) // nothing moved without control
    }

    @Test
    fun `pause then the next step resumes with start before the targets`() = runBlocking {
        val fake = FakeTreadmill()
        val s = sink(fake)
        s.startWorkout(5.0, 0.0)
        fake.sent.clear()
        assertTrue(s.applyStep(0.0, 0.0))
        assertEquals(listOf(Ftms.pause().toList()), fake.sent.map { it.toList() })
        fake.sent.clear()
        assertTrue(s.applyStep(5.0, 2.0))
        assertEquals(listOf(0x07, 0x02, 0x03), fake.ops())
    }

    @Test
    fun `a refused target stops the belt, and a refused step is a failure, not ignored`() = runBlocking {
        val fake = FakeTreadmill(refuse = setOf(0x03))
        val s = sink(fake)
        assertFalse(s.startWorkout(5.0, 2.0))
        assertEquals(Ftms.stop().toList(), fake.sent.last().toList())
        assertTrue(s.lastRefusal!!.contains("refused"))
        fake.refuse = setOf(0x02)
        assertFalse(sink(fake).applyStep(5.0, 0.0))
    }

    @Test
    fun `stop is tried three times and reports whether it got through`() = runBlocking {
        val silent = FakeTreadmill(silent = true)
        assertFalse(sink(silent).stopWorkout())
        assertEquals(3, silent.sent.size)
        val fine = FakeTreadmill()
        assertTrue(sink(fine).stopWorkout())
        assertEquals(1, fine.sent.size)
    }

    @Test
    fun `NaN and infinite targets never pass the safety limits`() {
        val l = SafetyLimits(maxSpeedKph = 12.0, maxInclinePercent = 10.0)
        assertTrue(l.checkSpeed(Double.NaN) is LimitCheck.Refused)
        assertTrue(l.checkSpeed(Double.POSITIVE_INFINITY) is LimitCheck.Refused)
        assertTrue(l.checkSpeed(-1.0) is LimitCheck.Refused)
        assertTrue(l.checkIncline(Double.NaN) is LimitCheck.Refused)
        assertTrue(l.checkSpeed(0.0) is LimitCheck.Accepted) // zero still always gets through
    }
}
