package com.ofit.app.workout

import com.ofit.protocol.RidePhysics
import com.ofit.protocol.RideProgram
import com.ofit.protocol.WorkoutStep

/**
 * The road's real hills (user 2026-11-26): the workout's incline plan as "metres,percent;metres,percent;...",
 * from where each step starts, for the 3D page to build a road that climbs and falls where the workout will.
 * Null when the plan is flat (or all one grade), where tilting the whole view is right.
 */
object RoadProfile {
    /** A run: each step's start by the belt's speed and time. */
    fun forRun(steps: List<WorkoutStep>): String? {
        var metres = 0.0
        val points = steps.map { s -> (metres to s.inclinePercent).also { metres += s.speedKph / 3.6 * s.durationSeconds } }
        return encode(points)
    }

    /**
     * The course's own hills for a ride (user 2026-11-26: "I want hills on the course itself"): a smooth rolling grade, in percent, at [distance]
     * metres, on top of the workout's own step grades. [amplitude] is how hilly the landscape is, [phase] makes each ride's hills its own.
     */
    fun course(distance: Double, amplitude: Double, phase: Double): Double =
        amplitude * (0.62 * kotlin.math.sin(distance / 320.0 + phase) + 0.38 * kotlin.math.sin(distance / 140.0 + 2 * phase))

    /** How hilly each landscape is: the largest grade its rolling hills add (percent). */
    fun amplitudeFor(land: String?): Double = when (land) {
        "mountains" -> 6.0; "tuscany" -> 4.5; "pine", "moor" -> 4.0; "forest", "autumn", "tropics" -> 3.0; "desert", "meadow" -> 2.5
        "coast", "town", "fields" -> 1.8; else -> 3.0
    }

    /** A ride: the road from the step grades and the course's hills, sampled every 25 m, started where each step starts by the speed its power gives. */
    fun forRide(program: RideProgram, ftpWatts: Int, massKg: Double, amplitude: Double = 0.0, phase: Double = 0.0): String? {
        var metres = 0.0
        val points = mutableListOf<Pair<Double, Double>>()
        for (s in program.steps) {
            var left = s.durationSeconds.toDouble()
            while (left > 0) {
                val grade = (s.gradePercent + course(metres, amplitude, phase)).coerceIn(-10.0, 20.0)
                val v = RidePhysics.speedForPower(s.watts(ftpWatts).toDouble(), grade, massKg).coerceAtLeast(1.0)
                points += metres to grade
                val slice = minOf(25.0, v * left) // metres, or what is left of the step
                metres += slice
                left -= slice / v
            }
        }
        return encode(points, 0.25)
    }

    private fun encode(points: List<Pair<Double, Double>>, minChange: Double = 0.0): String? {
        if (points.map { it.second }.distinct().size < 2) return null
        val merged = mutableListOf<Pair<Double, Double>>()
        for (p in points) if (merged.isEmpty() || kotlin.math.abs(merged.last().second - p.second) > minChange) merged += p
        return merged.joinToString(";") { "%d,%.1f".format(java.util.Locale.ROOT, it.first.toInt(), it.second) }
    }
}
