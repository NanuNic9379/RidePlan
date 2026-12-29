package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MissingCoverageTest {
    private val italy = AreaFixtures.italy
    private val alps = AreaFixtures.alps
    private val published = listOf(italy, alps)

    private val milan = LatLon(45.46, 9.19)
    private val lugano = LatLon(46.00, 8.95)
    private val rome = LatLon(41.90, 12.50)
    private val bari = LatLon(41.12, 16.87)
    private val tirana = LatLon(41.33, 19.82)
    private val istanbul = LatLon(41.01, 28.98)
    private val ankara = LatLon(39.93, 32.86)
    private val limassol = LatLon(34.68, 33.04)
    private val thessaloniki = LatLon(40.64, 22.94)
    private val tyrrhenianSea = LatLon(40.0, 11.0)

    /** An area with only a box (lon min, lat min, lon max, lat max). */
    private fun box(id: String, vararg bbox: Double) = RoutingAreas.parse(
        """{"format": 1, "areas": [{"id": "$id", "release": "routing-$id", "bbox": [${bbox.joinToString()}]}]}""",
    ).first { it.id == id }

    @Test
    fun turkeyIsNamedWhenNoAreaHoldsIt() {
        val missing = assertNotNull(MissingCoverage.of(published, listOf(istanbul, ankara)))
        assertEquals(listOf("TR"), missing.countries)
        assertEquals(MissingCoverage.Kind.ONE_COUNTRY, missing.kind)
    }

    @Test
    fun bariToTiranaNamesAlbaniaWhileOnlyItalyIsPublished() {
        val missing = assertNotNull(MissingCoverage.of(published, listOf(bari, tirana)))
        assertEquals(listOf("AL"), missing.countries)
        assertEquals(false, missing.between)
    }

    @Test
    fun anAreaHoldingBothEndsLeavesNothingMissing() {
        // The Balkans area holds Apulia too, so the Bari - Durres ferry is in the same build.
        val balkans = box("balkans", 13.0, 34.5, 29.7, 46.9)
        assertNull(MissingCoverage.of(published + balkans, listOf(bari, tirana)))
    }

    @Test
    fun severalCountriesInRideOrder() {
        val missing = assertNotNull(MissingCoverage.of(published, listOf(rome, tirana, istanbul)))
        assertEquals(listOf("AL", "TR"), missing.countries)
        assertEquals(MissingCoverage.Kind.COUNTRIES, missing.kind)
    }

    @Test
    fun theLandBetweenCoveredStopsIsNamed() {
        // Origin and destination covered, by areas that do not meet: Albania lies between.
        val greece = box("gr", 21.5, 36.0, 27.0, 42.0)
        val missing = assertNotNull(MissingCoverage.of(listOf(italy, greece), listOf(rome, thessaloniki)))
        assertTrue(missing.between)
        assertEquals("AL", missing.countries.first())
        assertEquals(MissingCoverage.Kind.BETWEEN, missing.kind)
    }

    @Test
    fun anOceanBetweenCoveredStopsIsNoMissingData() {
        val america = box("us", -80.0, 39.0, -66.0, 48.0)
        val iberia = box("iberia", -10.0, 35.0, 5.0, 44.0)
        val missing = assertNotNull(MissingCoverage.of(listOf(iberia, america), listOf(LatLon(38.72, -9.14), LatLon(40.71, -74.0))))
        assertTrue(missing.countries.isEmpty())
        assertEquals(MissingCoverage.Kind.NO_WAY, missing.kind)
    }

    @Test
    fun landWithNoNameBetweenCoveredStopsIsNotNoWay() {
        // Kansas is land with no data here, and no country outline of the app says its name.
        val east = box("east", -80.0, 39.0, -66.0, 48.0)
        val west = box("west", -125.0, 32.0, -115.0, 48.0)
        assertNull(MissingCoverage.of(listOf(west, east), listOf(LatLon(34.05, -118.24), LatLon(40.71, -74.0))))
    }

    @Test
    fun areasThatJoinMissNothing() {
        assertNull(MissingCoverage.of(published, listOf(milan, lugano)))
        assertNull(MissingCoverage.of(published, listOf(milan, rome)))
    }

    @Test
    fun aStopAtSeaKeepsTheStopMessage() {
        // No country to name: the stops themselves are named instead (RouteState.NotCovered.outside).
        assertNull(MissingCoverage.of(published, listOf(rome, tyrrhenianSea)))
    }

    @Test
    fun nothingKnownNothingNamed() {
        assertNull(MissingCoverage.of(emptyList(), listOf(istanbul)))
        assertNull(MissingCoverage.of(published, emptyList()))
    }

    @Test
    fun theFallbackItalyAlsoNamesTheMissingCountry() {
        // Before the index is read: only Italy, by country.
        val missing = assertNotNull(MissingCoverage.of(RoutingAreas.FALLBACK, listOf(bari, tirana)))
        assertEquals(listOf("AL"), missing.countries)
    }

    @Test
    fun namedOnlyCountriesStayOutOfTheRules() {
        assertEquals("TR", Countries.named(ankara))
        assertEquals("CY", Countries.named(limassol))
        assertEquals("AL", Countries.named(tirana))
        // Turkey has no rules: it is never a crossed country for the warnings.
        assertNull(Countries.at(ankara))
        assertTrue("TR" !in Countries.known && "TR" in Countries.nameable)
    }
}
