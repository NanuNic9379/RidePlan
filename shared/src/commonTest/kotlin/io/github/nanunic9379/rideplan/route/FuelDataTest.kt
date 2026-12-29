package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FuelDataTest {
    private val header = "#rideplan-fuel 1\tlat\tlon\tbrand\tname"

    private fun cell(lon: Int, lat: Int, fuel: Boolean = true): RoutingPack {
        val id = "l1-${(lat + 90) * 360 + (lon + 180)}"
        return RoutingPack(
            id, 1, listOf(lon.toDouble(), lat.toDouble(), lon + 1.0, lat + 1.0), "$id-7.zip", 1, 1, "ff",
            fuel = if (fuel) FuelFile("fuel-$id-7.tsv", 100, "ee") else null,
        )
    }

    /** Two cells side by side: 12-13 °E and 13-14 °E, 41-42 °N. */
    private val west = cell(12, 41)
    private val east = cell(13, 41)
    private val cells = RoutingCells("7", "d", "3.9.2", listOf(west, east))

    @Test
    fun parsesTheList() {
        val text = "$header\n41.5\t12.5\tEni\tEni Orte\n41.6\t12.6\t\t\n\n"
        assertEquals(
            listOf(FuelStation(LatLon(41.5, 12.5), "Eni", "Eni Orte"), FuelStation(LatLon(41.6, 12.6))),
            FuelData.parse(text),
        )
        assertEquals(emptyList(), FuelData.parse(header + "\n"))
    }

    @Test
    fun aBrokenLineIsSkippedAWrongHeaderFails() {
        assertEquals(1, FuelData.parse("$header\nx\t12\n41.5\t12.5\tQ8\n99\t12\n").size)
        assertFailsWith<IllegalArgumentException> { FuelData.parse("lat\tlon\n41.5\t12.5") }
        assertFailsWith<IllegalArgumentException> { FuelData.parse("#rideplan-fuel 2\tlat\n41.5\t12.5") }
        assertFailsWith<IllegalArgumentException> { FuelData.parse("") }
    }

    @Test
    fun stationsFromEveryCellAlongTheLine() {
        val line = listOf(LatLon(41.5, 12.5), LatLon(41.5, 13.5))
        val files = mapOf(
            west.id to "$header\n41.5\t12.6\tA\t\n",
            east.id to "$header\n41.5\t13.4\tB\t\n",
        )
        assertEquals(listOf("A", "B"), FuelData.stationsAlong(cells, line) { files[it] }?.map { it.brand })
    }

    @Test
    fun unknownWhenACellAlongTheLineHasNoList() {
        val line = listOf(LatLon(41.5, 12.5), LatLon(41.5, 13.5))
        assertNull(FuelData.stationsAlong(cells, line) { if (it == west.id) "$header\n" else null })
        // An unreadable list counts as missing, never as "no stations".
        assertNull(FuelData.stationsAlong(cells, line) { if (it == west.id) "$header\n" else "garbage" })
    }

    @Test
    fun unknownWhenTheLineLeavesTheCells() {
        val line = listOf(LatLon(41.5, 12.5), LatLon(41.5, 14.5))
        assertNull(FuelData.stationsAlong(cells, line) { "$header\n" })
        assertNull(FuelData.stationsAlong(cells, emptyList()) { "$header\n" })
    }

    @Test
    fun theNeighbourCellCountsWhenTheRoadRunsAlongItsEdge() {
        // 300 m west of the 13 °E edge: stations just across it may be within 1 km.
        val line = listOf(LatLon(41.3, 12.996), LatLon(41.7, 12.996))
        assertEquals(listOf(west, east), FuelData.cellsAlong(cells, line))
        // Far from the edge only its own cell.
        assertEquals(listOf(west), FuelData.cellsAlong(cells, listOf(LatLon(41.5, 12.5))))
        // The neighbour's list is needed then: without it the stations are unknown.
        assertNull(FuelData.stationsAlong(cells, line) { if (it == west.id) "$header\n" else null })
    }

    @Test
    fun manifestKeepsTheFuelListAndOldManifestsStillWork() {
        val json = """
            {"format":1,"build":"123","osmDate":"d","valhalla":"3.9.2","packs":[
             {"id":"l1-47352","level":1,"bbox":[12.0,41.0,13.0,42.0],"file":"l1-47352-123.zip","bytes":4000000,"tileBytes":12000000,"sha256":"bb",
              "fuel":{"file":"fuel-l1-47352-123.tsv","bytes":9000,"sha256":"cc"}},
             {"id":"l1-47353","level":1,"bbox":[13.0,41.0,14.0,42.0],"file":"l1-47353-123.zip","bytes":4000000,"tileBytes":12000000,"sha256":"dd"}]}
        """.trimIndent()
        val c = RoutingCells.parse(json)
        assertEquals(FuelFile("fuel-l1-47352-123.tsv", 9000, "cc"), c.packs[0].fuel)
        assertNull(c.packs[1].fuel)
        assertEquals(c, RoutingCells.parse(c.toJson()))
        // The download size includes the lists.
        assertEquals(8_009_000, CellsDownload(c, c.packs, wipe = false).bytes)
        // A file name that could leave the download directory, or a broken entry, is dropped,
        // but the road data stays usable.
        val bad = RoutingCells.parse(json.replace("fuel-l1-47352-123.tsv", "../x.tsv"))
        assertNull(bad.packs[0].fuel)
        assertNotNull(RoutingCells.parse(json.replace("\"sha256\":\"cc\"", "\"sha\":\"cc\"")).packs[0].let { assertNull(it.fuel); it })
    }

    private val block = "$header\n#cell\tl1-47352\n41.5\t12.5\tQ8\tNord\n41.6\t12.6\t\t\n#cell\tl1-47353\n#cell\tl1-47354\n41.1\t14.5\tEni\t\n"

    @Test
    fun sharedListGivesEachCellItsOwnSection() {
        val first = FuelData.section(block, "l1-47352")!!
        assertEquals(listOf(FuelStation(LatLon(41.5, 12.5), "Q8", "Nord"), FuelStation(LatLon(41.6, 12.6))), FuelData.parse(first))
        // A cell without stations has a section too: known and empty, not unknown.
        assertEquals(emptyList(), FuelData.parse(FuelData.section(block, "l1-47353")!!))
        assertEquals(listOf(FuelStation(LatLon(41.1, 14.5), "Eni")), FuelData.parse(FuelData.section(block, "l1-47354")!!))
        // No section: the stations of that cell are unknown.
        assertNull(FuelData.section(block, "l1-1"))
        assertNull(FuelData.section(block, "l1-4735"))
        assertFailsWith<IllegalArgumentException> { FuelData.section("#rideplan-fuel 2\n#cell\tl1-1\n", "l1-1") }
    }

    @Test
    fun manifestAcceptsBlockListsAndCountsThemOnce() {
        val json = """
            {"format":1,"build":"123","osmDate":"d","valhalla":"3.9.2","packs":[
             {"id":"l1-47352","level":1,"bbox":[12.0,41.0,13.0,42.0],"file":"l1-47352-123.zip","bytes":4000000,"tileBytes":12000000,"sha256":"bb",
              "fuel":{"file":"fuel-l0-2928-123.tsv","bytes":9000,"sha256":"cc"}},
             {"id":"l1-47353","level":1,"bbox":[13.0,41.0,14.0,42.0],"file":"l1-47353-123.zip","bytes":4000000,"tileBytes":12000000,"sha256":"dd",
              "fuel":{"file":"fuel-l0-2928-123.tsv","bytes":9000,"sha256":"cc"}}]}
        """.trimIndent()
        val c = RoutingCells.parse(json)
        assertEquals(true, c.packs[0].fuel?.shared)
        assertEquals(false, FuelFile("fuel-l1-5-1.tsv", 1, "a").shared)
        assertEquals(8_009_000, CellsDownload(c, c.packs, wipe = false).bytes)
        assertEquals(c, RoutingCells.parse(c.toJson()))
        assertNull(RoutingCells.parse(json.replace("fuel-l0-2928-123.tsv", "fuel-l2-1-1.tsv")).packs[0].fuel)
    }

    @Test
    fun aLineAcrossTwoAreasTakesTheStationsOfBoth() {
        // Area one holds 12-13 °E, area two 13-14 °E: no single area covers the whole line (#912).
        val one = RoutingCells("7", "d", "3.9.2", listOf(west))
        val two = RoutingCells("7", "d", "3.9.2", listOf(east))
        val line = listOf(LatLon(41.5, 12.5), LatLon(41.5, 13.5))
        val files = mapOf(west.id to "$header\n41.5\t12.6\tA\t\n", east.id to "$header\n41.5\t13.4\tB\t\n")
        val sources = listOf(FuelData.Source(one) { files[it] }, FuelData.Source(two) { files[it] })
        assertNull(FuelData.stationsAlong(one, line) { files[it] })
        assertEquals(listOf("A", "B"), FuelData.stationsAcross(sources, line)?.map { it.brand })
    }

    @Test
    fun aStationInTheOverlapOfTwoAreasCountsOnce() {
        val a = RoutingCells("7", "d", "3.9.2", listOf(west, east))
        val b = RoutingCells("7", "d", "3.9.2", listOf(east))
        val line = listOf(LatLon(41.5, 12.5), LatLon(41.5, 13.5))
        val files = mapOf(west.id to "$header\n41.5\t12.6\tA\t\n", east.id to "$header\n41.5\t13.4\tB\t\n")
        val found = FuelData.stationsAcross(listOf(FuelData.Source(a) { files[it] }, FuelData.Source(b) { files[it] }), line)
        assertEquals(listOf("A", "B"), found?.map { it.brand })
    }

    @Test
    fun unknownWhenOnePartOfTheRideIsInNoAreaOrHasNoList() {
        val one = RoutingCells("7", "d", "3.9.2", listOf(west))
        val two = RoutingCells("7", "d", "3.9.2", listOf(east))
        val files = mapOf(west.id to "$header\n")
        val far = listOf(LatLon(41.5, 12.5), LatLon(41.5, 14.5))
        assertNull(FuelData.stationsAcross(listOf(FuelData.Source(one) { files[it] }, FuelData.Source(two) { "$header\n" }), far))
        val line = listOf(LatLon(41.5, 12.5), LatLon(41.5, 13.5))
        // The east cell is in the second area but its list is not on the phone.
        assertNull(FuelData.stationsAcross(listOf(FuelData.Source(one) { files[it] }, FuelData.Source(two) { null }), line))
        assertNull(FuelData.stationsAcross(emptyList(), line))
    }

    @Test
    fun aLongRideAcrossThreeAreasGetsItsFuelStopsEveryDay() {
        // 12 °E to 27 °E along 41.5 °N (about 1250 km), three areas of five cells, a station in each cell, three days.
        val areas = (0 until 3).map { k -> (0 until 5).map { cell(12 + k * 5 + it, 41) } }
        val sources = areas.map { cs ->
            val files = cs.associate { c -> c.id to "$header\n41.5\t${c.bbox[0] + 0.5}\tQ8\t\n" }
            FuelData.Source(RoutingCells("7", "d", "3.9.2", cs)) { files[it] }
        }
        val line = (0..150).map { LatLon(41.5, 12.0 + 15.0 * it / 150 - 0.0001 * (if (it == 150) 1 else 0)) }
        assertNull(FuelData.stationsAlong(sources[0].cells, line) { null })
        val found = assertNotNull(FuelData.stationsAcross(sources, line))
        assertEquals(15, found.size)
        val report = FuelAlong.report(line, found)
        val stations = RidePlanAdvisor.unpriced(report.stations)
        assertTrue(stations.isNotEmpty())
        val total = report.stations.maxOf { it.km } + 40.0
        val days = listOf(DaySpan(1, 0.0, total / 3), DaySpan(2, total / 3, 2 * total / 3), DaySpan(3, 2 * total / 3, total))
        val plan = RidePlanAdvisor.plan(stations, days, 280.0)
        assertTrue(plan.stops.isNotEmpty(), "no fuel stop planned")
        assertEquals(setOf(1, 2, 3), plan.stops.map { it.day }.toSet())
    }

    @Test
    fun aLongRideWithAHighwayGapStillGetsFuelStopsEveryDay() {
        // The same 3 areas, 3 days, but the road runs through cells nobody downloaded: no list for 19-20 °E and 24-25 °E.
        val areas = (0 until 3).map { k -> (0 until 5).map { cell(12 + k * 5 + it, 41) } }
        val gaps = setOf(cell(19, 41).id, cell(24, 41).id)
        val sources = areas.map { cs ->
            val files = cs.filter { it.id !in gaps }.associate { c -> c.id to "$header\n41.5\t${c.bbox[0] + 0.5}\tQ8\t\n" }
            FuelData.Source(RoutingCells("7", "d", "3.9.2", cs), "a${cs.first().id}") { files[it] }
        }
        val line = (0..150).map { LatLon(41.5, 12.0 + 15.0 * it / 150 - 0.0001 * (if (it == 150) 1 else 0)) }
        // A cell is about 83 km: over the default margin the stretch is unknown, with a wider one it is planned.
        assertNull(FuelData.stationsAcross(sources, line))
        assertEquals(2, FuelData.missingLists(sources, line).size)
        val found = assertNotNull(FuelData.stationsAcross(sources, line, maxGapKm = 120.0))
        assertEquals(13, found.size)
        val report = FuelAlong.report(line, found)
        val stations = RidePlanAdvisor.unpriced(report.stations)
        val total = 1250.0
        val days = listOf(DaySpan(1, 0.0, total / 3), DaySpan(2, total / 3, 2 * total / 3), DaySpan(3, 2 * total / 3, total))
        val plan = RidePlanAdvisor.plan(stations, days, 280.0)
        assertEquals(setOf(1, 2, 3), plan.stops.map { it.day }.toSet())
    }

    @Test
    fun aStationJustOverTheEdgeOfAnotherAreaIsFoundWestOfGreenwichToo() {
        // A road 500 m west of 3 °W and 500 m south of 42 °N: the cells east, north and north-east of it are near.
        val near = listOf(cell(-4, 41), cell(-3, 41), cell(-4, 42), cell(-3, 42))
        val away = listOf(cell(-5, 41), cell(-2, 41), cell(-4, 40), cell(3, 41))
        val files = (near + away).associate { c -> c.id to "$header\n${c.bbox[1]}\t${c.bbox[0]}\t\t${c.id}\n" }
        val sources = (near + away).map { FuelData.Source(RoutingCells("7", "d", "3.9.2", listOf(it)), it.id) { id -> files[id] } }
        val found = assertNotNull(FuelData.stationsAcross(sources, listOf(LatLon(41.9955, -3.006), LatLon(41.9956, -3.006))))
        assertEquals(near.map { it.id }.toSet(), found.map { it.name }.toSet())
        // The list to fetch is the one of the cell that holds the road.
        val none = near.map { FuelData.Source(RoutingCells("7", "d", "3.9.2", listOf(it)), it.id) { null } }
        assertEquals(listOf(near[0].id), FuelData.missingLists(none, listOf(LatLon(41.9955, -3.006))).map { it.second.id })
    }

    @Test
    fun aShortGapIsToleratedButNotAtTheStartOrTheEnd() {
        val one = RoutingCells("7", "d", "3.9.2", listOf(west, east))
        val files = mapOf(west.id to "$header\n41.5\t12.6\tA\t\n", east.id to "$header\n41.5\t13.4\tB\t\n")
        // Points every 10 km along 41.5 °N: 12.2 to 13.8 is 133 km.
        val line = (0..16).map { LatLon(41.5, 12.2 + it * 0.1) }
        fun src(hide: Set<String>) = listOf(FuelData.Source(one, "it") { id -> files[id].takeIf { id !in hide } })
        assertNotNull(FuelData.stationsAcross(src(emptySet()), line))
        // No list for the east cell: the end of the line is unknown.
        assertNull(FuelData.stationsAcross(src(setOf(east.id)), line, maxGapKm = 500.0))
    }

    @Test
    fun onlyAShortStretchMayLieOutsideEveryArea() {
        // Two areas with a whole cell (13-14 °E, about 83 km) between them that no area holds.
        val far = cell(14, 41)
        val files = mapOf(west.id to "$header\n41.5\t12.6\tA\t\n", far.id to "$header\n41.5\t14.4\tB\t\n")
        val sources = listOf(
            FuelData.Source(RoutingCells("7", "d", "3.9.2", listOf(west)), "a") { files[it] },
            FuelData.Source(RoutingCells("7", "d", "3.9.2", listOf(far)), "b") { files[it] },
        )
        val across = (0..20).map { LatLon(41.5, 12.5 + it * 0.1) }
        assertNull(FuelData.stationsAcross(sources, across, maxGapKm = 500.0))
        // Along the north edge of the cells, one point steps just outside them (about 4 km): still known.
        val one = listOf(FuelData.Source(cells, "it") { id -> if (id == west.id) "$header\n41.98\t12.6\tA\t\n" else "$header\n41.98\t13.4\tB\t\n" })
        val edge = (0..16).map { LatLon(if (it == 8) 42.01 else 41.98, 12.2 + it * 0.1) }
        assertNotNull(FuelData.stationsAcross(one, edge))
    }
}
