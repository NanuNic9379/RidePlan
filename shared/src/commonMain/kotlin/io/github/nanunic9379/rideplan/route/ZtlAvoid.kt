package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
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
            .distinctBy { it.id }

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
            val fresh = toAvoid(onRoute, vehicle, at, language).filter { z -> avoid.none { it.id == z.id } }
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

    /**
     * A new road from off the route (#287), around the zones as at planning ([around]). [ride]:
     * from where the rider is, with the areas already excluded in [Ride.avoid]; [route]: asks the
     * engine for its road; [fits]: false for a road not to be used. When no way around is found or
     * fits, the direct road is kept: null only when that one is not found or does not fit.
     */
    fun reroute(
        ride: Ride,
        zones: List<Ztl>,
        vehicle: ZtlVehicle,
        at: ZtlTime,
        language: String?,
        fits: (Ride) -> Boolean,
        route: (Ride) -> Ride,
    ): Ride? {
        fun attempt(avoid: List<AvoidedRoad>): Ride? = try {
            route(ride.copy(avoid = avoid)).takeIf(fits)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val first = attempt(ride.avoid) ?: return null
        return around(first, { it.track }, zones, ride.avoid, vehicle, at, language, ::attempt).result
    }
}
