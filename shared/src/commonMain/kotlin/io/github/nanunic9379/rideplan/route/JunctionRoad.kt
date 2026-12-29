package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * Moves the hidden junctions of a ride across areas onto the road the ride would take anyway (#1044).
 *
 * [CrossArea.junction] knows only outlines: its place is on the straight line between two stops, and in the mountains
 * that is a side valley. The ride went up there and back, 300 km longer than over the motorway pass. Neither area can
 * tell alone, but where they overlap both have the roads. So, with a road through the first junction: the area before
 * routes to the last place of the road after it that it holds too, and the area after goes on from the first place of
 * that road it holds. Each step can only find a better way, and the junction ends on a road ridden through.
 * Better is what the engine means by it for the options asked ([ValhallaRoute.Result.cost]): in Curvy not the quicker main road.
 */
object JunctionRoad {
    /** Looks at one junction this many times at most, as long as each one finds a way at least [WORTH_S] shorter. */
    const val MAX_ROUNDS = 3
    const val WORTH_S = 180.0

    /** A way that saves less is the same one. */
    const val MIN_S = 10.0

    /** A junction is not looked for closer than this to a stop of the ride. */
    const val STOP_KM = 2.0

    /** Spacing of the places tried along a road. */
    const val STEP_KM = 2.0

    /** [BorderGates] tried for one junction, and how close to the road one is on it. */
    const val MAX_GATES = 2
    const val ON_ROAD_KM = 5.0

    /**
     * [settled]: the changes of area, by the position of the leg before them, to leave as they are. [gates]: also try the
     * motorway passes on the way: from a place in the mountains the steps above only find the best road around it.
     */
    fun improve(
        found: AcrossRoute.Routed,
        areas: List<RoutingArea>,
        settled: Set<Int> = emptySet(),
        gates: Boolean = false,
        rounds: Int = MAX_ROUNDS,
        /** Does the work for each of the places given, at the same time where it can: no two of them share a leg. */
        together: (List<Int>, (Int) -> Unit) -> Unit = { all, work -> all.forEach(work) },
        routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result,
    ): AcrossRoute.Routed {
        val byId = areas.associateBy { it.id }
        val legs = found.legs.toMutableList()
        val parts = found.parts.toMutableList()
        fun change(k: Int) {
            val a = byId[legs[k].area] ?: return
            val b = byId[legs[k + 1].area] ?: return
            /** Takes a [way] when it is better; how much it saves. */
            fun take(way: () -> Better?): Double {
                val better = try { way() } catch (e: RouteException) { null } ?: return 0.0
                val saved = saved(parts[k], parts[k + 1], better)
                if (saved < MIN_S) return 0.0
                legs[k] = legs[k].copy(after = better.at)
                legs[k + 1] = legs[k + 1].copy(before = better.before.shape.last())
                parts[k] = better.before
                parts[k + 1] = better.after
                return saved
            }
            fun smooth() {
                for (round in 1..rounds) if (take { better(k, legs, parts, a, b, routeLeg) } < WORTH_S) break
            }
            smooth()
            if (!gates) return
            val from = toJunction(parts[k])
            val to = fromJunction(parts[k + 1])
            val near = BorderGates.between(a, b, from.first(), to.last())
            // The road goes through the best one already: the others are further.
            if (near.firstOrNull()?.let { gate -> (from + to).any { distanceKm(it, gate) <= ON_ROAD_KM } } != false) return
            var moved = false
            for (gate in near.take(MAX_GATES)) if (take { via(k, legs, parts, gate, routeLeg) } > 0) moved = true
            if (moved) smooth()
        }
        // Every other one: the legs around a change are its own while it moves.
        val changes = (0 until legs.lastIndex).filter { it !in settled && legs[it].after != null }
        for (turn in 0..1) changes.filter { it % 2 == turn }.let { if (it.isNotEmpty()) together(it, ::change) }
        return AcrossRoute.Routed(parts, legs, found.moved)
    }

    private class Better(val at: LatLon, val before: ValhallaRoute.Result, val after: ValhallaRoute.Result)

    /** In the engine's cost, about seconds; in seconds when it gave none. */
    private fun saved(before: ValhallaRoute.Result, after: ValhallaRoute.Result, way: Better): Double {
        val was = (before.cost ?: Double.NaN) + (after.cost ?: Double.NaN)
        val now = (way.before.cost ?: Double.NaN) + (way.after.cost ?: Double.NaN)
        return (was - now).takeUnless { it.isNaN() } ?: (before.seconds + after.seconds - way.before.seconds - way.after.seconds)
    }

    private fun better(k: Int, legs: List<AreaLeg>, parts: List<ValhallaRoute.Result>, a: RoutingArea, b: RoutingArea, routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result): Better? {
        val far = places(fromJunction(parts[k + 1])).lastOrNull { shared(a, b, it) } ?: return null
        val there = routeLeg(k, legs[k].copy(after = far))
        val at = places(toJunction(there)).firstOrNull { shared(a, b, it) } ?: return null
        return via(k, legs, parts, at, routeLeg)
    }

    /** The two legs with the junction at [at]; null when it is not on a road, or a ferry is taken that was not before. */
    private fun via(k: Int, legs: List<AreaLeg>, parts: List<ValhallaRoute.Result>, at: LatLon, routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result): Better? {
        val before = routeLeg(k, legs[k].copy(after = at))
        if (!AcrossRoute.endsOnLand(before, at)) return null
        val start = before.shape.last()
        val after = routeLeg(k + 1, legs[k + 1].copy(before = start))
        if (!AcrossRoute.startsOnLand(after, start)) return null
        return if (wet(before, after) && !wet(parts[k], parts[k + 1])) null else Better(at, before, after)
    }

    private fun wet(before: ValhallaRoute.Result, after: ValhallaRoute.Result) =
        AcrossRoute.usesFerry(AcrossRoute.beforeJunction(before.maneuvers)) || AcrossRoute.usesFerry(AcrossRoute.afterJunction(after.maneuvers))

    /** The road of [part] from its last stop to the junction it ends at. */
    private fun toJunction(part: ValhallaRoute.Result): List<LatLon> =
        part.shape.subList(part.maneuvers.dropLast(1).lastOrNull { it.isArrival }?.beginIndex ?: 0, part.shape.size)

    /** The road of [part] from the junction it starts at to its first stop. */
    private fun fromJunction(part: ValhallaRoute.Result): List<LatLon> =
        part.shape.subList(0, (part.maneuvers.firstOrNull { it.isArrival }?.beginIndex ?: part.shape.lastIndex) + 1)

    /** Both areas have complete roads around [p]. */
    private fun shared(a: RoutingArea, b: RoutingArea, p: LatLon) = CrossArea.depth(a, b, p) >= CrossArea.DEEP_KM

    /** Places along [road], [STEP_KM] apart, away from its ends. */
    private fun places(road: List<LatLon>): List<LatLon> {
        if (road.size < 2) return emptyList()
        val out = ArrayList<LatLon>()
        var last = road.first()
        for (p in road) if (distanceKm(last, p) >= STEP_KM) { out += p; last = p }
        return out.filter { distanceKm(it, road.first()) >= STOP_KM && distanceKm(it, road.last()) >= STOP_KM }
    }
}
