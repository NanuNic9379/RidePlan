package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.abs

/**
 * Keeps the cells of a leg in one piece over land (#998). The cells near the straight line can fall
 * into separate groups when the line crosses the sea: Bari - Tarvisio runs over the Adriatic, and the
 * cells of Pesaro and Rimini, the only way between Ancona and the north, are too far from it. The road
 * data then holds both ends and no road between them. Only published cells exist, so a way from cell to
 * cell is a way over land (or a strait).
 */
internal object CellLinks {
    /** The [cells] to add to [chosen] so that both ends of every leg are joined through cells that share a side; the fewest, near the line first. */
    fun missing(cells: List<RoutingPack>, chosen: List<RoutingPack>, legs: List<Pair<LatLon, LatLon>>): Set<RoutingPack> {
        val have = chosen.toMutableSet()
        val added = LinkedHashSet<RoutingPack>()
        // The neighbours are worked out only for a leg that needs them: a drag on the map asks this often.
        val neighbours = HashMap<RoutingPack, List<RoutingPack>>()
        fun next(c: RoutingPack) = neighbours.getOrPut(c) { cells.filter { it !== c && shareSide(it.bbox, c.bbox) } }
        for ((a, b) in legs) {
            val from = have.firstOrNull { it.contains(a) } ?: continue
            val to = have.firstOrNull { it.contains(b) } ?: continue
            if (from == to || joined(from, to, have, ::next)) continue
            val way = cheapest(from, to, ::next) { if (it in have) 0.0 else 1.0 + offLineDeg(it, a, b) / 1000 } ?: continue
            for (c in way) if (have.add(c)) added += c
        }
        return added
    }

    private fun joined(from: RoutingPack, to: RoutingPack, have: Set<RoutingPack>, next: (RoutingPack) -> List<RoutingPack>): Boolean {
        val seen = hashSetOf(from)
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            for (n in next(queue.removeFirst())) if (n in have && seen.add(n)) { if (n == to) return true; queue.addLast(n) }
        }
        return false
    }

    /** The way from cell to cell with the lowest sum of [cost]; null when the two are not joined at all (an island). */
    private fun cheapest(from: RoutingPack, to: RoutingPack, next: (RoutingPack) -> List<RoutingPack>, cost: (RoutingPack) -> Double): List<RoutingPack>? {
        val best = hashMapOf(from to 0.0)
        val before = HashMap<RoutingPack, RoutingPack>()
        val done = HashSet<RoutingPack>()
        val open = hashSetOf(from)
        while (open.isNotEmpty()) {
            val c = open.minBy { best.getValue(it) }
            if (c == to) return generateSequence(c) { before[it] }.toList()
            open.remove(c)
            done.add(c)
            for (n in next(c)) {
                if (n in done) continue
                val d = best.getValue(c) + cost(n)
                if (d < (best[n] ?: Double.MAX_VALUE)) { best[n] = d; before[n] = c; open.add(n) }
            }
        }
        return null
    }

    /** The two boxes touch along a side, not only at a corner. */
    private fun shareSide(p: List<Double>, q: List<Double>): Boolean {
        val lon = minOf(p[2], q[2]) - maxOf(p[0], q[0])
        val lat = minOf(p[3], q[3]) - maxOf(p[1], q[1])
        return (abs(lon) < EPS && lat > EPS) || (abs(lat) < EPS && lon > EPS)
    }

    /** Rough distance in degrees of the centre of [c] from the line a-b: only to choose between equal ways. */
    private fun offLineDeg(c: RoutingPack, a: LatLon, b: LatLon): Double {
        val x = (c.bbox[0] + c.bbox[2]) / 2 - a.lon
        val y = (c.bbox[1] + c.bbox[3]) / 2 - a.lat
        val dx = b.lon - a.lon
        val dy = b.lat - a.lat
        val len = kotlin.math.hypot(dx, dy)
        return if (len == 0.0) kotlin.math.hypot(x, y) else abs(x * dy - y * dx) / len
    }

    private const val EPS = 1e-6
}
