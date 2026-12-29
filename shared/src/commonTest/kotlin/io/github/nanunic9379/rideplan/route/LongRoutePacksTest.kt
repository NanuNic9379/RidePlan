package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A long ride across areas (#937): the packs it needs are chosen per area, the ones already on
 * the phone are reused, and the cleanup never takes the packs of the ride in progress.
 */
class LongRoutePacksTest {
    private fun pack(level: Int, lon: Int, lat: Int): RoutingPack {
        val size = if (level == 0) 4 else 1
        val col = floor((lon + 180.0) / size).toInt()
        val row = floor((lat + 90.0) / size).toInt()
        val id = "l$level-${row * (360 / size) + col}"
        val lon0 = -180.0 + col * size
        val lat0 = -90.0 + row * size
        return RoutingPack(id, level, listOf(lon0, lat0, lon0 + size, lat0 + size), "$id-7.zip", 5_000_000, 20_000_000, "ff")
    }

    /** Cells of one build around Milan and Lugano: the same cells in both areas, only the build differs. */
    private fun cells(build: String) = RoutingCells(
        build = build,
        osmDate = "2026-11-22T21:00:00Z",
        valhalla = "3.9.2",
        packs = listOf(pack(0, 8, 44)) + (7..10).flatMap { lon -> (44..47).map { lat -> pack(1, lon, lat) } },
    )

    private val italy = AreaFixtures.italy
    private val alps = AreaFixtures.alps
    private val milan = LatLon(45.46, 9.19)
    private val lugano = LatLon(46.00, 8.95)
    private val ride = listOf(milan, lugano)

    private fun published(buildIt: String = "1", buildAlps: String = "1") =
        listOf(PublishedArea(italy, cells(buildIt)), PublishedArea(alps, cells(buildAlps)))

    private fun onPhone(download: AreasDownload) =
        download.parts.map { LocalArea(it.area, it.cells, it.packs.map { p -> p.id }.toSet()) }

    @Test
    fun everyAreaOfTheRideGetsItsOwnPacks() {
        val plan = assertNotNull(CrossArea.plan(published(), emptyList(), ride))
        assertEquals(setOf("it", "alps"), plan.parts.map { it.area }.toSet())
        assertTrue(plan.parts.all { it.packs.isNotEmpty() })
        assertFalse(plan.ready)
    }

    @Test
    fun packsAlreadyOnThePhoneAreNotDownloadedAgain() {
        val first = assertNotNull(CrossArea.plan(published(), emptyList(), ride))
        val again = assertNotNull(CrossArea.plan(published(), onPhone(first), ride))
        assertTrue(again.ready)
        assertEquals(0L, again.bytes)
        assertTrue(again.parts.none { it.wipe })
        assertTrue(again.shares.all { it.onPhone })
    }

    @Test
    fun aRideThatNeedsMoreOnlyDownloadsTheDifference() {
        val first = assertNotNull(CrossArea.plan(published(), emptyList(), ride))
        // One pack of the Alps is gone (cleaned up, or never finished): only that one comes again.
        val local = onPhone(first).map { a -> if (a.id == "alps") a.copy(installed = a.installed - a.installed.first()) else a }
        val again = assertNotNull(CrossArea.plan(published(), local, ride))
        assertEquals(1, again.parts.single { it.area == "alps" }.packs.size)
        assertTrue(again.parts.single { it.area == "it" }.packs.isEmpty())
    }

    @Test
    fun aNewBuildReplacesOnlyItsOwnArea() {
        val first = assertNotNull(CrossArea.plan(published(), emptyList(), ride))
        val again = assertNotNull(CrossArea.plan(published(buildAlps = "2"), onPhone(first), ride))
        assertTrue(again.parts.single { it.area == "it" }.packs.isEmpty())
        val newer = again.parts.single { it.area == "alps" }
        assertTrue(newer.wipe)
        assertEquals(first.parts.single { it.area == "alps" }.packs.size, newer.packs.size)
    }

    @Test
    fun aNewBuildBringsAlongTheOtherPacksOfTheArea() {
        val first = assertNotNull(CrossArea.plan(published(), emptyList(), ride))
        val newer = assertNotNull(CrossArea.plan(published(buildAlps = "2"), onPhone(first), ride)).parts.single { it.area == "alps" }
        val other = newer.cells.packs.first { p -> newer.packs.none { it.id == p.id } }
        val all = newer.keeping(setOf(other.id, newer.packs.first().id, "gone-from-the-new-build"), newer.cells.format)
        assertEquals(newer.packs + other, all.packs)
        assertEquals(setOf(other.id), all.kept)
        // The same build adds packs to the ones there: nothing would be lost.
        val same = newer.copy(wipe = false)
        assertEquals(same, same.keeping(setOf(other.id), newer.cells.format))
        // In the old format a cell held its local roads too: they come as a pack of their own.
        val cell = newer.cells.packs.first { it.level == 1 && it.id != newer.packs.first().id }
        val local = cell.copy(id = "l2-" + cell.cellNumber, level = 2)
        val split = newer.copy(cells = newer.cells.copy(format = RoutingCells.FORMAT_SPLIT, packs = listOf(cell, local)), packs = emptyList())
        assertEquals(listOf(cell, local), split.keeping(setOf(cell.id), 1).packs)
        assertEquals(listOf(cell), split.keeping(setOf(cell.id), RoutingCells.FORMAT_SPLIT).packs)
    }

    @Test
    fun anAreaMetTwiceDownloadsEachPackOnce() {
        val back = assertNotNull(CrossArea.plan(published(), emptyList(), listOf(milan, lugano, milan)))
        val packs = back.parts.single { it.area == "it" }.packs.map { it.id }
        assertEquals(packs.distinct(), packs)
    }

    @Test
    fun theOpenRideKeepsThePacksOfEveryAreaItCrosses() {
        val first = assertNotNull(CrossArea.plan(published(), emptyList(), ride))
        val local = onPhone(first)
        val keep = AutoData.keep(local, listOf(ride))
        for (area in first.parts) assertTrue(area.packs.all { PackRef(area.area, it.id) in keep }, "area ${area.area}")
    }

    @Test
    fun cleanupNeverTouchesPacksOfADownloadInProgress() {
        val first = assertNotNull(CrossArea.plan(published(), emptyList(), ride))
        val refs = first.parts.flatMap { part -> part.packs.map { PackRef(part.area, it.id) } }
        val installed = onPhone(first).associate { it.id to it.installed }
        var ledger = AutoDataLedger()
        for (part in first.parts) ledger = ledger.fetched(part.area, part.packs.map { it.id }, AutoData.OPEN_RIDE)
        // The ride is open and holds them: nothing goes, even with nothing "kept" by position.
        assertTrue(AutoData.cleanup(ledger, emptySet(), installed).isEmpty)
        // A second area is still being unpacked when another holder lets go: busy packs stay.
        val released = ledger.release(AutoData.OPEN_RIDE)
        val busy = refs.filter { it.area == "alps" }.toSet()
        val plan = AutoData.cleanup(released, emptySet(), installed, busy)
        assertTrue(plan.delete.none { it in busy })
        assertTrue(plan.delete.any { it.area == "it" })
    }
}
