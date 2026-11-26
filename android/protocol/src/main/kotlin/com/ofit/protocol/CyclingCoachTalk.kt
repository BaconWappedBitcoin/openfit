package com.ofit.protocol

/**
 * What the cycling coach says, and when (cyclist support, 2026-11-26). The running coach talks about
 * speed and incline; a cyclist needs cadence, power zones, gears, climbing, standing and fuelling.
 * Like [CoachTalk], lines are dealt from shuffled pools so nothing repeats until all have been used,
 * and nothing comes more often than every [MIN_GAP_MILLIS], except the warning before a change.
 */
class CyclingCoachTalk(
    private val random: kotlin.random.Random = kotlin.random.Random.Default,
    /** The rider's power zones, to say "zone 4" as well as watts; null: watts only. */
    var zones: PowerZones? = null,
) {
    /** What a step asks of the rider. Absent parts are free (ride how you like). */
    data class Target(
        val watts: Int? = null,
        val cadenceRpm: Int? = null,
        val gradePercent: Double = 0.0,
        val standing: Boolean = false,
    )

    /** The ride right now, as the coach sees it. */
    data class State(
        val running: Boolean,
        val coolingDown: Boolean = false,
        val elapsedMillis: Long,
        val remainingMillis: Long,
        val stepIndex: Int,
        val stepRemainingMillis: Long,
        val powerWatts: Int? = null,
        val cadenceRpm: Int? = null,
        val target: Target? = null,
        val next: Target? = null,
    )

    private val encouragement = ShuffleBag(ENCOURAGEMENT, random)
    private val cadenceUp = ShuffleBag(CADENCE_UP, random)
    private val cadenceDown = ShuffleBag(CADENCE_DOWN, random)
    private val powerUp = ShuffleBag(POWER_UP, random)
    private val powerDown = ShuffleBag(POWER_DOWN, random)
    private val climbTips = ShuffleBag(CLIMB_TIPS, random)
    private val formTips = ShuffleBag(FORM_TIPS, random)
    private val fuel = ShuffleBag(FUEL, random)

    private var lastAt = Long.MIN_VALUE / 2
    private var warnedStep = -1
    private val said = mutableSetOf<String>()
    private var offCadenceSince = -1L
    private var offPowerSince = -1L
    private var lastCue = Long.MIN_VALUE / 2
    private var lastCheckIn = 0L
    private var lastFuelMinute = 0

    fun reset() {
        lastAt = Long.MIN_VALUE / 2; warnedStep = -1; said.clear()
        offCadenceSince = -1L; offPowerSince = -1L; lastCue = Long.MIN_VALUE / 2; lastCheckIn = 0L; lastFuelMinute = 0
    }

    /** The line to say now, or null. Call about once a second. */
    fun update(s: State, nowMillis: Long): String? {
        if (s.coolingDown) return once("cool", nowMillis, urgent = true) { COOL.random(random) }
        if (!s.running) return null

        // Ten seconds before the next block: what it is, and how to meet it.
        val next = s.next
        if (next != null && s.stepRemainingMillis in 5_000..11_000 && warnedStep != s.stepIndex) {
            warnedStep = s.stepIndex
            return say(warning(s.target, next), nowMillis, urgent = true)
        }
        if (s.elapsedMillis < 20_000) return once("start", nowMillis) { START.random(random) }
        if (s.remainingMillis in 1..60_000) return once("last", nowMillis, urgent = true) { LAST.random(random) }
        val total = s.elapsedMillis + s.remainingMillis
        if (total > 8 * 60_000 && s.elapsedMillis >= total / 2) {
            return once("half", nowMillis) { "Halfway. ${minutes(s.remainingMillis)} to go. ${encouragement.next()}" }
        }

        // Fuelling: a drink every fifteen minutes, food on a long ride.
        val minute = (s.elapsedMillis / 60_000).toInt()
        if (minute >= 15 && minute % 15 == 0 && minute != lastFuelMinute && canSpeak(nowMillis)) {
            lastFuelMinute = minute
            return say(fuel.next(), nowMillis)
        }

        // Cues against the step's target, each only after the rider has been off it for a while.
        val target = s.target
        if (target != null) {
            cadenceCue(s, target, nowMillis)?.let { return it }
            powerCue(s, target, nowMillis)?.let { return it }
        }
        // Every few minutes a check-in, taking turns between encouragement and form.
        if (s.elapsedMillis - lastCheckIn >= CHECK_IN_MILLIS && s.elapsedMillis > 60_000 && canSpeak(nowMillis)) {
            lastCheckIn = s.elapsedMillis
            return say(if ((s.elapsedMillis / CHECK_IN_MILLIS) % 2 == 0L) encouragement.next() else formTips.next(), nowMillis)
        }
        return null
    }

    private fun cadenceCue(s: State, t: Target, now: Long): String? {
        val want = t.cadenceRpm ?: return null
        val have = s.cadenceRpm ?: return null
        if (have <= 0 || kotlin.math.abs(have - want) <= CADENCE_SLACK) { offCadenceSince = -1L; return null }
        if (offCadenceSince < 0) offCadenceSince = s.elapsedMillis
        if (s.elapsedMillis - offCadenceSince < OFF_TARGET_MILLIS || s.elapsedMillis - lastCue < CUE_GAP_MILLIS || !canSpeak(now)) return null
        lastCue = s.elapsedMillis
        offCadenceSince = -1L
        val line = if (have < want) cadenceUp.next() else cadenceDown.next()
        return say(line.replace("{rpm}", want.toString()), now)
    }

    private fun powerCue(s: State, t: Target, now: Long): String? {
        val want = t.watts ?: return null
        val have = s.powerWatts ?: return null
        val off = kotlin.math.abs(have - want) > want * POWER_SLACK && have > 0
        if (!off) { offPowerSince = -1L; return null }
        if (offPowerSince < 0) offPowerSince = s.elapsedMillis
        if (s.elapsedMillis - offPowerSince < OFF_TARGET_MILLIS || s.elapsedMillis - lastCue < CUE_GAP_MILLIS || !canSpeak(now)) return null
        lastCue = s.elapsedMillis
        offPowerSince = -1L
        val line = if (have < want) powerUp.next() else powerDown.next()
        return say(line.replace("{watts}", want.toString()), now)
    }

    /** The warning before a change: what is coming and how to ride it. */
    fun warning(current: Target?, next: Target): String {
        val parts = mutableListOf<String>()
        parts += OPENING.random(random)
        if (next.standing && current?.standing != true) {
            parts += "Out of the saddle for the next block: hands wide, weight back over the pedals."
        } else if (current?.standing == true && !next.standing) {
            parts += "Back in the saddle."
        }
        if (next.gradePercent >= 4.0 && next.gradePercent > (current?.gradePercent ?: 0.0) + 1.5) {
            parts += "A climb of ${"%.0f".format(java.util.Locale.ROOT, next.gradePercent)} percent. ${climbTips.next()}"
        }
        next.watts?.let { w ->
            val zone = zones?.zoneOf(w)
            val where = zone?.let { ", zone $it, ${PowerZones.zone(it).name.lowercase()}" } ?: ""
            val cur = current?.watts
            val how = when {
                cur == null -> "Settle in at"
                w > cur * 1.1 -> "Step it up to"
                w < cur * 0.9 -> "Ease off to"
                else -> "Hold"
            }
            parts += "$how $w watts$where."
        }
        next.cadenceRpm?.let { parts += "Aim for $it revs a minute." }
        return parts.joinToString(" ")
    }

    private fun minutes(millis: Long): String {
        val m = ((millis + 30_000) / 60_000).toInt().coerceAtLeast(1)
        return if (m == 1) "one minute" else "$m minutes"
    }

    private fun once(key: String, now: Long, urgent: Boolean = false, line: () -> String): String? {
        if (key in said) return null
        if (!urgent && now - lastAt < MIN_GAP_MILLIS) return null
        said += key
        lastAt = now
        return line()
    }

    private fun canSpeak(now: Long) = now - lastAt >= MIN_GAP_MILLIS

    /** Say [line] now: warnings (urgent) always, anything else only if the last line was long enough ago. */
    private fun say(line: String, now: Long, urgent: Boolean = false): String? {
        if (!urgent && !canSpeak(now)) return null
        lastAt = now
        return line
    }

    companion object {
        const val MIN_GAP_MILLIS = 8_000L
        const val CHECK_IN_MILLIS = 4 * 60_000L
        const val CUE_GAP_MILLIS = 90_000L
        const val OFF_TARGET_MILLIS = 12_000L
        const val CADENCE_SLACK = 8
        const val POWER_SLACK = 0.12

        private val OPENING = listOf("Ten seconds.", "Change coming.", "Get ready.", "Next block in ten.")
        private val START = listOf(
            "Let's ride. Easy spin to start, find your rhythm.",
            "Good to see you on the bike. Spin it loose for the first few minutes.",
            "Here we go. Smooth pedal strokes, shoulders relaxed.",
        )
        private val LAST = listOf(
            "Last minute. Empty the tank.",
            "One minute left. Finish strong.",
            "Final minute: everything you have left.",
        )
        private val COOL = listOf(
            "Cool-down. Drop the gear, spin easy, let your heart rate settle.",
            "Nice work. Easy spinning now, light resistance, breathe it out.",
            "Roll it out gently. You earned an easy spin.",
        )
        private val ENCOURAGEMENT = listOf(
            "Strong and smooth. Keep it going.", "You're riding really well.", "Stay tall, breathe deep.",
            "That's the effort. Hold it.", "Good rhythm. Don't let it drift.", "Looking strong.",
            "Every pedal stroke counts. Keep turning.", "You're doing great.",
        )
        private val FORM_TIPS = listOf(
            "Check your shoulders: drop them, and loosen your grip.", "Pedal in circles, not squares: pull up as well as push down.",
            "Keep your hips still and your core tight.", "Relax your hands and breathe from the belly.",
            "Eyes up, chin level, elbows soft.", "Smooth is fast. Even pressure all the way round.",
        )
        private val CADENCE_UP = listOf(
            "Spin it up a touch: aim for {rpm}.", "Lighter gear, quicker legs. Target {rpm} revs.",
            "Your cadence has dropped: pick it up to {rpm}.", "Quicken the pedals, back to {rpm}.",
        )
        private val CADENCE_DOWN = listOf(
            "Settle your cadence: aim for {rpm}.", "You're spinning too fast. Add a little gear, back to {rpm}.",
            "Slow the legs a touch, target {rpm}.", "Smooth it out at {rpm} revs.",
        )
        private val POWER_UP = listOf(
            "A bit under target. Push to {watts} watts.", "Find a little more: {watts} watts is the goal.",
            "Dig in and bring it up to {watts}.", "You've slipped under. Back to {watts} watts.",
        )
        private val POWER_DOWN = listOf(
            "You're over target. Ease back to {watts} watts.", "Hold back a little: {watts} watts, no more.",
            "Too hot, settle to {watts}.", "Save something for later. Back to {watts} watts.",
        )
        private val CLIMB_TIPS = listOf(
            "Shift down early, stay seated, keep your cadence up.", "Settle into a rhythm and don't charge it.",
            "Keep your upper body quiet and breathe steadily.", "Find a gear you can spin and stay in it.",
        )
        private val FUEL = listOf(
            "Time for a drink. Small sips, often.", "Take some water now, you can't ride on empty.",
            "Have a drink, and some food if this ride is long.", "Sip some fluid while the effort is steady.",
        )
    }
}
