package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor

/**
 * The part of [line] still to ride, to draw over the part already ridden (#1003). Where the ride comes back
 * on a road it already used, both passes lie on the same place of the map: it shows the pass nearer to now.
 * So the road just behind the rider never looks "to ride" because of a return hours later, and the return
 * does once it is the nearer one, as right after turning round.
 *
 * Building it looks at the whole ride once; [from] is then cheap.
 */
class RoadAhead(private val line: RouteLine) {
    /** Metres [from]..[to] of the line lie on a road used before, [back] tells where for each of its samples. */
    private class Repeat(val from: Double, val to: Double, val back: DoubleArray)

    private val repeats: List<Repeat> = findRepeats()

    /** The pieces to draw as "to ride" with the rider [atM] metres along. */
    fun from(atM: Double): List<List<LatLon>> {
        val at = atM.coerceIn(0.0, line.length)
        val pieces = ArrayList<List<LatLon>>()
        var start = at
        for (r in repeats) {
            if (r.to <= at) continue
            var hiddenFrom: Double? = null
            for (k in r.back.indices) {
                val here = r.from + k * STEP_M
                val before = r.back[k]
                // Ridden more recently than it will be ridden again.
                val hidden = here > at && before < at && at - before < here - at
                if (hidden && hiddenFrom == null) hiddenFrom = here
                if (!hidden && hiddenFrom != null) {
                    pieces += line.between(start, hiddenFrom)
                    start = here
                    hiddenFrom = null
                }
            }
            if (hiddenFrom != null) {
                pieces += line.between(start, hiddenFrom)
                start = r.to
            }
        }
        pieces += line.between(start, line.length)
        return pieces.filter { it.size >= 2 }
    }

    /**
     * From where the road up to [atM] can be painted as ridden without hiding what comes next: [backM] metres
     * behind, less where the ride turns round and those metres are the next to ride.
     */
    fun tailFrom(atM: Double, backM: Double): Double {
        // The turning point lies halfway between the two passes, which begin a little apart.
        val turn = repeats.filter { it.from - it.back.first() < 2 * MIN_APART_M + STEP_M }
            .map { (it.from + it.back.first()) / 2 }.lastOrNull { it <= atM }
        return maxOf(atM - backM, turn ?: 0.0, 0.0)
    }

    private fun findRepeats(): List<Repeat> {
        if (line.points.size < 2 || line.length < MIN_APART_M) return emptyList()
        val n = floor(line.length / STEP_M).toInt() + 1
        val points = line.samples(STEP_M, n)
        // Of the place nearest a pole, so that a cell is nowhere narrower.
        val kx = points.minOf { cos(it.lat * PI / 180) }.coerceAtLeast(0.1)
        fun row(p: LatLon) = floor(p.lat / CELL_DEG).toLong()
        fun col(p: LatLon) = floor(p.lon * kx / CELL_DEG).toLong()
        fun key(r: Long, c: Long) = r * 100_000_000L + c
        val seen = HashMap<Long, MutableList<Int>>()
        val back = IntArray(n) { -1 }
        val apart = (MIN_APART_M / STEP_M).toInt()
        for (i in 0 until n) {
            val p = points[i]
            // The latest earlier pass; samples too close along the ride are the same pass.
            if (i >= apart) {
                val old = i - apart
                seen.getOrPut(key(row(points[old]), col(points[old]))) { ArrayList(2) } += old
                for (r in row(p) - 1..row(p) + 1) for (c in col(p) - 1..col(p) + 1) {
                    seen[key(r, c)]?.forEach { if (it > back[i] && distanceKm(points[it], p) * 1000 <= SAME_ROAD_M) back[i] = it }
                }
            }
        }
        val out = ArrayList<Repeat>()
        var i = 0
        while (i < n) {
            if (back[i] < 0) { i++; continue }
            val first = i
            while (i < n && back[i] >= 0) i++
            // A crossing is not the same road.
            if ((i - first) * STEP_M >= MIN_SHARED_M) {
                out += Repeat(first * STEP_M, minOf(i * STEP_M, line.length), DoubleArray(i - first) { back[first + it] * STEP_M })
            }
        }
        return out
    }

    companion object {
        const val STEP_M = 25.0
        private const val SAME_ROAD_M = 18.0
        private const val MIN_APART_M = 200.0
        private const val MIN_SHARED_M = 75.0
        /** About 33 m: neighbouring cells hold everything within [SAME_ROAD_M]. */
        private const val CELL_DEG = 0.0003
    }
}

/** The line between [fromM] and [toM] metres from the start. */
internal fun RouteLine.between(fromM: Double, toM: Double): List<LatLon> {
    val a = fromM.coerceIn(0.0, length)
    val b = toM.coerceIn(0.0, length)
    if (points.size < 2 || b <= a) return emptyList()
    val first = along.indexAfter(a)
    val last = along.indexAfter(b)
    val out = ArrayList<LatLon>(last - first + 2)
    out += pointAt(a)!!
    for (i in first until last) if (along[i] < b) out += points[i]
    out += pointAt(b)!!
    return out
}

/** The index of the first value above [m] (the array is sorted). */
private fun DoubleArray.indexAfter(m: Double): Int {
    var lo = 0
    var hi = size
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (this[mid] <= m) lo = mid + 1 else hi = mid
    }
    return lo
}

/** [n] points of the line, one every [stepM] metres from the start. */
private fun RouteLine.samples(stepM: Double, n: Int): List<LatLon> {
    var i = 0
    return List(n) { k ->
        val m = k * stepM
        while (i < points.size - 2 && along[i + 1] < m) i++
        val span = along[i + 1] - along[i]
        val t = if (span <= 0) 0.0 else ((m - along[i]) / span).coerceIn(0.0, 1.0)
        val a = points[i]
        val b = points[i + 1]
        LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }
}
