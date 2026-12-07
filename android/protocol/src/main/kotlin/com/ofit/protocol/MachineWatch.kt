package com.ofit.protocol

/**
 * Lessons about the motor board from the STRIDE project's protocol notes
 * (github.com/keranm/strideApp, protocol/FITPRO_PROTOCOL.md, Apache-2.0), kept as pure logic so they
 * are unit-tested without a treadmill.
 */
object MachineWatch {

    /**
     * The safety key being out shows up as WorkoutMode DMK (8), and the board reports it in bursts
     * rather than holding it, so a poll can miss it. Latch it: once seen, the key counts as out until
     * [holdMillis] passes without seeing it again.
     */
    class SafetyKeyLatch(private val holdMillis: Long = 5_000) {
        private var lastSeenMillis: Long? = null

        /** Feed each poll's mode; returns whether the key should be treated as out. */
        fun observe(mode: WorkoutMode?, nowMillis: Long): Boolean {
            if (mode == WorkoutMode.DMK) lastSeenMillis = nowMillis
            return isOut(nowMillis)
        }

        fun isOut(nowMillis: Long): Boolean {
            val seen = lastSeenMillis ?: return false
            return nowMillis - seen <= holdMillis
        }

        fun reset() { lastSeenMillis = null }
    }

    /**
     * The board goes dormant on its own timer (mode SLEEP, 12) and then ignores the belt. Writing
     * WorkoutMode IDLE, in a frame of its own, wakes it. RESULTS needs the same step before a start.
     * Neither moves the belt: IDLE is the stopped state.
     */
    fun needsIdleBeforeStart(mode: WorkoutMode?): Boolean =
        mode == WorkoutMode.SLEEP || mode == WorkoutMode.RESULTS

    /**
     * Boards with software version 75 or lower have no security: they neither need nor support the
     * VerifySecurity unlock. [deviceInfoFrame] is the whole DeviceInfo (0x81) reply frame,
     * `[device][len][cmd][status][softwareVersion]...`. Unknown (too short) counts as needing it.
     */
    fun needsUnlock(deviceInfoFrame: ByteArray?): Boolean {
        if (deviceInfoFrame == null || deviceInfoFrame.size < 5) return true
        return (deviceInfoFrame[4].toInt() and 0xFF) > 75
    }
}
