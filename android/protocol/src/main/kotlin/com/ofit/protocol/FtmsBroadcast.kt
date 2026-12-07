package com.ofit.protocol

/**
 * The treadmill as other apps see it: the bytes of a Bluetooth Fitness Machine Service (FTMS) that
 * let Zwift, Kinomap and similar apps pair with this tablet as if it were a treadmill.
 *
 * TELEMETRY ONLY. FTMS also defines a Control Point that lets the far end set speed and incline.
 * It is deliberately absent: the feature word below claims no target settings, so a client knows
 * there is nothing to write to. Nothing outside this app can move the belt.
 *
 * Idea and encoding approach adapted from the STRIDE project (github.com/keranm/strideApp,
 * Apache-2.0, copyright The Idea Works), which showed a console can be an FTMS treadmill. The
 * field order is the Bluetooth SIG's FTMS 1.0 order, and the flags must agree with [FEATURE_BITS]:
 * a client that reads a frame contradicting the feature word hangs up.
 */
object FtmsBroadcast {
    /** Fitness Machine Feature bits claimed: average speed (0), total distance (2), inclination
     *  (3), heart rate (10), elapsed time (12). */
    const val FEATURE_BITS: Int = (1 shl 0) or (1 shl 2) or (1 shl 3) or (1 shl 10) or (1 shl 12)

    /**
     * Treadmill Data flags. Bit 0 is "more data": instantaneous speed is present when it is clear,
     * so it stays 0. Then average speed (1), total distance (2), inclination and ramp angle (3),
     * heart rate (8), elapsed time (10). Must agree with [FEATURE_BITS].
     */
    const val DATA_FLAGS: Int = (1 shl 1) or (1 shl 2) or (1 shl 3) or (1 shl 8) or (1 shl 10)

    /** Advertised service data: flags (machine available), then machine type (treadmill). */
    val SERVICE_DATA: ByteArray = byteArrayOf(0x01, 0x01, 0x00)

    /** Fitness Machine Feature value: 4 bytes of features, then 4 bytes of target settings (none). */
    fun featureBytes(): ByteArray {
        val b = ByteArray(8)
        le32(b, 0, FEATURE_BITS)
        return b
    }

    /** What a client is told. Absent values are sent as zero, or "unknown" where the spec has one. */
    data class Telemetry(
        val speedKph: Double?,
        val averageSpeedKph: Double?,
        val inclinePercent: Double?,
        val distanceMeters: Long?,
        val elapsedSeconds: Long?,
        val heartRateBpm: Int?,
    )

    /** One Treadmill Data (0x2ACD) notification: 16 bytes in the order [DATA_FLAGS] promises. */
    fun treadmillData(t: Telemetry): ByteArray {
        val b = ByteArray(16)
        var i = 0
        i = le16(b, i, DATA_FLAGS)
        i = le16(b, i, Math.round((t.speedKph ?: 0.0).coerceAtLeast(0.0) * 100.0).toInt().coerceIn(0, 0xFFFF))
        i = le16(b, i, Math.round((t.averageSpeedKph ?: 0.0).coerceAtLeast(0.0) * 100.0).toInt().coerceIn(0, 0xFFFF))
        i = le24(b, i, (t.distanceMeters ?: 0L).coerceIn(0L, 0xFFFFFFL).toInt())
        // Inclination is signed (decline goes negative), 0.1 % steps.
        i = le16(b, i, Math.round((t.inclinePercent ?: 0.0) * 10.0).toInt().coerceIn(-32768, 32767))
        // Ramp angle, 0.1 degree steps: the machine reports grade, so derive the angle from it
        // (a "not available" marker would be shown as 3276.7 degrees by some clients).
        val angle = Math.toDegrees(Math.atan((t.inclinePercent ?: 0.0) / 100.0))
        i = le16(b, i, Math.round(angle * 10.0).toInt().coerceIn(-32768, 32767))
        b[i++] = (t.heartRateBpm ?: 0).coerceIn(0, 255).toByte()
        le16(b, i, (t.elapsedSeconds ?: 0L).coerceIn(0L, 0xFFFFL).toInt())
        return b
    }

    private fun le16(b: ByteArray, at: Int, v: Int): Int {
        b[at] = (v and 0xFF).toByte()
        b[at + 1] = ((v shr 8) and 0xFF).toByte()
        return at + 2
    }

    private fun le24(b: ByteArray, at: Int, v: Int): Int {
        b[at] = (v and 0xFF).toByte()
        b[at + 1] = ((v shr 8) and 0xFF).toByte()
        b[at + 2] = ((v shr 16) and 0xFF).toByte()
        return at + 3
    }

    private fun le32(b: ByteArray, at: Int, v: Int) {
        for (k in 0..3) b[at + k] = ((v shr (8 * k)) and 0xFF).toByte()
    }
}
