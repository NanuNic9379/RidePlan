package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FuelPlannerTest {
    // A bike with 20 km/L and a safe range of 200 km (a 12 L tank at 85 % is about 204 km).
    private val kmpl = 20.0
    private val safe = 200.0

    private fun st(km: Double, price: Double, off: Double = 0.2, age: Int = 0, id: Int = km.toInt()) = PricedStation(
        StationOnRide(FuelStation(LatLon(45.0, 9.0 + km / 100)), km, off),
        StationPrice(id, LatLon(45.0, 9.0 + km / 100), price, "2026-12-21", "Q8"),
        age,
    )

    private fun plan(stations: List<PricedStation>, total: Double, from: Double = 0.0, range: Double = safe) =
        FuelPlanner.plan(stations, total, from, range, safe, kmpl)

    @Test
    fun noStopWhenTheFuelLeftIsEnough() {
        val p = assertNotNull(plan(listOf(st(100.0, 1.7)), 150.0))
        assertTrue(p.stops.isEmpty())
        assertNull(FuelPlanner.suggest(listOf(st(100.0, 1.7)), 150.0, 0.0, safe, safe, kmpl))
    }

    @Test
    fun picksTheCheaperStationWithinReach() {
        // 300 km ride: one stop is needed. 150 is dear, 190 cheap.
        val stations = listOf(st(150.0, 1.95), st(190.0, 1.75))
        val p = assertNotNull(plan(stations, 300.0))
        assertEquals(listOf(190.0), p.stops.map { it.at.km })
        // A cheaper one at 230 is out of reach from the start (200 km): it can only come after 190.
        val more = assertNotNull(plan(stations + st(230.0, 1.60), 300.0))
        assertEquals(190.0, more.stops.first().at.km)
    }

    @Test
    fun noStretchIsEverLongerThanTheSafeRange() {
        val stations = (1..30).map { st(it * 20.0, 1.5 + (it % 7) * 0.05) }
        val p = assertNotNull(plan(stations, 620.0))
        var at = 0.0
        for (s in p.stops) {
            assertTrue(s.at.km - at <= safe + 1e-6, "stretch ${s.at.km - at} from $at")
            at = s.at.km
        }
        assertTrue(620.0 - at <= safe + 1e-6)
    }

    @Test
    fun noPlanWhenAStretchIsTooLong() {
        // 100 km to the only station, then 250 km to the finish: more than the range after it.
        assertNull(plan(listOf(st(100.0, 1.7)), 350.0))
        assertNull(plan(emptyList(), 350.0))
        assertNull(FuelPlanner.suggest(listOf(st(100.0, 1.7)), 350.0, 0.0, safe, safe, kmpl))
    }

    @Test
    fun aStationOverTheDetourLimitIsNeverUsed() {
        // The cheap one is 2 km from the road: 4 km there and back, over the 3 km limit.
        val stations = listOf(st(100.0, 1.50, off = 2.0), st(150.0, 1.90, off = 1.0))
        val p = assertNotNull(plan(stations, 300.0))
        assertEquals(listOf(150.0), p.stops.map { it.at.km })
        // Exactly 3 km (1.5 off the road) is allowed.
        val ok = assertNotNull(plan(listOf(st(100.0, 1.50, off = 1.5)), 250.0))
        assertEquals(listOf(100.0), ok.stops.map { it.at.km })
    }

    @Test
    fun aStalePriceIsNotACandidate() {
        val stations = listOf(st(100.0, 1.40, age = 15), st(150.0, 1.90, age = 5))
        val p = assertNotNull(plan(stations, 300.0))
        assertEquals(listOf(150.0), p.stops.map { it.at.km })
    }

    @Test
    fun buysOnlyWhatIsNeededWhenTheNextStopIsCheaper() {
        // Dear first station at 120, cheap one at 200: buy just enough to get there, fill up at 200.
        val stations = listOf(st(120.0, 2.10, off = 0.0), st(200.0, 1.60, off = 0.0))
        val p = assertNotNull(plan(stations, 390.0, range = 130.0))
        assertEquals(listOf(120.0, 200.0), p.stops.map { it.at.km })
        val first = p.stops[0]
        // 130 km of fuel at the start: 10 km left on arrival; it buys about 80 km worth (to reach km 200 with 0).
        assertTrue(first.litres * kmpl < 100.0, "bought ${first.litres * kmpl} km at the dear station")
    }

    @Test
    fun theDetourBurnsFuelThatIsBoughtToo() {
        val near = assertNotNull(plan(listOf(st(100.0, 1.80, off = 0.0)), 250.0))
        val far = assertNotNull(plan(listOf(st(100.0, 1.80, off = 1.5)), 250.0))
        assertTrue(far.costEur > near.costEur)
    }

    @Test
    fun suggestsOnlyWhenTheSavingIsAtLeastOneEuro() {
        // 400 km ride from a full tank (200 km). Baseline: the last station before the range runs out.
        val dear = st(190.0, 2.10)
        val cheap = st(120.0, 1.70)
        val s = assertNotNull(FuelPlanner.suggest(listOf(cheap, dear), 380.0, 0.0, safe, safe, kmpl))
        assertEquals(190.0, s.baselineFirst.km)
        assertTrue(s.savingEur >= FuelPlanner.MIN_SAVING_EUR)
        assertEquals(s.baseline.costEur - s.plan.costEur, s.savingEur, 1e-9)
        // Same prices within a cent: no suggestion.
        assertNull(FuelPlanner.suggest(listOf(st(120.0, 1.80), st(190.0, 1.81)), 380.0, 0.0, safe, safe, kmpl))
    }

    @Test
    fun theCheapestPlanNeverCostsMoreThanTheBaseline() {
        val stations = (1..25).map { st(it * 18.0, 1.6 + ((it * 7) % 11) * 0.03, off = (it % 4) * 0.3) }
        val p = assertNotNull(plan(stations, 460.0))
        val b = assertNotNull(FuelPlanner.baseline(stations, 460.0, 0.0, safe, safe, kmpl))
        assertTrue(p.costEur <= b.costEur + 0.02 * b.stops.size, "plan ${p.costEur} baseline ${b.costEur}")
    }

    @Test
    fun startingWithLessFuelStillNeedsAStopInReach() {
        // 60 km of fuel left, station at 50: reachable. Station at 90 is not.
        assertNotNull(plan(listOf(st(50.0, 1.8)), 200.0, range = 60.0))
        assertNull(plan(listOf(st(90.0, 1.8)), 200.0, range = 60.0))
    }

    @Test
    fun resumesFromTheRidersPosition() {
        // Navigation: 120 km ridden, 80 km of range left, the finish at 300.
        val stations = listOf(st(100.0, 1.5), st(160.0, 1.9), st(200.0, 1.7))
        val p = assertNotNull(plan(stations, 300.0, from = 120.0, range = 90.0))
        assertTrue(p.stops.all { it.at.km > 120.0 })
        assertEquals(listOf(200.0), p.stops.map { it.at.km })
    }

    @Test
    fun anEmptyOrBrokenSetupGivesNoPlan() {
        assertNull(FuelPlanner.plan(emptyList(), 100.0, 0.0, 10.0, 0.0, 20.0))
        assertNull(FuelPlanner.plan(emptyList(), 100.0, 0.0, 10.0, 200.0, 0.0))
    }
}

