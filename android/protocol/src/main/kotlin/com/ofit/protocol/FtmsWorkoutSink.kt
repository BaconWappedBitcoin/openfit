package com.ofit.protocol

/**
 * A treadmill's FTMS control point (0x2AD9): send one command and get the machine's answer to it.
 * The BLE transport implements it; tests use a fake.
 */
fun interface FtmsControl {
    /** Send [payload] and return the machine's answer. Throws if the link fails or nothing answers. */
    suspend fun send(payload: ByteArray): Ftms.Response
}

/**
 * The workout engine's commands, sent to a standard FTMS treadmill (issue #1; first version by
 * cth35 in github.com/cth35/openfit, tested on a Domyos Run 500).
 *
 * Every speed and incline passes the same [SafetyLimits] as the iFit console path before anything
 * is written, and the machine's own answer decides success: a command it refuses, or that gets no
 * answer, fails the step instead of being ignored. Incline is always sent, so a step back to 0 %
 * levels the deck. Pausing uses FTMS "stop or pause" (pause); the next non-zero step resumes with
 * "start or resume" and then sets speed and incline.
 */
class FtmsWorkoutSink(
    private val control: FtmsControl,
    private val limits: () -> SafetyLimits,
    private val readiness: () -> MachineReadiness,
    /**
     * Take control when a workout starts on a machine that is not armed yet, as the console
     * session does on its own Start; true once the machine is armed.
     */
    private val arm: suspend () -> Boolean = { false },
) : WorkoutCommandSink {

    @Volatile
    private var paused = false

    @Volatile
    override var lastRefusal: String? = null
        private set

    override suspend fun startWorkout(speedKph: Double, inclinePercent: Double): Boolean {
        if (readiness() != MachineReadiness.ARMED && readiness() != MachineReadiness.BUSY_LOCAL) arm()
        val check = limits().check(speedKph, inclinePercent, readiness())
        if (check is LimitCheck.Refused) {
            lastRefusal = check.reason.explanation
            return false
        }
        lastRefusal = null
        if (!accepted(Ftms.start())) {
            lastRefusal = lastRefusal ?: "The treadmill did not start."
            return false
        }
        if (!setTargets(speedKph, inclinePercent)) {
            // Started but would not take the targets: do not leave it running at its own idea of speed.
            stopWorkout()
            return false
        }
        paused = false
        return true
    }

    override suspend fun applyStep(speedKph: Double, inclinePercent: Double): Boolean {
        if (speedKph == 0.0) {
            val ok = accepted(Ftms.pause())
            if (ok) paused = true
            return ok
        }
        val check = limits().check(speedKph, inclinePercent, readiness())
        if (check is LimitCheck.Refused) {
            lastRefusal = check.reason.explanation
            return false
        }
        if (paused) {
            if (!accepted(Ftms.start())) return false
            paused = false
        }
        return setTargets(speedKph, inclinePercent)
    }

    /** Stop is the one command that must get through: up to [STOP_ATTEMPTS] tries. */
    override suspend fun stopWorkout(): Boolean {
        paused = false
        repeat(STOP_ATTEMPTS) {
            if (accepted(Ftms.stop())) return true
        }
        return false
    }

    private suspend fun setTargets(speedKph: Double, inclinePercent: Double): Boolean =
        accepted(Ftms.setTargetSpeed(speedKph)) && accepted(Ftms.setTargetInclination(inclinePercent))

    /** Whether the machine accepted [payload]; a refusal or a failed link is a no, with the reason kept. */
    private suspend fun accepted(payload: ByteArray): Boolean {
        val response = runCatching { control.send(payload) }.getOrElse {
            lastRefusal = "The treadmill did not answer: ${it.message}"
            return false
        }
        if (!response.accepted) {
            lastRefusal = "The treadmill refused the command (${response.result.name.lowercase().replace('_', ' ')})."
        }
        return response.accepted
    }

    companion object {
        const val STOP_ATTEMPTS = 3
    }
}
