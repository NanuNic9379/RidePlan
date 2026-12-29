package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Long rides across the catalogue the app really downloads: a copy of the published areas.json
 * (routing-index-data branch, #653, 2026-12-24), with only a start and an end so that every area
 * change is a hidden junction. Bari - Paris / Madrid / Lisbon / Tromso were computed as "no data".
 */
class CrossAreaLongRidesTest {
    private val index = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .map { File(it, "shared/src/androidHostTest/fixtures/published-areas-2026-12-24.json") }
        .first { it.isFile }
    private val areas = RoutingAreas.parse(index.readText())
    private val byId = areas.associateBy { it.id }

    private val bari = LatLon(41.117, 16.871)
    private val paris = LatLon(48.857, 2.352)
    private val madrid = LatLon(40.417, -3.704)
    private val lisbon = LatLon(38.722, -9.139)
    private val tromso = LatLon(69.649, 18.956)

    private fun legs(to: LatLon): List<AreaLeg> {
        val ride = listOf(bari, to)
        val legs = assertNotNull(CrossArea.split(areas, ride), "no way across")
        assertEquals(0, legs.first().first)
        assertEquals(ride.lastIndex, legs.last().last)
        for ((a, b) in legs.zipWithNext()) {
            val j = assertNotNull(a.after)
            assertEquals(j, b.before)
            assertTrue(CrossArea.depth(byId.getValue(a.area), byId.getValue(b.area), j) >= CrossArea.DEEP_KM, "$a then $b")
        }
        for (leg in legs) assertTrue(leg.points(ride).all(byId.getValue(leg.area)::covers), "$leg leaves its area")
        return legs
    }

    @Test
    fun theIndexHasEveryAreaOfTheseRides() {
        for (id in listOf("it", "france-north", "france-south", "iberia", "austria-hungary", "germany-south", "germany-nw", "nordics", "norway")) {
            assertTrue(id in byId, id)
        }
    }

    @Test
    fun bariToParisThroughSouthernFrance() {
        assertEquals(listOf("it", "france-south", "france-north"), legs(paris).map { it.area })
    }

    @Test
    fun bariToMadridAndLisbonCrossItalyFranceAndIberia() {
        // The straight line is at sea: Italy meets France only in the Alps, far from it.
        assertEquals(listOf("it", "france-south", "iberia"), legs(madrid).map { it.area })
        assertEquals(listOf("it", "france-south", "iberia"), legs(lisbon).map { it.area })
    }

    @Test
    fun bariToTromsoCrossesSixAreas() {
        val ids = legs(tromso).map { it.area }
        assertEquals("it", ids.first())
        assertEquals("norway", ids.last())
        assertTrue(ids.size <= CrossArea.MAX_BETWEEN + 2, "$ids")
    }

    @Test
    fun theAreasToReadForTheRideIncludeTheOnesInBetween() {
        // The app reads the published list of a few areas near the stops only: with those the ride cannot be split.
        val ride = listOf(bari, madrid)
        val near = RoutingAreas.candidates(areas, ride).take(4)
        assertEquals(null, CrossArea.split(near, ride))
        val toRead = RoutingAreas.toRead(areas, ride, 4)
        assertTrue(listOf("it", "france-south", "iberia").all { id -> toRead.any { it.id == id } }, "$toRead")
        assertNotNull(CrossArea.split(toRead, ride))
    }

    private fun split(from: LatLon, to: LatLon): List<AreaLeg> = assertNotNull(CrossArea.split(areas, listOf(from, to)), "no way across")

    private val nenana = LatLon(64.56, -149.09)
    private val oaxaca = LatLon(17.07, -96.72)
    private val barletta = LatLon(41.32, 16.28)

    @Test
    fun alaskaToMexicoLeavesOnTheOnlyRoad() {
        // It met Canada in the Pacific: no country outside Europe had an outline (#1049).
        for (ride in listOf(split(nenana, oaxaca), split(oaxaca, nenana).asReversed())) {
            // On from there by California or by the inland states.
            assertEquals(listOf("us-alaska-hawaii", "ca-west", "us-pnw", "mexico"), ride.map { it.area }.filter { it != "us-southwest" && it != "us-california" })
            val gate = assertNotNull(ride.first().after ?: ride.first().before)
            assertTrue(distanceKm(gate, LatLon(62.965, -141.638)) < 1, "$gate")
        }
    }

    @Test
    fun hawaiiHasNoWayToTheMainland() {
        // One area with Alaska, 3,800 km apart: no ferry, and not the road out of Alaska.
        for (to in listOf(LatLon(40.71, -74.0), LatLon(47.61, -122.33), LatLon(60.72, -135.06))) {
            assertNull(CrossArea.split(areas, listOf(LatLon(21.31, -157.86), to)), "$to")
            assertNull(CrossArea.split(areas, listOf(to, LatLon(21.31, -157.86))), "$to")
        }
    }

    @Test
    fun theTownsOfThePanhandleAreNotSentBackThroughAlaska() {
        val haines = LatLon(59.24, -135.45)
        val gate = LatLon(62.965, -141.638)
        for (to in listOf(LatLon(47.61, -122.33), LatLon(25.76, -80.19))) {
            for (leg in split(haines, to) + split(to, haines)) leg.after?.let { assertTrue(distanceKm(it, gate) > 200, "$to: $it") }
        }
        // The others leave on the highway, also for places not far from the panhandle.
        for (to in listOf(LatLon(60.72, -135.06), LatLon(54.78, -127.17))) assertTrue(distanceKm(split(LatLon(61.22, -149.9), to).first().after!!, gate) < 1, "$to")
    }

    @Test
    fun aLongWayRoundIsOnlyForTheStretchThatNeedsIt() {
        val alone = split(paris, bari)
        val both = assertNotNull(CrossArea.split(areas, listOf(paris, bari, LatLon(39.9, 32.8))))
        assertEquals(alone.map { it.area to it.after }.dropLast(1), both.map { it.area to it.after }.take(alone.size - 1))
        assertEquals("tr", both.last().area)
    }

    @Test
    fun aMissingAreaIsNoReasonForALongWayRound() {
        val ride = listOf(barletta, LatLon(39.9, 32.8))
        // With every area it needs the long way round: with a part of them it is good too.
        val way = CrossArea.split(areas, ride)!!.map { it.area }.toSet()
        assertNotNull(CrossArea.splitPart(areas.filter { it.id in way }, ride, emptySet(), areas))
        // New York - Mexico needs none: without the area of Texas another is missing, not a road.
        val south = listOf(LatLon(40.71, -74.0), oaxaca)
        val part = areas.filter { it.id != "us-south-central" }
        assertNotNull(CrossArea.split(part, south))
        assertNull(CrossArea.splitPart(part, south, emptySet(), areas))
        assertEquals(CrossArea.split(areas, south), CrossArea.splitPart(areas, south, emptySet(), areas))
        assertTrue(RoutingAreas.toRead(areas, south, 0, unavailable = setOf("us-south-central")).isEmpty())
    }

    @Test
    fun outsideEuropeTheAreaChangesOnLand() {
        val rides = listOf(
            nenana to oaxaca, LatLon(40.71, -74.0) to LatLon(34.05, -118.24), LatLon(34.05, -118.24) to LatLon(8.98, -79.52),
            LatLon(30.04, 31.24) to LatLon(-33.92, 18.42), LatLon(10.4, -75.51) to LatLon(-54.8, -68.3), LatLon(-31.95, 115.86) to LatLon(-33.87, 151.2),
            LatLon(1.35, 103.82) to LatLon(39.9, 116.4),
        )
        for ((a, b) in rides) for (leg in split(a, b)) leg.after?.let { assertTrue(CrossArea.onLand(it), "$a - $b: $it is at sea") }
        assertTrue(!CrossArea.onLand(LatLon(54.3, -137.7)) && CrossArea.onLand(LatLon(39.0, -100.0)) && CrossArea.onLand(LatLon(-25.0, 135.0)))
    }

    @Test
    fun newYorkToLosAngelesStaysInTheUnitedStates() {
        // One area less through Canada, and 700 km more.
        assertTrue(split(LatLon(40.71, -74.0), LatLon(34.05, -118.24)).all { it.area.startsWith("us-") })
    }

    @Test
    fun italyToTurkeyAndIndiaAreFound() {
        // The Balkans area holds Apulia on a piece of its own, for the ferry; round the Adriatic it is far off the line.
        assertEquals("tr", split(barletta, LatLon(39.9, 32.8)).last().area)
        assertEquals("in-north", split(barletta, LatLon(28.61, 77.21)).last().area)
    }

    @Test
    fun anAreaOnBothSidesOfTheAntimeridianIsNotNearEverywhere() {
        val ak = byId.getValue("us-alaska-hawaii")
        assertTrue(ak.bbox[2] - ak.bbox[0] > 300, "the box of the area spans the world")
        assertTrue(!ak.inBox(bari) && !ak.inBox(lisbon) && !ak.inBox(madrid))
        assertTrue("us-alaska-hawaii" !in RoutingAreas.candidates(areas, listOf(bari, lisbon)).map { it.id })
        // Its own places still find it: Anchorage, Honolulu.
        for (p in listOf(LatLon(61.22, -149.9), LatLon(21.31, -157.86))) {
            assertTrue(ak.covers(p), "$p")
            assertEquals("us-alaska-hawaii", RoutingAreas.candidates(areas, listOf(p)).first().id)
        }
    }

    @Test
    fun aRideWithNoWayAcrossAnswersFast() {
        // Malta and Iceland have no area that meets the ones around them; New York is more areas away than a ride may cross.
        val valletta = LatLon(35.899, 14.514)
        val reykjavik = LatLon(64.147, -21.942)
        val newYork = LatLon(40.713, -74.006)
        for (to in listOf(valletta, reykjavik, newYork)) {
            val ride = listOf(bari, to)
            val start = System.nanoTime()
            // No chain of areas leads there (within the limit): the answer comes before any junction is searched.
            val from = areas.first { it.covers(bari) }
            val dest = areas.first { it.covers(to) }
            assertTrue(!CrossArea.connected(areas, from, dest), "$to is within reach of the start")
            assertNull(CrossArea.split(areas, ride), "$to")
            MissingCoverage.of(areas, ride)
            RoutingAreas.toRead(areas, ride, 4)
            val ms = (System.nanoTime() - start) / 1_000_000
            assertTrue(ms < 1000, "$to took $ms ms")
        }
    }

    @Test
    fun boiseToTorontoCrossesTheThinBandBetweenTheWestAndTheCentre() {
        // ca-central and us-pnw overlap in a band about 15 km wide: a coarse grid over the boxes misses it.
        val boise = LatLon(43.615, -116.202)
        val toronto = LatLon(43.653, -79.383)
        val ride = listOf(boise, toronto)
        val legs = assertNotNull(CrossArea.split(areas, ride), "no way across")
        assertEquals(0, legs.first().first)
        assertEquals(1, legs.last().last)
        for (leg in legs) assertTrue(leg.points(ride).all(byId.getValue(leg.area)::covers), "$leg leaves its area")
    }

    @Test
    fun aLongRideWithManyStopsAnswersFastAndAgainFaster() {
        // Bari - Paris - Madrid - Lisbon - Tromso is not a real ride; every pair of stops is a separate crossing.
        val stops = listOf(bari, paris, madrid, lisbon, paris, tromso, bari, madrid)
        val start = System.nanoTime()
        val legs = assertNotNull(CrossArea.split(areas, stops), "no way across")
        val first = (System.nanoTime() - start) / 1_000_000
        assertEquals(0, legs.first().first)
        assertEquals(stops.lastIndex, legs.last().last)
        assertTrue(legs.map { it.area }.distinct().size >= 5)
        assertTrue(first < 20_000, "took $first ms")
        // The download plan, the message and the list of areas to read split it again with other lists.
        val again = System.nanoTime()
        CrossArea.split(areas.filter { it.id != "benelux" }, stops)
        RoutingAreas.toRead(areas, stops, 4)
        val second = (System.nanoTime() - again) / 1_000_000
        assertTrue(second < 20_000, "took $second ms")
        println("many-stops split: $first ms, then $second ms")
    }

    @Test
    fun aRideCutByTheAntimeridianIsOnePiece() {
        val ru = byId.getValue("ru-pacific-north")
        // Two sides of lon 180 in Chukotka: both rings of the area are one piece.
        val west = LatLon(66.0, 175.0)
        val east = LatLon(66.0, -175.0)
        assertTrue(ru.covers(west) && ru.covers(east), "Chukotka is in the area")
        assertEquals(ru.ringOf(west), ru.ringOf(east))
    }

    @Test
    fun anAreaMissingFromTheIndexIsGoneRound() {
        // With no published build of france-south the way to Madrid goes round it, if there is one: asking again without it.
        val ride = listOf(bari, madrid)
        val way = RoutingAreas.toRead(areas, ride, 0).map { it.id }
        assertTrue("france-south" in way, "$way")
        val without = RoutingAreas.toRead(areas, ride, 0, setOf("france-south")).map { it.id }
        assertTrue("france-south" !in without, "$without")
    }

    @Test
    fun bariToStockholmHasEveryJunctionOnLand() {
        // #959: eastern Germany and the Nordics overlap in the Baltic and Italy and the Alps in the Adriatic;
        // an outline holds the sea next to the coast. No junction may be at sea, nor close to the coast.
        val stockholm = LatLon(59.329, 18.069)
        val legs = legs(stockholm)
        val junctions = legs.mapNotNull { it.after }
        assertTrue(junctions.isNotEmpty())
        for (j in junctions) assertTrue(CrossArea.onLand(j, CrossArea.LAND_FAR_KM), "junction $j (${Countries.named(j)}) is at sea or on the coast")
        // The way round the Baltic: through Denmark (the north-west of Germany), not over the water from the east.
        assertTrue(legs.map { it.area }.last() == "nordics", "${legs.map { it.area }}")
    }

    @Test
    fun twoAreasThatMeetOnlyOverTheSeaAreNoWayAcross() {
        val germanyEast = byId.getValue("germany-east")
        val nordics = byId.getValue("nordics")
        val landPlaces = CrossArea.deepPlaces(germanyEast, nordics, landKm = CrossArea.LAND_MARGIN_KM)
        val allPlaces = CrossArea.deepPlaces(germanyEast, nordics)
        assertTrue(allPlaces.isNotEmpty(), "the outlines overlap")
        assertTrue(landPlaces.all { CrossArea.onLand(it.at) })
        for (p in allPlaces.filter { !CrossArea.onLand(it.at) }) assertTrue(p !in landPlaces)
    }

    private fun lineKm(ride: List<LatLon>, legs: List<AreaLeg>) =
        legs.sumOf { leg -> leg.points(ride).zipWithNext().sumOf { (p, q) -> distanceKm(p, q) } }

    @Test
    fun amongAsManyAreasTheShortestWayWins() {
        // #1024: Udine - Bamberg went through Switzerland and Rome - Warsaw through Ukraine, 160 and 340 km more than the straight line.
        val udine = LatLon(46.06, 13.24)
        val bamberg = LatLon(49.89, 10.89)
        val berlin = LatLon(52.52, 13.40)
        val rome = LatLon(41.9, 12.5)
        val warsaw = LatLon(52.23, 21.01)
        for (ride in listOf(listOf(udine, bamberg), listOf(udine, berlin), listOf(rome, warsaw), listOf(bari, bamberg))) {
            val legs = assertNotNull(CrossArea.split(areas, ride))
            assertTrue(lineKm(ride, legs) < distanceKm(ride[0], ride[1]) * 1.05, "${legs.map { it.area }}")
        }
    }

    /** An area whose cells cover it all, on the phone ([installed]) or with nothing useful in it. */
    private fun onPhone(id: String, installed: Boolean = true): LocalArea {
        val packs = listOf(0, 1).map { RoutingPack("l$it-1", it, byId.getValue(id).bbox, "l$it-1-7.zip", 1, 1, "ff") }
        return LocalArea(id, RoutingCells("7", "2026-12-01T00:00:00Z", "3.9.2", packs), if (installed) packs.map { it.id }.toSet() else emptySet())
    }

    private val northOut = listOf(LatLon(46.06, 13.24), LatLon(49.89, 10.89))

    @Test
    fun theDataOnThePhoneThatGoesALongWayRoundIsUsed() {
        val round = listOf("it", "switzerland", "germany-south").map { onPhone(it) }
        assertEquals(listOf("it", "switzerland", "germany-south"), assertNotNull(CrossArea.local(areas, round, northOut)).parts.map { it.leg.area })
    }

    @Test
    fun anAreaOnTheShortWayWithoutTheCellsIsGoneRound() {
        // A few packs of Austria on the phone, not the ones of this ride: Switzerland, complete, still does.
        val between = CrossArea.split(areas, northOut)!!.filter { it.passesThrough }.map { it.area }
        val local = listOf("it", "switzerland", "germany-south").map { onPhone(it) } + between.map { onPhone(it, installed = false) }
        // Only when asked: otherwise the missing cells are to be fetched.
        assertNull(CrossArea.local(areas, local, northOut))
        assertEquals(listOf("it", "switzerland", "germany-south"), assertNotNull(CrossArea.local(areas, local, northOut, around = true)).parts.map { it.leg.area })
    }

    @Test
    fun anAreaWithAStopIsLeftOutWhenAnotherHoldsIt() {
        // Bolzano is in Italy and in the Alps: the one without the cells is left out, whichever comes first.
        val ride = listOf(LatLon(46.50, 11.35), LatLon(49.89, 10.89))
        for (empty in listOf("it", "alps")) {
            assertTrue(byId.getValue(empty).covers(ride[0]))
            val local = listOf("it", "austria-hungary", "alps", "germany-south").map { onPhone(it, installed = it != empty) }
            val legs = assertNotNull(CrossArea.local(areas, local, ride, around = true)).parts.map { it.leg.area }
            assertTrue(empty !in legs, "$legs")
        }
    }

    private val vienna = LatLon(48.21, 16.37)
    private val udine = northOut[0]
    private val bamberg = northOut[1]

    /** Austria with all its cells on the phone but the ones from Salzburg to the west, north of the Alps. */
    private val austriaEast = byId.getValue("austria-hungary").bbox.let { (w, s, e, n) ->
        val packs = listOf(
            RoutingPack("l0-1", 0, listOf(w, s, e, n), "l0-1-7.zip", 1, 1, "ff"),
            RoutingPack("l1-1", 1, listOf(13.0, s, e, n), "l1-1-7.zip", 1, 1, "ff"),
            RoutingPack("l1-2", 1, listOf(w, s, 13.0, 47.3), "l1-2-7.zip", 1, 1, "ff"),
            RoutingPack("l1-3", 1, listOf(w, 47.3, 13.0, n), "l1-3-7.zip", 1, 1, "ff"),
        )
        LocalArea("austria-hungary", RoutingCells("7", "2026-12-01T00:00:00Z", "3.9.2", packs), setOf("l0-1", "l1-1", "l1-2"))
    }

    @Test
    fun anAreaWithoutTheCellsOfOneStretchStillServesAnother() {
        // #1027: only Austria holds Vienna, and it has no data for the way from Udine to Bamberg.
        val ride = listOf(vienna, udine, bamberg)
        val local = listOf("it", "switzerland", "germany-south").map { onPhone(it) } + austriaEast
        assertNull(CrossArea.local(areas, local, ride))
        val legs = assertNotNull(CrossArea.local(areas, local, ride, around = true)).parts.map { it.leg }
        assertEquals("austria-hungary", legs.first().area)
        assertEquals(listOf("it", "switzerland", "germany-south"), legs.takeLast(3).map { it.area })
        assertInOrder(ride, legs)
        // The other way round, and with a fuel stop on the way from Vienna.
        val back = assertNotNull(CrossArea.local(areas, local, ride.reversed(), around = true)).parts.map { it.leg }
        assertInOrder(ride.reversed(), back)
        val withFuel = listOf(vienna, LatLon(47.07, 15.44), udine, bamberg)
        assertInOrder(withFuel, assertNotNull(CrossArea.local(areas, local, withFuel, fuel = setOf(1), around = true)).parts.map { it.leg })
    }

    @Test
    fun stretchesInTheSameAreaAreOneLeg() {
        val ride = listOf(vienna, LatLon(47.07, 15.44), udine, bamberg, LatLon(49.45, 11.08))
        val local = listOf("it", "switzerland", "germany-south").map { onPhone(it) } + austriaEast
        val legs = assertNotNull(CrossArea.local(areas, local, ride, around = true)).parts.map { it.leg }
        assertInOrder(ride, legs)
        assertTrue(legs.zipWithNext().all { (a, b) -> a.area != b.area }, "$legs")
    }

    @Test
    fun aStretchThatNoDataCoversIsStillNotCovered() {
        val local = listOf("it", "germany-south").map { onPhone(it) } + austriaEast
        assertNull(CrossArea.local(areas, local, listOf(vienna, udine, bamberg), around = true))
    }

    @Test
    fun aLongRideNoDataCoversAnswersFastToo() {
        // Every area holds some cells and misses others: the search leaves out one after the other and finds nothing.
        val random = kotlin.random.Random(7)
        val ends = listOf(bari, LatLon(52.52, 13.40), udine, bamberg, LatLon(47.5, 19.04), paris, madrid)
        val ride = (0..14).map { ends[it % ends.size].let { p -> LatLon(p.lat + it * 0.01, p.lon + it * 0.01) } }
        val local = areas.map { a -> onPhone(a.id, installed = random.nextInt(3) > 0) }
        val start = System.nanoTime()
        val found = CrossArea.local(areas, local, ride, around = true)
        val ms = (System.nanoTime() - start) / 1_000_000
        println("not covered: ${found == null}, $ms ms")
        assertTrue(ms < 10_000, "$ms ms")
    }

    /** An area on the phone with a few packs, none of use. */
    private fun useless(id: String) = onPhone(id, installed = false)

    @Test
    fun aStretchInsideOneAreaWithoutTheCellsGoesThroughOthers() {
        // Verona and Graz are both in the Alps area, which has no data: Italy and then Austria do.
        val ride = listOf(LatLon(45.44, 10.99), LatLon(47.07, 15.44), udine, bamberg)
        assertTrue(ride.take(2).all(byId.getValue("alps")::covers))
        val local = listOf("it", "switzerland", "germany-south").map { onPhone(it) } + austriaEast + useless("alps")
        val legs = assertNotNull(CrossArea.local(areas, local, ride, around = true)).parts.map { it.leg }
        assertInOrder(ride, legs)
        assertTrue(legs.none { it.area == "alps" }, "$legs")
    }

    @Test
    fun anAreaThatOnlyMissesCellsNearTheFirstJunctionIsKept() {
        // Southern Germany has no data near Salzburg, where the way through Austria comes in, but has it from Lake Constance on.
        val (w, s, e, n) = byId.getValue("germany-south").bbox
        val packs = listOf(
            RoutingPack("l0-1", 0, listOf(w, s, e, n), "l0-1-7.zip", 1, 1, "ff"),
            RoutingPack("l1-1", 1, listOf(w, s, 12.3, n), "l1-1-7.zip", 1, 1, "ff"),
            RoutingPack("l1-2", 1, listOf(12.3, s, e, n), "l1-2-7.zip", 1, 1, "ff"),
        )
        val germany = LocalArea("germany-south", RoutingCells("7", "2026-12-01T00:00:00Z", "3.9.2", packs), setOf("l0-1", "l1-1"))
        val local = listOf("it", "switzerland").map { onPhone(it) } + useless("austria-hungary") + germany
        val first = assertNotNull(CrossArea.split(areas.filter { a -> local.any { it.id == a.id } }, northOut))
        assertTrue(first.any { it.area == "austria-hungary" }, "$first")
        assertTrue(!CellsDownload.coveredLocally(germany.cells, germany.installed, first.last().dataPoints(northOut)), "$first")
        assertEquals(listOf("it", "switzerland", "germany-south"), assertNotNull(CrossArea.local(areas, local, northOut, around = true)).parts.map { it.leg.area })
    }

    /** What [CrossArea.local] did before #1027: the first area that misses cells is left out of the whole ride. */
    private fun wholeAreasLeftOut(local: List<LocalArea>, ride: List<LatLon>): Boolean {
        var usable = areas.filter { a -> local.any { it.id == a.id } }
        while (true) {
            val legs = CrossArea.split(usable, ride) ?: return false
            val missing = legs.firstOrNull { leg -> local.first { it.id == leg.area }.let { !CellsDownload.coveredLocally(it.cells, it.installed, leg.dataPoints(ride)) } } ?: return legs.size > 1
            usable = usable.filter { it.id != missing.area }
        }
    }

    @Test
    fun noRideThatWasCoveredIsLost() {
        // Random rides around the Alps with one-degree cells missing here and there: always the same ones (fixed seed).
        val random = kotlin.random.Random(1027)
        val ids = listOf("it", "alps", "switzerland", "austria-hungary", "germany-south", "france-south")
        var before = 0
        var now = 0
        var slowest = 0L
        repeat(500) {
            val local = ids.map { id ->
                val (w, s, e, n) = byId.getValue(id).bbox
                val cells = (kotlin.math.floor(w).toInt()..e.toInt()).flatMap { x -> (kotlin.math.floor(s).toInt()..n.toInt()).map { y -> x to y } }
                val packs = listOf(RoutingPack("l0-1", 0, listOf(w - 1, s - 1, e + 1, n + 1), "a.zip", 1, 1, "ff")) +
                    cells.map { (x, y) -> RoutingPack("l1-${(y + 90) * 360 + x + 180}", 1, listOf(x.toDouble(), y.toDouble(), x + 1.0, y + 1.0), "b.zip", 1, 1, "ff") }
                val gone = if (random.nextInt(3) == 0) emptySet() else List(random.nextInt(1, 6)) { packs[random.nextInt(1, packs.size)].id }.toSet()
                LocalArea(id, RoutingCells("7", "2026-12-01T00:00:00Z", "3.9.2", packs), packs.map { it.id }.toSet() - gone)
            }
            val ride = List(random.nextInt(2, 7)) { LatLon(random.nextDouble(44.0, 50.0), random.nextDouble(6.0, 14.0)) }
            val start = System.nanoTime()
            val found = CrossArea.local(areas, local, ride, around = true)
            if (it > 20) slowest = maxOf(slowest, (System.nanoTime() - start) / 1_000_000)
            if (found != null) {
                now++
                assertInOrder(ride, found.parts.map { it.leg })
                for (p in found.parts) assertTrue(local.first { it.id == p.leg.area }.let { CellsDownload.coveredLocally(it.cells, it.installed, p.leg.dataPoints(ride)) }, "$ride ${p.leg}")
            }
            if (wholeAreasLeftOut(local, ride)) {
                before++
                assertNotNull(found, "$ride")
            }
        }
        println("covered: $before before, $now now, slowest $slowest ms")
        assertTrue(before > 10 && now > before, "$before before, $now now")
    }

    @Test
    fun onlyTheStretchWithoutTheCellsGoesRound() {
        // Austria has the data from Udine to Klagenfurt and back but not the one to Bamberg.
        val ride = listOf(udine, LatLon(46.62, 14.31), udine, bamberg)
        val local = listOf("it", "switzerland", "germany-south").map { onPhone(it) } + austriaEast
        val legs = assertNotNull(CrossArea.local(areas, local, ride, around = true)).parts.map { it.leg }
        assertInOrder(ride, legs)
        assertTrue(legs.filter { it.area == "switzerland" }.all { it.first == 3 }, "$legs")
    }

    @Test
    fun manyStopsWithIncompleteAreasAnswerFast() {
        // Twenty crossings with areas in the middle that have nothing: each stretch still finds the way round.
        val ends = listOf(bari, LatLon(52.52, 13.40), udine, bamberg, LatLon(47.5, 19.04), paris)
        val ride = (0..20).map { ends[it % ends.size].let { p -> LatLon(p.lat + it * 0.01, p.lon + it * 0.01) } }
        val empty = setOf("alps", "switzerland")
        val local = areas.map { onPhone(it.id, installed = it.id !in empty) }
        val start = System.nanoTime()
        val legs = assertNotNull(CrossArea.local(areas, local, ride, around = true)).parts.map { it.leg }
        val ms = (System.nanoTime() - start) / 1_000_000
        println("many stops, incomplete areas: $ms ms")
        assertInOrder(ride, legs)
        assertTrue(legs.none { it.area in empty }, "$legs")
        assertTrue(ms < 20_000, "$ms ms")
    }

    /** Every stop of [ride] is in a leg, in order, inside its area; two legs meet at a junction or at a stop. */
    private fun assertInOrder(ride: List<LatLon>, legs: List<AreaLeg>) {
        assertEquals(0, legs.first().first)
        assertEquals(ride.lastIndex, legs.last().last)
        for (leg in legs) assertTrue(leg.points(ride).size > 1 && leg.points(ride).all(byId.getValue(leg.area)::covers), "$leg")
        for ((a, b) in legs.zipWithNext()) {
            assertEquals(a.after, b.before)
            assertEquals(if (a.after == null) a.last else a.last + 1, b.first, "$legs")
        }
    }

    @Test
    fun manyStopsLeaveWorkForTheLastOnes() {
        // Twenty crossings, no two alike: the search for shorter ways must not use up what the others need.
        val ends = listOf(bari, LatLon(52.52, 13.40), madrid, LatLon(52.23, 21.01), paris, LatLon(47.5, 19.04), lisbon, tromso)
        val stops = (0..20).map { ends[it % ends.size].let { p -> LatLon(p.lat + it * 0.01, p.lon + it * 0.01) } }
        val start = System.nanoTime()
        val legs = assertNotNull(CrossArea.split(areas, stops), "no way across")
        assertEquals(stops.lastIndex, legs.last().last)
        assertTrue((System.nanoTime() - start) / 1_000_000 < 20_000)
    }
}
