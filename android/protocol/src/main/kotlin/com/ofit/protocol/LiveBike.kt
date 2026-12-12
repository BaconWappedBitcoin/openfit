package com.ofit.protocol

/**
 * A real smart bike or trainer over standard FTMS (Indoor Bike Data 0x2AD2), in place of
 * [SimulatedBike] on the ride screen. Its readings are the bike's own; the workout's target power
 * is sent in ERG mode (Set Target Power), and only when it changes by [MIN_CHANGE_WATTS] or more, or
 * every [RESEND_SECONDS] so a bike that missed one catches up. Commands go out through [send], which
 * the app queues on the link; nothing here waits on Bluetooth.
 *
 * A bike cannot run away like a treadmill belt, but the power asked for is still kept within
 * [maxWatts], and Stop ([stop]) eases the bike off when the ride ends.
 */
class LiveBike(
    private val send: (ByteArray) -> Unit,
    private val maxWatts: Int = 1_000,
) : Bike {

    @Volatile
    private var latest: Ftms.BikeData? = null
    private var distanceMeters = 0.0
    private var lastSentWatts: Int? = null
    private var sinceSentSeconds = 0.0
    private var started = false

    /** A new reading from the bike. Fields a notification leaves out keep their last value. */
    fun onData(data: Ftms.BikeData) {
        val before = latest
        latest = if (before == null) data else Ftms.BikeData(
            speedKph = data.speedKph ?: before.speedKph,
            averageSpeedKph = data.averageSpeedKph ?: before.averageSpeedKph,
            cadenceRpm = data.cadenceRpm ?: before.cadenceRpm,
            averageCadenceRpm = data.averageCadenceRpm ?: before.averageCadenceRpm,
            distanceMeters = data.distanceMeters ?: before.distanceMeters,
            resistanceLevel = data.resistanceLevel ?: before.resistanceLevel,
            powerWatts = data.powerWatts ?: before.powerWatts,
            averagePowerWatts = data.averagePowerWatts ?: before.averagePowerWatts,
            totalKcal = data.totalKcal ?: before.totalKcal,
            heartRateBpm = data.heartRateBpm ?: before.heartRateBpm,
            elapsedSeconds = data.elapsedSeconds ?: before.elapsedSeconds,
            remainingSeconds = data.remainingSeconds ?: before.remainingSeconds,
        )
    }

    override fun step(dtSeconds: Double, input: SimulatedBike.Input): BikeReading {
        val dt = dtSeconds.coerceIn(0.0, 1.0)
        if (input.pedalling) {
            if (!started) {
                // Take control and start before the first target, as FTMS asks.
                send(Ftms.requestControl())
                send(Ftms.start())
                started = true
            }
            val target = input.targetWatts.coerceIn(0, maxWatts)
            sinceSentSeconds += dt
            val last = lastSentWatts
            if (last == null || kotlin.math.abs(target - last) >= MIN_CHANGE_WATTS || sinceSentSeconds >= RESEND_SECONDS) {
                send(Ftms.setTargetPower(target))
                lastSentWatts = target
                sinceSentSeconds = 0.0
            }
        }
        val d = latest
        val speed = d?.speedKph ?: 0.0
        distanceMeters += speed / 3.6 * dt
        return BikeReading(
            powerWatts = (d?.powerWatts ?: 0).coerceAtLeast(0),
            cadenceRpm = (d?.cadenceRpm ?: 0.0).toInt().coerceAtLeast(0),
            speedKph = speed,
            distanceMeters = distanceMeters,
            gradePercent = input.gradePercent,
            resistanceLevel = d?.resistanceLevel,
        )
    }

    /** The ride is over: ease the bike off and let go. */
    fun stop() {
        if (!started) return
        send(Ftms.stop())
        started = false
        lastSentWatts = null
    }

    companion object {
        const val MIN_CHANGE_WATTS = 5
        const val RESEND_SECONDS = 5.0
    }
}
