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
 * A return that is still behind another pass to ride first is not drawn there but beside the road ([returns]), so the
 * direction to follow now is told from the later one.
 *
 * Building it looks at the whole ride once; [pieces] and [returns] are then cheap.
 *
 * [before]: the road ridden before [line] was joined, as after a new road from where the rider is.
 */
class RoadAhead(val line: RouteLine, val before: RiddenBefore? = null) {
    /** The samples that lie on a road used before, in order, and for each the samples of all the passes before it. */
    private val again: IntArray
    private val passes: Array<IntArray>
    /**
     * Of those, the passes of [line] itself that lie on the very same line: only they can stand for the later one. The other
     * carriageway, or a road that parts slowly, is close too but has its own place on the map.
     */
    private val sameLine: Array<IntArray>
    /** The samples on a road the ride uses again later, in order. */
    private val usedLater: IntArray

    /** Some road is ridden more than once: what is drawn ahead changes with the rider. */
    val repeats: Boolean get() = again.isNotEmpty()

    init {
        val found = findPasses()
        again = found.keys.toIntArray()
        passes = found.values.map { it.first }.toTypedArray()
        sameLine = found.values.map { it.second }.toTypedArray()
        usedLater = sameLine.flatMap { it.asList() }.distinct().sorted().toIntArray()
    }

    /**
     * What to draw as "to ride" between [fromM] and [toM] metres, with the rider somewhere between [riderFromM]
     * and [riderToM]: what one of those positions would show as just ridden is left out.
     */
    fun pieces(fromM: Double, toM: Double, riderFromM: Double, riderToM: Double = riderFromM): List<List<LatLon>> {
        val out = ArrayList<List<LatLon>>()
        var start = fromM.coerceAtLeast(0.0)
        val end = toM.coerceAtMost(line.length)
        var k = again.firstFrom(floor(start / STEP_M).toInt())
        while (k < again.size) {
            val here = again[k] * STEP_M
            if (here - STEP_M / 2 >= end) break
            if (behind(k, riderFromM, riderToM) || later(k, riderToM) && awayFromForks(k, riderToM)) {
                line.between(start, minOf(here - STEP_M / 2, end)).let { if (it.size >= 2) out += it }
                start = maxOf(start, here + STEP_M / 2)
            }
            k++
        }
        line.between(start, end).let { if (it.size >= 2) out += it }
        return out
    }

    /** The [k]th sample of [again] was ridden more recently than it will be ridden again. */
    private fun behind(k: Int, riderFromM: Double, riderToM: Double): Boolean {
        val here = again[k] * STEP_M
        return here > riderToM && passes[k].any { it * STEP_M < riderToM && it * STEP_M + here > 2 * riderFromM }
    }

    /** Another pass of the [k]th sample of [again] is still to ride before it: that one is on the road, this one beside it. */
    private fun later(k: Int, riderToM: Double): Boolean =
        again[k] * STEP_M > riderToM && sameLine[k].any { it * STEP_M >= riderToM }

    /** Where two passes part the later one is drawn from a little before, or a hole shows at the fork. */
    private fun awayFromForks(k: Int, riderToM: Double): Boolean = intArrayOf(k - FORK, k + FORK).all {
        it in again.indices && again[it] - again[k] == it - k && later(it, riderToM)
    }

    /**
     * The road between [fromM] and [toM] metres that the ride uses again later, to draw the return beside it: in the
     * direction of the pass to ride first, with the rider between [riderFromM] and [riderToM].
     */
    fun returns(fromM: Double, toM: Double, riderFromM: Double = fromM, riderToM: Double = riderFromM): List<List<LatLon>> {
        val out = ArrayList<List<LatLon>>()
        val from = maxOf(fromM, riderToM, 0.0)
        val end = toM.coerceAtMost(line.length)
        var k = usedLater.firstFrom(floor(from / STEP_M).toInt())
        var first = -1
        var last = -1
        fun close() {
            if (first >= 0) line.between(maxOf(first * STEP_M - STEP_M / 2, from), minOf(last * STEP_M + STEP_M / 2, end)).let { if (it.size >= 2) out += it }
            first = -1
        }
        while (k < usedLater.size && usedLater[k] * STEP_M - STEP_M / 2 < end) {
            val i = usedLater[k++]
            // Not drawn on the road itself: behind the rider, or a return of its own.
            val before = again.firstFrom(i)
            if (before < again.size && again[before] == i && (behind(before, riderFromM, riderToM) || later(before, riderToM))) continue
            if (first >= 0 && i - last > JOIN) close()
            if (first < 0) first = i
            last = i
        }
        close()
        return out
    }

