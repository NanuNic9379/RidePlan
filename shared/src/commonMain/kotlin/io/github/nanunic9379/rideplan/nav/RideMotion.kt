package io.github.nanunic9379.rideplan.nav

/**
 * How the bike is moving, in one word (#motion-state). Computed once per fix by [MotionTracker]
 * from [GroundSpeed] and read by everything that used to guess its own "stopped / moving".
 */
enum class RideMotion {
    /** Standing still (a red light, a break, a parked phone drifting). */
    STOPPED,
    /** Rolling slowly: a queue, a car park, a hairpin. Small taps are safe. */
    SLOW,
    /** Riding: no tap is offered, nothing needs the rider's hands. */
    MOVING,
}

/**
 * The named thresholds of [RideMotion], in m/s. Each boundary has an enter and a leave value, so a speed
 * hovering on the line never flickers: a state is left only when the speed is clearly past it.
 *
 * Crash detection ([CrashDetector]) keeps its own thresholds: it is a safety function with a
 * different meaning (a sudden stop after an impact), and is deliberately not tied to this.
 */
object MotionThresholds {
    /** Below this a rider who was SLOW/MOVING becomes STOPPED (3.6 km/h). */
    const val STOPPED_ENTER_MPS = 1.0
    /** A STOPPED rider needs at least this to count as moving again (5.4 km/h). */
    const val STOPPED_LEAVE_MPS = 1.5
    /** At least this and a SLOW rider becomes MOVING (about 20 km/h). */
    const val MOVING_ENTER_MPS = 5.6
    /** Below this a MOVING rider becomes SLOW again (18 km/h). */
    const val MOVING_LEAVE_MPS = 5.0

    /** The state for [mps] with no history: the enter values. */
    fun of(mps: Double?): RideMotion = when {
        mps == null || !mps.isFinite() || mps < STOPPED_ENTER_MPS -> RideMotion.STOPPED
        mps >= MOVING_ENTER_MPS -> RideMotion.MOVING
        else -> RideMotion.SLOW
    }
}

/**
 * Turns a stream of speeds into a [RideMotion] with hysteresis. No reading (null) counts as STOPPED:
 * nothing says the bike moves.
 */
class MotionTracker {
    var motion: RideMotion = RideMotion.STOPPED
        private set
    private var stoppedSinceMs: Long? = null

    /** Feeds [speedMps] (null = unknown) taken at [nowMs]; returns the state. */
    fun update(nowMs: Long, speedMps: Double?): RideMotion {
        val v = speedMps?.takeIf { it.isFinite() }
        val next = if (v == null) RideMotion.STOPPED else when (motion) {
            RideMotion.STOPPED -> when {
                v >= MotionThresholds.MOVING_ENTER_MPS -> RideMotion.MOVING
                v >= MotionThresholds.STOPPED_LEAVE_MPS -> RideMotion.SLOW
                else -> RideMotion.STOPPED
            }
            RideMotion.SLOW -> when {
                v < MotionThresholds.STOPPED_ENTER_MPS -> RideMotion.STOPPED
                v >= MotionThresholds.MOVING_ENTER_MPS -> RideMotion.MOVING
                else -> RideMotion.SLOW
            }
            RideMotion.MOVING -> when {
                v < MotionThresholds.STOPPED_ENTER_MPS -> RideMotion.STOPPED
                v < MotionThresholds.MOVING_LEAVE_MPS -> RideMotion.SLOW
                else -> RideMotion.MOVING
            }
        }
        stoppedSinceMs = when {
            next != RideMotion.STOPPED -> null
            v == null -> null
            motion != RideMotion.STOPPED -> nowMs
            else -> stoppedSinceMs
        }
        motion = next
        return next
    }

    /**
     * How long it has been STOPPED at [nowMs]. A tracker that never saw movement (or lost the
     * reading) has been stopped "forever": [Long.MAX_VALUE].
     */
    fun stoppedForMs(nowMs: Long): Long {
        if (motion != RideMotion.STOPPED) return 0L
        val since = stoppedSinceMs ?: return Long.MAX_VALUE
        return (nowMs - since).coerceAtLeast(0L)
    }
}
