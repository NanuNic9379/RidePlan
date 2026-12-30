package io.github.nanunic9379.rideplan.route

/**
 * Which priced stations the route map shows, from the fuel intelligence: only the ones around the points of the
 * ride where the reserve would trigger. Pure: every figure comes in as a value, and the range is the one of
 * [FuelRange] (the caller passes [FuelModel.firstLegKm] and [FuelModel.fullLegKm], which count the bike's reserve level); nothing is worked out twice.
 *
 * From the start the bike can ride [firstLegKm] before the reserve; that is the first reserve point. The stations in the
 * [WINDOW_KM] just before it (the best candidates to stop at) are shown, the cheapest of them highlighted. The rider is
 * then assumed to refuel at that cheapest one, so the next reserve point is [fullLegKm] after it, and so on to the finish.
 */
object FuelReservePoints {
    /** Stations this far (km of road) before a reserve point count as its candidates. */
    const val WINDOW_KM = 30.0

    /**
     * Safety stop for absurd inputs (a tiny range on a huge ride). Far above any ride of 60 days:
     * the road after the last point would look as if it needed no fuel.
     */
    private const val MAX_POINTS = 1000

    /** One reserve point, the stations shown around it and the one highlighted (the cheapest of them). */
    data class Window(val reserveKm: Double, val stations: List<PricedStation>, val best: PricedStation)

    /**
     * The windows along a ride of [totalKm]. Empty when the fuel left covers the whole ride, or when no station
     * is usable. [stations] are filtered by [FuelPlanner.candidates] (fresh price, short detour).
     */
    fun windows(stations: List<PricedStation>, totalKm: Double, firstLegKm: Double, fullLegKm: Double): List<Window> =
        walk(FuelPlanner.candidates(stations), { it.km }, totalKm, firstLegKm, fullLegKm) { shown ->
            shown.minWith(compareBy<PricedStation>({ it.price.perLitre }, { -it.km }))
        }.map { (reserve, shown, best) -> Window(reserve, shown, best) }

    /**
     * The same reserve points for stations without prices (the day ends of a split ride, #885): the rider is
     * assumed to refuel at the last station before each point, so a plan without fresh prices still says
     * where the tank runs low. Each result is the reserve point (km) and the station the rider refuels at.
     */
    fun refills(stations: List<StationOnRide>, totalKm: Double, firstLegKm: Double, fullLegKm: Double): List<Pair<Double, StationOnRide>> =
        walk(stations.sortedBy { it.km }, { it.km }, totalKm, firstLegKm, fullLegKm) { shown -> shown.maxBy { it.km } }
            .map { (reserve, _, best) -> reserve to best }

    /** The walk both lists share: reserve point, the stations around it, the one the rider refuels at. */
    private fun <T> walk(
        usable: List<T>,
        km: (T) -> Double,
        totalKm: Double,
        firstLegKm: Double,
        fullLegKm: Double,
        pick: (List<T>) -> T,
    ): List<Triple<Double, List<T>, T>> {
        if (fullLegKm <= 0 || firstLegKm < 0) return emptyList()
        val out = mutableListOf<Triple<Double, List<T>, T>>()
        var reserve = firstLegKm
        var from = -1.0
        while (reserve < totalKm && out.size < MAX_POINTS) {
            val before = usable.filter { km(it) > from && km(it) <= reserve }
            val shown = before.filter { km(it) >= reserve - WINDOW_KM }.ifEmpty {
                // Nothing in the window: the closest one before the point, else the first one after it.
                listOfNotNull(before.lastOrNull() ?: usable.firstOrNull { km(it) > reserve })
            }
            if (shown.isEmpty()) break
            val best = pick(shown)
            out += Triple(reserve, shown, best)
            from = km(best)
            reserve = km(best) + fullLegKm
        }
        return out
    }

    /** Every station of [windows], by MIMIT id, and the highlighted ones. */
    fun shownIds(windows: List<Window>): Set<Int> = windows.flatMap { w -> w.stations.map { it.price.id } }.toSet()

    fun bestIds(windows: List<Window>): Set<Int> = windows.map { it.best.price.id }.toSet()
}
