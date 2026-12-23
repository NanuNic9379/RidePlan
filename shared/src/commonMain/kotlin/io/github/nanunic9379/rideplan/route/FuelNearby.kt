package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * The station the "Fuel station" button of the widget leads to (#878): the stations around a point, with the prices
 * the phone knows, and the choice among them. Pure: the position, the lists and the day come in as values, and
 * nothing here reads or keeps a location.
 */
object FuelNearby {
    /** The search never goes further than this from the rider. */
    const val MAX_RADIUS_KM = 15.0

    /** Nor does it stay closer than this, even with almost nothing left. */
    const val MIN_RADIUS_KM = 5.0

    /** The search covers this share of the km left: a bike near empty must reach what is offered. */
    const val RANGE_SHARE = 0.8

    /** A price counts only when it is younger than this (days): the stations change prices often. */
    const val MAX_PRICE_AGE_DAYS = 3

    /** A farther station is chosen only when it saves more than this per litre (EUR). */
    const val MIN_SAVING = 0.02

    /** A station around the rider: [km] in a straight line, with its [price] when a fresh enough one is matched. */
    data class Candidate(val station: FuelStation, val km: Double, val price: StationPrice? = null, val ageDays: Int? = null)

    /** The chosen station; [pricesKnown] false: no price was usable, so it is only the nearest and the rider is told. */
    data class Choice(val candidate: Candidate, val pricesKnown: Boolean)

    /** The search radius for a bike with [kmLeft] of range left (null = unknown): 15 km, or 80% of it if smaller, never under 5. */
    fun radiusKm(kmLeft: Double?): Double =
        if (kmLeft == null) MAX_RADIUS_KM else minOf(MAX_RADIUS_KM, kmLeft * RANGE_SHARE).coerceAtLeast(MIN_RADIUS_KM)

    /**
     * The stations of [stations] within [radiusKm] of [centre], nearest first, each with the price matched from
     * [prices] on [today] (YYYY-MM-DD); a station with no price is kept, without one.
     */
    fun around(centre: LatLon, radiusKm: Double, stations: List<FuelStation>, prices: List<StationPrice>, today: String): List<Candidate> {
        val inside = FuelMap.nearest(stations, centre, FuelMap.around(centre, radiusKm))
            .map { StationOnRide(it, distanceKm(centre, it.point), 0.0) }
            .filter { it.km <= radiusKm }
        val priced = StationMatching.match(inside, prices, today).associateBy { it.station.station.point }
        return inside.sortedBy { it.km }.map { s ->
            val p = priced[s.station.point]
            Candidate(s.station, s.km, p?.price, p?.ageDays)
        }
    }

    /**
     * The cheapest station with a price under [MAX_PRICE_AGE_DAYS] days old; when a closer one costs less than
     * [MIN_SAVING] more per litre, the closest of those wins. No usable price: the nearest station, [Choice.pricesKnown]
     * false. No station: null.
     */
    fun choose(candidates: List<Candidate>): Choice? {
        if (candidates.isEmpty()) return null
        val fresh = candidates.filter { it.price != null && (it.ageDays ?: Int.MAX_VALUE) < MAX_PRICE_AGE_DAYS }
        if (fresh.isEmpty()) return Choice(candidates.minBy { it.km }, pricesKnown = false)
        val cheapest = fresh.minWith(compareBy<Candidate>({ it.price!!.perLitre }, { it.km }))
        val best = fresh.filter { savingMilli(it, cheapest) < MIN_SAVING * 1000 }.minBy { it.km }
        return Choice(best, pricesKnown = true)
    }

    /** The extra price of [a] over [cheapest] in thousandths of a euro, rounded: 0.02 must not depend on float noise. */
    private fun savingMilli(a: Candidate, cheapest: Candidate): Int = kotlin.math.round((a.price!!.perLitre - cheapest.price!!.perLitre) * 1000).toInt()
}