    private fun findPasses(): Map<Int, Pair<IntArray, IntArray>> {
        val found = LinkedHashMap<Int, Pair<IntArray, IntArray>>()
        if (line.points.size < 2) return found
        // The road ridden before comes first in the list, its end at the metre where the line was joined.
        val past = before?.takeIf { it.points.size >= 2 }?.let { RouteLine(it.points.asReversed()) }
            ?.let { it.samples(STEP_M, floor(it.length / STEP_M).toInt() + 1).asReversed() }.orEmpty()
        val joined = floor((before?.joinedAtM ?: 0.0) / STEP_M).toInt()
        val points = past + line.samples(STEP_M, floor(line.length / STEP_M).toInt() + 1)
        val n = points.size
        fun metre(i: Int) = if (i < past.size) joined - (past.size - 1 - i) else i - past.size
        // Of the place nearest a pole, so that a cell is nowhere narrower.
        val kx = points.minOf { cos(it.lat * PI / 180) }.coerceAtLeast(0.1)
        fun row(p: LatLon) = floor(p.lat / CELL_DEG).toLong()
        fun col(p: LatLon) = floor(p.lon * kx / CELL_DEG).toLong()
        fun key(r: Long, c: Long) = r * 100_000_000L + c
        /** How far [p] is beside the road at sample [j]: samples of two passes are at different points along it. */
        fun aside(p: LatLon, j: Int): Double = RouteLine(points.subList(maxOf(j - 1, 0), minOf(j + 2, n))).snap(p)?.offset ?: Double.MAX_VALUE
        // The samples of a cell as a chain: the last one, then the one before each.
        val last = HashMap<Long, Int>()
        val before = IntArray(n) { -1 }
        val run = ArrayList<Pair<Int, Pair<IntArray, IntArray>>>()
        fun endRun() {
            // A crossing is not the same road.
            if (run.size >= MIN_SHARED) run.forEach { (i, p) -> if (i >= past.size) found[metre(i)] = p }
            run.clear()
        }
        for (i in 0 until n) {
            val p = points[i]
            // Samples too close along the ride are the same pass.
            val old = i - APART
            if (old >= 0) {
                val k = key(row(points[old]), col(points[old]))
                before[old] = last[k] ?: -1
                last[k] = old
            }
            var hits: MutableList<Int>? = null
            for (r in row(p) - 1..row(p) + 1) for (c in col(p) - 1..col(p) + 1) {
                var j = last[key(r, c)] ?: -1
                while (j >= 0) {
                    if (distanceKm(points[j], p) * 1000 <= SAME_ROAD_M) (hits ?: ArrayList<Int>().also { hits = it }) += j
                    j = before[j]
                }
            }
            val near = hits
            if (near == null) endRun()
            else run += i to (IntArray(near.size) { metre(near[it]) } to near.filter { it >= past.size && aside(p, it) <= SAME_LINE_M }.map(::metre).toIntArray())
        }
        endRun()
        return found
    }

    companion object {
        const val STEP_M = 20.0
        /** The same road is the same line; the rest is the distance between samples. */
        private const val SAME_ROAD_M = 12.0
        private const val APART = 2
        /** The same line, but for the corners cut between two samples. */
        private const val SAME_LINE_M = 4.0
        private const val MIN_SHARED = 3
        /** Samples at each end of a shared stretch: two roads that part slowly are [SAME_LINE_M] apart only after a while. */
        private const val FORK = 2
        /** A shorter hole, in samples, is where the two passes were sampled at different points. */
        private const val JOIN = 3
        /** About 22 m: neighbouring cells hold everything within [SAME_ROAD_M]. */
        private const val CELL_DEG = 0.0002
    }
}

/** The road ridden before the rider joined the current one at its metre [joinedAtM], oldest first. */
class RiddenBefore(val points: List<LatLon>, val joinedAtM: Double) {
    /** With the part of [line] ridden up to [toM] and then [offRoad], for the next road, joined at [joinedAtM] of it. */
    fun then(line: RouteLine, toM: Double, offRoad: List<LatLon>, joinedAtM: Double): RiddenBefore {
        val all = RouteLine(points + line.between(this.joinedAtM.coerceAtMost(toM), toM) + offRoad)
        return RiddenBefore(all.between(all.length - KEEP_M, all.length), joinedAtM)
    }

    companion object {
        val NONE = RiddenBefore(emptyList(), 0.0)
        /** What was ridden earlier than this is not kept. */
        const val KEEP_M = 100_000.0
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

/** The position of the first of these ascending numbers that is [value] or more; the size when there is none. */
private fun IntArray.firstFrom(value: Int): Int {
    var low = 0
    var high = size
    while (low < high) {
        val mid = (low + high) / 2
        if (this[mid] < value) low = mid + 1 else high = mid
    }
    return low
}
