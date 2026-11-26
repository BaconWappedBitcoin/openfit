package com.ofit.protocol

import kotlin.math.roundToInt

/**
 * Cycling power zones as a share of the rider's FTP (functional threshold power, the most a rider
 * can hold for about an hour), in the widely used seven-zone model (Coggan). A cyclist's target in
 * a workout is usually "zone 4" or "95 % of FTP", not a number of watts that only suits one person.
 */
class PowerZones(val ftpWatts: Int) {
    init { require(ftpWatts > 0) { "FTP must be positive" } }

    data class Zone(val number: Int, val name: String, val feel: String)

    /** The share of FTP, in percent, a power is. */
    fun percent(watts: Int): Int = (watts * 100.0 / ftpWatts).roundToInt()

    /** The zone a power is in, 1 to 7. */
    fun zoneOf(watts: Int): Int {
        val p = watts * 100.0 / ftpWatts
        return when {
            p < 55.5 -> 1
            p < 75.5 -> 2
            p < 90.5 -> 3
            p < 105.5 -> 4
            p < 120.5 -> 5
            p < 150.5 -> 6
            else -> 7
        }
    }

    /** The lowest power (watts) in [zone]. */
    fun lowerBound(zone: Int): Int = when (zone.coerceIn(1, 7)) {
        1 -> 0
        2 -> at(55.5)
        3 -> at(75.5)
        4 -> at(90.5)
        5 -> at(105.5)
        6 -> at(120.5)
        else -> at(150.5)
    }

    /** The highest power (watts) in [zone]; null for zone 7, which has none. */
    fun upperBound(zone: Int): Int? = if (zone >= 7) null else lowerBound(zone + 1) - 1

    /** A target power for [zone]: the middle of its band (zone 7: a sprint above the zone's start). */
    fun targetFor(zone: Int): Int {
        val z = zone.coerceIn(1, 7)
        val upper = upperBound(z) ?: return (ftpWatts * 1.7).roundToInt()
        return (lowerBound(z) + upper) / 2
    }

    private fun at(percent: Double) = Math.ceil(ftpWatts * percent / 100.0).toInt()

    companion object {
        val ZONES = listOf(
            Zone(1, "Active recovery", "very easy, you could chat all day"),
            Zone(2, "Endurance", "steady and comfortable, full sentences"),
            Zone(3, "Tempo", "working, a few words at a time"),
            Zone(4, "Threshold", "hard but steady, short phrases only"),
            Zone(5, "VO2 max", "very hard, a few minutes at most"),
            Zone(6, "Anaerobic", "all out for a short burst"),
            Zone(7, "Neuromuscular", "a sprint"),
        )

        fun zone(number: Int): Zone = ZONES[number.coerceIn(1, 7) - 1]

        /** An FTP estimate from the average power of a 20-minute all-out test: 95 % of it. */
        fun ftpFromTwentyMinuteTest(averageWatts: Int): Int = (averageWatts * 0.95).roundToInt()
    }
}
