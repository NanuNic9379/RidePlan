package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The station the widget's button leads to (#878). */
class FuelNearbyTest {
    private val here = LatLon(45.0, 9.0)

    /** About 1.1 km north per 0.01 degree of latitude. */
    private fun station(km: Double) = FuelStation(LatLon(45.0 + km / 111.2, 9.0), name = "S$km")

    private fun price(km: Double, perLitre: Double, date: String = "2026-12-22", id: Int = (km * 10).toInt()) =
        StationPrice(id, LatLon(45.0 + km / 111.2, 9.0), perLitre, date, "")

    private fun candidate(km: Double, price: Double?, age: Int? = if (price == null) null else 0) =
        FuelNearby.Candidate(station(km), km, price?.let { price(km, it) }, age)

    @Test
    fun theRadiusIsFifteenKmOr80PercentOfTheRangeLeftNeverUnderFive() {
        assertEquals(15.0, FuelNearby.radiusKm(null), 1e-9)
        assertEquals(15.0, FuelNearby.radiusKm(200.0), 1e-9)
        assertEquals(8.0, FuelNearby.radiusKm(10.0), 1e-9)
        assertEquals(5.0, FuelNearby.radiusKm(2.0), 1e-9)
        assertEquals(5.0, FuelNearby.radiusKm(0.0), 1e-9)
    }

    @Test
    fun aroundKeepsTheStationsInTheRadiusNearestFirstWithTheirPrices() {
        val list = listOf(station(9.0), station(3.0), station(30.0))
        val found = FuelNearby.around(here, 15.0, list, listOf(price(9.0, 1.80)), "2026-12-23")
        assertEquals(listOf(3.0, 9.0), found.map { kotlin.math.round(it.km) })
        assertNull(found[0].price)
        assertEquals(1.80, found[1].price!!.perLitre, 1e-9)
        assertEquals(1, found[1].ageDays)
    }

    @Test
    fun theCheapestStationWithAFreshPriceWins() {
        val choice = assertNotNull(FuelNearby.choose(listOf(candidate(2.0, 1.90), candidate(6.0, 1.80), candidate(9.0, 1.85))))
        assertTrue(choice.pricesKnown)
        assertEquals(6.0, choice.candidate.km, 1e-9)
    }

    @Test
    fun aCloserStationWinsWhenTheSavingIsUnderTwoCents() {
        // 1.839 vs 1.859: 2.0 cents exactly is a saving worth the detour; 1.5 cents is not (the cents FuelPlanner ignores).
        val worth = assertNotNull(FuelNearby.choose(listOf(candidate(2.0, 1.859), candidate(8.0, 1.839))))
        assertEquals(8.0, worth.candidate.km, 1e-9)
        val notWorth = assertNotNull(FuelNearby.choose(listOf(candidate(2.0, 1.854), candidate(8.0, 1.839))))
        assertEquals(2.0, notWorth.candidate.km, 1e-9)
    }

    @Test
    fun theCloserStationMustItselfBeWithinTwoCentsOfTheCheapest() {
        val choice = assertNotNull(FuelNearby.choose(listOf(candidate(2.0, 1.90), candidate(5.0, 1.85), candidate(9.0, 1.84))))
        assertEquals(5.0, choice.candidate.km, 1e-9)
    }

    @Test
    fun aPriceIsUsedUnderTheSameAgeRuleAsTheCheapFuelPlanner() {
        // Under 15 days counts (a price from 4 days ago is "check at the pump", not dropped); older is not used.
        val warn = assertNotNull(FuelNearby.choose(listOf(candidate(2.0, 1.90, age = 0), candidate(6.0, 1.50, age = 5))))
        assertEquals(6.0, warn.candidate.km, 1e-9)
        val stale = assertNotNull(FuelNearby.choose(listOf(candidate(2.0, 1.90, age = 0), candidate(6.0, 1.50, age = StationPrices.STALE_DAYS + 1))))
        assertEquals(2.0, stale.candidate.km, 1e-9)
        assertTrue(stale.pricesKnown)
    }

    @Test
    fun withoutAnyUsablePriceTheNearestStationIsChosenAndTheChoiceSaysSo() {
        val none = assertNotNull(FuelNearby.choose(listOf(candidate(7.0, null), candidate(3.0, null))))
        assertFalse(none.pricesKnown)
        assertEquals(3.0, none.candidate.km, 1e-9)
        val tooOld = assertNotNull(FuelNearby.choose(listOf(candidate(7.0, 1.7, age = 20), candidate(3.0, null))))
        assertFalse(tooOld.pricesKnown)
        assertEquals(3.0, tooOld.candidate.km, 1e-9)
    }

    @Test
    fun noStationMeansNoChoice() {
        assertNull(FuelNearby.choose(emptyList()))
        assertNull(FuelNearby.choose(FuelNearby.around(here, 5.0, listOf(station(40.0)), emptyList(), "2026-12-23")))
    }
}
