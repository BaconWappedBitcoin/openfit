package com.ofit.protocol

import kotlin.math.roundToInt

/**
 * A step of a cycling workout (cyclist support, 2026-11-26): how long, how hard (as a share of the
 * rider's FTP, so the same workout suits any rider), and optionally a cadence, a road gradient and
 * whether to stand. The cyclist's counterpart of [WorkoutStep], which is speed and incline.
 */
data class RideStep(
    val durationSeconds: Int,
    val powerPercentFtp: Int,
    val cadenceRpm: Int? = null,
    val gradePercent: Double = 0.0,
    val standing: Boolean = false,
    val label: String = "",
) {
    /** The target in watts for a rider with [ftpWatts]. */
    fun watts(ftpWatts: Int): Int = (ftpWatts * powerPercentFtp / 100.0).roundToInt()
}

/** A cycling workout: steps in order, ending with a cool-down that is part of it ([coolDownFromSeconds]). */
data class RideProgram(
    val name: String,
    val steps: List<RideStep>,
    val description: String = "",
    val coolDownFromSeconds: Int? = null,
    /** The step (index) whose average power estimates FTP: set for the FTP tests. */
    val testStepIndex: Int? = null,
) {
    val totalDurationSeconds: Int get() = steps.sumOf { it.durationSeconds }
    val minutes: Int get() = (totalDurationSeconds / 60.0).roundToInt()
    val hardestPercent: Int get() = steps.maxOfOrNull { it.powerPercentFtp } ?: 0
}

/** The workouts a cyclist can pick, built in code: each with a warm-up and a ten-minute cool-down. */
object RideWorkouts {
    /** A ramp of one-minute steps between two intensities. */
    private fun ramp(minutes: Int, fromPercent: Int, toPercent: Int, label: String, cadence: Int? = null): List<RideStep> =
        (0 until minutes).map { i ->
            val share = if (minutes == 1) 0.0 else i.toDouble() / (minutes - 1)
            RideStep(60, (fromPercent + (toPercent - fromPercent) * share).roundToInt(), cadence, label = label)
        }

    private fun warmUp(minutes: Int = 8) = ramp(minutes, 45, 68, "Warm-up")
    private fun coolDown() = ramp(CoolDown.MINUTES, 55, 38, "Cool-down")

    private fun build(name: String, description: String, body: List<RideStep>, test: Int? = null): RideProgram {
        val warm = warmUp()
        val cool = coolDown()
        val steps = warm + body + cool
        val minutes = steps.sumOf { it.durationSeconds } / 60
        return RideProgram(
            name = "$name · $minutes min",
            steps = steps,
            description = description,
            coolDownFromSeconds = (warm + body).sumOf { it.durationSeconds },
            testStepIndex = test?.let { warm.size + it },
        )
    }

    private fun block(minutes: Int, percent: Int, label: String, cadence: Int? = null, grade: Double = 0.0, standing: Boolean = false) =
        RideStep(minutes * 60, percent, cadence, grade, standing, label)

    fun endurance(minutes: Int = 42) = build("Endurance", "Steady, comfortable riding: the base of all fitness.", listOf(block(minutes, 66, "Endurance", 88)))

    fun tempo() = build(
        "Tempo", "Two long blocks just below threshold: comfortably hard.",
        listOf(block(12, 83, "Tempo", 90), block(4, 55, "Easy"), block(12, 83, "Tempo", 90)),
    )

    fun sweetSpot() = build(
        "Sweet spot", "Three 10-minute blocks at 90 %: the most training for the tiredness.",
        listOf(block(10, 90, "Sweet spot", 90), block(4, 55, "Easy"), block(10, 90, "Sweet spot", 90), block(4, 55, "Easy"), block(10, 90, "Sweet spot", 90)),
    )

    fun threshold() = build(
        "Threshold", "Two 15-minute blocks at your FTP: raises the power you can hold.",
        listOf(block(15, 100, "Threshold", 92), block(5, 55, "Easy"), block(15, 100, "Threshold", 92)),
    )

    fun vo2() = build(
        "VO2 max", "Five hard 3-minute efforts with 3 minutes between: builds your top end.",
        (0 until 5).flatMap { i -> listOf(block(3, 115, "VO2 max", 95)) + if (i < 4) listOf(block(3, 50, "Recover")) else emptyList() },
    )

    fun overUnders() = build(
        "Over-unders", "Ride just under and just over threshold, back and forth: teaches your body to clear the effort.",
        (0 until 3).flatMap { i ->
            listOf(block(2, 95, "Under", 90), block(1, 108, "Over", 92), block(2, 95, "Under", 90), block(1, 108, "Over", 92)) +
                if (i < 2) listOf(block(4, 55, "Easy")) else emptyList()
        },
    )

    fun climbs() = build(
        "Climbs", "Four hill repeats: seated on the slope, standing for the last half minute.",
        (0 until 4).flatMap { i ->
            listOf(
                RideStep(270, 86, 78, 6.0, false, "Climb"),
                RideStep(30, 105, 60, 7.0, true, "Stand"),
            ) + if (i < 3) listOf(RideStep(180, 50, 90, 0.0, false, "Roll down")) else emptyList()
        },
    )

