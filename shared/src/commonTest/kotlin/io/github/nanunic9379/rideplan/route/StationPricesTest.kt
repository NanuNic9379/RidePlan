package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StationPricesTest {
    private val index = """{"schema":1,"country":"IT","extracted":"2026-12-21","generated":"2026-12-22","tileDeg":1,
        "tiles":{"43_10":2,"45_9":1},"sources":{},"attribution":"x"}"""

    private fun tile(rows: String = "[1,31000,52000,1789,0,0],[2,31000,52010,1899,2,1]", extra: String = "") =
        """{"schema":1,"country":"IT","tile":"43_10","extracted":"2026-12-21","fuel":"petrol","self":true,
        "brands":["Q8","Agip Eni"],"stations":[$rows],"source":"mimit"$extra}"""

    @Test
    fun readsTheIndex() {
        val i = assertNotNull(StationPrices.parseIndex(index))
        assertEquals("2026-12-21", i.extracted)
        assertEquals(mapOf("43_10" to 2, "45_9" to 1), i.tiles)
    }

    @Test
    fun refusesAnIndexThatIsNotOurs() {
        assertNull(StationPrices.parseIndex("not json"))
        assertNull(StationPrices.parseIndex(index.replace("\"schema\":1", "\"schema\":2")))
        assertNull(StationPrices.parseIndex(index.replace("\"IT\"", "\"FR\"")))
        assertNull(StationPrices.parseIndex(index.replace("2026-12-21", "2026-13-40")))
        assertNull(StationPrices.parseIndex(index.replace("\"tileDeg\":1", "\"tileDeg\":2")))
        assertNull(StationPrices.parseIndex(index.replace("\"43_10\":2,\"45_9\":1", "\"x\":2")))
    }

    @Test
    fun readsATileInDegreesAndDates() {
        val list = assertNotNull(StationPrices.parseTile(tile(), "43_10", "2026-12-21"))
        assertEquals(2, list.size)
        val a = list[0]
        assertEquals(1, a.id)
        assertEquals(43.31, a.point.lat, 1e-9)
        assertEquals(10.52, a.point.lon, 1e-9)
        assertEquals(1.789, a.perLitre, 1e-9)
        assertEquals("2026-12-21", a.date)
        assertEquals("Q8", a.brand)
        // A price reported two days before the extraction: 19 Dec.
        assertEquals("2026-12-19", list[1].date)
        assertEquals("Agip Eni", list[1].brand)
    }

    @Test
    fun dropsBadRowsAndKeepsTheRest() {
        val rows = "[1,31000,52000,1789,0,0],[1,31000,52000,1800,0,0],[3,31000,52000,99999,0,0]," +
            "[4,31000,52000,1789,15,0],[5,31000,52000,1789,0,9],[6,200000,52000,1789,0,0],[7,1,2,3],[0,1,2,1700,0,0]," +
            "[8,31000,52000,\"1789\",0,0],[9,31000,52000,1700,0,1]"
        val list = assertNotNull(StationPrices.parseTile(tile(rows), "43_10"))
        assertEquals(listOf(1, 9), list.map { it.id })
    }

    private val frIndex = """{"schema":1,"country":"FR","extracted":"2026-12-22","generated":"2026-12-22","tileDeg":1,
        "tiles":{"48_3":2,"44_-1":1},"sources":{},"attribution":"x"}"""

    private val frTile = """{"schema":1,"country":"FR","tile":"44_-1","extracted":"2026-12-22","fuel":"petrol","self":true,
        "brands":[""],"stations":[[2310001,97600,28000,1936,0,0],[10100002,50900,73200,1832,3,0]],"source":"prix-carburants"}"""

    @Test
    fun readsAFrenchIndexAndTileWithNegativeLongitude() {
        assertNull(StationPrices.parseIndex(frIndex))
        val i = assertNotNull(StationPrices.parseIndex(frIndex, "FR"))
        assertEquals("FR", i.country)
        assertEquals(mapOf("48_3" to 2, "44_-1" to 1), i.tiles)
        // Bordeaux area: west of Greenwich, the offset is from the south-west corner of tile 44_-1.
        assertEquals(listOf("44_-1"), StationPrices.tilesAlong(i, listOf(LatLon(44.84, -0.58), LatLon(44.85, -0.57))))
        assertNull(StationPrices.parseTile(frTile, "44_-1"))
        val list = assertNotNull(StationPrices.parseTile(frTile, "44_-1", country = "FR"))
        assertEquals(2, list.size)
        // Ids are negated so that they never meet an Italian id in the same ride; the brand is unknown.
        assertEquals(listOf(-2310001, -10100002), list.map { it.id })
        assertEquals("", list[0].brand)
        assertEquals("FR", list[0].country)
        assertEquals(44.976, list[0].point.lat, 1e-9)
        assertEquals(-0.72, list[0].point.lon, 1e-9)
        assertEquals("2026-12-19", list[1].date)
        assertEquals("data.gouv.fr, prix des carburants (Licence Ouverte 2.0)", StationPrices.sourceNames(listOf("FR")))
        assertEquals("MIMIT (IODL 2.0), data.gouv.fr, prix des carburants (Licence Ouverte 2.0)", StationPrices.sourceNames(setOf("FR", "IT")))
    }

    @Test
    fun spanishTilesGetTheirOwnIdsAndCredit() {
        val tile = """{"schema":1,"country":"ES","tile":"41_2","extracted":"2026-12-24","fuel":"petrol","self":true,"brands":["Bp Oil"],"stations":[[100,38000,17000,1579,0,0]]}"""
        val list = assertNotNull(StationPrices.parseTile(tile, "41_2", country = "ES"))
        assertEquals(listOf(-1_000_000_100), list.map { it.id })
        assertEquals("ES", list[0].country)
        assertEquals("MITECO, Geoportal de gasolineras (reutilizacion de informacion publica)", StationPrices.sourceNames(listOf("ES")))
    }

    @Test
    fun portugueseTilesGetTheirOwnIdsAndCredit() {
        val tile = """{"schema":1,"country":"PT","tile":"41_-9","extracted":"2026-12-25","fuel":"petrol","self":true,"brands":["Leclerc"],"stations":[[93389,26460,70740,1638,1,0]]}"""
        val list = assertNotNull(StationPrices.parseTile(tile, "41_-9", country = "PT"))
        assertEquals(listOf(-2_000_093_389), list.map { it.id })
        assertEquals("PT", list[0].country)
        assertEquals("DGEG, Precos dos Combustiveis", StationPrices.sourceNames(listOf("PT")))
    }

    @Test
    fun anUnknownBrandNeverAgreesAndHasNoName() {
        assertTrue(!StationMatching.brandAgrees(FuelStation(LatLon(0.0, 0.0), "Esso"), ""))
        val m = StationMatching.match(listOf(osm(45.0, 9.0)), listOf(StationPrice(-1, LatLon(45.0, 9.0), 1.8, "2026-12-21", "", "FR")), "2026-12-22")
        assertEquals(1, m.size)
    }

    @Test
    fun refusesATileThatIsNotWhatWasAskedFor() {
        assertNull(StationPrices.parseTile(tile(), "44_10"))
        assertNull(StationPrices.parseTile(tile(), "43_10", "2026-12-20"))
        assertNull(StationPrices.parseTile(tile().replace("\"schema\":1", "\"schema\":2"), "43_10"))
        assertNull(StationPrices.parseTile(tile().replace("\"self\":true", "\"self\":false"), "43_10"))
        assertNull(StationPrices.parseTile(tile(rows = ""), "43_10"))
        assertNull(StationPrices.parseTile("{", "43_10"))
        assertNull(StationPrices.parseTile(tile(), "../x"))
    }

    @Test
    fun tilesAlongARideAreTheOnesItCrosses() {
        val i = StationPriceIndex("2026-12-21", mapOf("43_10" to 5, "44_10" to 5, "44_11" to 5, "45_9" to 5, "40_10" to 5))
        // Livorno (43.55, 10.31) to Bologna-ish (44.5, 11.3).
        val line = listOf(LatLon(43.55, 10.31), LatLon(44.0, 10.8), LatLon(44.5, 11.3))
        assertEquals(listOf("43_10", "44_10", "44_11"), StationPrices.tilesAlong(i, line))
        // A ride outside every tile needs none.
        assertTrue(StationPrices.tilesAlong(i, listOf(LatLon(48.0, 2.0), LatLon(48.5, 2.5))).isEmpty())
        // Near a tile edge the neighbour is included (a station 1 km away may be in it).
        assertEquals(listOf("43_10", "44_10"), StationPrices.tilesAlong(i, listOf(LatLon(43.995, 10.5), LatLon(43.996, 10.5))))
    }

    @Test
    fun priceAgeIsNormalThenWarningThenStale() {
        assertEquals(0, StationPrices.ageDays("2026-12-21", "2026-12-21"))
        assertEquals(9, StationPrices.ageDays("2026-12-13", "2026-12-22"))
        assertEquals(0, StationPrices.ageDays("2026-12-23", "2026-12-22"))
        assertNull(StationPrices.ageDays("bad", "2026-12-22"))
        assertEquals(PriceAge.FRESH, StationPrices.age(3))
        assertEquals(PriceAge.WARN, StationPrices.age(4))
        assertEquals(PriceAge.WARN, StationPrices.age(14))
        assertEquals(PriceAge.STALE, StationPrices.age(15))
    }

    @Test
    fun dayArithmeticRoundTrips() {
        for (d in listOf("2026-12-21", "2027-01-01", "2028-02-29", "2026-03-01", "2100-02-28")) {
            assertEquals(d, IsoDay.format(IsoDay.parse(d)!!))
        }
        assertEquals("2026-12-31", IsoDay.format(IsoDay.parse("2027-01-02")!! - 2))
        assertEquals("2026-12-22", IsoDay.ofMillis(IsoDay.parse("2026-12-22")!! * 86_400_000L + 3_600_000L))
        assertNull(IsoDay.parse("2026-02-30"))
    }

    // --- matching ---

    private fun osm(lat: Double, lon: Double, brand: String? = null, name: String? = null, km: Double = 10.0) =
        StationOnRide(FuelStation(LatLon(lat, lon), brand, name), km, 0.1)

    private fun priced(id: Int, lat: Double, lon: Double, price: Double = 1.8, brand: String = "Q8", date: String = "2026-12-21") =
        StationPrice(id, LatLon(lat, lon), price, date, brand)

    private val today = "2026-12-22"

    @Test
    fun matchesTheNearestPricedStationWithin150Metres() {
        // 0.001 degrees of latitude are about 111 m.
        val m = StationMatching.match(listOf(osm(45.0, 9.0)), listOf(priced(1, 45.001, 9.0), priced(2, 45.0005, 9.0)), today)
        assertEquals(listOf(2), m.map { it.price.id })
        assertEquals(1, m.first().ageDays)
    }

    @Test
    fun noMatchBeyond150MetresAndNeverInvented() {
        assertTrue(StationMatching.match(listOf(osm(45.0, 9.0)), listOf(priced(1, 45.002, 9.0)), today).isEmpty())
        assertTrue(StationMatching.match(emptyList(), listOf(priced(1, 45.0, 9.0)), today).isEmpty())
        assertTrue(StationMatching.match(listOf(osm(45.0, 9.0)), emptyList(), today).isEmpty())
    }

    @Test
    fun theBrandBreaksATieBetweenCloseStations() {
        // Two priced stations about 90 m and 60 m away: the nearest is another brand.
        val near = priced(1, 45.00054, 9.0, brand = "Eni")
        val farther = priced(2, 45.0008, 9.0, brand = "Q8")
        val q8 = osm(45.0, 9.0, brand = "Q8", name = "Q8 Cecina")
        assertEquals(listOf(2), StationMatching.match(listOf(q8), listOf(near, farther), today).map { it.price.id })
        // Without a brand on the OSM side the nearest wins.
        assertEquals(listOf(1), StationMatching.match(listOf(osm(45.0, 9.0)), listOf(near, farther), today).map { it.price.id })
        // The brand only decides within 50 m: a matching station 100 m further loses.
        val far = priced(3, 45.0014, 9.0, brand = "Q8")
        assertEquals(listOf(1), StationMatching.match(listOf(q8), listOf(near, far), today).map { it.price.id })
    }

    @Test
    fun aPricedStationIsUsedOnceByTheClosest() {
        val a = osm(45.0, 9.0, km = 10.0)
        val b = osm(45.0007, 9.0, km = 11.0)
        val only = priced(1, 45.0001, 9.0)
        val m = StationMatching.match(listOf(a, b), listOf(only), today)
        assertEquals(1, m.size)
        assertEquals(a, m.first().station)
        // With a second priced station the other OSM station gets it.
        val two = StationMatching.match(listOf(a, b), listOf(only, priced(2, 45.0008, 9.0)), today)
        assertEquals(listOf(1, 2), two.map { it.price.id })
    }

    @Test
    fun stalePricesAreLeftOut() {
        val old = priced(1, 45.0, 9.0, date = "2026-12-01")
        assertTrue(StationMatching.match(listOf(osm(45.0, 9.0)), listOf(old), today).isEmpty())
        val warn = priced(1, 45.0, 9.0, date = "2026-12-13")
        val m = StationMatching.match(listOf(osm(45.0, 9.0)), listOf(warn), today)
        assertEquals(PriceAge.WARN, m.single().age)
    }

    @Test
    fun brandAgreementIgnoresCaseAndPunctuation() {
        assertTrue(StationMatching.brandAgrees(FuelStation(LatLon(0.0, 0.0), "Eni"), "Agip Eni"))
        assertTrue(StationMatching.brandAgrees(FuelStation(LatLon(0.0, 0.0), null, "IP Matic"), "IP"))
        assertTrue(!StationMatching.brandAgrees(FuelStation(LatLon(0.0, 0.0), "Esso"), "Q8"))
        assertTrue(!StationMatching.brandAgrees(FuelStation(LatLon(0.0, 0.0)), "Q8"))
        assertTrue(!StationMatching.brandAgrees(FuelStation(LatLon(0.0, 0.0), "Esso"), ""))
    }
}
