package com.ofit.protocol

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class SimulatedBikeTest {
    private fun ride(bike: SimulatedBike, seconds: Int, input: SimulatedBike.Input): BikeReading {
        var r = bike.step(0.1, input)
        repeat(seconds * 10 - 1) { r = bike.step(0.1, input) }
        return r
    }

    @Test
    fun `power and cadence settle on what the rider pushes, with a little noise`() {
        val bike = SimulatedBike()
        val input = SimulatedBike.Input(targetWatts = 200, targetCadenceRpm = 90)
        val early = bike.step(0.1, input)
        assertTrue(early.powerWatts < 50 && early.cadenceRpm < 20, "it starts from standing: $early") // a lag, not a jump
        repeat(100) { bike.step(0.1, input) } // ten seconds to get up to it
        val readings = (0 until 600).map { bike.step(0.1, input) }
        assertTrue(readings.all { it.powerWatts in 180..220 }, "power stays within 10 % of target")
        assertTrue(readings.map { it.powerWatts }.toSet().size > 5, "and it wanders")
        assertTrue(readings.all { it.cadenceRpm in 86..94 })
    }

    @Test
    fun `speed follows power and gradient, and distance adds up`() {
        val flat = ride(SimulatedBike(), 90, SimulatedBike.Input(200, 90, 0.0))
        assertEquals(33.0, flat.speedKph, 3.0)
        val climb = ride(SimulatedBike(), 90, SimulatedBike.Input(200, 90, 6.0))
        assertEquals(13.0, climb.speedKph, 2.0)
        assertTrue(climb.speedKph < flat.speedKph / 2)
        // 90 seconds at about 30 km/h is a bit over 600 m once it has got going.
        assertTrue(flat.distanceMeters in 500.0..900.0, flat.distanceMeters.toString())
        assertEquals(6.0, climb.gradePercent, 0.0)
    }

    @Test
    fun `coasting stops the pedals and slows the bike slowly, and the same seed gives the same ride`() {
        val bike = SimulatedBike()
        ride(bike, 60, SimulatedBike.Input(250, 90, 0.0))
        val coasting = ride(bike, 10, SimulatedBike.Input(0, 0, 0.0, pedalling = false))
        assertEquals(0, coasting.powerWatts); assertEquals(0, coasting.cadenceRpm)
        assertTrue(coasting.speedKph in 15.0..36.0, "still rolling after ten seconds: ${coasting.speedKph}")
        val a = ride(SimulatedBike(70.0, Random(9)), 30, SimulatedBike.Input(180, 85, 2.0))
        val b = ride(SimulatedBike(70.0, Random(9)), 30, SimulatedBike.Input(180, 85, 2.0))
        assertEquals(a, b)
        bike.reset()
        assertEquals(0.0, bike.step(0.1, SimulatedBike.Input(0, 0, 0.0, false)).speedKph, 0.0)
    }

    @Test
    fun `it feeds the ride numbers like a real bike would`() {
        val bike = SimulatedBike()
        val stats = RideStats(PowerZones(250))
        val input = SimulatedBike.Input(250, 90, 0.0)
        var elapsed = 0L
        repeat(300) { second ->
            repeat(10) { r -> bike.step(0.1, input).also { if (r == 9) stats.add(elapsed, it.powerWatts, it.cadenceRpm) } }
            elapsed += 1000
        }
        assertTrue(stats.averagePowerWatts in 225..255, stats.averagePowerWatts.toString())
        assertTrue(stats.secondsInZone(4) > 200, "threshold power is zone 4")
        assertTrue(stats.kcal > 60)
    }
}
