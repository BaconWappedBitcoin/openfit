package com.ofit.protocol

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * What a ride adds up to, from power and cadence readings (about one a second): the numbers a
 * cyclist looks for on the screen and in the summary. Work is the honest calorie measure on a
 * bike: with the body's roughly 24 % efficiency, kilojoules of work come out within a percent of
 * kilocalories burned, so no body model is needed.
 */
class RideStats(private val zones: PowerZones? = null) {
    private var lastElapsed = -1L
    private var powerSeconds = 0.0          // watts x seconds = joules
    private var seconds = 0.0
    private var cadenceSum = 0.0
    private var cadenceSeconds = 0.0
    private val zoneSeconds = DoubleArray(8)
    private val window = ArrayDeque<Int>()  // the last 30 one-second samples, for normalized power
    private var fourthPowerSum = 0.0
    private var fourthPowerCount = 0
    var maxPowerWatts = 0
        private set

    /** Add a reading at [elapsedMillis] into the workout. Gaps longer than 5 s count as 5 s (a dropout, not a rest). */
    fun add(elapsedMillis: Long, powerWatts: Int, cadenceRpm: Int? = null) {
        val dt = if (lastElapsed < 0) 1.0 else ((elapsedMillis - lastElapsed) / 1000.0).coerceIn(0.0, 5.0)
        lastElapsed = elapsedMillis
        val w = powerWatts.coerceAtLeast(0)
        seconds += dt
        powerSeconds += w * dt
        maxPowerWatts = maxOf(maxPowerWatts, w)
        if (cadenceRpm != null && cadenceRpm > 0) { cadenceSum += cadenceRpm * dt; cadenceSeconds += dt }
        zones?.let { zoneSeconds[it.zoneOf(w)] += dt }
        // Normalized power: the fourth-power mean of a 30-second rolling average, back to a power.
        window.addLast(w)
        if (window.size > 30) window.removeFirst()
        if (window.size == 30) { fourthPowerSum += window.average().pow(4); fourthPowerCount++ }
    }

    val elapsedSeconds: Int get() = seconds.roundToInt()
    val averagePowerWatts: Int get() = if (seconds > 0) (powerSeconds / seconds).roundToInt() else 0
    val averageCadenceRpm: Int get() = if (cadenceSeconds > 0) (cadenceSum / cadenceSeconds).roundToInt() else 0

    /** Normalized power: what the same average would be if the ride had been perfectly steady; null in the first 30 s. */
    val normalizedPowerWatts: Int? get() =
        if (fourthPowerCount == 0) null else (fourthPowerSum / fourthPowerCount).pow(0.25).roundToInt()

    /** Work done, kilojoules. */
    val kilojoules: Double get() = powerSeconds / 1000.0

    /** Calories burned (kilocalories): kilojoules over 4.184 kJ per kcal, divided by about 24 % efficiency. */
    val kcal: Int get() = (kilojoules / 4.184 / 0.24).roundToInt()

    /** Seconds spent in power zone [zone] (needs the zones). */
    fun secondsInZone(zone: Int): Int = zoneSeconds[zone.coerceIn(1, 7)].roundToInt()

    /** Intensity factor (normalized power over FTP) and training stress score, for the summary; null without data. */
    fun intensityFactor(): Double? = normalizedPowerWatts?.let { zones?.let { z -> it.toDouble() / z.ftpWatts } }
    fun trainingStress(): Int? {
        val np = normalizedPowerWatts ?: return null
        val ftp = zones?.ftpWatts ?: return null
        val intensity = np.toDouble() / ftp
        return ((seconds * np * intensity) / (ftp * 3600.0) * 100).roundToInt()
    }

    /** Watts per kilogram of body weight. */
    fun wattsPerKg(watts: Int, weightKg: Double): Double = if (weightKg > 0) watts / weightKg else 0.0
}
