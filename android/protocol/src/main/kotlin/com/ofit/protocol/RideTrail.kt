package com.ofit.protocol

import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Virtual rides (user request 2026-11-26): the cyclist's counterpart of the virtual trails. A ride for
 * each 3D landscape, built from a length and an effort. The landscape sets the hills; the power eases
 * with the effort and rises a little on climbs (and the rider stands on the steep ones); every ride
 * starts with a warm-up and ends with a cool-down. The same landscape, length and effort always give
 * the same ride.
 */
object RideTrailProgram {
    /** How hard, as a share of FTP on the flat. */
    enum class Effort(val label: String, val percentFtp: Int) {
        EASY("Easy", 55), STEADY("Steady", 68), TEMPO("Tempo", 80), HARD("Hard", 92),
    }

    const val WARM_UP_MINUTES = 3
    const val COOL_DOWN_MINUTES = 3

    fun program(trail: TrailProgram.Trail, minutes: Int, effort: Effort, seed: Int = trail.key.hashCode()): RideProgram {
        val total = minutes.coerceIn(WARM_UP_MINUTES + COOL_DOWN_MINUTES + 1, 240)
        val phase = (seed and 0xffff) / 65535.0 * 2 * PI
        // Bikes climb gentler hills than the trail's walking ones, so the grade is scaled down a little.
        val steps = (0 until total).map { m ->
            val warm = m < WARM_UP_MINUTES
            val cool = m >= total - COOL_DOWN_MINUTES
            when {
                warm -> RideStep(60, (effort.percentFtp * (0.6 + 0.12 * m)).roundToInt(), 90, 0.0, false, "Warm-up")
                cool -> RideStep(60, (effort.percentFtp * 0.55).roundToInt(), 85, 0.0, false, "Cool-down")
                else -> {
                    val t = (m - WARM_UP_MINUTES).toDouble() / (total - WARM_UP_MINUTES - COOL_DOWN_MINUTES).coerceAtLeast(1)
                    val wave = 0.5 + 0.35 * sin(2 * PI * trail.waves * t + phase) + 0.15 * sin(2 * PI * trail.waves * 2.7 * t + phase * 1.7)
                    val grade = (wave.coerceIn(0.0, 1.0) * trail.maxIncline * 0.8 * 2).roundToInt() / 2.0
                    val power = (effort.percentFtp + grade * 2.5).roundToInt().coerceAtMost(110)
                    RideStep(60, power, null, grade, grade >= 6.0, if (grade >= 3.0) "Climb" else "Ride")
                }
            }
        }
        return RideProgram(
            name = "${trail.name} ride · $total min",
            steps = steps,
            description = trail.blurb,
            coolDownFromSeconds = (total - COOL_DOWN_MINUTES) * 60,
        )
    }
}
