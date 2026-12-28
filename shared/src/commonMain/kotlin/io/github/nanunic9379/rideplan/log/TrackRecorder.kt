package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Records where navigation really went (#299), only while it runs and only in memory: nothing
 * is written to the profile until the rider marks the ride as done. (The temporary recording
 * file of [RideRecording] is separate and deleted at the end.)
 */
class TrackRecorder {
    private val fixes = ArrayList<Fix>()
    private var inaccurate = 0
    private var jumps = 0
    private var cut = false
    private var lastSampled: Fix? = null

    /** The length so far, by the same rule as [sample] gives the outing. */
    var km = 0.0
        private set

    /** The accepted fixes so far, in order: also the time base of the sensors (#296). */
    val all: List<Fix> get() = fixes

    val isEmpty: Boolean get() = fixes.size < 2

    fun add(fix: Fix) {
        if ((fix.accuracyM ?: 0.0) > MAX_ACCURACY_M) { inaccurate++; return }
        val last = fixes.lastOrNull()
        if (last != null) {
            val dt = (fix.timeMs - last.timeMs) / 1000.0
            if (dt <= 0) return
            // A jump no motorcycle makes: a bad fix, not the road.
            if (distanceKm(last.point, fix.point) * 1000 / dt > MAX_SPEED_MPS) { jumps++; return }
        }
        if (fixes.size >= MAX_FIXES) { cut = true; return }
        fixes += fix
        val from = lastSampled
        if (from == null || counts(from, fix)) {
            if (from != null) km += distanceKm(from.point, fix.point)
            lastSampled = fix
        }
    }

    /** What was left out so far, for the outing's [RecordingQuality] (#296 A4). */
    internal fun counters() = GpsCounters(inaccurate, jumps, cut)

    /** The outing to save, or null when too little was recorded. [now] is the wall clock. */
    fun build(rideId: String, day: Long, now: Long, lean: LeanResult? = null, trimStillTail: Boolean = false): OutingTrack? =
        build(fixes, rideId, day, now, lean, counters(), trimStillTail)

    companion object {
        /** Coarser fixes are noise for a track. */
        const val MAX_ACCURACY_M = 30.0
        const val MAX_SPEED_MPS = 90.0
        /** Twelve hours at one fix per second. */
        const val MAX_FIXES = 43_200
        /** Points kept in the profile: a long day is still a few tens of kB. */
        const val MAX_POINTS = 2_500
        const val SAMPLE_M = 5.0
        const val MOVING_MPS = 1.5
        const val STOP_S = 120
        const val CLIMB_STEP_M = 4.0

        /**
         * [counters]: what the recorder left out; with them the outing gets its [RecordingQuality].
         * Null leaves it without one (as outings saved before it existed).
         */
        internal fun build(
            allFixes: List<Fix>, rideId: String, day: Long, now: Long, lean: LeanResult? = null, counters: GpsCounters? = null,
            trimStillTail: Boolean = false,
        ): OutingTrack? {
            if (allFixes.size < 2) return null
            val fixes = if (trimStillTail) withoutStillTail(allFixes) else allFixes
            if (fixes.size < 2) return null
            val t0 = fixes.first().timeMs
            val sampled = sample(fixes)
            val km = sampled.zipWithNext { a, b -> distanceKm(a.point, b.point) }.sum()
            if (km < 0.05) return null
            val points = simplify(sampled.map { it.toPoint(t0) }, MAX_POINTS)
            val totalS = ((fixes.last().timeMs - t0) / 1000).toInt()
            return OutingTrack(
                rideId = rideId,
                day = day,
                // The start stays where it was even when the still tail was cut off the end.
                startedAt = now - (allFixes.last().timeMs - t0),
                points = TrackCodec.encodePoints(points),
                summary = summary(fixes, km, totalS),
                storedLean = lean?.withLeanAt(points, t0),
                quality = counters?.let { RecordingQuality.of(fixes, it, lean?.sensor) },
            )
        }

        /**
         * The fixes up to the last one that was moving. A detected ride is only saved after a long
         * wait at the end (fuel, a coffee, or just arriving); that wait is not part of the ride and
         * would otherwise count as total time.
         */
        internal fun withoutStillTail(fixes: List<Fix>): List<Fix> {
            for (i in fixes.lastIndex downTo 1) {
                val a = fixes[i - 1]
                val b = fixes[i]
                val dt = (b.timeMs - a.timeMs) / 1000.0
                val speed = b.speedMps ?: if (dt > 0) distanceKm(a.point, b.point) * 1000 / dt else 0.0
                if (speed >= MOVING_MPS) return fixes.subList(0, i + 1)
            }
            return fixes
        }

        /**
         * One fix every [SAMPLE_M] metres, plus the first and the last one. Fixes the GPS gives as
         * standing still are left out: while the bike is stopped the position wanders by a few
         * metres, and counting that as distance pushed the average speed (distance over moving
         * time, which leaves the stop out) above the top speed (#296).
         */
        internal fun sample(fixes: List<Fix>): List<Fix> {
            val out = ArrayList<Fix>()
            for (f in fixes) {
                val last = out.lastOrNull()
                if (last == null || counts(last, f)) out += f
            }
            if (out.last() !== fixes.last()) out += fixes.last()
            return out
        }

        /** [to] is far enough from the sample [from], and not standing still. */
        private fun counts(from: Fix, to: Fix): Boolean =
            to.speedMps?.let { it < MOVING_MPS } != true && distanceKm(from.point, to.point) * 1000 >= SAMPLE_M

        internal fun summary(fixes: List<Fix>, km: Double, totalS: Int): TrackSummary {
            var moving = 0.0
            var maxMps = 0.0
            var stillSince: Long? = null
            var stops = 0
            var moved = false
            for (i in 1 until fixes.size) {
                val a = fixes[i - 1]
                val b = fixes[i]
                val dt = (b.timeMs - a.timeMs) / 1000.0
                val derived = distanceKm(a.point, b.point) * 1000 / dt
                val speed = b.speedMps ?: derived
                if (speed >= MOVING_MPS && derived < MAX_SPEED_MPS) {
                    moving += dt
                    // Waiting before the start is not a stop.
                    stillSince?.let { if (moved && (a.timeMs - it) / 1000 >= STOP_S) stops++ }
                    stillSince = null
                    moved = true
                } else if (stillSince == null) stillSince = a.timeMs
                // The Doppler speed is the reliable one; a derived speed only over a fair distance.
                val reliable = b.speedMps ?: derived.takeIf { dt >= 3 }
                if (reliable != null && (b.accuracyM ?: 0.0) <= 20.0) maxMps = maxOf(maxMps, reliable)
            }
            return TrackSummary(
                km = km,
                movingS = moving.roundToInt(),
                totalS = totalS,
                maxKmh = maxMps * 3.6,
                climbM = climb(fixes.mapNotNull { it.altitudeM }),
                stops = stops,
            )
        }

        /** Metres climbed, ignoring the up-and-down noise of GPS altitude. */
        internal fun climb(altitudes: List<Double>): Int? {
            if (altitudes.size < 2) return null
            var ref = altitudes.first()
            var up = 0.0
            for (a in altitudes) {
                if (a > ref + CLIMB_STEP_M) { up += a - ref; ref = a }
                else if (a < ref - CLIMB_STEP_M) ref = a
            }
            return up.roundToInt()
        }

        private fun Fix.toPoint(t0: Long) = TrackPoint(
            lat = point.lat,
            lon = point.lon,
            t = ((timeMs - t0) / 1000).toInt(),
            kmh = speedMps?.let { (it * 3.6).roundToInt() },
            altM = altitudeM?.roundToInt(),
        )

        /** Douglas–Peucker, with a tolerance that grows until the points fit in [max]. */
        internal fun simplify(points: List<TrackPoint>, max: Int): List<TrackPoint> {
            if (points.size <= 2) return points
            var tolerance = 2.0
            while (true) {
                val kept = douglasPeucker(points, tolerance)
                if (kept.size <= max) return kept
                tolerance *= 1.5
            }
        }

        private fun douglasPeucker(points: List<TrackPoint>, toleranceM: Double): List<TrackPoint> {
            val keep = BooleanArray(points.size)
            keep[0] = true
            keep[points.lastIndex] = true
            val lat0 = points.first().lat
            val kx = 111_320.0 * cos(lat0 * kotlin.math.PI / 180)
            val ky = 110_540.0
            val stack = ArrayDeque<Pair<Int, Int>>()
            stack.addLast(0 to points.lastIndex)
            while (stack.isNotEmpty()) {
                val (from, to) = stack.removeLast()
                if (to - from < 2) continue
                val ax = points[from].lon * kx
                val ay = points[from].lat * ky
                val bx = points[to].lon * kx
                val by = points[to].lat * ky
                var worst = -1.0
                var at = -1
                for (i in from + 1 until to) {
                    val d = segmentDistance(points[i].lon * kx, points[i].lat * ky, ax, ay, bx, by)
                    if (d > worst) { worst = d; at = i }
                }
                if (worst > toleranceM) {
                    keep[at] = true
                    stack.addLast(from to at)
                    stack.addLast(at to to)
                }
            }
            return points.filterIndexed { i, _ -> keep[i] }
        }

        private fun segmentDistance(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
            val dx = bx - ax
            val dy = by - ay
            val len = dx * dx + dy * dy
            val f = if (len == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len).coerceIn(0.0, 1.0)
            val x = ax + f * dx - px
            val y = ay + f * dy - py
            return sqrt(x * x + y * y).let { abs(it) }
        }
    }
}
