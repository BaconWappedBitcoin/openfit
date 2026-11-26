package com.ofit.protocol

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class CyclingTest {
    // ---- power zones ----
    @Test
    fun `zones are a share of FTP and their edges line up`() {
        val z = PowerZones(200)
        assertEquals(1, z.zoneOf(100)); assertEquals(2, z.zoneOf(140)); assertEquals(3, z.zoneOf(170))
        assertEquals(4, z.zoneOf(200)); assertEquals(5, z.zoneOf(230)); assertEquals(6, z.zoneOf(280)); assertEquals(7, z.zoneOf(400))
        for (zone in 1..6) assertEquals(z.lowerBound(zone + 1) - 1, z.upperBound(zone))
        assertNull(z.upperBound(7))
        assertEquals(50, z.percent(100)); assertEquals(100, z.percent(200))
        // Every power falls in the zone whose bounds contain it.
        for (w in 0..500 step 7) {
            val zone = z.zoneOf(w)
            assertTrue(w >= z.lowerBound(zone) && (z.upperBound(zone)?.let { w <= it } ?: true), "$w W in zone $zone")
        }
        assertEquals(4, z.zoneOf(z.targetFor(4)))
        assertEquals(190, PowerZones.ftpFromTwentyMinuteTest(200))
        assertEquals("Threshold", PowerZones.zone(4).name)
    }

    // ---- ride numbers ----
    @Test
    fun `a steady ride adds up to the right work, calories and averages`() {
        val stats = RideStats(PowerZones(200))
        // Ten minutes at 200 W, 90 rpm: 120 kJ of work, about 120 kcal (work in kJ is within a percent of kcal).
        for (s in 0 until 600) stats.add(s * 1000L, 200, 90)
        assertEquals(600, stats.elapsedSeconds)
        assertEquals(200, stats.averagePowerWatts)
        assertEquals(90, stats.averageCadenceRpm)
        assertEquals(120.0, stats.kilojoules, 0.5)
        assertEquals(120, stats.kcal)
        assertEquals(200, stats.normalizedPowerWatts)
        assertEquals(600, stats.secondsInZone(4))
        assertEquals(1.0, stats.intensityFactor()!!, 0.01)
        assertEquals(2.5, stats.wattsPerKg(200, 80.0), 1e-9)
    }

    @Test
    fun `a variable ride has a higher normalized power than its average, and dropouts and coasting are handled`() {
        val stats = RideStats(PowerZones(250))
        for (s in 0 until 600) stats.add(s * 1000L, if ((s / 30) % 2 == 0) 100 else 300, if (s % 30 < 25) 85 else 0)
        assertEquals(200, stats.averagePowerWatts)
        assertTrue(stats.normalizedPowerWatts!! > 200)
        assertEquals(85, stats.averageCadenceRpm) // zero cadence (coasting) is left out of the average
        assertEquals(300, stats.maxPowerWatts)
        // A one-minute dropout counts as five seconds, not sixty.
        val gap = RideStats(); gap.add(0, 100); gap.add(60_000, 100)
        assertEquals(6, gap.elapsedSeconds)
        assertNull(RideStats().normalizedPowerWatts)
    }

    // ---- the cycling coach ----
    private fun state(
        elapsed: Long, remaining: Long = 1_800_000, stepRemaining: Long = 120_000, step: Int = 0, power: Int? = null, cadence: Int? = null,
        target: CyclingCoachTalk.Target? = null, next: CyclingCoachTalk.Target? = null, cooling: Boolean = false,
    ) = CyclingCoachTalk.State(true, cooling, elapsed, remaining, step, stepRemaining, power, cadence, target, next)

    @Test
    fun `it greets, warns before a block with watts and zone, and says the last minute once`() {
        val coach = CyclingCoachTalk(Random(1), PowerZones(200))
        assertNotNull(coach.update(state(2_000), 2_000), "a greeting at the start")
        assertNull(coach.update(state(3_000), 3_000), "only once")
        val warn = coach.update(
            state(600_000, stepRemaining = 9_000, target = CyclingCoachTalk.Target(watts = 150), next = CyclingCoachTalk.Target(watts = 220, cadenceRpm = 90)),
            600_000,
        )!!
        assertTrue("220 watts" in warn && "zone 5" in warn && "Step it up" in warn && "90 revs" in warn, warn)
        assertNull(coach.update(state(601_000, stepRemaining = 8_000, next = CyclingCoachTalk.Target(watts = 220)), 601_000), "one warning per step")
        assertNotNull(coach.update(state(1_740_000, remaining = 50_000), 1_740_000))
        assertNull(coach.update(state(1_745_000, remaining = 45_000), 1_745_000))
    }

    @Test
    fun `climbs and standing blocks are called out`() {
        val coach = CyclingCoachTalk(Random(2))
        val flat = CyclingCoachTalk.Target(watts = 180)
        val hill = CyclingCoachTalk.Target(watts = 230, gradePercent = 7.0)
        val warn = coach.warning(flat, hill)
        assertTrue("climb of 7 percent" in warn, warn)
        val stand = coach.warning(flat, CyclingCoachTalk.Target(watts = 300, standing = true))
        assertTrue("Out of the saddle" in stand, stand)
        assertTrue("Back in the saddle" in coach.warning(CyclingCoachTalk.Target(standing = true), flat))
    }

    @Test
    fun `cadence and power cues wait until the rider has been off target a while, then come at most every ninety seconds`() {
        val coach = CyclingCoachTalk(Random(3))
        val target = CyclingCoachTalk.Target(watts = 200, cadenceRpm = 90)
        coach.update(state(2_000), 2_000) // the greeting
        var line: String? = null
        var at = 100_000L
        // Cadence 70 against 90, power on target: silent for the first seconds, then one cue.
        val lines = mutableListOf<String>()
        while (at < 140_000L) {
            coach.update(state(at, power = 200, cadence = 70, target = target), at)?.let { lines += it }
            at += 1_000
        }
        assertEquals(1, lines.size, lines.toString())
        assertTrue("90" in lines[0], lines[0])
        // On target: nothing.
        val quiet = CyclingCoachTalk(Random(3)); quiet.update(state(2_000), 2_000)
        assertTrue((100..200).none { quiet.update(state(it * 1000L, power = 205, cadence = 88, target = target), it * 1000L) != null })
        // Far under power: a power cue naming the target.
        val low = CyclingCoachTalk(Random(4)); low.update(state(2_000), 2_000)
        val cues = (100..130).mapNotNull { low.update(state(it * 1000L, power = 120, cadence = 90, target = target), it * 1000L) }
        assertEquals(1, cues.size); assertTrue("200" in cues[0], cues[0])
        assertFalse(line != null)
    }

    @Test
    fun `no line repeats before the pool is used, there is a drink every fifteen minutes, and the cool-down is announced once`() {
        val coach = CyclingCoachTalk(Random(5))
        val seen = mutableListOf<String>()
        var t = 70_000L
        // Check-ins every four minutes for 25 minutes (the pools hold six or more lines each).
        while (t < 1_500_000L) { coach.update(state(t, remaining = 4_000_000), t)?.let { seen += it }; t += 1_000 }
        assertTrue(seen.any { "drink" in it.lowercase() || "water" in it.lowercase() || "fluid" in it.lowercase() })
        val checkIns = seen.filter { "drink" !in it.lowercase() && "water" !in it.lowercase() && "fluid" !in it.lowercase() && "Halfway" !in it }
        assertEquals(checkIns.size, checkIns.toSet().size, "no repeats in a short run of check-ins")
        val cool = CyclingCoachTalk(Random(6))
        assertNotNull(cool.update(state(900_000, cooling = true), 900_000))
        assertNull(cool.update(state(901_000, cooling = true), 901_000))
        assertNull(cool.update(CyclingCoachTalk.State(false, false, 5_000, 100_000, 0, 10_000), 5_000), "silent when not running")
    }

    // ---- power to speed ----
    @Test
    fun `power gives believable speeds on the flat, climbing and descending`() {
        val mass = 80.0 // rider and bike
        // 200 W on the flat: about 33 km/h for a rider on the hoods.
        val flat = RidePhysics.mpsToKph(RidePhysics.speedForPower(200.0, 0.0, mass))
        assertEquals(33.0, flat, 2.0)
        // The same power up a 6 % climb is far slower, around 13 km/h.
        val climb = RidePhysics.mpsToKph(RidePhysics.speedForPower(200.0, 6.0, mass))
        assertEquals(13.0, climb, 1.5)
        // And downhill it is much faster.
        assertTrue(RidePhysics.speedForPower(200.0, -4.0, mass) > RidePhysics.speedForPower(200.0, 0.0, mass))
        // More power is always more speed; no power is no speed; the answer solves the equation.
        assertTrue(RidePhysics.speedForPower(300.0, 3.0, mass) > RidePhysics.speedForPower(200.0, 3.0, mass))
        assertEquals(0.0, RidePhysics.speedForPower(0.0, 5.0, mass), 0.0)
        val v = RidePhysics.speedForPower(250.0, 2.0, mass)
        assertEquals(250.0, RidePhysics.powerForSpeed(v, 2.0, mass), 0.5)
        // A heavier rider climbs slower.
        assertTrue(RidePhysics.speedForPower(250.0, 8.0, 95.0) < RidePhysics.speedForPower(250.0, 8.0, 70.0))
    }
}
