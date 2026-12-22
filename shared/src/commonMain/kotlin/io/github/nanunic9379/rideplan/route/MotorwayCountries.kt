package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon

/** The countries a ride is planned through, to decide where a small bike may not use motorways (#148). */
object MotorwayCountries {
    /**
     * The countries of the stops ([Countries.at]) and the ones the straight lines between them
     * cross ([Countries.crossed]). Null when a stop is in no known country or there are no stops:
     * the caller then keeps the safe rule.
     */
    fun of(stops: List<LatLon>): List<String>? {
        if (stops.isEmpty()) return null
        val atStops = stops.map { Countries.at(it) }
        if (atStops.any { it == null }) return null
        return (atStops.filterNotNull() + Countries.crossed(stops)).distinct()
    }
}
