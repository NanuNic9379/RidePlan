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

    /** On a reroute, all the time the try around the zones may take before the direct road is given. */
    const val REROUTE_TIME_MS = 5_000L

    /** A way around is taken when it is at most twice the direct road, or this much longer: the larger. */
    private const val MAX_LONGER_KM = 10.0

    /** A way around taken before is taken again when no longer than it was, within this. */
    private const val SAME_ROAD_KM = 2.0

    private const val MAX_ENTRANCES = 6

    /**
     * A new road from off the route (#287). [ride]: from where the rider is (its first stop), with
     * the areas already excluded in [Ride.avoid]; [route]: asks the engine for its road, which it
     * gives up when the given check says so; [fits]: false for a road not to be used; [now]: a clock
     * in milliseconds; [cancelled]: the whole reroute is given up.
     *
     * The rider is waiting, so there is one try around the zones, of [REROUTE_TIME_MS]: when it finds
     * no road, takes longer or gives a much longer one, the direct road is used and the zone warning
     * still tells the rider. [memory] spares the next reroute the same work. Null only when the
     * direct road is not found or does not fit.
     */
    fun reroute(
        ride: Ride,
        zones: List<Ztl>,
        vehicle: ZtlVehicle,
        at: ZtlTime,
        language: String?,
        memory: ZtlMemory,
        now: () -> Long,
        cancelled: () -> Boolean,
        fits: (Ride) -> Boolean,
        route: (Ride, () -> Boolean) -> Ride,
    ): Ride? {
        val here = ride.stops.first().point
        val end = ride.stops.last().point
        fun attempt(avoid: List<AvoidedRoad>, stop: () -> Boolean = { false }): Ride? = try {
            route(ride.copy(avoid = avoid), stop).takeIf(fits)
        } catch (e: CancellationException) {
            // Stopped by the time limit is not given up: there is just no such road in time.
            if (cancelled() || !stop()) throw e else null
        } catch (e: Exception) {
            null
        }
        fun inside(road: AvoidedRoad) = zones.any { it.id == road.id && it.isArea && ZtlAlong.contains(it.ring, here) }
        fun matters(road: AvoidedRoad) = !inside(road) && zones.any { it.id == road.id && restricts(it.check(vehicle, at)) }
        // The start is the moving bike: a zone ahead is avoidable however near, only being inside is not.
        fun crossed(road: Ride) = toAvoid(ZtlAlong.onRide(road.track, zones, startKm = 0.0), vehicle, at, language).filterNot(::inside)
        fun km(road: Ride) = road.route?.km ?: road.track.zipWithNext(::distanceKm).sum()

        // The way around of the last time, in one go.
        memory.way?.takeIf { it.end == end }?.let { way ->
            val areas = way.areas.filter { matters(it) && !covered(it, ride.avoid) }
            if (areas.isNotEmpty()) {
                attempt(ride.avoid + areas)
                    ?.takeIf { km(it) <= way.km + SAME_ROAD_KM && crossed(it).all { z -> covered(z, memory.noWay.flatten()) } }
                    ?.let { return it }
            }
        }

        val direct = attempt(ride.avoid) ?: return null
        val fresh = crossed(direct).filterNot { covered(it, ride.avoid) }
        // Zones with no way around stay so together; one of them alone may have one.
        if (fresh.isEmpty() || memory.noWay.any { failed -> failed.all { covered(it, fresh) } }) return direct
        val entrances = memory.entrances.filter { matters(it) && !covered(it, ride.avoid + fresh) }
        val areas = entrances + fresh
        val began = now()
        val late = { now() - began >= REROUTE_TIME_MS }
        val around = attempt(ride.avoid + areas, late)?.takeUnless { late() }
            ?.takeIf { km(it) <= maxOf(2 * km(direct), km(direct) + MAX_LONGER_KM) }
        val still = around?.let(::crossed)
        if (around != null && still.isNullOrEmpty()) {
            memory.way = ZtlMemory.Way(end, areas, km(around))
            return around
        }
        if (!still.isNullOrEmpty() && still.none { covered(it, ride.avoid + areas) }) {
            // Another way in, not a road the engine had to take: the next new road closes it too.
            memory.entrances = (memory.entrances + fresh + still).distinct().takeLast(MAX_ENTRANCES)
        } else {
            memory.noWay = memory.noWay + listOf(fresh)
        }
        return direct
    }
}

/** What one navigation has learned about the restricted zones on its new roads (#287). */
class ZtlMemory {
    /** The last way around that was taken: where it led, what it kept out and how long it was. */
    internal class Way(val end: LatLon, val areas: List<AvoidedRoad>, val km: Double)

    internal var way: Way? = null

    /** The zones of each try that found no way around: not tried again while all of them are ahead. */
    internal var noWay: List<List<AvoidedRoad>> = emptyList()

    /** Ways into large zones seen so far, excluded with the next try. */
    internal var entrances: List<AvoidedRoad> = emptyList()
}
