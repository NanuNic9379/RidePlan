package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

private const val UNKNOWN_ACCURACY_M = 15.0

/**
 * Ground speed of [fix] in m/s. The receiver's own (Doppler) speed is trusted when there is one.
 * Without it the speed comes from the distance to [previous], after taking off the two fixes'
 * accuracy radii: a phone lying still still "jumps" a few tens of metres between fixes, and that
 * jitter must not read as riding (#502, #503).
 */
fun groundSpeedMps(previous: Fix?, fix: Fix): Double {
    fix.speedMps?.let { return it.coerceAtLeast(0.0) }
    if (previous == null) return 0.0
    val seconds = (fix.timeMs - previous.timeMs) / 1000.0
    if (seconds <= 0.0) return 0.0
    val jitterM = (previous.accuracyM ?: UNKNOWN_ACCURACY_M) + (fix.accuracyM ?: UNKNOWN_ACCURACY_M)
    val movedM = distanceKm(previous.point, fix.point) * 1000 - jitterM
    return if (movedM > 0) movedM / seconds else 0.0
}

/** What a GPS fix or a tick did to the movement followed by [RideMovement]. */
enum class MovementEvent {
    NONE,

    /** Something moves: start recording, a ride is possible. */
    STARTED,

    /** Motorcycle-like speed was held long enough: it is a ride. */
    CONFIRMED,

    /** The movement never reached riding speed (a walk, a bicycle, GPS jitter): let it go, save nothing. */
    DISCARDED,

    /** A confirmed ride stopped for a long time: save it. The detection stays armed for the next ride. */
    ENDED,
}

/**
 * The life of one automatically detected ride (#391), as a pure function of GPS fixes and time, on
 * the monotonic clock of the fixes.
 *
 * - A fix at [MOVING_MPS] starts a possible ride ([MovementEvent.STARTED]).
 * - Only [RIDE_SPEED_MPS] (about 25 km/h) held for [RIDE_EVIDENCE_MS] and [START_DISTANCE_M] away
 *   from where it began makes it a ride ([MovementEvent.CONFIRMED]). Walking or cycling never gets
 *   there, and such a movement is dropped ([MovementEvent.DISCARDED], #503).
 * - A confirmed ride ends after [endAfterMs] with no movement at [MOVING_MPS] ([MovementEvent.ENDED]),
 *   however many fixes still arrive, so a parked phone with a noisy GPS cannot keep it open (#502).
 */
class RideMovement(var endAfterMs: Long = DetectionPlan.RIDE_END_AFTER_MS) {
    enum class Phase { STILL, CANDIDATE, RIDING }

    var phase: Phase = Phase.STILL
        private set
    private var previous: Fix? = null
    private var startedAtMs = 0L
    private var startPoint: LatLon? = null
    private var lastMovingMs = 0L
    private var fastSinceMs: Long? = null
    private var ignoreSlowUntilMs = 0L

    /** Forget the current movement (it was saved, discarded, or the detection pauses). */
    fun reset() {
        phase = Phase.STILL
        startPoint = null
        fastSinceMs = null
    }

    fun onFix(fix: Fix): MovementEvent {
        val speed = groundSpeedMps(previous, fix)
        previous = fix
        val now = fix.timeMs
        val moving = speed >= MOVING_MPS
        val riding = speed >= RIDE_SPEED_MPS
        return when (phase) {
            Phase.STILL -> {
                // Right after a dropped movement only a fix at riding speed may start another.
                if (!moving || (!riding && now < ignoreSlowUntilMs)) return MovementEvent.NONE
                phase = Phase.CANDIDATE
                startedAtMs = now
                startPoint = fix.point
                lastMovingMs = now
                fastSinceMs = if (riding) now else null
                MovementEvent.STARTED
            }
            Phase.CANDIDATE -> {
                if (moving) lastMovingMs = now
                fastSinceMs = if (riding) fastSinceMs ?: now else null
                val fastForMs = fastSinceMs?.let { now - it } ?: 0L
                val fromStartM = startPoint?.let { distanceKm(it, fix.point) * 1000 } ?: 0.0
                if (fastForMs >= RIDE_EVIDENCE_MS && fromStartM >= START_DISTANCE_M) {
                    phase = Phase.RIDING
                    MovementEvent.CONFIRMED
                } else {
                    giveUpIfStale(now)
                }
            }
            Phase.RIDING -> {
                if (now - lastMovingMs >= endAfterMs) return finish()
                if (moving) lastMovingMs = now
                MovementEvent.NONE
            }
        }
    }

    /** Time passes with or without fixes (indoors, no signal): a long stop still ends the ride. */
    fun onTick(nowMs: Long): MovementEvent = when (phase) {
        Phase.STILL -> MovementEvent.NONE
        Phase.CANDIDATE -> giveUpIfStale(nowMs)
        Phase.RIDING -> if (nowMs - lastMovingMs >= endAfterMs) finish() else MovementEvent.NONE
    }

    private fun giveUpIfStale(nowMs: Long): MovementEvent = when {
        nowMs - lastMovingMs >= CANDIDATE_GRACE_MS -> drop()
        nowMs - startedAtMs >= CANDIDATE_TIMEOUT_MS -> {
            ignoreSlowUntilMs = nowMs + CANDIDATE_COOLDOWN_MS
            drop()
        }
        else -> MovementEvent.NONE
    }

    private fun drop(): MovementEvent {
        reset()
        return MovementEvent.DISCARDED
    }

    private fun finish(): MovementEvent {
        reset()
        return MovementEvent.ENDED
    }

    companion object {
        /** About 18 km/h: faster than anyone walks or runs. A movement starts here. */
        const val MOVING_MPS = DetectionPower.MOVING_MPS

        /** About 25 km/h: motorcycle-like speed, the evidence that a movement is a ride. */
        const val RIDE_SPEED_MPS = 7.0
        const val RIDE_EVIDENCE_MS = 20_000L
        const val START_DISTANCE_M = 100.0

        /** A possible ride without a fix at [MOVING_MPS] for this long was a glitch. */
        const val CANDIDATE_GRACE_MS = 20_000L

        /** A movement that never held riding speed (a bicycle) is dropped after this. */
        const val CANDIDATE_TIMEOUT_MS = 3 * 60_000L
        const val CANDIDATE_COOLDOWN_MS = 5 * 60_000L
    }
}
