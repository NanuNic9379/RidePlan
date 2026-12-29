package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon

/**
 * What the app knows about station prices along one ride (#743): the stations of the route that
 * have a fresh price, and the cheapest plan when it is worth suggesting.
 */
data class CheapFuelPricing(
    /** The route's stations with a matched, not stale price, sorted by km. */
    val priced: List<PricedStation>,
    /** The day of the MIMIT extraction of the oldest tile used (YYYY-MM-DD). */
    val extracted: String,
    /** The day of the ride: ages are counted to it. */
    val today: String,
    val suggestion: FuelSuggestion?,
    /** Every station of the road, with or without a price: the Ride plan needs them where no price is known (#1047). */
    val road: List<StationOnRide> = emptyList(),
) {
    /** Who to credit for the prices on this route (MIMIT, French open data). */
    val sources: String get() = StationPrices.sourceNames(priced.map { it.price.country }.toSet().ifEmpty { setOf("IT") })

    /** The lowest price on the route: the "cheapest" chip. */
    val cheapest: PricedStation? get() = priced.minByOrNull { it.price.perLitre }

    /** The average price of the stations on the route (EUR per litre), null without any. */
    val average: Double? get() = priced.takeIf { it.isNotEmpty() }?.let { p -> p.sumOf { it.price.perLitre } / p.size }

    /** Age of the tiles' extraction in days: what the sheet warns about when it is 4 days or more. */
    val extractedAgeDays: Int get() = StationPrices.ageDays(extracted, today) ?: 0

    /** True when the prices are old enough for "check at the pump". */
    val oldWarning: Boolean get() = StationPrices.age(extractedAgeDays) != PriceAge.FRESH
}

object CheapFuel {
    /** Stations count for the plan when their detour (to the station and back) is within the limit. */
    const val NEAR_KM = FuelPlanner.MAX_DETOUR_KM / 2

    /**
     * The pricing of a ride along [line] ([totalKm] long) from the OSM [stations] and the [prices]
     * of the tiles; [fullRangeKm] and [kmPerLitre] come from the bike in the garage (null: no
     * suggestion, prices still show). A rider is assumed to leave with a full tank, as in #7.
     */
    fun of(
        line: List<LatLon>,
        totalKm: Double,
        stations: List<FuelStation>,
        prices: StationPriceResult.Ready,
        today: String,
        fullRangeKm: Double?,
        kmPerLitre: Double?,
    ): CheapFuelPricing {
        val onRide = FuelAlong.report(line, stations, totalKm, NEAR_KM).stations
        val priced = StationMatching.match(onRide, prices.stations, today)
        val safe = fullRangeKm?.takeIf { it > 0 }?.let(FuelPlanner::safeRangeKm)
        val suggestion = if (safe != null && kmPerLitre != null && kmPerLitre > 0) {
            FuelPlanner.suggest(priced, totalKm, 0.0, safe, safe, kmPerLitre)
        } else null
        return CheapFuelPricing(priced, prices.extracted, today, suggestion, onRide.filter { it.offKm <= FuelAlong.NEAR_KM })
    }

    /**
     * The suggestion for a rider [alongKm] from the start with [rangeLeftKm] of safe range left
     * (navigation, #743): the same plan from here. Null when there is nothing worth suggesting.
     */
    fun from(
        pricing: CheapFuelPricing,
        totalKm: Double,
        alongKm: Double,
        rangeLeftKm: Double,
        fullRangeKm: Double,
        kmPerLitre: Double,
    ): FuelSuggestion? {
        if (fullRangeKm <= 0 || kmPerLitre <= 0) return null
        return FuelPlanner.suggest(pricing.priced, totalKm, alongKm, rangeLeftKm, FuelPlanner.safeRangeKm(fullRangeKm), kmPerLitre)
    }

    /**
     * The next stop of [suggestion] ahead of the rider that lies in the reserve window (#743): from
     * [FuelReservePoints.WINDOW_KM] before the reserve point at [reserveAlongKm] onwards (a stop beyond the point is
     * the plan's own choice, still within the range). Nothing earlier: with fuel to spare no station is proposed.
     */
    fun hint(suggestion: FuelSuggestion?, alongKm: Double, dismissed: Set<Int>, reserveAlongKm: Double): PlannedStop? {
        val stop = suggestion?.plan?.stops?.firstOrNull { it.at.km > alongKm + PASSED_KM } ?: return null
        if (stop.at.km < reserveAlongKm - FuelReservePoints.WINDOW_KM || stop.at.price.id in dismissed) return null
        return stop
    }

    private const val PASSED_KM = 0.2
}
