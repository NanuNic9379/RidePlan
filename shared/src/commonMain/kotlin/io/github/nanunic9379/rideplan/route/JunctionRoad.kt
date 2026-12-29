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

    /** A change of area moved this far may move the one next to it. */
    const val MOVED_KM = 20.0

    /** Spacing of the places tried along a road. */
    const val STEP_KM = 2.0

    /** Other places tried for one junction, and how close to the road one is on it. */
    const val MAX_PLACES = 2
    const val ON_ROAD_KM = 5.0

    /**
     * [settled]: the changes of area, by the position of the leg before them, to leave as they are. [places]: others to try
     * between two areas on the way from one place to another, as the [BorderGates]: from a place in the mountains the steps
     * above only find the best road around it. [quick]: the rider waits for directions: a place given that is good is enough.
     */
    fun improve(
        found: AcrossRoute.Routed,
        areas: List<RoutingArea>,
        settled: Set<Int> = emptySet(),
        quick: Boolean = false,
        places: (RoutingArea, RoutingArea, LatLon, LatLon) -> List<LatLon> = { _, _, _, _ -> emptyList() },
        /** Does the work for each of the places given, at the same time where it can: no two of them share a leg. */
        together: (List<Int>, (Int) -> Unit) -> Unit = { all, work -> all.forEach(work) },
        routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result,
    ): AcrossRoute.Routed {
        val byId = areas.associateBy { it.id }
        val legs = found.legs.toMutableList()
        val parts = found.parts.toMutableList()
        val complete = MutableList(legs.size) { true }
        fun change(k: Int) {
            val a = byId[legs[k].area] ?: return
            val b = byId[legs[k + 1].area] ?: return
            /** Takes a [way] when it is better; how much it saves, less than nothing when it is worse, null when there is no such way. */
            fun take(way: () -> Better?): Double? {
                val better = try {
                    way()
                } catch (e: RouteException) {
                    if (e.error != RouteError.NO_ROUTE) complete[k] = false
                    null
                } ?: return null
                val saved = saved(parts[k], parts[k + 1], better)
                if (saved < MIN_S) return saved
                legs[k] = legs[k].copy(after = better.at)
                legs[k + 1] = legs[k + 1].copy(before = better.before.shape.last())
                parts[k] = better.before
                parts[k + 1] = better.after
                return saved
            }
            fun smooth() {
                for (round in 1..(if (quick) 1 else MAX_ROUNDS)) if ((take { better(k, legs, parts, a, b, routeLeg) } ?: 0.0) < WORTH_S) break
            }
            if (!quick) smooth()
            var good = false
            for (at in places(a, b, toJunction(parts[k]).first(), fromJunction(parts[k + 1]).last()).take(MAX_PLACES)) {
                // Already ridden over. Before [smooth] the road may pass there and still go up a valley and back: tried all the same.
                if (!quick && (toJunction(parts[k]) + fromJunction(parts[k + 1])).any { distanceKm(it, at) <= ON_ROAD_KM }) continue
                val saved = take { via(k, legs, parts, at, routeLeg) } ?: continue
                // As good as the planned road: no need to look around.
                if (saved > -MIN_S) good = true
                if (!quick && saved >= MIN_S) take { better(k, legs, parts, a, b, routeLeg) }
            }
            if (quick && !good) smooth()
        }
        // Every other one: the legs around a change are its own while it moves.
        val changes = (0 until legs.lastIndex).filter { it !in settled && legs[it].after != null }
        fun turn(all: List<Int>) { if (all.isNotEmpty()) together(all, ::change) }
        turn(changes.filter { it % 2 == 0 })
        val was = legs.map { it.after }
        turn(changes.filter { it % 2 == 1 })
        // The first ones again where the next change is now elsewhere and no stop of the ride lies between the two.
        fun moved(k: Int) = legs.getOrNull(k)?.after?.let { now -> was[k]?.let { distanceKm(it, now) > MOVED_KM } } == true
        if (!quick) turn((0 until legs.lastIndex).filter { it % 2 == 0 && legs[it].after != null && ((moved(it - 1) && legs[it].passesThrough) || (moved(it + 1) && legs[it + 1].passesThrough)) })
        // A leg routed again may end on the other side of the road: the next one goes on from there.
        for (k in 1..legs.lastIndex) {
            val end = parts[k - 1].shape.last()
            if (legs[k].before == null || legs[k].before == end) continue
            try {
                val leg = legs[k].copy(before = end)
                parts[k] = routeLeg(k, leg)
                legs[k] = leg
            } catch (e: RouteException) {
                complete[k] = false
            }
        }
        return AcrossRoute.Routed(parts, legs, found.moved, complete.all { it })
    }

    private class Better(val at: LatLon, val before: ValhallaRoute.Result, val after: ValhallaRoute.Result)

    /** In the engine's cost, about seconds; in seconds when it gave none. */
    private fun saved(before: ValhallaRoute.Result, after: ValhallaRoute.Result, way: Better): Double {
        val was = (before.cost ?: Double.NaN) + (after.cost ?: Double.NaN)
        val now = (way.before.cost ?: Double.NaN) + (way.after.cost ?: Double.NaN)
        return (was - now).takeUnless { it.isNaN() } ?: (before.seconds + after.seconds - way.before.seconds - way.after.seconds)
    }

    private fun better(k: Int, legs: List<AreaLeg>, parts: List<ValhallaRoute.Result>, a: RoutingArea, b: RoutingArea, routeLeg: (Int, AreaLeg) -> ValhallaRoute.Result): Better? {
        val far = shared(places(fromJunction(parts[k + 1])).asReversed(), a, b) ?: return null
        val there = routeLeg(k, legs[k].copy(after = far))
        val at = shared(places(toJunction(there)), a, b) ?: return null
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

    /** The first of [places] with complete roads of both areas around it; where they overlap less, the first one well in both. */
    private fun shared(places: List<LatLon>, a: RoutingArea, b: RoutingArea): LatLon? =
        places.firstOrNull { CrossArea.depth(a, b, it) >= CrossArea.DEEP_KM } ?: places.firstOrNull { CrossArea.depth(a, b, it) >= BorderGates.DEPTH_KM }

    /** Where [road], ridden so far, changes from [a] to [b] on the way [from]-[to], not where it comes back; null when it does not. */
    fun on(road: List<LatLon>, a: RoutingArea, b: RoutingArea, from: LatLon, to: LatLon): LatLon? {
        val along = places(road)
        // For each place, whether the first one after it that only one of the two holds is in b.
        var toB = true
        val onward = BooleanArray(along.size)
        for (i in along.indices.reversed()) {
            val inA = a.covers(along[i])
            val inB = b.covers(along[i])
            if (inA != inB) toB = inB
            onward[i] = toB
        }
        return along.indices.filter { onward[it] }.map { along[it] to CrossArea.depth(a, b, along[it]) }.filter { it.second >= BorderGates.DEPTH_KM }
            .let { all -> all.filter { it.second >= CrossArea.DEEP_KM }.ifEmpty { all } }
            .minByOrNull { (p, _) -> distanceKm(from, p) + distanceKm(p, to) }?.first
    }

    /** Places along [road], [STEP_KM] apart, away from its ends. */
    private fun places(road: List<LatLon>): List<LatLon> {
        if (road.size < 2) return emptyList()
        val out = ArrayList<LatLon>()
        var last = road.first()
        for (p in road) if (distanceKm(last, p) >= STEP_KM) { out += p; last = p }
        return out.filter { distanceKm(it, road.first()) >= STOP_KM && distanceKm(it, road.last()) >= STOP_KM }
    }
}
