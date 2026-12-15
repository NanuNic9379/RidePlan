package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min

/**
 * Do two GPS tracks follow substantially the same road? Used to recognise an outing recorded in
 * the background as another time done of a ride you already have.
 *
 * Both tracks are resampled every [STEP_M] metres; the share of the points of each that lie
 * within [NEAR_M] metres of the other is computed, in both directions, and the tracks match when
 * both shares are at least [MIN_SHARE]. Both directions, so a short piece of a long ride (or a
 * long outing that contains a short ride) does not match. The direction of travel is ignored: a
 * ride done the other way round is the same road. Everything is computed on the phone.
 */
object RouteMatch {
    const val STEP_M = 40.0
    const val NEAR_M = 80.0
    const val MIN_SHARE = 0.8

    /** Fewer samples than this (about 300 m) is too little to say anything. */
    const val MIN_SAMPLES = 8

    /** A track ready to compare: the raw bounding box is known at once, the resampling is lazy. */
    class Road(private val raw: List<LatLon>) {
        val minLat: Double = raw.minOfOrNull { it.lat } ?: 0.0
        val maxLat: Double = raw.maxOfOrNull { it.lat } ?: 0.0
        val minLon: Double = raw.minOfOrNull { it.lon } ?: 0.0
        val maxLon: Double = raw.maxOfOrNull { it.lon } ?: 0.0
        val samples: List<LatLon> by lazy { resample(raw, STEP_M) }
        private val cellLat = NEAR_M / M_PER_DEG
        private val cellLon = cellLat / cos(Math2.rad((minLat + maxLat) / 2)).coerceAtLeast(0.01)
        private val grid: Map<Long, List<LatLon>> by lazy { samples.groupBy { key(cellOf(it.lat, cellLat), cellOf(it.lon, cellLon)) } }

        val usable: Boolean get() = raw.size >= 2 && samples.size >= MIN_SAMPLES

        /** Raw boxes grown by [NEAR_M] do not touch: no point of one can be near the other. */
        fun apart(other: Road): Boolean {
            val dLat = NEAR_M / M_PER_DEG
            val dLon = dLat / cos(Math2.rad((minLat + maxLat) / 2)).coerceAtLeast(0.01)
            return other.minLat > maxLat + dLat || other.maxLat < minLat - dLat ||
                other.minLon > maxLon + dLon || other.maxLon < minLon - dLon
        }

        /** The share of [from] samples that have a sample of this road within [NEAR_M]. */
        fun shareNear(from: List<LatLon>): Double {
            if (from.isEmpty()) return 0.0
            var near = 0
            for (p in from) {
                val cy = cellOf(p.lat, cellLat)
                val cx = cellOf(p.lon, cellLon)
                var found = false
                loop@ for (dy in -1..1) for (dx in -1..1) {
                    val cell = grid[key(cy + dy, cx + dx)] ?: continue
                    for (q in cell) if (meters(p, q) <= NEAR_M) { found = true; break@loop }
                }
                if (found) near++
            }
            return near.toDouble() / from.size
        }
    }

    /** How much [a] and [b] are the same road, from 0 to 1: the lower of the two shares. 0 when they cannot match. */
    fun score(a: Road, b: Road): Double {
        if (!a.usable || !b.usable || a.apart(b)) return 0.0
        val ab = b.shareNear(a.samples)
        if (ab < MIN_SHARE) return ab
        return min(ab, a.shareNear(b.samples))
    }

    fun same(a: List<LatLon>, b: List<LatLon>): Boolean = score(Road(a), Road(b)) >= MIN_SHARE

    /** Points along [track] every [stepM] metres (and its end), whatever the spacing of the fixes. */
    fun resample(track: List<LatLon>, stepM: Double): List<LatLon> {
        if (track.size < 2) return track
        val out = ArrayList<LatLon>()
        out.add(track.first())
        var need = stepM
        for (i in 1 until track.size) {
            val p = track[i - 1]
            val q = track[i]
            val len = meters(p, q)
            if (len <= 0.0) continue
            var at = 0.0
            while (len - at >= need) {
                at += need
                val f = at / len
                out.add(LatLon(p.lat + (q.lat - p.lat) * f, p.lon + (q.lon - p.lon) * f))
                need = stepM
            }
            need -= len - at
        }
        if (meters(out.last(), track.last()) > stepM / 2) out.add(track.last())
        return out
    }

    private const val M_PER_DEG = 111_320.0

    private fun meters(a: LatLon, b: LatLon): Double = distanceKm(a, b) * 1000

    private fun cellOf(v: Double, size: Double): Long = floor(v / size).toLong()

    private fun key(cy: Long, cx: Long): Long = cy * 100_000_007L + cx

    private object Math2 {
        fun rad(deg: Double): Double = abs(deg) * kotlin.math.PI / 180.0
    }
}
