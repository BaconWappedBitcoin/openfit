package com.ofit.protocol

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RideWorkoutTest {
    @Test
    fun `every workout warms up, ends with a ten minute cool-down and keeps to sensible lengths`() {
        assertEquals(11, RideWorkouts.all.size)
        for (w in RideWorkouts.all) {
            assertTrue(w.name.endsWith("min") && w.name.contains(w.minutes.toString()), w.name)
            assertEquals("Warm-up", w.steps.first().label, w.name)
            val tail = w.steps.takeLast(CoolDown.MINUTES)
            assertTrue(tail.all { it.label == "Cool-down" && it.powerPercentFtp <= 55 }, w.name)
            assertEquals(w.totalDurationSeconds - CoolDown.MINUTES * 60, w.coolDownFromSeconds, w.name)
            assertTrue(w.steps.all { it.durationSeconds > 0 && it.powerPercentFtp in 30..170 }, w.name)
            assertTrue(w.minutes in 25..75, "${w.name} is ${w.minutes} min")
        }
    }

    @Test
    fun `targets are a share of the rider's FTP and the hard workouts are hard`() {
        val sweet = RideWorkouts.sweetSpot()
        assertEquals(225, sweet.steps.first { it.label == "Sweet spot" }.watts(250))
        assertEquals(180, sweet.steps.first { it.label == "Sweet spot" }.watts(200))
        assertEquals(100, RideWorkouts.threshold().steps.first { it.label == "Threshold" }.powerPercentFtp)
        assertTrue(RideWorkouts.vo2().hardestPercent > 110)
        assertTrue(RideWorkouts.recoverySpin().hardestPercent < 70)
        assertEquals(5, RideWorkouts.vo2().steps.count { it.label == "VO2 max" })
        // The climbs have a road gradient and a standing part.
        val climbs = RideWorkouts.climbs()
        assertTrue(climbs.steps.any { it.gradePercent >= 6.0 } && climbs.steps.any { it.standing })
    }

    @Test
    fun `the FTP test marks its twenty-minute step and the ramp rises to its end`() {
        val test = RideWorkouts.ftpTest()
        val step = test.steps[test.testStepIndex!!]
        assertEquals("20-minute test", step.label)
        assertEquals(20 * 60, step.durationSeconds)
        val ramp = RideWorkouts.rampTest().steps.filter { it.label == "Ramp" }
        assertEquals(23, ramp.size)
        assertTrue(ramp.zipWithNext().all { (a, b) -> b.powerPercentFtp >= a.powerPercentFtp })
        assertEquals(190, PowerZones.ftpFromTwentyMinuteTest(200))
    }

    @Test
    fun `the engine moves through the steps, pauses, skips and ends`() {
        val program = RideProgram(
            "T", listOf(RideStep(60, 60, label = "a"), RideStep(120, 90, label = "b"), RideStep(30, 50, label = "c")),
            coolDownFromSeconds = 180,
        )
        val e = RideEngine(program)
        e.tick(10_000)
        assertEquals(RideEngine.Phase.NOT_STARTED, e.snapshot.phase)
        assertEquals(0L, e.snapshot.totalElapsedMillis)
        e.start()
        e.tick(30_000)
        assertEquals(0, e.snapshot.stepIndex)
        assertEquals(30_000L, e.snapshot.stepRemainingMillis)
        assertEquals("b", e.snapshot.next?.label)
        e.pause(); e.tick(60_000)
        assertEquals(30_000L, e.snapshot.totalElapsedMillis)
        e.resume(); e.tick(45_000) // finishes a, 15 s into b
        assertEquals("b", e.snapshot.step?.label)
        assertEquals(15_000L, e.snapshot.stepElapsedMillis)
        assertEquals(75_000L, e.snapshot.totalElapsedMillis)
        assertEquals(135_000L, e.snapshot.totalRemainingMillis)
        e.skip()
        assertEquals("c", e.snapshot.step?.label)
        assertEquals(180_000L, e.snapshot.totalElapsedMillis)
        assertTrue(e.snapshot.coolingDown)
        e.tick(40_000)
        assertEquals(RideEngine.Phase.DONE, e.snapshot.phase)
        assertEquals(210_000L, e.snapshot.totalElapsedMillis)
        assertFalse(RideEngine(program).also { it.start(); it.end() }.snapshot.phase == RideEngine.Phase.RUNNING)
        assertNotNull(RideEngine(program).snapshot.step)
    }

    @Test
    fun `one long tick crosses several steps`() {
        val e = RideEngine(RideProgram("T", List(5) { RideStep(60, 70) }))
        e.start(); e.tick(150_000)
        assertEquals(2, e.snapshot.stepIndex)
        assertEquals(30_000L, e.snapshot.stepElapsedMillis)
        e.tick(1_000_000)
        assertEquals(RideEngine.Phase.DONE, e.snapshot.phase)
        assertEquals(300_000L, e.snapshot.totalElapsedMillis)
    }

    @Test
    fun `seeking jumps to the right step and time`() {
        val e = RideEngine(RideProgram("x", listOf(RideStep(60, 50), RideStep(60, 80), RideStep(60, 60))))
        e.seekTo(30_000)
        assertEquals(0L, e.snapshot.totalElapsedMillis) // not started: seeking does nothing
        e.start()
        e.seekTo(90_000)
        assertEquals(1, e.snapshot.stepIndex)
        assertEquals(30_000L, e.snapshot.stepElapsedMillis)
        assertEquals(90_000L, e.snapshot.totalElapsedMillis)
        e.seekTo(10_000_000)
        assertEquals(2, e.snapshot.stepIndex)
        e.seekTo(-5)
        assertEquals(0, e.snapshot.stepIndex)
    }
}
