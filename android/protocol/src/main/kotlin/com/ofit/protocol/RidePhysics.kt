package com.ofit.protocol

import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

/**
 * How fast a rider goes for a given power on a given gradient: the standard cycling power
 * equation (rolling resistance, gravity and air drag), the same idea virtual cycling apps use to
 * turn watts into speed. It gives a bike on a trainer, which has no road under it, a believable
 * speed for the 3D ride, and a simulated bike something to report.
 */
object RidePhysics {
    const val GRAVITY = 9.80665
    const val AIR_DENSITY = 1.226      // kg/m3, sea level
    const val ROLLING_RESISTANCE = 0.004 // tarmac, road tyres
    const val DRAG_AREA = 0.36           // CdA in m2, a typical rider on the hoods
    const val DRIVETRAIN_EFFICIENCY = 0.975

    /** Power (watts at the pedals) needed to hold [speedMps] on [gradePercent] with [massKg] (rider and bike). */
    fun powerForSpeed(speedMps: Double, gradePercent: Double, massKg: Double): Double {
        val theta = atan(gradePercent / 100.0)
        val roll = massKg * GRAVITY * cos(theta) * ROLLING_RESISTANCE
        val climb = massKg * GRAVITY * sin(theta)
        val drag = 0.5 * AIR_DENSITY * DRAG_AREA * speedMps * speedMps
        return (roll + climb + drag) * speedMps / DRIVETRAIN_EFFICIENCY
    }

    /**
     * The steady speed in metres per second for [watts] on [gradePercent]. Zero power gives zero
     * (a trainer rider who stops pedalling stops, whatever the road did). Found by bisection, so it
     * is exact to a centimetre a second and cannot go wrong on a steep downhill.
     */
    fun speedForPower(watts: Double, gradePercent: Double, massKg: Double): Double {
        if (watts <= 0.0) return 0.0
        var lo = 0.0
        var hi = 30.0 // 108 km/h
        if (powerForSpeed(hi, gradePercent, massKg) <= watts) return hi
        // On a descent the power needed can be negative at low speed: find the first speed that needs [watts].
        repeat(60) {
            val mid = (lo + hi) / 2
            if (powerForSpeed(mid, gradePercent, massKg) < watts) lo = mid else hi = mid
        }
        return (lo + hi) / 2
    }

    fun mpsToKph(mps: Double) = mps * 3.6
}
