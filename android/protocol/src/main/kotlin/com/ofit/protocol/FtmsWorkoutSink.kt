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

    /**
     * Whether a run the app started is in progress (like the console's ControlGate). Speed, incline
     * and resume are only sent while it is; Stop and Pause always are. The machine's own STOP, its
     * safety key, a reset or a lost control end it, so the app can never restart a belt someone
     * stopped at the treadmill.
     */
    @Volatile
    var ownsRun = false
        private set

    @Volatile
    override var lastRefusal: String? = null
        private set

    override suspend fun startWorkout(speedKph: Double, inclinePercent: Double): Boolean {
        // Control is asked for at every start, armed or not: some machines (Domyos TC, seen in
        // qdomyos-zwift) drop it after each stop, and asking again when already granted is harmless.
        if (readiness() != MachineReadiness.BUSY_LOCAL) arm()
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
        ownsRun = true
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
        if (!ownsRun) {
            lastRefusal = "The treadmill's own controls ended this run, so OpenFit sends it nothing more."
            return false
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
        ownsRun = false
        repeat(STOP_ATTEMPTS) {
            if (accepted(Ftms.stop())) return true
        }
        return false
    }

    /**
     * What the machine said about itself. Returns true when it ended the app's run (its STOP, its
     * safety key, a reset, or a lost control), so the caller can end the workout and say why.
     */
    fun onMachineStatus(status: Ftms.MachineStatus): Boolean {
        val ends = status.event in setOf(
            Ftms.MachineEvent.STOPPED_BY_USER, Ftms.MachineEvent.STOPPED_BY_SAFETY_KEY,
            Ftms.MachineEvent.RESET, Ftms.MachineEvent.CONTROL_LOST,
        )
        if (status.event == Ftms.MachineEvent.PAUSED_BY_USER) paused = true
        if (ends && ownsRun) {
            ownsRun = false
            paused = false
            return true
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