class CheapFuelTest {
    // A straight road along latitude 45, 0.01 degree of longitude is about 0.79 km.
    private val line = (0..400).map { LatLon(45.0, 9.0 + it * 0.01 * 1.26582) }
    private val total = FuelAlong.report(line, emptyList()).totalKm

    private fun osm(km: Double, off: Double = 0.0) =
        FuelStation(LatLon(45.0 + off / 111.0, 9.0 + km / (111.32 * kotlin.math.cos(45.0 * kotlin.math.PI / 180))), "Q8")

    private fun price(of: FuelStation, id: Int, p: Double, date: String = "2026-12-21") =
        StationPrice(id, of.point, p, date, "Q8")

    private fun ready(vararg ps: StationPrice) = StationPriceResult.Ready(ps.toList(), "2026-12-21")

    @Test
    fun pricesAreMatchedAndAPlanIsSuggestedWhenItPays() {
        // About 400 km. Safe range 12 L x 20 km/L x 0.85 = 204 km.
        val a = osm(120.0)
        val b = osm(190.0)
        val c = osm(300.0)
        val pricing = CheapFuel.of(
            line, total, listOf(a, b, c), ready(price(a, 1, 1.70), price(b, 2, 2.10), price(c, 3, 1.80)),
            today = "2026-12-22", fullRangeKm = 240.0, kmPerLitre = 20.0,
        )
        assertEquals(3, pricing.priced.size)
        assertEquals(1, pricing.cheapest!!.price.id)
        assertEquals((1.70 + 2.10 + 1.80) / 3, pricing.average!!, 1e-9)
        assertNotNull(pricing.suggestion)
        assertTrue(pricing.suggestion!!.savingEur >= FuelPlanner.MIN_SAVING_EUR)
        assertEquals(1, pricing.extractedAgeDays)
        assertTrue(!pricing.oldWarning)
    }

