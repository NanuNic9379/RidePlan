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
 * that road it holds. Each step can only find a faster way, and the junction ends on a road ridden through.
 */
object JunctionRoad {
    /** Looks at one junction this many times at most, as long as each one finds a way at least [WORTH_S] shorter. */
    const val MAX_ROUNDS = 3
    const val WORTH_S = 180.0

    /** A junction is not looked for closer than this to a stop of the ride. */
    const val STOP_KM = 2.0

    /** Spacing of the places tried along a road. */
    const val STEP_KM = 2.0

    /** [settled]: the changes of area, by the position of the leg before them, to leave as they are. */
    fun improve(
        found: AcrossRoute.Routed,
        areas: List<RoutingArea>,
        settled: Set<Int> = emptySet(),
        routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result,
    ): AcrossRoute.Routed {
        val byId = areas.associateBy { it.id }
        val legs = found.legs.toMutableList()
        val parts = found.parts.toMutableList()
        for (k in 0 until legs.lastIndex) {
            if (k in settled || legs[k].after == null) continue
            val a = byId[legs[k].area] ?: continue
            val b = byId[legs[k + 1].area] ?: continue
            for (round in 1..MAX_ROUNDS) {
                val better = try {
                    better(k, legs, parts, a, b, routeLeg)
                } catch (e: RouteException) {
                    null
                } ?: break
                val saved = parts[k].seconds + parts[k + 1].seconds - better.before.seconds - better.after.seconds
                if (saved <= 0) break
                legs[k] = legs[k].copy(after = better.at)
                legs[k + 1] = legs[k + 1].copy(before = better.before.shape.last())
                parts[k] = better.before
                parts[k + 1] = better.after
                if (saved < WORTH_S) break
            }
        }
        return AcrossRoute.Routed(parts, legs, found.moved)
    }

    private class Better(val at: LatLon, val before: ValhallaRoute.Result, val after: ValhallaRoute.Result)

    private fun better(k: Int, legs: List<AreaLeg>, parts: List<ValhallaRoute.Result>, a: RoutingArea, b: RoutingArea, routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result): Better? {
        val wet = AcrossRoute.usesFerry(AcrossRoute.beforeJunction(parts[k].maneuvers)) || AcrossRoute.usesFerry(AcrossRoute.afterJunction(parts[k + 1].maneuvers))
        val onward = parts[k + 1].let { it.shape.subList(0, (it.maneuvers.firstOrNull { m -> m.isArrival }?.beginIndex ?: it.shape.lastIndex) + 1) }
        val far = places(onward).lastOrNull { shared(a, b, it) } ?: return null
        val there = routeLeg(k, legs[k].copy(after = far))
        val from = there.maneuvers.dropLast(1).lastOrNull { it.isArrival }?.beginIndex ?: 0
        val at = places(there.shape.subList(from, there.shape.size)).firstOrNull { shared(a, b, it) } ?: return null
        val before = routeLeg(k, legs[k].copy(after = at))
        if (!AcrossRoute.endsOnLand(before, at)) return null
        val start = before.shape.last()
        val after = routeLeg(k + 1, legs[k + 1].copy(before = start))
        if (!AcrossRoute.startsOnLand(after, start)) return null
        val ferry = AcrossRoute.usesFerry(AcrossRoute.beforeJunction(before.maneuvers)) || AcrossRoute.usesFerry(AcrossRoute.afterJunction(after.maneuvers))
        return if (ferry && !wet) null else Better(at, before, after)
    }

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
