package com.ofit.protocol

import kotlin.math.roundToInt

/**
 * Video rides (user request 2026-11-26): the cyclist's counterpart of the YouTube running workouts. A
 * virtual cycling video plays behind the ride, its clock tied to the workout's, and the workout asks for
 * power as a share of FTP. The video's road is not read, so the ride is flat with the effort rolling a
 * little (a steady block, then a short harder one), between a warm-up and a cool-down.
 */
data class RideVideo(val id: String, val title: String, val place: String, val blurb: String)

object RideVideos {
    /** Virtual cycling videos found on YouTube (2026-11-26); they play in YouTube's own embedded player. */
    val ALL = listOf(
        RideVideo("v30uG7yFf4g", "Scenic ride in the Allgäu", "Bavaria, Germany", "Rolling Alpine foothills, meadows and villages."),
        RideVideo("AX8sC_kR46M", "Autumn through Bavaria", "Bavaria, Germany", "Golden autumn woods and quiet lanes, natural sound."),
        RideVideo("oyHU84nY3CY", "Heiligenblut mountain roads", "Austria", "Mountain roads under the Grossglockner."),
        RideVideo("70eKJysb1Zs", "Leafy lanes of central England", "Worcestershire, England", "Hedgerows and country lanes, no music."),
        RideVideo("bspsWfRnEzI", "Gravel ride in Germany", "Germany", "Gravel tracks through fields and forest."),
        RideVideo("MlXB6WTtuc4", "Stationary bike scenery", "Scenic route", "A steady scenic ride for the indoor bike."),
        RideVideo("cmeAyWi5A7M", "Spain interval ride", "Spain", "A training ride on Spanish roads."),
    )
}

object RideVideoProgram {
    /** One-minute steps: a warm-up, the effort rolling (three minutes steady, one a little harder), a cool-down. */
    fun program(title: String, minutes: Int, effort: RideTrailProgram.Effort): RideProgram {
        val total = minutes.coerceIn(RideTrailProgram.WARM_UP_MINUTES + RideTrailProgram.COOL_DOWN_MINUTES + 1, 240)
        val warm = RideTrailProgram.WARM_UP_MINUTES
        val cool = RideTrailProgram.COOL_DOWN_MINUTES
        val steps = (0 until total).map { m ->
            when {
                m < warm -> RideStep(60, (effort.percentFtp * (0.6 + 0.12 * m)).roundToInt(), 90, 0.0, false, "Warm-up")
                m >= total - cool -> RideStep(60, (effort.percentFtp * 0.55).roundToInt(), 85, 0.0, false, "Cool-down")
                (m - warm) % 4 == 3 -> RideStep(60, (effort.percentFtp * 1.12).roundToInt().coerceAtMost(110), null, 0.0, false, "Push")
                else -> RideStep(60, effort.percentFtp, null, 0.0, false, "Ride")
            }
        }
        return RideProgram(name = "$title · $total min", steps = steps, description = "A video ride: the road is on screen, the targets are yours.", coolDownFromSeconds = (total - cool) * 60)
    }
}
