package io.github.nanunic9379.rideplan.live

/**
 * Detects "this rider is moving again" (#621) from the fixes of one friend, without any platform.
 * A rider is armed once they stood still for [FriendsConfig.stationaryBeforeMs] (flagged stopped, or
 * under the moving speed); [FriendsConfig.movingFixesNeeded] consecutive moving fixes then fire it
 * once. A gap longer than the stale time between two fixes erases everything: a rider whose
 * signal was lost is neither stopped nor started. A single fast fix inside a stop (GPS jitter)
 * does not count, and the same rider is never announced twice within [FriendsConfig.startedRepeatMs].
 */
internal class MovingAgain(private val config: FriendsConfig) {
    private var lastFixAt: Long? = null
    private var stationarySince: Long? = null
    private var movingFixes = 0
    private var lastFiredAt: Long? = null

    /** Feeds one fix received at [atMs]; true when the rider just started moving again. */
    fun fix(atMs: Long, speedKmh: Int?, stopped: Boolean): Boolean {
        val last = lastFixAt
        lastFixAt = atMs
        if (last != null && atMs - last > config.staleAfterMs) reset()
        val moving = !stopped && speedKmh != null && speedKmh >= CruisingSpeed.MIN_MOVING_KMH
        val still = stopped || (speedKmh != null && speedKmh < CruisingSpeed.MIN_MOVING_KMH)
        if (still) {
            movingFixes = 0
            if (stationarySince == null) stationarySince = atMs
            return false
        }
        // No speed and not flagged stopped: no evidence either way.
        if (!moving) return false
        movingFixes++
        if (movingFixes < config.movingFixesNeeded) return false
        val since = stationarySince
        val armed = since != null && atMs - since >= config.stationaryBeforeMs
        // Rolling again (or never stood): start over, the next stop is a new one.
        stationarySince = null
        movingFixes = 0
        if (!armed) return false
        if (lastFiredAt?.let { atMs - it < config.startedRepeatMs } == true) return false
        lastFiredAt = atMs
        return true
    }

    private fun reset() {
        stationarySince = null
        movingFixes = 0
    }
}