    @Test
    fun noBikeDataMeansPricesWithoutASuggestion() {
        val a = osm(120.0)
        val pricing = CheapFuel.of(line, total, listOf(a), ready(price(a, 1, 1.70)), "2026-12-22", fullRangeKm = null, kmPerLitre = null)
        assertEquals(1, pricing.priced.size)
        assertNull(pricing.suggestion)
    }

    @Test
    fun aStationFartherThanTheDetourLimitIsNotPriced() {
        val far = osm(120.0, off = 2.0)
        val pricing = CheapFuel.of(line, total, listOf(far), ready(price(far, 1, 1.70)), "2026-12-22", 240.0, 20.0)
        assertTrue(pricing.priced.isEmpty())
    }

    @Test
    fun oldTilesWarnAndVeryOldPricesAreDropped() {
        val a = osm(120.0)
        val old = CheapFuel.of(line, total, listOf(a), ready(price(a, 1, 1.70, "2026-12-17")), "2026-12-22", 240.0, 20.0)
        assertEquals(1, old.priced.size)
        assertEquals(PriceAge.WARN, old.priced.single().age)
        val stale = CheapFuel.of(line, total, listOf(a), ready(price(a, 1, 1.70, "2026-12-01")), "2026-12-22", 240.0, 20.0)
        assertTrue(stale.priced.isEmpty())
    }

    @Test
    fun theHintIsTheNextStopAheadAndCanBeDismissed() {
        val a = osm(100.0)
        val b = osm(190.0)
        val pricing = CheapFuel.of(line, total, listOf(a, b), ready(price(a, 1, 1.60), price(b, 2, 2.20)), "2026-12-22", 250.0, 20.0)
        val s = pricing.suggestion
        // From the start: the stop at 100 km is 100 km away, beyond the hint distance.
        assertNull(CheapFuel.hint(s, 0.0, emptySet(), reserveAlongKm = 200.0))
        val stop = assertNotNull(CheapFuel.hint(s, 60.0, emptySet(), reserveAlongKm = 0.0))
        assertEquals(1, stop.at.price.id)
        assertNull(CheapFuel.hint(s, 60.0, setOf(1), reserveAlongKm = 0.0))
        // Passed: no hint for a stop behind the rider.
        assertTrue(CheapFuel.hint(s, 101.0, emptySet(), reserveAlongKm = 0.0)?.at?.price?.id != 1)
    }

    @Test
    fun theSuggestionFromHereUsesTheRangeLeft() {
        val a = osm(100.0)
        val b = osm(190.0)
        val pricing = CheapFuel.of(line, total, listOf(a, b), ready(price(a, 1, 1.60), price(b, 2, 2.20)), "2026-12-22", 250.0, 20.0)
        // 120 km ridden, 80 km of range left: the stop at 190 is 70 km on, within reach.
        val s = CheapFuel.from(pricing, total, 120.0, 80.0, 250.0, 20.0)
        assertTrue(s == null || s.plan.stops.all { it.at.km > 120.0 })
        assertNull(CheapFuel.from(pricing, total, 120.0, 80.0, 0.0, 20.0))
    }
}
