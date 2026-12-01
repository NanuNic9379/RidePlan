package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * The speed navigation rides with (#300): the receiver's own value when it is believable, the
 * distance between the last two fixes over their time otherwise.
 *
 * Some receivers report a speed of 0 (or none) while the phone is plainly moving. Trusting that 0
 * held the map at the slowest zoom and the turn announcements at walking pace. A reported speed
 * that is about zero loses to the computed one only when the position moved well beyond its own
 * error, so the jitter of a phone standing still never makes it look like it is riding.
 */
object GroundSpeed {
    /** About 360 km/h: a reported or computed speed above this is a glitch, not a ride. */
    const val MAX_MPS = 100.0
    /** A reported speed below this counts as "standing still". */
    const val STILL_MPS = 1.0
    /** The computed speed must be at least this to overrule a reported standstill. */
    const val MOVING_MPS = 3.0
    /** Fixes further apart than this in time say nothing about the current speed. */
    const val MAX_GAP_S = 10.0
    private const val DEFAULT_ACCURACY_M = 10.0
    private const val MIN_NOISE_M = 5.0
    private const val MAX_NOISE_M = 20.0

    /**
     * [reportedMps] by the receiver (null when it gives none); [movedM] between the previous fix
     * and this one, [dtS] seconds apart (both null for the first fix); [accuracyM] of this fix.
     * Null when nothing usable is known.
     */
    fun choose(reportedMps: Double?, movedM: Double?, dtS: Double?, accuracyM: Double?): Double? {
        val reported = reportedMps?.takeIf { it.isFinite() && it in 0.0..MAX_MPS }
        val derived = derived(movedM, dtS)
        if (reported == null) return derived
        if (derived == null || reported >= STILL_MPS) return reported
        val noiseM = (accuracyM?.takeIf { it.isFinite() } ?: DEFAULT_ACCURACY_M).coerceIn(MIN_NOISE_M, MAX_NOISE_M)
        val clearlyMoving = derived >= MOVING_MPS && movedM!! > noiseM
        return if (clearlyMoving) derived else reported
    }

    /** [choose] for [fix], with [previous] the fix before it (null for the first one). */
    fun of(fix: Fix, previous: Fix?): Double? = choose(
        reportedMps = fix.speedMps,
        movedM = previous?.let { distanceKm(it.point, fix.point) * 1000 },
        dtS = previous?.let { (fix.timeMs - it.timeMs) / 1000.0 },
        accuracyM = fix.accuracyM,
    )

    /** [movedM] over [dtS], or null when the gap is unusable or the result impossible. */
    fun derived(movedM: Double?, dtS: Double?): Double? {
        if (movedM == null || dtS == null || !movedM.isFinite() || movedM < 0) return null
        if (dtS <= 0 || dtS > MAX_GAP_S) return null
        return (movedM / dtS).takeIf { it <= MAX_MPS }
    }
}
