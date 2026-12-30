package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.ceil

/** The rider is by [mark] and no longer getting closer (#1001): in [secondsLeft] of [seconds] it counts as reached. [next]: the stop after it, if it has a name. */
data class NearStop(val mark: StopMark, val distanceM: Double, val secondsLeft: Int, val next: String?, val seconds: Int = 60)

/**
 * A stop is often reached without passing on its very point: parked in the next street, for example (#1001).
 * Within [NEAR_M] of it, once the rider stops getting closer, [countMs] later it counts as reached.
 * Riding on towards it, by the road or as the crow flies, starts over: slow traffic does not skip a stop.
 * It counts only for a stop the rider rode towards: parked at one stop, the next one in the same town is safe.
 */
class NearStopCountdown(private val countMs: Long = 60_000L) {
    private var stop: LatLon? = null
    private var farthestM: Double? = null
    private var longestRoadM: Double? = null
    private var sinceMs = 0L
    private var counting = false
    private var quietUntilMs: Long? = null
    /** The rider came closer to this stop since it is the next one; until then, how far it was at most. */
    private var onTheWay = false
    private var awayM = 0.0
    private var awayRoadM: Double? = null

    /**
     * [distanceM]: to [stop], as the crow flies; [roadM]: along the road, null off it. [moving]: the bike moves,
     * otherwise a changing position is only GPS noise. Seconds left while the countdown is on, 0 when it is over; else null.
     */
    fun update(nowMs: Long, stop: LatLon?, distanceM: Double, roadM: Double?, moving: Boolean): Int? {
        if (stop != this.stop) {
            this.stop = stop
            quietUntilMs = null
            onTheWay = false
            awayM = distanceM
            awayRoadM = roadM
            restart(nowMs, null, null)
        }
        if (stop == null) return null
        if (!onTheWay) {
            if (!moving) return null
            val most = awayRoadM
            onTheWay = distanceM < awayM - ON_THE_WAY_M || (roadM != null && most != null && roadM < most - ON_THE_WAY_M)
            awayM = maxOf(awayM, distanceM)
            if (roadM != null) awayRoadM = maxOf(most ?: roadM, roadM)
            if (!onTheWay) return null
        }
        if (distanceM > if (counting) LEAVE_M else NEAR_M) {
            restart(nowMs, null, null)
            return null
        }
        quietUntilMs?.let { until ->
            if (nowMs < until) return null
            quietUntilMs = null
            restart(nowMs, distanceM, roadM)
        }
        val far = farthestM
        val road = longestRoadM
        if (far == null || (moving && (distanceM < far - CLOSER_M || (roadM != null && road != null && roadM < road - CLOSER_M)))) {
            restart(nowMs, distanceM, roadM)
            return null
        }
        if (moving) {
            farthestM = maxOf(far, distanceM)
            if (roadM != null) longestRoadM = maxOf(road ?: roadM, roadM)
        }
        var left = GRACE_MS + countMs - (nowMs - sinceMs)
        if (left > countMs) return null
        // The phone slept before the countdown was ever shown: the rider gets all of it, to say "Not yet".
        if (!counting && left < countMs - GRACE_MS) {
            sinceMs = nowMs - GRACE_MS
            left = countMs
        }
        counting = true
        return ceil(left.coerceAtLeast(0) / 1000.0).toInt()
    }

    /** "Not yet": quiet for a while about this stop. */
    fun notYet(nowMs: Long) {
        quietUntilMs = nowMs + QUIET_MS
        counting = false
    }

    private fun restart(nowMs: Long, distanceM: Double?, roadM: Double?) {
        farthestM = distanceM
        longestRoadM = roadM
        sinceMs = nowMs
        counting = false
    }

    companion object {
        const val NEAR_M = 500.0
        /** Once it counts, riding away from the stop goes on counting up to here. */
        const val LEAVE_M = 1_000.0
        const val CLOSER_M = 10.0
        const val ON_THE_WAY_M = 50.0
        /** A short halt or a turn is not shown yet. */
        const val GRACE_MS = 8_000L
        const val QUIET_MS = 10 * 60_000L
    }
}
