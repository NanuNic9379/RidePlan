package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [CheapFuel] and the planner rules around it (#743): ties, no data, off the route, the detour cut-off. */
class CheapFuelEdgeCaseTest {
    private val kmpl = 20.0
    private val fullRange = 235.0
    private val safe = FuelPlanner.safeRangeKm(fullRange)

    /** A road heading east along latitude 45, one degree of longitude is ~78.7 km. */
    private val line = (0..40).map { LatLon(45.0, 9.0 + it * 0.0125) }
    private val totalKm = 39.3 * 6

    private fun st(km: Double, price: Double, off: Double = 0.2, age: Int = 0, id: Int = km.toInt()) = PricedStation(
        StationOnRide(FuelStation(LatLon(45.0, 9.0 + km / 100)), km, off),
        StationPrice(id, LatLon(45.0, 9.0 + km / 100), price, "2026-12-21", "Q8"),
        age,
    )

    private fun pricing(priced: List<PricedStation>, suggestion: FuelSuggestion? = null) =
        CheapFuelPricing(priced, extracted = "2026-12-21", today = "2026-12-22", suggestion = suggestion)

    // --- ties ---

    @Test
    fun theCheapestOfTwoEqualPricesIsTheFirstAlongTheRide() {
        val p = pricing(listOf(st(40.0, 1.70), st(90.0, 1.70), st(150.0, 1.80)))
        assertEquals(40.0, assertNotNull(p.cheapest).km)
    }

    @Test
    fun theSameCostPlanPrefersFewerStops() {
        // Two stations at the same price: one stop is enough for 300 km, never two for the same money.
        val stations = listOf(st(120.0, 1.70), st(190.0, 1.70))
        val plan = assertNotNull(FuelPlanner.plan(stations, 300.0, 0.0, safe, safe, kmpl))
        assertEquals(1, plan.stops.size)
    }

    @Test
    fun aTiePlanIsStableForTheSameInput() {
        val stations = listOf(st(150.0, 1.70, id = 1), st(150.0, 1.70, id = 2))
        val a = assertNotNull(FuelPlanner.plan(stations, 300.0, 0.0, safe, safe, kmpl))
        val b = assertNotNull(FuelPlanner.plan(stations, 300.0, 0.0, safe, safe, kmpl))
        assertEquals(a, b)
    }

    @Test
    fun noSuggestionWhenTheSavingIsBelowTheMinimum() {
        // The same price everywhere: the plan costs what the baseline costs.
        val stations = listOf(st(120.0, 1.70), st(180.0, 1.70))
        assertNull(FuelPlanner.suggest(stations, 300.0, 0.0, safe, safe, kmpl))
    }

    // --- no price data ---

    @Test
    fun noPriceDataMeansNoCheapestNoAverageAndNoPlan() {
        val p = pricing(emptyList())
        assertNull(p.cheapest)
        assertNull(p.average)
        assertNull(FuelPlanner.plan(emptyList(), 300.0, 0.0, safe, safe, kmpl))
        assertNull(CheapFuel.hint(null, 0.0, emptySet(), reserveAlongKm = 0.0))
    }

    @Test
    fun aFileWithNoMatchingStationGivesAnEmptyPricing() {
        val far = StationPrice(1, LatLon(46.0, 10.0), 1.7, "2026-12-21", "Q8")
        val onRoad = FuelStation(LatLon(45.0, 9.2))
        val result = CheapFuel.of(line, totalKm, listOf(onRoad), StationPriceResult.Ready(listOf(far), "2026-12-21"), "2026-12-22", fullRange, kmpl)
        assertTrue(result.priced.isEmpty())
        assertNull(result.suggestion)
    }

    @Test
    fun withoutTheBikesRangeOrConsumptionThePricesShowButNothingIsSuggested() {
        val s = FuelStation(LatLon(45.0, 9.2))
        val ready = StationPriceResult.Ready(listOf(StationPrice(1, s.point, 1.7, "2026-12-21", "Q8")), "2026-12-21")
        val noRange = CheapFuel.of(line, totalKm, listOf(s), ready, "2026-12-22", null, kmpl)
        assertEquals(1, noRange.priced.size)
        assertNull(noRange.suggestion)
        assertNull(CheapFuel.of(line, totalKm, listOf(s), ready, "2026-12-22", fullRange, null).suggestion)
        assertNull(CheapFuel.of(line, totalKm, listOf(s), ready, "2026-12-22", 0.0, kmpl).suggestion)
        assertNull(CheapFuel.of(line, totalKm, listOf(s), ready, "2026-12-22", fullRange, 0.0).suggestion)
    }

    @Test
    fun theAverageIsOverTheStationsOnTheRoute() {
        val p = pricing(listOf(st(40.0, 1.60), st(90.0, 1.80)))
        assertEquals(1.70, assertNotNull(p.average), 1e-9)
    }

    // --- a stop off the route ---

    @Test
    fun aStationFarFromTheRoadIsNotOnTheRide() {
        val near = FuelStation(LatLon(45.0 + 0.5 / 111.32, 9.2))
        val far = FuelStation(LatLon(45.0 + 3.0 / 111.32, 9.3))
        val prices = StationPriceResult.Ready(
            listOf(near, far).mapIndexed { i, s -> StationPrice(i + 1, s.point, 1.70 + i * 0.1, "2026-12-21", "Q8") },
            "2026-12-21",
        )
        val result = CheapFuel.of(line, totalKm, listOf(near, far), prices, "2026-12-22", fullRange, kmpl)
        assertEquals(1, result.priced.size)
        assertEquals(1, result.priced.single().price.id)
    }

    @Test
    fun aStationAtTheDetourLimitCountsAndJustBeyondDoesNot() {
        fun at(offKm: Double) = FuelAlong.report(line, listOf(FuelStation(LatLon(45.0 + offKm / 111.32, 9.2))), totalKm, CheapFuel.NEAR_KM).stations
        assertEquals(1, at(CheapFuel.NEAR_KM - 0.05).size)
        assertEquals(0, at(CheapFuel.NEAR_KM + 0.05).size)
    }

    // --- the detour cut-off ---

    @Test
    fun theDetourIsTwiceTheDistanceOffTheRoad() {
        assertEquals(3.0, st(100.0, 1.7, off = 1.5).detourKm, 1e-9)
    }

    @Test
    fun aDetourOfExactlyThreeKmIsACandidateAndMoreIsNot() {
        val ok = st(100.0, 1.7, off = FuelPlanner.MAX_DETOUR_KM / 2, id = 1)
        val over = st(110.0, 1.7, off = FuelPlanner.MAX_DETOUR_KM / 2 + 0.01, id = 2)
        assertEquals(listOf(1), FuelPlanner.candidates(listOf(over, ok)).map { it.price.id })
    }

    @Test
    fun nearKmMatchesTheHalfOfTheDetourLimit() {
        assertEquals(FuelPlanner.MAX_DETOUR_KM / 2, CheapFuel.NEAR_KM, 0.0)
    }

    @Test
    fun aStalePriceIsNeverACandidate() {
        val stale = st(100.0, 1.2, age = StationPrices.STALE_DAYS + 1, id = 1)
        val warn = st(110.0, 1.7, age = StationPrices.WARN_DAYS, id = 2)
        assertEquals(listOf(2), FuelPlanner.candidates(listOf(stale, warn)).map { it.price.id })
    }

    // --- the hint while riding ---

    private fun suggestion(vararg kms: Double): FuelSuggestion {
        val stops = kms.mapIndexed { i, km -> PlannedStop(st(km, 1.60, id = 100 + i), 5.0, 8.0) }
        val plan = FuelPlan(stops)
        return FuelSuggestion(plan, FuelPlan(listOf(PlannedStop(st(kms.first(), 1.9, id = 99), 5.0, 9.5))), 1.5)
    }

    @Test
    fun theHintOnlyShowsInsideTheReserveWindow() {
        val s = suggestion(100.0, 220.0)
        val w = FuelReservePoints.WINDOW_KM
        // Reserve at km 110: the stop at 100 is inside the 30 km window, from 80 km on.
        assertEquals(100.0, assertNotNull(CheapFuel.hint(s, 40.0, emptySet(), reserveAlongKm = 110.0)).at.km)
        // Plenty of fuel (reserve at km 300): the stop is too early to propose.
        assertNull(CheapFuel.hint(s, 40.0, emptySet(), reserveAlongKm = 100.0 + w + 0.1))
        // Exactly at the window edge it counts.
        assertNotNull(CheapFuel.hint(s, 40.0, emptySet(), reserveAlongKm = 100.0 + w))
        // Reserve already crossed: the next planned stop shows.
        assertNotNull(CheapFuel.hint(s, 90.0, emptySet(), reserveAlongKm = 50.0))
    }

    @Test
    fun aStopLessThan200mAheadCountsAsPassedAndTheNextOneIsTheHint() {
        val s = suggestion(100.0, 150.0)
        assertEquals(100.0, assertNotNull(CheapFuel.hint(s, 99.7, emptySet(), reserveAlongKm = 0.0)).at.km)
        // 200 m is the margin: at exactly that distance the stop is already behind.
        assertEquals(150.0, assertNotNull(CheapFuel.hint(s, 99.8, emptySet(), reserveAlongKm = 0.0)).at.km)
        assertEquals(150.0, assertNotNull(CheapFuel.hint(s, 100.0, emptySet(), reserveAlongKm = 0.0)).at.km)
        assertEquals(150.0, assertNotNull(CheapFuel.hint(s, 110.0, emptySet(), reserveAlongKm = 0.0)).at.km)
        assertNull(CheapFuel.hint(s, 151.0, emptySet(), reserveAlongKm = 0.0))
    }

    @Test
    fun aDismissedStopIsNeverTheHintAgain() {
        val s = suggestion(100.0)
        val id = s.plan.stops.single().at.price.id
        assertNull(CheapFuel.hint(s, 80.0, setOf(id), reserveAlongKm = 0.0))
        assertNotNull(CheapFuel.hint(s, 80.0, setOf(id + 1), reserveAlongKm = 0.0))
    }

    @Test
    fun fromHereGivesNothingWithoutABikeOrWhenTheFuelLeftIsEnough() {
        val priced = listOf(st(150.0, 1.60), st(190.0, 1.75))
        val p = pricing(priced)
        assertNull(CheapFuel.from(p, 300.0, 0.0, safe, 0.0, kmpl))
        assertNull(CheapFuel.from(p, 300.0, 0.0, safe, fullRange, 0.0))
        // 100 km to go with 150 km of range: no stop needed.
        assertNull(CheapFuel.from(p, 300.0, 200.0, 150.0, fullRange, kmpl))
    }
}
