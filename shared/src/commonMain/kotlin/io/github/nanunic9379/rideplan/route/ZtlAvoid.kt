package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.coroutines.cancellation.CancellationException

/**
 * "Restricted zones (ZTL)" in the route options (#287). The routing engine (Valhalla 3.9) does not
 * enforce ZTL hours on the motorcycle profile, so the app does it: route as usual, find the zones
 * on the route that are active or unreadable at the departure and not open to the vehicle, route
 * again with those areas excluded, up to [MAX_TRIES] times. If no way around is found the original
 * route is kept and the ride sheet says so ([Outcome.crossing]).
 */
object ZtlAvoid {
    const val MAX_TRIES = 3

    /** The zones of [onRide] worth keeping out of the route: active or unreadable now, not exempt, and not at the very start or end. */
    fun toAvoid(onRide: List<ZtlOnRide>, vehicle: ZtlVehicle, at: ZtlTime, language: String?): List<AvoidedRoad> =
        onRide.filter { it.avoidable && restricts(it.check(vehicle, at)) }
            .map { it.avoided(language) }
            // A large zone entered twice gives two squares with one id: both are kept out.
            .distinctBy { it.id to it.area }

    /**
     * True when [road] is already kept out by [by]. The id is not enough: of a large zone only a square
     * at one entrance is excluded ([ZtlOnRide.avoided]), and another way in is still open.
     */
    private fun covered(road: AvoidedRoad, by: List<AvoidedRoad>): Boolean {
        val corners = road.area.dropLast(1)
        val centre = LatLon(corners.sumOf { it.lat } / corners.size, corners.sumOf { it.lon } / corners.size)
        return by.any { it.id == road.id && (it.area == road.area || ZtlAlong.contains(it.area, centre)) }
    }

    /** True for the verdicts that warn: active, or rules that cannot be read. */
    fun restricts(verdict: ZtlVerdict): Boolean = verdict == ZtlVerdict.ACTIVE || verdict == ZtlVerdict.UNKNOWN

    /**
     * [result]: the route to use, [avoid]: the areas that were kept out of it (to store with the
     * ride), [crossing]: true when the route still enters a restricted zone that was asked to be
     * avoided (no way around), [tries]: how many times the engine was asked again.
     */
    class Outcome<T>(val result: T, val avoid: List<AvoidedRoad>, val crossing: Boolean, val tries: Int)

    /**
     * Routes around the zones of [zones] that matter at [at]. [first]: the route without zones
     * excluded; [shapeOf]: its line; [existing]: areas already excluded (kept); [reroute]: asks the
     * engine again with the full list of excluded areas, null when it finds no road.
     */
    fun <T : Any> around(
        first: T,
        shapeOf: (T) -> List<LatLon>,
        zones: List<Ztl>,
        existing: List<AvoidedRoad>,
        vehicle: ZtlVehicle,
        at: ZtlTime,
        language: String?,
        reroute: (List<AvoidedRoad>) -> T?,
    ): Outcome<T> {
        if (zones.isEmpty()) return Outcome(first, existing, crossing = false, tries = 0)
        var result = first
        var avoid = existing
        var tries = 0
        while (tries < MAX_TRIES) {
            val onRoute = ZtlAlong.onRide(shapeOf(result), zones)
            val fresh = toAvoid(onRoute, vehicle, at, language).filterNot { covered(it, avoid) }
            if (fresh.isEmpty()) {
                // Nothing new to exclude. Still crossing a zone that is already excluded (the
                // engine had to enter it) or one that cannot be avoided at the ends: keep what we have.
                val stillCrossing = toAvoid(onRoute, vehicle, at, language).isNotEmpty()
                return if (stillCrossing && result !== first) Outcome(first, existing, crossing = true, tries = tries)
                else Outcome(result, avoid, crossing = stillCrossing, tries = tries)
            }
            tries++
            val next = reroute(avoid + fresh) ?: return Outcome(first, existing, crossing = true, tries = tries)
            result = next
            avoid = avoid + fresh
        }
        // Out of tries: the last route may still cross; keep it only if it is clean.
        val clean = toAvoid(ZtlAlong.onRide(shapeOf(result), zones), vehicle, at, language).isEmpty()
        return if (clean) Outcome(result, avoid, crossing = false, tries = tries) else Outcome(first, existing, crossing = true, tries = tries)
    }

