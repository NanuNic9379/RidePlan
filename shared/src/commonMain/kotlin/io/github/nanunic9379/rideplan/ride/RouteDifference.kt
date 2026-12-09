package io.github.nanunic9379.rideplan.ride

import kotlin.math.abs
import kotlin.math.max

/**
 * A ride received by link computes differently from the sender's (#105): another road data
 * version, a bike under 150 cc on one side only, other route settings or an area missing on the
 * phone. The rider should know before the ride, not at the first junction.
 *
 * [senderKm] and [ownKm]: the two lengths; [reason]: the likely reason.
 */
data class RouteDifference(val senderKm: Double, val ownKm: Double, val reason: Reason) {
    enum class Reason {
        /** This phone's bike is under 150 cc and the sender's is not: no motorways here. */
        OWN_SMALL_BIKE,

        /** The sender's bike is under 150 cc and this one is not: the sender kept off motorways. */
        SENDER_SMALL_BIKE,

        /** The rider changed the route settings the link came with. */
        SETTINGS,

        /** The road data has another version than the sender's. */
        ROAD_DATA,

        /** Same rules and, as far as known, same data: an area missing or other data. */
        UNKNOWN,
    }

    val diffKm: Double get() = abs(ownKm - senderKm)

    companion object {
        /** Below this many km the two roads count as the same: rounding, a snapped stop. */
        const val MIN_KM = 1.0

        /** Below this share of the sender's length too (0.03 = 3%). */
        const val MIN_SHARE = 0.03

        /**
         * The difference between [ride]'s computed road and the sender's; null when there is
         * nothing to compare (no check value in the link, not computed yet, stops changed since)
         * or the two are close enough.
         */
        fun of(ride: Ride): RouteDifference? {
            val sent = ride.sent ?: return null
            val route = ride.route ?: return null
            if (ride.stops.map { it.point to it.kind } != sent.stops) return null
            val senderKm = sent.route.km
            if (abs(route.km - senderKm) < max(MIN_KM, senderKm * MIN_SHARE)) return null
            val asked = ride.sharedOptions
            val reason = when {
                route.options.noMotorways && !sent.route.noMotorways -> Reason.OWN_SMALL_BIKE
                !route.options.noMotorways && sent.route.noMotorways -> Reason.SENDER_SMALL_BIKE
                sent.options != null && asked != null && RideLink.optionsCode(sent.options) != RideLink.optionsCode(asked) -> Reason.SETTINGS
                sent.route.dataId != null && sent.route.dataId != route.regionId -> Reason.ROAD_DATA
                else -> Reason.UNKNOWN
            }
            return RouteDifference(senderKm, route.km, reason)
        }
    }
}
