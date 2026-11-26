package com.ofit.protocol

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RideTrailTest {
    @Test
    fun `every landscape gives a ride with a warm-up, hills and a cool-down`() {
        for (trail in TrailProgram.TRAILS) {
            val p = RideTrailProgram.program(trail, 30, RideTrailProgram.Effort.STEADY)
            assertEquals(30 * 60, p.totalDurationSeconds)
            assertEquals("Warm-up", p.steps.first().label)
            assertEquals("Cool-down", p.steps.last().label)
            assertEquals(27 * 60, p.coolDownFromSeconds)
            assertTrue(p.steps.all { it.gradePercent <= trail.maxIncline })
        }
    }

    @Test
    fun `the same inputs give the same ride and harder efforts ask for more power`() {
        val t = TrailProgram.trail("mountains")
        assertEquals(RideTrailProgram.program(t, 45, RideTrailProgram.Effort.TEMPO), RideTrailProgram.program(t, 45, RideTrailProgram.Effort.TEMPO))
        val easy = RideTrailProgram.program(t, 45, RideTrailProgram.Effort.EASY).steps.sumOf { it.powerPercentFtp }
        val hard = RideTrailProgram.program(t, 45, RideTrailProgram.Effort.HARD).steps.sumOf { it.powerPercentFtp }
        assertTrue(hard > easy)
    }
}
