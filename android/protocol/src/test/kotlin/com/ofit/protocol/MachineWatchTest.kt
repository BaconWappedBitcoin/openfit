package com.ofit.protocol

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MachineWatchTest {
    @Test
    fun `safety key out is latched across polls that miss it`() {
        val latch = MachineWatch.SafetyKeyLatch(holdMillis = 5_000)
        assertFalse(latch.observe(WorkoutMode.IDLE, 0))
        assertTrue(latch.observe(WorkoutMode.DMK, 1_000))
        // The burst passed; the next polls read IDLE but the key still counts as out.
        assertTrue(latch.observe(WorkoutMode.IDLE, 2_000))
        assertTrue(latch.observe(WorkoutMode.IDLE, 6_000))
        assertFalse(latch.observe(WorkoutMode.IDLE, 6_001))
    }

    @Test
    fun `seeing the key out again extends the latch`() {
        val latch = MachineWatch.SafetyKeyLatch(holdMillis = 5_000)
        latch.observe(WorkoutMode.DMK, 0)
        latch.observe(WorkoutMode.DMK, 4_000)
        assertTrue(latch.observe(null, 8_000))
        latch.reset()
        assertFalse(latch.isOut(8_000))
    }

    @Test
    fun `sleep and results need idle before a start, other modes do not`() {
        assertTrue(MachineWatch.needsIdleBeforeStart(WorkoutMode.SLEEP))
        assertTrue(MachineWatch.needsIdleBeforeStart(WorkoutMode.RESULTS))
        assertFalse(MachineWatch.needsIdleBeforeStart(WorkoutMode.IDLE))
        assertFalse(MachineWatch.needsIdleBeforeStart(WorkoutMode.RUNNING))
        assertFalse(MachineWatch.needsIdleBeforeStart(null))
    }

    @Test
    fun `unlock is only needed above software version 75`() {
        fun frame(version: Int) = byteArrayOf(0x02, 0x0A, 0x81.toByte(), 0x02, version.toByte(), 0, 0, 0, 0, 0)
        assertFalse(MachineWatch.needsUnlock(frame(75)))
        assertFalse(MachineWatch.needsUnlock(frame(40)))
        assertTrue(MachineWatch.needsUnlock(frame(76)))
        assertTrue(MachineWatch.needsUnlock(frame(200)))
        assertTrue(MachineWatch.needsUnlock(null))
        assertTrue(MachineWatch.needsUnlock(byteArrayOf(1, 2)))
    }
}
