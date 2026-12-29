package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.routeFirst
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Route first (#898): manifest formats 1 and 2, what is downloaded first, what comes later. */
class RoutingSplitCellsTest {
    private fun pack(level: Int, lon: Int, lat: Int): RoutingPack {
        val size = if (level == 0) 4 else 1
        val col = floor((lon + 180.0) / size).toInt()
        val row = floor((lat + 90.0) / size).toInt()
        val id = "l$level-${row * (360 / size) + col}"
        val lon0 = -180.0 + col * size
        val lat0 = -90.0 + row * size
        // Level 2 packs (local roads) are the big ones.
        val bytes = if (level == 2) 7_000_000L else if (level == 1) 1_000_000L else 3_000_000L
        return RoutingPack(id, level, listOf(lon0, lat0, lon0 + size, lat0 + size), "$id-7.zip", bytes, bytes * 3, "ff")
    }

    private val lons = 8..12
    private val lats = 43..47

    private fun blocks() = listOf(pack(0, 8, 44), pack(0, 12, 44), pack(0, 8, 48), pack(0, 12, 48))
    private fun levelOne() = lons.flatMap { lon -> lats.map { lat -> pack(1, lon, lat) } }
    private fun levelTwo() = lons.flatMap { lon -> lats.map { lat -> pack(2, lon, lat) } }

    /** Format 1: cell packs hold all the roads, no level 2 packs. */
    private fun old(build: String = "100") = RoutingCells(build, "2026-12-01T00:00:00Z", "3.9.2", blocks() + levelOne())

    /** Format 2: level 1 and level 2 packs of every cell apart. */
    private fun split(build: String = "100") =
        RoutingCells(build, "2026-12-01T00:00:00Z", "3.9.2", blocks() + levelOne() + levelTwo(), format = RoutingCells.FORMAT_SPLIT)

    private val milano = LatLon(45.46, 9.19)
    private val bologna = LatLon(44.49, 11.34)
    private val stelvio = LatLon(46.53, 10.45)

    private fun cellOf(p: LatLon, level: Int) = pack(level, floor(p.lon).toInt(), floor(p.lat).toInt()).id

    // --- Manifest parsing: old and new ---

    @Test
    fun theOldManifestStillParses() {
        val json = """{"format":1,"build":"5","osmDate":"2026-11-01","valhalla":"3.9.2","packs":[
            {"id":"l0-3","level":0,"bbox":[8,44,12,48],"file":"l0-3-5.zip","bytes":10,"tileBytes":30,"sha256":"aa"},
            {"id":"l1-9","level":1,"bbox":[9,45,10,46],"file":"l1-9-5.zip","bytes":20,"tileBytes":60,"sha256":"bb"}]}"""
        val cells = RoutingCells.parse(json)
        assertEquals(1, cells.format)
        assertEquals(listOf(0, 1), cells.packs.map { it.level })
        assertTrue(cells.detailsAlong(listOf(milano, bologna), emptySet()).isEmpty())
    }

    @Test
    fun theSplitManifestParsesAndKeepsItsFormatWhenSaved() {
        val json = """{"format":2,"build":"5","osmDate":"2026-11-01","valhalla":"3.9.2","packs":[
            {"id":"l1-9","level":1,"bbox":[9,45,10,46],"file":"s1-9-5.zip","bytes":20,"tileBytes":60,"sha256":"bb"},
            {"id":"l2-9","level":2,"bbox":[9,45,10,46],"file":"s2-9-5.zip","bytes":90,"tileBytes":270,"sha256":"cc"}]}"""
        val cells = RoutingCells.parse(json)
        assertEquals(2, cells.format)
        assertEquals(listOf(1, 2), cells.packs.map { it.level })
        assertEquals("9", cells.packs[1].cellNumber)
        val again = RoutingCells.parse(cells.toJson())
        assertEquals(2, again.format)
        assertEquals(cells.packs, again.packs)
        assertEquals(1, RoutingCells.parse(old().toJson()).format)
    }

    @Test
    fun unknownFormatsAndPackLevelsAreRefused() {
        assertFailsWith<IllegalArgumentException> { RoutingCells.parse("""{"format":3,"build":"5","osmDate":"x","valhalla":"3","packs":[]}""") }
        val bad = """{"format":2,"build":"5","osmDate":"x","valhalla":"3","packs":[
            {"id":"l3-9","level":3,"bbox":[9,45,10,46],"file":"a.zip","bytes":1,"tileBytes":1,"sha256":"bb"}]}"""
        assertFailsWith<IllegalArgumentException> { RoutingCells.parse(bad) }
    }

    // --- Selection of the cells ---

    @Test
    fun withTheSwitchOffEverythingComesFirst() {
        val all = assertNotNull(split().needed(listOf(milano, bologna))).map { it.id }.toSet()
        val levelOnes = all.filter { it.startsWith("l1-") }.map { it.substringAfter('-') }.toSet()
        val levelTwos = all.filter { it.startsWith("l2-") }.map { it.substringAfter('-') }.toSet()
        assertTrue(levelOnes.isNotEmpty())
        assertEquals(levelOnes, levelTwos)
    }

    @Test
    fun routeFirstTakesLevelOneEverywhereAndLocalRoadsOnlyAroundTheStops() {
        val points = listOf(milano, stelvio, bologna)
        val first = assertNotNull(split().needed(points, deferDetails = true))
        val everything = assertNotNull(split().needed(points))
        val ids = first.map { it.id }.toSet()
        // The same main roads and cells as without the switch.
        assertEquals(everything.filter { it.level != 2 }.map { it.id }.toSet(), ids.filter { !it.startsWith("l2-") }.toSet())
        // Local roads around the stops.
        assertTrue(cellOf(milano, 2) in ids)
        assertTrue(cellOf(bologna, 2) in ids)
        assertTrue(cellOf(stelvio, 2) in ids)
        // Not along the long legs: a cell on the way, 60 km from the nearest stop, has its level 1 only.
        val middle = LatLon(44.5, 10.5)
        assertTrue(cellOf(middle, 1) in ids)
        assertFalse(cellOf(middle, 2) in ids)
        // The first download is much smaller.
        assertTrue(first.sumOf { it.bytes } * 2 < everything.sumOf { it.bytes })
    }

    @Test
    fun aShortLegGetsLocalRoadsAlongAllItsLength() {
        val a = LatLon(45.40, 9.10)
        val b = LatLon(45.60, 9.40)
        val first = assertNotNull(split().needed(listOf(a, b), deferDetails = true))
        val everything = assertNotNull(split().needed(listOf(a, b)))
        assertEquals(everything.map { it.id }.toSet(), first.map { it.id }.toSet())
    }

    @Test
    fun theOldFormatHasNothingToDefer() {
        val points = listOf(milano, stelvio, bologna)
        val plain = assertNotNull(old().needed(points)).map { it.id }
        val deferred = assertNotNull(old().needed(points, deferDetails = true)).map { it.id }
        assertEquals(plain, deferred)
        assertTrue(plain.none { it.startsWith("l2-") })
    }

    @Test
    fun localRoadsAlongTheRouteComeNearestToTheStartFirstAndSkipWhatIsInstalled() {
        val route = listOf(milano, LatLon(45.2, 9.8), LatLon(44.9, 10.6), bologna)
        val packs = split().detailsAlong(route, emptySet())
        assertTrue(packs.all { it.level == 2 })
        assertEquals(cellOf(milano, 2), packs.first().id)
        assertEquals(cellOf(bologna, 2), packs.last().id)
        // A narrow band: a cell two degrees north of the road is not fetched.
        assertFalse(cellOf(stelvio, 2) in packs.map { it.id })
        // Each cell once, and what the phone has is not asked again.
        assertEquals(packs.size, packs.map { it.id }.toSet().size)
        val rest = split().detailsAlong(route, setOf(cellOf(milano, 2)))
        assertEquals(packs.drop(1), rest)
        assertTrue(split().detailsAlong(route, packs.map { it.id }.toSet()).isEmpty())
        assertTrue(split().detailsAlong(listOf(milano), emptySet()).isEmpty())
    }

    // --- What the download plan asks for ---

    @Test
    fun theRouteFirstPlanDownloadsLessAndTheSwitchOffPlanDownloadsAll() {
        val points = listOf(milano, stelvio, bologna)
        val first = assertNotNull(CellsDownload.plan(split(), null, emptySet(), points, deferDetails = true))
        val all = assertNotNull(CellsDownload.plan(split(), null, emptySet(), points, deferDetails = false))
        assertTrue(first.bytes * 2 < all.bytes)
        assertTrue(all.packs.any { it.level == 2 && it.id !in first.packs.map { p -> p.id } })
        // The default is the old behaviour.
        assertEquals(all.packs, assertNotNull(CellsDownload.plan(split(), null, emptySet(), points)).packs)
    }

    @Test
    fun whatIsOnThePhoneIsNotDownloadedAgain() {
        val points = listOf(milano, stelvio, bologna)
        val first = assertNotNull(CellsDownload.plan(split(), null, emptySet(), points, deferDetails = true))
        val installed = first.packs.map { it.id }.toSet()
        val local = split()
        assertTrue(CellsDownload.plan(split(), local, installed, points, deferDetails = true)!!.packs.isEmpty())
        // With the switch off the rest (local roads along the legs) is missing.
        val rest = CellsDownload.plan(split(), local, installed, points, deferDetails = false)!!.packs
        assertTrue(rest.isNotEmpty() && rest.all { it.level == 2 })
        assertFalse(CellsDownload.coveredLocally(local, installed, points, deferDetails = false))
        assertTrue(CellsDownload.coveredLocally(local, installed, points, deferDetails = true))
    }

    @Test
    fun anotherManifestFormatOfTheSameBuildIsReplacedWhole() {
        val points = listOf(milano, bologna)
        val installed = assertNotNull(CellsDownload.plan(old(), null, emptySet(), points)).packs.map { it.id }.toSet()
        // Same build, old format on the phone: its "l1-x" held all roads, the new "l1-x" does not.
        val plan = assertNotNull(CellsDownload.plan(split(), old(), installed, points))
        assertTrue(plan.wipe)
        assertTrue(plan.packs.any { it.level == 2 })
        assertEquals(assertNotNull(split().needed(points)).size, plan.packs.size)
        // Same format and build: only what is missing.
        assertFalse(assertNotNull(CellsDownload.plan(split(), split(), emptySet(), points)).wipe)
    }

    // --- The switch ---

    @Test
    fun theSwitchIsOnByDefaultAndNeedsTheAutomaticRoadData() {
        assertTrue(AppSettings().deferNavigationDetails)
        assertTrue(AppSettings().routeFirst)
        assertFalse(AppSettings(deferNavigationDetails = false).routeFirst)
        // Without the automatic road data nothing would fetch the local roads later: everything comes first.
        assertFalse(AppSettings(autoRoadData = false).routeFirst)
    }

    // --- Fuel stops along the road (#1023) ---

    private val piacenza = LatLon(45.05, 9.70)

    @Test
    fun aFuelStopAlongTheRoadNeedsNoOtherMainRoads() {
        val alone = split().needed(listOf(milano, bologna), deferDetails = true)!!.map { it.id }.toSet()
        val ride = DataPoints(listOf(milano, piacenza, bologna), setOf(1))
        val more = split().needed(ride, deferDetails = true)!!.map { it.id }.toSet() - alone
        assertTrue(more.all { it.startsWith("l2-") }, "$more")
        // Next to the road already calculated: it goes on with the data on the phone.
        assertTrue(CellsDownload.coveredLocally(split(), alone, ride, deferDetails = true, onRoad = setOf(piacenza)))
        // Anywhere else the local roads that lead to it are needed.
        assertFalse(CellsDownload.coveredLocally(split(), alone, ride, deferDetails = true))
    }

    @Test
    fun aFuelStopFarFromTheRoadCountsAsAnyStop() {
        val near = listOf(LatLon(43.3, 8.2), LatLon(43.4, 8.4))
        val alone = split().needed(near)!!.map { it.id }.toSet()
        val ride = DataPoints(listOf(near[0], stelvio, near[1]), setOf(1))
        assertEquals(split().needed(ride.points)!!.map { it.id }.toSet(), split().needed(ride)!!.map { it.id }.toSet())
        assertFalse(CellsDownload.coveredLocally(split(), alone, ride))
    }

    @Test
    fun aFuelStopThatMovesTheRoadIsNotLostByTheOthers() {
        // The second one is far to the north: the way through it no longer passes by the first.
        val onLine = LatLon(43.5, 10.5)
        val north = LatLon(47.5, 10.5)
        val ride = DataPoints(listOf(LatLon(43.5, 8.2), onLine, north, LatLon(43.5, 12.8)), setOf(1, 2))
        val ids = split().needed(ride)!!.map { it.id }
        assertTrue(cellOf(onLine, 1) in ids && cellOf(north, 1) in ids)
        // The cleanup keeps what was chosen.
        val all = split()
        val kept = AutoData.keep(listOf(LocalArea("it", all, all.packs.map { it.id }.toSet())), AutoData.corridors(ride.points, ride.fuel)).map { it.pack }
        assertTrue(kept.containsAll(all.needed(ride)!!.filter { it.level == 1 }.map { it.id }))
    }

    @Test
    fun aFuelStopAtTheFarEdgeOfACellIsNotAlongTheRoad() {
        // 60 km from a 100 km leg, whose corridor is 50 km wide and touches the cell.
        val ride = DataPoints(listOf(LatLon(44.95, 9.0), LatLon(45.55, 9.6), LatLon(44.95, 10.2)), setOf(1))
        assertEquals(ride.points, ride.road)
    }

    @Test
    fun aFuelStopIsNextToTheRoadWithinAKilometre() {
        val road = listOf(LatLon(45.0, 9.0), LatLon(45.0, 9.5), LatLon(45.0, 10.0))
        assertTrue(DataPoints.nextTo(LatLon(45.005, 9.7), road))
        assertFalse(DataPoints.nextTo(LatLon(45.05, 9.7), road))
        assertFalse(DataPoints.nextTo(LatLon(45.0, 9.7), emptyList()))
    }

    @Test
    fun theCellsBetweenTheOldAndTheNewPlaceToChangeAreaAreNeeded() {
        val ride = DataPoints(listOf(LatLon(43.3, 8.2), LatLon(43.4, 8.4)), links = listOf(bologna to LatLon(44.6, 11.4)))
        assertTrue(cellOf(bologna, 1) in split().needed(ride)!!.map { it.id })
    }

    @Test
    fun theCleanupKeepsTheCorridorWithoutTheFuelStops() {
        val all = listOf(milano, piacenza, bologna)
        assertEquals(listOf(all, listOf(milano, bologna)), AutoData.corridors(all, setOf(1)))
        assertEquals(listOf(all), AutoData.corridors(all, emptySet()))
    }
}
