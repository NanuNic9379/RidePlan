package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * Routes a ride across areas leg by leg (#14) and keeps every hidden junction on land (#913).
 *
 * A junction is chosen inside both outlines of two areas, and an outline includes the sea next to
 * the coast: the junction can lie 20 km off Sanremo or in the Adriatic. The engine then snaps it to
 * the nearest "road" within its search distance: a dead-end spur, or a ferry line, so the route
 * rides out to sea and back. The junction is judged by the route that was really computed
 * ([endsOnLand], [startsOnLand]): where it is not on a road at the junction, or the leg ends or
 * starts on a ferry that is no stop of the ride, the next place deep in both areas ([CrossArea.alternatives])
 * is tried, and the next leg starts where the previous one really ended, never at the raw junction.
 */
object AcrossRoute {
    /** The engine puts a junction on a road within this distance of it, or the junction is not on land. */
    const val MAX_SNAP_KM = 3.0

    /** Junctions tried for one change of area before the best one so far is kept. */
    const val MAX_JUNCTIONS = 5

    /** Legs routed in all, retries included: a ride must not search for ever. */
    const val MAX_ROUTINGS = 40

    private const val FERRY_ENTER = 28
    private const val FERRY_EXIT = 29

    /** The leg ends on a ferry, or at a place [MAX_SNAP_KM] away from [junction] where the engine had to put it. */
    fun endsOnLand(part: ValhallaRoute.Result, junction: LatLon): Boolean {
        val end = part.shape.lastOrNull() ?: return false
        return distanceKm(end, junction) <= MAX_SNAP_KM && !endsOnFerry(part.maneuvers)
    }

    /** The mirror of [endsOnLand] for the leg that goes on from [junction]. */
    fun startsOnLand(part: ValhallaRoute.Result, junction: LatLon): Boolean {
        val start = part.shape.firstOrNull() ?: return false
        return distanceKm(start, junction) <= MAX_SNAP_KM && !startsOnFerry(part.maneuvers)
    }

    /** Whether the last ferry the route takes is not left again before the end. */
    internal fun endsOnFerry(maneuvers: List<Maneuver>): Boolean {
        var on = false
        for (m in maneuvers) when (m.type) {
            FERRY_ENTER -> on = true
            FERRY_EXIT -> on = false
        }
        return on
    }

    /** Whether the route begins on a ferry (it leaves one it never boarded). */
    internal fun startsOnFerry(maneuvers: List<Maneuver>): Boolean {
        for (m in maneuvers) when (m.type) {
            FERRY_ENTER -> return false
            FERRY_EXIT -> return true
        }
        return false
    }

    /** What [route] gives back: the part of each leg and the legs as they were routed (junctions moved, starts at the real end of the part before). */
    class Routed(val parts: List<ValhallaRoute.Result>, val legs: List<AreaLeg>)

    /**
     * Routes [legs] one by one with [routeLeg], moving a junction that fails. [areas]: the areas
     * of the legs (an area that is not in the list keeps its junction as it is).
     */
    fun route(legs: List<AreaLeg>, areas: List<RoutingArea>, routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result): Routed {
        val byId = areas.associateBy { it.id }
        val n = legs.size
        // The junction at the end of leg i (null: none), where the leg really starts, and the junctions already tried.
        val after = legs.map { it.after }.toMutableList()
        val start = legs.map { it.before }.toMutableList()
        val tried = List(n) { ArrayList<LatLon>() }
        // Alternatives not tried yet for the change after leg i; null until the first failure.
        val spare = arrayOfNulls<ArrayDeque<LatLon>>(n)
        // The failed attempt that came closest, kept when no junction works.
        val best = arrayOfNulls<Triple<Double, LatLon, ValhallaRoute.Result>>(n)
        val parts = arrayOfNulls<ValhallaRoute.Result>(n)
        var routings = 0
        var failure: RouteException? = null
        var i = 0

        /** The next junction to try after leg [k], or null when there is none left. */
        fun move(k: Int): Boolean {
            val from = after[k] ?: return false
            val a = byId[legs[k].area]
            val b = byId[legs[k + 1].area]
            if (a == null || b == null || tried[k].size >= MAX_JUNCTIONS) return false
            val queue = spare[k] ?: ArrayDeque(CrossArea.alternatives(a, b, from, tried[k])).also { spare[k] = it }
            val next = queue.removeFirstOrNull() ?: return false
            after[k] = next
            return true
        }

        while (i < n) {
            val leg = legs[i].copy(before = start[i], after = after[i])
            val out = after[i]
            // A junction that was moved may need data that is not on the phone: that is a failed junction, not a failed ride.
            val moved = tried[i].isNotEmpty() || (i > 0 && tried[i - 1].isNotEmpty())
            val part = try {
                routeLeg(i, leg)
            } catch (e: RouteException) {
                if (!moved || e.error != RouteError.NO_ROUTE || routings >= MAX_ROUTINGS) throw e
                failure = e
                null
            }
            routings++
            val settled = routings >= MAX_ROUTINGS
            if (part == null) {
                if (tried[i].isNotEmpty() && out != null) {
                    tried[i] += out
                    if (move(i)) continue
                    (best[i] ?: throw failure!!).let { (_, at, bestPart) -> after[i] = at; parts[i] = bestPart }
                } else {
                    // The leg after a moved junction cannot start where the one before ended.
                    tried[i - 1] += after[i - 1]!!
                    if (move(i - 1)) { i--; continue }
                    throw failure!!
                }
            } else {
                parts[i] = part
                if (out != null && !settled && !endsOnLand(part, out)) {
                    tried[i] += out
                    val miss = part.shape.lastOrNull()?.let { distanceKm(it, out) } ?: Double.MAX_VALUE
                    val score = miss + if (endsOnFerry(part.maneuvers)) FERRY_PENALTY_KM else 0.0
                    if (best[i] == null || score < best[i]!!.first) best[i] = Triple(score, out, part)
                    if (move(i)) continue
                    // No junction on land: keep the one that came closest.
                    best[i]?.let { (_, at, bestPart) -> after[i] = at; parts[i] = bestPart }
                }
            }
            if (after[i] != null) start[i + 1] = parts[i]!!.shape.last()
            if (i > 0 && !settled && legs[i].before != null && !startsOnLand(parts[i]!!, start[i]!!)) {
                // The next area has no road at the place the last leg ended: the junction before is no good.
                tried[i - 1] += after[i - 1]!!
                if (move(i - 1)) {
                    i--
                    continue
                }
            }
            i++
        }
        val used = legs.indices.map { k -> legs[k].copy(before = start[k], after = after[k]) }
        return Routed(parts.map { it!! }, used)
    }

    /** A leg that ends on a ferry counts as this much further from its junction than it is. */
    private const val FERRY_PENALTY_KM = 1000.0
}
