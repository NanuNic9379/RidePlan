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
    const val MAX_JUNCTIONS = 8

    /** Legs routed in all, retries included: a ride must not search for ever. */
    const val MAX_ROUTINGS = 40

    /** How many times a ride that can not be routed is tried with another junction, and how many of these for one leg that fails. */
    const val MAX_OTHERS = 16
    private const val MAX_OTHERS_PER_LEG = 8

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

    /**
     * Whether the route takes a ferry anywhere (#959). A leg next to a hidden junction has no
     * reason to: a junction at the coast is snapped to a port and the leg crosses the water
     * (Germany - Nordics over the Baltic, Ancona - Split). Such a junction is moved, as one that
     * is not on a road; when every junction does the same, the least bad one is kept.
     */
    internal fun usesFerry(maneuvers: List<Maneuver>): Boolean = maneuvers.any { it.type == FERRY_ENTER || it.type == FERRY_EXIT }

    /**
     * What is ridden from the last stop of the ride to the junction at the end of a part: a ferry between two stops
     * before it is the rider's way, and no other junction avoids it (#989).
     */
    internal fun beforeJunction(maneuvers: List<Maneuver>): List<Maneuver> =
        maneuvers.drop(maneuvers.dropLast(1).indexOfLast { it.isArrival } + 1)

    /** The mirror of [beforeJunction]: from the junction a part starts at to the first stop of the ride. */
    internal fun afterJunction(maneuvers: List<Maneuver>): List<Maneuver> = maneuvers.takeWhile { !it.isArrival }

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

    /**
     * What [route] gives back: the part of each leg, the legs as they were routed (junctions moved,
     * starts at the real end of the part before) and the junctions that were moved, by the place
     * they were first chosen at (to be given back as `hints`, so that a reroute does not search again).
     */
    class Routed(
        val parts: List<ValhallaRoute.Result>,
        val legs: List<AreaLeg>,
        val moved: Map<LatLon, LatLon> = emptyMap(),
        /** False when the engine failed on a way: a better one may have been missed, so the places are not worth keeping. */
        val complete: Boolean = true,
    )

    /** The best junction found so far for one change of area: how far from good it is, and the leg routed with it from [startUsed]. */
    private class Best(val score: Double, val junction: LatLon, val part: ValhallaRoute.Result, val startUsed: LatLon?)

    private enum class Step { RETRY, ADVANCE }

    /**
     * Routes [legs] one by one with [routeLeg] (a trial routing: no more than the shape and the
     * ferries is needed), moving a junction that fails. Then [finish] gives each leg its full
     * routing, once, with the junctions that were chosen. [areas]: the areas of the legs (an area
     * that is not in the list keeps its junction as it is). [hints]: junctions chosen by an earlier
     * look at the same ride, tried first.
     *
     * [settled]: for a change of area, by the position of the leg before it, the junction a search for the same stops ended
     * with. It is not judged again, only moved if the ride cannot be routed with it.
     *
     * A ride that can be routed with the junctions as [CrossArea.split] chose them is never failed
     * by the search: when it finds nothing better, it goes back to the best junction it saw, and in
     * the end to the first one. The number of legs routed in all stays within [MAX_ROUTINGS].
     *
     * A ride that can not be routed with the first ones either gets others, up to [others] times (#1049): in the
     * wilderness the place can be on a forest road that joins the rest only beyond the edge of the area. One change of area
     * is moved at a time, at the far end of the leg that fails and at its start in turn; a new place is kept only when the
     * ride then gets further. The legs routed for all of them together stay within [MAX_ROUTINGS] more.
     */
    fun route(
        legs: List<AreaLeg>,
        areas: List<RoutingArea>,
        hints: Map<LatLon, LatLon> = emptyMap(),
        finish: (Int, AreaLeg, ValhallaRoute.Result) -> ValhallaRoute.Result = { _, _, part -> part },
        settled: Map<Int, LatLon> = emptyMap(),
        others: Int = MAX_OTHERS,
        routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result,
    ): Routed {
        val byId = areas.associateBy { it.id }
        // The ride as far as it is known to get, the leg it stops at, and what is being tried.
        var base = legs
        var baseKept = settled
        var stuck = -1
        var ways = legs
        var kept = settled
        val places = arrayOfNulls<ArrayDeque<LatLon>>(legs.size)
        var first: RouteException? = null
        var left = others
        var here = 0
        // The legs asked for while other places are tried: the same one again costs nothing.
        val asked = HashSet<Triple<Int, LatLon?, LatLon?>>()
        var spent = false

        /** Another place for the change after leg [k]: a main road across the border first. */
        fun other(k: Int): LatLon? {
            val from = legs.getOrNull(k)?.after ?: return null
            val a = byId[legs[k].area] ?: return null
            val b = byId[legs[k + 1].area] ?: return null
            val queue = places[k] ?: ArrayDeque(
                BorderGates.near(a, b, from).take(MAX_OTHERS / 4) + CrossArea.alternatives(a, b, from, listOf(from), MAX_OTHERS / 2),
            ).also { places[k] = it }
            return queue.removeFirstOrNull()
        }
        while (true) {
            var at = -1
            try {
                val found = routeOnce(ways, areas, hints, finish, kept) { k, leg ->
                    first?.let { if (spent || asked.add(Triple(k, leg.before, leg.after)) && asked.size > MAX_ROUTINGS) { spent = true; throw it } }
                    try { routeLeg(k, leg) } catch (e: RouteException) { at = k; throw e }
                }
                if (first == null) return found
                // The places by the ones the caller asked with.
                val moved = legs.indices.mapNotNull { k ->
                    val was = legs[k].after
                    val used = found.legs[k].after
                    if (was != null && used != null && was != used) was to used else null
                }.toMap()
                return Routed(found.parts, found.legs, moved, found.complete)
            } catch (e: RouteException) {
                val failure = first ?: e
                first = failure
                if (e.error != RouteError.NO_ROUTE || at < 0 || spent) throw failure
                if (at > stuck) {
                    // It gets further than before: the places tried last are good.
                    base = ways
                    baseKept = kept
                    stuck = at
                    here = 0
                }
                if (left-- <= 0 || here >= MAX_OTHERS_PER_LEG) throw failure
                // The far end of the leg that fails first, then the end it starts from, in turn.
                val ends = if (here % 2 == 0) listOf(stuck, stuck - 1) else listOf(stuck - 1, stuck)
                here++
                val (k, next) = ends.firstNotNullOfOrNull { k -> other(k)?.let { k to it } } ?: throw failure
                ways = base.mapIndexed { i, l -> if (i == k) l.copy(after = next) else if (i == k + 1) l.copy(before = next) else l }
                kept = baseKept - k
            }
        }
    }

    private fun routeOnce(
        legs: List<AreaLeg>,
        areas: List<RoutingArea>,
        hints: Map<LatLon, LatLon>,
        finish: (Int, AreaLeg, ValhallaRoute.Result) -> ValhallaRoute.Result,
        settled: Map<Int, LatLon>,
        routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result,
    ): Routed {
        val byId = areas.associateBy { it.id }
        val n = legs.size
        // The junction at the end of leg i (null: none) and where the leg really starts.
        val initial = legs.mapIndexed { k, l -> l.after?.let { settled[k] ?: hints[it] } ?: l.after }
        // Judged by an earlier search: see [settled].
        val trusted = BooleanArray(n) { it in settled }
        val after = initial.toMutableList()
        val start = legs.map { it.before }.toMutableList()
        // What the search for the change after leg i knows, for the start the leg has now (ctxStart).
        val tried = List(n) { ArrayList<LatLon>() }
        val spare = arrayOfNulls<ArrayDeque<LatLon>>(n)
        val best = arrayOfNulls<Best>(n)
        val ctxStart = start.toMutableList()
        val lastTry = arrayOfNulls<Pair<LatLon?, LatLon?>>(n)
        // A junction that is settled (the best one, or the first): not moved any more.
        val frozen = BooleanArray(n)
        // The leg starts at the raw junction, as before this search existed (the real end did not work).
        val rawStart = BooleanArray(n)
        val parts = arrayOfNulls<ValhallaRoute.Result>(n)
        var routings = 0
        var i = 0

        /** Whether leg [k] and the ones after it can still be routed within the limit, one more time. */
        fun canSearch(k: Int) = routings + (n - k) <= MAX_ROUTINGS

        /** The next junction to try after leg [k], or false when there is none left. */
        fun move(k: Int): Boolean {
            val from = after[k] ?: return false
            val a = byId[legs[k].area]
            val b = byId[legs[k + 1].area]
            if (a == null || b == null || tried[k].size >= MAX_JUNCTIONS) return false
            val queue = spare[k] ?: ArrayDeque(CrossArea.alternatives(a, b, from, tried[k])).also { spare[k] = it }
            val next = queue.removeFirstOrNull() ?: return false
            after[k] = next
            trusted[k] = false
            return true
        }

        fun note(k: Int, score: Double, part: ValhallaRoute.Result) {
            val at = after[k] ?: return
            if (best[k]?.let { score >= it.score } != true) best[k] = Best(score, at, part, start[k])
        }

        /** Where leg [k] starts: the raw junction in force (never the one first chosen, which may have moved) or where the leg before really ended. */
        fun realStart(k: Int) = if (rawStart[k]) after[k - 1] else parts[k - 1]!!.shape.last()

        /** Keeps [b] for the change after leg [k]; false when its part was routed from another start (leg [k] must go again). */
        fun settle(k: Int, b: Best): Boolean {
            after[k] = b.junction
            frozen[k] = true
            best[k] = null
            if (b.startUsed != start[k]) return false
            parts[k] = b.part
            if (k + 1 < n) start[k + 1] = if (rawStart[k + 1]) b.junction else b.part.shape.last()
            return true
        }

        fun failStart(e: RouteException): Step {
            if (i == 0) throw e
            val k = i - 1
            if (!frozen[k]) {
                tried[k] += after[k]!!
                if (canSearch(k) && move(k)) { i = k; return Step.RETRY }
                val b = best[k]
                if (b != null && b.junction != after[k]) {
                    // Leg i goes again from where the best part of leg k ends (or leg k again, if that part is of another start).
                    if (!settle(k, b)) i = k
                    return Step.RETRY
                }
                if (after[k] != legs[k].after) {
                    after[k] = legs[k].after
                    frozen[k] = true
                    i = k
                    return Step.RETRY
                }
                frozen[k] = true
            }
            // The junction in force is settled: the leg goes again from the junction itself, not from where the leg before ended.
            if (!rawStart[i] && start[i] != after[k]) {
                rawStart[i] = true
                start[i] = after[k]
                return Step.RETRY
            }
            // Not even from there: the junction first chosen worked before this search existed.
            if (after[k] != legs[k].after) {
                after[k] = legs[k].after
                rawStart[i] = false
                i = k
                return Step.RETRY
            }
            throw e
        }

        fun failAfter(e: RouteException): Step {
            if (!frozen[i]) {
                tried[i] += after[i]!!
                if (canSearch(i) && move(i)) return Step.RETRY
                val b = best[i]
                if (b != null) {
                    return if (settle(i, b)) Step.ADVANCE else Step.RETRY
                }
                if (after[i] != legs[i].after) {
                    after[i] = legs[i].after
                    frozen[i] = true
                    return Step.RETRY
                }
                frozen[i] = true
            }
            // The first junction itself does not work from here: the start is what is wrong.
            if (start[i] != legs[i].before) return failStart(e)
            throw e
        }

        while (i < n) {
            if (ctxStart[i] != start[i]) {
                // The start changed: what was learned about the junction after this leg was for another start.
                ctxStart[i] = start[i]
                tried[i].clear()
                spare[i] = null
                best[i] = null
                lastTry[i] = null
                if (!frozen[i]) after[i] = initial[i]
            }
            val leg = legs[i].copy(before = start[i], after = after[i])
            val out = after[i]
            val previous = lastTry[i]
            var failure: RouteException? = null
            val part = try {
                routeLeg(i, leg)
            } catch (e: RouteException) {
                failure = e
                null
            }
            routings++
            lastTry[i] = start[i] to after[i]
            if (part == null) {
                val e = failure!!
                val afterMoved = after[i] != legs[i].after
                val startMoved = start[i] != legs[i].before
                // A ride that does not route with its first junctions fails here, and [route] looks for others.
                if ((!afterMoved && !startMoved) || routings > 2 * MAX_ROUTINGS) throw e
                val blameAfter = when {
                    !startMoved -> true
                    !afterMoved -> false
                    previous == null -> false
                    else -> previous.second != after[i]
                }
                val step = if (blameAfter) failAfter(e) else failStart(e)
                if (step == Step.RETRY) continue
            } else {
                parts[i] = part
                if (out != null && !frozen[i] && !trusted[i] && (!endsOnLand(part, out) || usesFerry(beforeJunction(part.maneuvers)))) {
                    tried[i] += out
                    val miss = part.shape.lastOrNull()?.let { distanceKm(it, out) } ?: Double.MAX_VALUE
                    note(i, miss + if (usesFerry(beforeJunction(part.maneuvers))) FERRY_PENALTY_KM else 0.0, part)
                    if (canSearch(i) && move(i)) continue
                    // No junction on land: keep the one that came closest.
                    settle(i, best[i]!!)
                }
            }
            if (after[i] != null) start[i + 1] = realStart(i + 1)
            if (i > 0 && !frozen[i - 1] && !trusted[i - 1] && legs[i].before != null && (!startsOnLand(parts[i]!!, start[i]!!) || usesFerry(afterJunction(parts[i]!!.maneuvers)))) {
                // The next area has no road at the place the last leg ended: the junction before is no good.
                val k = i - 1
                val first = parts[i]!!.shape.first()
                val miss = distanceKm(first, start[i]!!) + if (usesFerry(afterJunction(parts[i]!!.maneuvers))) FERRY_PENALTY_KM else 0.0
                note(k, miss, parts[k]!!)
                tried[k] += after[k]!!
                if (canSearch(k) && move(k)) { i = k; continue }
                val b = best[k]!!
                val was = start[i]
                if (b.junction != after[k]) settle(k, b) else frozen[k] = true
                if (start[i] != was) continue
            }
            i++
        }
        // Each leg, once, as the ride asks for it, with the junctions that were chosen.
        val used = legs.indices.map { k -> legs[k].copy(before = start[k], after = after[k]) }
        // From the last leg back: the engine of the last area is the one still open after the search.
        val full = arrayOfNulls<ValhallaRoute.Result>(n)
        for (k in n - 1 downTo 0) full[k] = finish(k, used[k], parts[k]!!)
        val moved = legs.indices.mapNotNull { k ->
            val first = legs[k].after
            val now = after[k]
            if (first != null && now != null && first != now) first to now else null
        }.toMap()
        return Routed(full.map { it!! }, used, moved)
    }

    /** A leg that ends on a ferry counts as this much further from its junction than it is. */
    private const val FERRY_PENALTY_KM = 1000.0
}