    fun pyramid() = build(
        "Pyramid", "Efforts of 1, 2, 3, 4, 3, 2 and 1 minutes, each with an equal rest.",
        listOf(1, 2, 3, 4, 3, 2, 1).flatMapIndexed { i, m -> listOf(block(m, 110, "Hard", 95)) + if (i < 6) listOf(block(m, 50, "Rest")) else emptyList() },
    )

    fun recoverySpin() = build("Recovery spin", "Very easy: lets the legs recover.", listOf(block(30, 48, "Spin", 90)))

    /** Steps of +5 % a minute until you cannot go on; FTP is about 75 % of your best minute. */
    fun rampTest() = build(
        "Ramp test", "Every minute a little harder until you cannot continue. Your FTP is about 75 % of your best minute.",
        ramp(5, 50, 50, "Settle") + ramp(23, 55, 165, "Ramp"),
    )

    /** The classic 20-minute test: FTP is 95 % of the average power of the last 20 minutes. */
    fun ftpTest(): RideProgram {
        val body = listOf(
            block(5, 62, "Spin", 90), block(1, 100, "Open", 100), block(1, 55, "Easy"), block(1, 100, "Open", 100), block(1, 55, "Easy"),
            block(5, 120, "All out", 95), block(10, 50, "Recover"), block(20, 100, "20-minute test", 92),
        )
        return build("FTP test", "Ride the 20-minute block as hard as you can hold: FTP is 95 % of its average power.", body, test = body.lastIndex)
    }

    /** Every workout, in the order they are offered. */
    val all: List<RideProgram> by lazy {
        listOf(endurance(), tempo(), sweetSpot(), threshold(), vo2(), overUnders(), climbs(), pyramid(), recoverySpin(), ftpTest(), rampTest())
    }
}

/**
 * Runs a ride (cyclist support, 2026-11-26): which step it is, how long is left, pausing, skipping and
 * ending. It only keeps time; the rider's power, the bike and the screen are outside it.
 */
class RideEngine(val program: RideProgram) {
    enum class Phase { NOT_STARTED, RUNNING, PAUSED, DONE }

    data class Snapshot(
        val phase: Phase,
        val stepIndex: Int,
        val stepCount: Int,
        val stepElapsedMillis: Long,
        val stepRemainingMillis: Long,
        val totalElapsedMillis: Long,
        val totalRemainingMillis: Long,
        val step: RideStep?,
        val next: RideStep?,
        val coolingDown: Boolean,
    )

    private var phase = Phase.NOT_STARTED
    private var index = 0
    private var inStep = 0L
    private var total = 0L

    fun start() { if (phase == Phase.NOT_STARTED) phase = Phase.RUNNING }
    fun pause() { if (phase == Phase.RUNNING) phase = Phase.PAUSED }
    fun resume() { if (phase == Phase.PAUSED) phase = Phase.RUNNING }
    fun end() { phase = Phase.DONE }

    /** Skip to the start of the next step. */
    fun skip() {
        if (phase == Phase.DONE || phase == Phase.NOT_STARTED) return
        val step = program.steps.getOrNull(index) ?: return
        total += step.durationSeconds * 1000L - inStep
        advance()
    }

    /** Jump to [millis] into the workout (while it is running or paused): the step and the time in it follow. */
    fun seekTo(millis: Long) {
        if (phase != Phase.RUNNING && phase != Phase.PAUSED) return
        val target = millis.coerceIn(0L, program.totalDurationSeconds * 1000L - 1)
        var left = target
        var i = 0
        while (i < program.steps.size - 1 && left >= program.steps[i].durationSeconds * 1000L) { left -= program.steps[i].durationSeconds * 1000L; i++ }
        index = i; inStep = left; total = target
    }

    /** Let [dtMillis] of the workout pass (only while running). */
    fun tick(dtMillis: Long) {
        if (phase != Phase.RUNNING) return
        var left = dtMillis.coerceAtLeast(0)
        while (left > 0 && phase == Phase.RUNNING) {
            val step = program.steps.getOrNull(index) ?: run { phase = Phase.DONE; return }
            val remaining = step.durationSeconds * 1000L - inStep
            val take = minOf(left, remaining)
            inStep += take; total += take; left -= take
            if (inStep >= step.durationSeconds * 1000L) advance()
        }
    }

    private fun advance() {
        index++; inStep = 0
        if (index >= program.steps.size) phase = Phase.DONE
    }

    val snapshot: Snapshot
        get() {
            val step = program.steps.getOrNull(index)
            val durationMs = program.totalDurationSeconds * 1000L
            return Snapshot(
                phase = phase, stepIndex = index.coerceAtMost(program.steps.size - 1), stepCount = program.steps.size,
                stepElapsedMillis = inStep, stepRemainingMillis = step?.let { it.durationSeconds * 1000L - inStep } ?: 0,
                totalElapsedMillis = total, totalRemainingMillis = (durationMs - total).coerceAtLeast(0),
                step = step, next = program.steps.getOrNull(index + 1),
                coolingDown = program.coolDownFromSeconds?.let { total / 1000 >= it } ?: false,
            )
        }
}