    /** On a reroute, no new try around the zones starts, and none is used, after this long from the direct road. */
    const val REROUTE_TIME_MS = 5_000L

    /** After a reroute ran out of that time, the next ones give the direct road for this long. */
    const val REROUTE_PAUSE_MS = 60_000L

    /** A way around is taken when it is at most twice the direct road, or this much longer: the larger. */
    private const val MAX_LONGER_KM = 10.0

    /**
     * A new road from off the route (#287). [ride]: from where the rider is (its first stop), with
     * the areas already excluded in [Ride.avoid]; [route]: asks the engine for its road, which it
     * gives up when the given check says so; [fits]: false for a road not to be used; [now]: a clock
     * in milliseconds; [cancelled]: the whole reroute is given up.
     *
     * The rider is waiting, so there are at most [MAX_TRIES] tries around the zones, in
     * [REROUTE_TIME_MS]. Each keeps out all the zones and ways into them met so far; when that finds
     * no road or a much longer one, one try keeps out the nearest zone only. Otherwise the direct road
     * is used and the zone warning still tells the rider. Null only when the direct road is not found
     * or does not fit.
     */
    fun reroute(
        ride: Ride,
        zones: List<Ztl>,
        vehicle: ZtlVehicle,
        at: ZtlTime,
        language: String?,
        pause: ZtlPause,
        now: () -> Long,
        cancelled: () -> Boolean,
        fits: (Ride) -> Boolean,
        route: (Ride, () -> Boolean) -> Ride,
    ): Ride? {
        val here = ride.stops.first().point
        fun attempt(avoid: List<AvoidedRoad>, stop: () -> Boolean): Ride? = try {
            route(ride.copy(avoid = avoid), stop).takeIf(fits)
        } catch (e: CancellationException) {
            // Stopped by the time limit is not given up: there is just no such road in time.
            if (cancelled() || !stop()) throw e else null
        } catch (e: Exception) {
            null
        }
        // The start is the moving bike: a zone ahead is avoidable however near, only being inside is not.
        fun crossed(road: Ride) = toAvoid(ZtlAlong.onRide(road.track, zones, startKm = 0.0), vehicle, at, language)
            .filterNot { a -> zones.any { it.id == a.id && it.isArea && ZtlAlong.contains(it.ring, here) } }
        fun km(road: Ride) = road.route?.km ?: road.track.zipWithNext(::distanceKm).sum()

        val direct = attempt(ride.avoid) { false } ?: return null
        val ahead = crossed(direct)
        if (ahead.isEmpty() || now() < pause.untilMs) return direct

        val began = now()
        val late = { now() - began >= REROUTE_TIME_MS }
        var tries = 0
        fun around(areas: List<AvoidedRoad>): Ride? {
            tries++
            return attempt(ride.avoid + areas, late)?.takeUnless { late() }
                ?.takeIf { km(it) <= maxOf(2 * km(direct), km(direct) + MAX_LONGER_KM) }
        }
        var areas = emptyList<AvoidedRoad>()
        var road = direct
        while (tries < MAX_TRIES && !late()) {
            val fresh = crossed(road).filterNot { covered(it, ride.avoid + areas) }
            // Nothing new to keep out: the engine had to go in.
            if (fresh.isEmpty()) break
            areas = areas + fresh
            road = around(areas) ?: break
            if (crossed(road).isEmpty()) return road
        }
        // One zone with no way around must not take the rider into the others.
        val nearest = ahead.first().id
        if (tries < MAX_TRIES && !late() && areas.any { it.id != nearest }) {
            around(areas.filter { it.id == nearest })?.takeIf { r -> crossed(r).none { it.id == nearest } }?.let { return it }
        }
        if (late()) pause.untilMs = now() + REROUTE_PAUSE_MS
        return direct
    }
}

/** The one thing kept between reroutes (#287): until when no way around zones is looked for. */
class ZtlPause {
    internal var untilMs = Long.MIN_VALUE
}
