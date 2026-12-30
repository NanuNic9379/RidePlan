package io.github.nanunic9379.rideplan.nav

import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Finds a crash while riding (#229) from the motion sensors and the GPS, on the phone.
 *
 * A crash is: a hard hit or a fast spin while moving; then, within [STILL_START_MS], the phone
 * lying still for [STILL_MS] with the bike stopped, at least [TILT_DEG] away from the way it sat
 * on the mount while riding. The angle is what tells a crash from a pothole followed by a normal
 * stop: on its mount the phone stays upright with the bike. In curves the specific force stays
 * along the bike's vertical, so the riding reference is stable there too.
 *
 * A phone falling off the mount onto the road looks the same: the countdown is there for that.
 * Samples and fixes share the monotonic clock. Fixes come every second while navigating and every few seconds
 * outside it, to spare the battery: how long the last one holds follows their pace.
 */
class CrashDetector {
    // The bike's "up" in the phone's axes: a slow mean of the specific force while riding.
    private val up = DoubleArray(3)
    private var upSamples = 0
    private var movingAtMs = Long.MIN_VALUE / 2
    private var lastSpeed = 0.0
    private var lastFixMs = Long.MIN_VALUE / 2
    private var lastFix: Fix? = null
    private var fastFixes = 0
    /** How much longer than a second passes between two fixes. */
    private var slackMs = 0L

    private var impactMs: Long? = null
    private val ref = DoubleArray(3)
    private var stillSinceMs: Long? = null
    private val stillSum = DoubleArray(3)
    private var stillN = 0

    fun onFix(fix: Fix) {
        val prev = lastFix
        // A receiver stuck at 0 while riding must not switch crash detection off (#300).
        val speed = GroundSpeed.of(fix, prev) ?: 0.0
        if (prev != null) slackMs = (fix.timeMs - prev.timeMs - 1000).coerceIn(0, MAX_SLACK_MS)
        lastFix = fix
        lastSpeed = speed
        lastFixMs = fix.timeMs
        // Indoors a weak fix can jump by tens of metres: one such fix, or a few poor ones, is not
        // a ride (#618). Riding needs [RIDE_FIXES] fast fixes in a row, each with a usable accuracy.
        val usable = (fix.accuracyM ?: 0.0) <= MAX_ACCURACY_M
        if (speed >= MOVING_MPS && usable) {
            fastFixes++
            if (fastFixes >= RIDE_FIXES) movingAtMs = fix.timeMs
        } else fastFixes = 0
        // Riding on after the hit: not a crash.
        val impact = impactMs
        if (impact != null && fix.timeMs > impact + 5000 && fastFixes >= RIDE_FIXES) reset()
    }

    /** How long after the last fast fix the bike still counts as riding, beyond the usual: until the next fix, no more. */
    private val waitMs: Long get() = if (lastFixMs == movingAtMs) slackMs else 0

    /** Gyroscope (rad/s) and accelerometer (m/s²) in the phone's axes. True when a crash is confirmed. */
    fun onSample(timeMs: Long, gx: Float, gy: Float, gz: Float, ax: Float, ay: Float, az: Float): Boolean {
        val a = sqrt((ax * ax + ay * ay + az * az).toDouble())
        val w = sqrt((gx * gx + gy * gy + gz * gz).toDouble())
        val impact = impactMs
        if (impact == null) {
            val riding = timeMs - movingAtMs <= 2000 + waitMs
            if (riding) {
                val k = 1.0 / minOf(upSamples + 1, UP_SAMPLES)
                up[0] += (ax - up[0]) * k; up[1] += (ay - up[1]) * k; up[2] += (az - up[2]) * k
                upSamples++
            }
            val hit = a >= IMPACT_MS2 || w >= SPIN_RADS
            if (hit && upSamples >= UP_SAMPLES && timeMs - movingAtMs <= 3000 + waitMs) {
                impactMs = timeMs
                up.copyInto(ref)
                stillSinceMs = null
            }
            return false
        }
        if (timeMs - impact > GIVE_UP_MS) {
            reset()
            return false
        }
        val still = w < STILL_RADS && kotlin.math.abs(a - G) < STILL_MS2
        if (!still) {
            stillSinceMs = null
            return false
        }
        val since = stillSinceMs ?: run {
            if (timeMs - impact > STILL_START_MS) return false
            stillSum.fill(0.0); stillN = 0
            timeMs.also { stillSinceMs = it }
        }
        stillSum[0] += ax; stillSum[1] += ay; stillSum[2] += az; stillN++
        if (timeMs - since < STILL_MS) return false
        val stopped = lastSpeed < STOPPED_MPS || timeMs - lastFixMs > 5000
        if (!stopped) return false
        val tilted = angleDeg(stillSum, ref) >= TILT_DEG
        reset()
        // After a crash the bike must be ridden again for a while before the next one counts.
        if (tilted) upSamples = 0
        return tilted
    }

    private fun reset() {
        impactMs = null
        stillSinceMs = null
        fastFixes = 0
    }

    private fun angleDeg(a: DoubleArray, b: DoubleArray): Double {
        val na = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
        val nb = sqrt(b[0] * b[0] + b[1] * b[1] + b[2] * b[2])
        if (na == 0.0 || nb == 0.0) return 0.0
        val c = ((a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) / (na * nb)).coerceIn(-1.0, 1.0)
        return acos(c) * 180 / kotlin.math.PI
    }

    companion object {
        const val G = 9.81
        /** About 2.5 g on a 50 ms mean: harder than riding, potholes pass the next checks. */
        const val IMPACT_MS2 = 25.0
        /** About 230°/s: a tumble, not a steering correction. */
        const val SPIN_RADS = 4.0
        const val MOVING_MPS = 5.0
        /** Consecutive fast fixes that make a ride; a GPS glitch in a shop is shorter (#618). */
        const val RIDE_FIXES = 4
        /** Fixes less accurate than this say nothing about riding. */
        const val MAX_ACCURACY_M = 50.0
        /** Fixes further apart than this and a second say nothing of what happens in between. */
        const val MAX_SLACK_MS = 5000L
        const val STOPPED_MPS = 2.0
        const val STILL_RADS = 0.5
        const val STILL_MS2 = 2.0
        const val STILL_MS = 10_000L
        const val STILL_START_MS = 20_000L
        const val GIVE_UP_MS = 60_000L
        const val TILT_DEG = 45.0
        /** 10 s of riding at 20 Hz before the "up" of the mount is known. */
        const val UP_SAMPLES = 200
    }
}
