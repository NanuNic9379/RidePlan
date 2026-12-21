package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.nav.Fix

/**
 * The last few fixes before a movement is detected (#609).
 *
 * The detection only starts recording at the first fix at riding pace ([RideMovement.MOVING_MPS]).
 * While the phone lies still it listens once a minute, so the road between leaving and that first
 * fast fix (up to a minute of riding) was never counted: every ride came out shorter than the real
 * one, and the odometer drifted behind the bike's. The fixes seen just before the start are kept
 * here and put in front of the ride; the recorder already drops the fixes that stand still, so a
 * parked phone adds no distance.
 */
class FixPreRoll(private val keepMs: Long = KEEP_MS) {
    private val recent = ArrayDeque<Fix>()

    /** Remembers [fix], forgetting what is older than [keepMs] before it. */
    fun add(fix: Fix) {
        recent.addLast(fix)
        while (recent.size > 1 && fix.timeMs - recent.first().timeMs > keepMs) recent.removeFirst()
    }

    /** The remembered fixes before [fix] (which is not among them), oldest first. */
    fun before(fix: Fix): List<Fix> = recent.filter { it.timeMs < fix.timeMs && fix.timeMs - it.timeMs <= keepMs }

    fun clear() = recent.clear()

    companion object {
        /** One idle fix interval and a little more. */
        const val KEEP_MS = 75_000L
    }
}
