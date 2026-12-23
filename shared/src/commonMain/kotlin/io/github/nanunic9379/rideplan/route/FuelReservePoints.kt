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

    /** Safety stop for absurd inputs (a tiny range on a huge ride). */
    private const val MAX_POINTS = 60

    /** One reserve point, the stations shown around it and the one highlighted (the cheapest of them). */
    data class Window(val reserveKm: Double, val stations: List<PricedStation>, val best: PricedStation)

    /**
     * The windows along a ride of [totalKm]. Empty when the fuel left covers the whole ride, or when no station
     * is usable. [stations] are filtered by [FuelPlanner.candidates] (fresh price, short detour).
     */
    fun windows(stations: List<PricedStation>, totalKm: Double, firstLegKm: Double, fullLegKm: Double): List<Window> {
        if (fullLegKm <= 0 || firstLegKm < 0) return emptyList()
        val usable = FuelPlanner.candidates(stations)
        val out = mutableListOf<Window>()
        var reserve = firstLegKm
        var from = -1.0
        while (reserve < totalKm && out.size < MAX_POINTS) {
            val before = usable.filter { it.km > from && it.km <= reserve }
            val shown = before.filter { it.km >= reserve - WINDOW_KM }.ifEmpty {
                // Nothing in the window: the closest one before the point, else the first one after it.
                listOfNotNull(before.lastOrNull() ?: usable.firstOrNull { it.km > reserve })
            }
            if (shown.isEmpty()) break
            val best = shown.minWith(compareBy<PricedStation>({ it.price.perLitre }, { -it.km }))
            out += Window(reserve, shown, best)
            from = best.km
            reserve = best.km + fullLegKm
        }
        return out
    }

    /** Every station of [windows], by MIMIT id, and the highlighted ones. */
    fun shownIds(windows: List<Window>): Set<Int> = windows.flatMap { w -> w.stations.map { it.price.id } }.toSet()

    fun bestIds(windows: List<Window>): Set<Int> = windows.map { it.best.price.id }.toSet()
}
