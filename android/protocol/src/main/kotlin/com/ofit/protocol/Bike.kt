package com.ofit.protocol

import kotlin.math.exp
import kotlin.random.Random

/** What kind of machine a workout is for. Treadmills have speed and incline; bikes have power, cadence and resistance. */
enum class MachineKind { TREADMILL, BIKE }

/** One reading from a bike (a real one over Bluetooth, or [SimulatedBike]). */
data class BikeReading(
    val powerWatts: Int,
    val cadenceRpm: Int,
    val speedKph: Double,
    /** Metres since the ride began. */
    val distanceMeters: Double,
    /** The road's gradient, percent: what the ride is simulating. */
    val gradePercent: Double,
    /** The machine's own resistance level, when it reports one. */
    val resistanceLevel: Int? = null,
)

/** Something that rides: the made-up [SimulatedBike], or a real one ([LiveBike]). */
interface Bike {
    /** Move on by [dtSeconds] with the rider's [input], and return the reading. */
    fun step(dtSeconds: Double, input: SimulatedBike.Input): BikeReading
}

/**
 * A made-up bike (cyclist support, 2026-11-26): nobody on this project owns one yet, so the whole
 * cyclist experience (the screens, the coach, the numbers) is built and tried against this, and a
 * real bike later replaces it without changing anything above. It behaves like a rider on a
 * trainer: power and cadence follow what the rider "pushes" with a little lag and a little noise,
 * and speed follows from the power and the gradient with the bike's inertia (see [RidePhysics]).
 */
class SimulatedBike(
    private val massKg: Double = 80.0,
    private val random: Random = Random(1),
) : Bike {
    /** What the simulated rider is doing. */
    data class Input(
        val targetWatts: Int,
        val targetCadenceRpm: Int = 90,
        val gradePercent: Double = 0.0,
        /** False: coasting, the pedals still. */
        val pedalling: Boolean = true,
    )

    private var power = 0.0
    private var cadence = 0.0
    private var speedMps = 0.0
    private var distance = 0.0

    /** Move the bike on by [dtSeconds] and return its reading. */
    override fun step(dtSeconds: Double, input: Input): BikeReading {
        val dt = dtSeconds.coerceIn(0.0, 1.0)
        val wantPower = if (input.pedalling) input.targetWatts.coerceAtLeast(0).toDouble() else 0.0
        val wantCadence = if (input.pedalling) input.targetCadenceRpm.coerceIn(0, 200).toDouble() else 0.0
        // A rider who stops pedalling puts no power in at once; the cadence and the bike slow down after.
        if (!input.pedalling) power = 0.0
        power += (wantPower - power) * (1 - exp(-dt / POWER_LAG_SECONDS))
        cadence += (wantCadence - cadence) * (1 - exp(-dt / CADENCE_LAG_SECONDS))
        // Noise: a rider's power wanders a few percent, their cadence a couple of rpm.
        val shownPower = if (power < 1.0) 0.0 else power * (1 + (random.nextDouble() - 0.5) * 0.08)
        val shownCadence = if (cadence < 1.0) 0.0 else cadence + (random.nextDouble() - 0.5) * 3.0
        // Speed: towards the steady speed for this power on this gradient; coasting loses speed to drag.
        val steady = if (power >= 1.0) RidePhysics.speedForPower(power, input.gradePercent, massKg) else 0.0
        val lag = if (power >= 1.0) SPEED_LAG_SECONDS else COAST_LAG_SECONDS
        speedMps += (steady - speedMps) * (1 - exp(-dt / lag))
        distance += speedMps * dt
        return BikeReading(
            powerWatts = shownPower.toInt(),
            cadenceRpm = shownCadence.toInt().coerceAtLeast(0),
            speedKph = RidePhysics.mpsToKph(speedMps),
            distanceMeters = distance,
            gradePercent = input.gradePercent,
        )
    }

    fun reset() { power = 0.0; cadence = 0.0; speedMps = 0.0; distance = 0.0 }

    companion object {
        const val POWER_LAG_SECONDS = 2.0
        const val CADENCE_LAG_SECONDS = 1.5
        const val SPEED_LAG_SECONDS = 6.0
        const val COAST_LAG_SECONDS = 25.0
    }
}
