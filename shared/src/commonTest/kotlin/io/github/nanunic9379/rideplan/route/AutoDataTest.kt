package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.MobileDownloads
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.SavedStop
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Automatic road data (#418): what a ride needs, when it is fetched, and what the cleanup removes. */
class AutoDataTest {
    /** Like routing_data.py: Valhalla tile numbering on the world grid. */
    private fun pack(level: Int, lon: Int, lat: Int): RoutingPack {
        val size = if (level == 0) 4 else 1
        val col = floor((lon + 180.0) / size).toInt()
        val row = floor((lat + 90.0) / size).toInt()
        val id = "l$level-${row * (360 / size) + col}"
        val lon0 = -180.0 + col * size
        val lat0 = -90.0 + row * size
        return RoutingPack(id, level, listOf(lon0, lat0, lon0 + size, lat0 + size), "$id-7.zip", 5_000_000, 20_000_000, "ff")
    }

    /** Southern Italy: cells from 12 to 18 east, 37 to 41 north, plus the main-road blocks. */
    private val italy = RoutingCells(
        build = "100",
        osmDate = "2026-11-22T21:00:00Z",
        valhalla = "3.9.2",
        packs = listOf(pack(0, 12, 38), pack(0, 16, 38), pack(0, 12, 42), pack(0, 16, 42)) +
            (12..17).flatMap { lon -> (37..41).map { lat -> pack(1, lon, lat) } },
    )

    private fun cell(lon: Int, lat: Int) = pack(1, lon, lat).id

    private val bari = LatLon(41.12, 16.87)
    private val taranto = LatLon(40.47, 17.24)
    private val tirana = LatLon(41.33, 19.82)
    private val naples = LatLon(40.85, 14.27)

    // --- Corridor -> cells ---

    @Test
    fun touchedIsTheRoutingCorridor() {
        val points = listOf(bari, taranto)
        assertEquals(italy.needed(points)?.map { it.id }, italy.touched(points).map { it.id })
    }

    @Test
    fun touchedKeepsThePartInsideWhenTheRideLeaves() {
        // Bari - Tirana: Albania is not in Italy's cells, so needed() gives up...
        assertNull(italy.needed(listOf(bari, tirana)))
        // ...but the Italian side of the ride still uses (and keeps) the cells around Bari.
        val ids = italy.touched(listOf(bari, tirana)).map { it.id }.toSet()
        assertTrue(cell(16, 41) in ids)
        assertTrue(cell(17, 41) in ids)
        assertTrue(pack(0, 16, 38).id in ids || pack(0, 16, 42).id in ids)
        // Far from the ride.
        assertFalse(cell(12, 37) in ids)
        assertFalse(cell(14, 38) in ids)
    }

    @Test
    fun touchedNothingForNoPoints() {
        assertTrue(italy.touched(emptyList()).isEmpty())
    }

    @Test
    fun keepPerAreaOnlyInstalled() {
        val installed = italy.touched(listOf(bari, taranto)).map { it.id }.toSet()
        val local = listOf(LocalArea("it", italy, installed - cell(17, 40)))
        val keep = AutoData.keep(local, listOf(listOf(bari, taranto)), home = null)
        assertTrue(PackRef("it", cell(16, 41)) in keep)
        // Not on the phone: nothing to keep.
        assertFalse(PackRef("it", cell(17, 40)) in keep)
        // The home area keeps its cells even with no ride there.
        val withHome = AutoData.keep(listOf(LocalArea("it", italy, italy.packs.map { it.id }.toSet())), emptyList(), naples)
        assertTrue(PackRef("it", cell(14, 40)) in withHome)
        assertFalse(PackRef("it", cell(17, 37)) in withHome)
    }

    // --- Network rules ---

    @Test
    fun wifiFetchesAnything() {
        assertEquals(AutoData.Decision.AUTO, AutoData.decide(true, metered = false, MobileDownloads.NEVER, 900_000_000))
    }

    @Test
    fun mobileDataAsChosen() {
        val small = AutoData.SMALL_BYTES
        assertEquals(AutoData.Decision.AUTO, AutoData.decide(true, true, MobileDownloads.SMALL, small))
        assertEquals(AutoData.Decision.ASK, AutoData.decide(true, true, MobileDownloads.SMALL, small + 1))
        assertEquals(AutoData.Decision.ASK, AutoData.decide(true, true, MobileDownloads.NEVER, 1))
        assertEquals(AutoData.Decision.AUTO, AutoData.decide(true, true, MobileDownloads.ALWAYS, 900_000_000))
    }

    @Test
    fun switchedOffAlwaysAsks() {
        assertEquals(AutoData.Decision.ASK, AutoData.decide(false, metered = false, MobileDownloads.ALWAYS, 1))
    }

    // --- Ref-counted cleanup ---

    private val a = PackRef("it", "l1-1")
    private val b = PackRef("it", "l1-2")
    private val c = PackRef("alps", "l1-3")
    private val installed = mapOf("it" to setOf("l1-1", "l1-2", "l1-9"), "alps" to setOf("l1-3"))

    @Test
    fun releasedPacksGo() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-2"), "rideA")
        assertTrue(AutoData.removable(ledger, emptySet(), installed).isEmpty())
        val released = ledger.release("rideA")
        assertEquals(setOf(a, b), AutoData.removable(released, emptySet(), installed).toSet())
    }

    @Test
    fun aPackStaysWhileAnotherHolderNeedsIt() {
        val ledger = AutoDataLedger()
            .fetched("it", listOf("l1-1", "l1-2"), "rideA")
            .fetched("it", listOf("l1-2"), "rideB")
        assertEquals(2, ledger.count(b))
        assertEquals(1, ledger.count(a))
        val afterA = ledger.release("rideA")
        assertEquals(listOf(a), AutoData.removable(afterA, emptySet(), installed))
        assertEquals(1, afterA.count(b))
        val afterB = afterA.release("rideB")
        assertEquals(setOf(a, b), AutoData.removable(afterB, emptySet(), installed).toSet())
    }

    @Test
    fun holdAddsAHolderOnlyToPacksFetchedByThemselves() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1"), "rideA").hold("rideB", listOf(a, PackRef("it", "l1-9")))
        assertEquals(2, ledger.count(a))
        // l1-9 was downloaded by hand: never in the ledger, never removed.
        assertEquals(0, ledger.count(PackRef("it", "l1-9")))
        assertTrue(AutoData.removable(ledger.releaseAll(), emptySet(), installed).none { it.pack == "l1-9" })
    }

    @Test
    fun keptRoutesAndHomeProtectReleasedPacks() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-2"), "rideA").fetched("alps", listOf("l1-3"), "rideA").release("rideA")
        assertEquals(listOf(a, c), AutoData.removable(ledger, keep = setOf(b), installed))
    }

    @Test
    fun packsNoLongerOnThePhoneAreNotRemovedAgain() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-7"), "rideA").releaseAll()
        assertEquals(listOf(a), AutoData.removable(ledger, emptySet(), installed))
    }

    @Test
    fun forgetAfterDeleteAndNewBuild() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-2"), "x").fetched("alps", listOf("l1-3"), "x")
        assertEquals(listOf(c), ledger.forgetArea("it").packs.map { PackRef(it.area, it.id) })
        assertEquals(setOf(b, c), ledger.forget(listOf(a)).packs.map { PackRef(it.area, it.id) }.toSet())
    }

    @Test
    fun fetchedTwiceIsOnePack() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1"), "x").fetched("it", listOf("l1-1"), "x")
        assertEquals(1, ledger.packs.size)
        assertEquals(1, ledger.count(a))
    }

    @Test
    fun ledgerFile() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1"), "open").fetched("alps", listOf("l1-3"), "open").release("open")
        assertEquals(ledger, AutoDataLedger.decode(ledger.encode()))
        // A broken file deletes nothing.
        assertEquals(AutoDataLedger(), AutoDataLedger.decode("{not json"))
        assertEquals(AutoDataLedger(), AutoDataLedger.decode(null))
    }

    // --- What stays after a ride is closed ---

    private val day = 24L * 60 * 60 * 1000
    private val now = 1_800_000_000_000L

    private fun saved(id: String, savedAt: Long, ridden: List<Long> = emptyList(), vararg stops: LatLon) = SavedRide(
        id = id,
        name = id,
        savedAt = savedAt,
        km = 10.0,
        source = "PLANNED",
        stops = stops.map { SavedStop(null, it.lat, it.lon) },
        ridden = ridden,
    )

    @Test
    fun upcomingRidesKeepTheirData() {
        val upcoming = saved("next", now - 3 * day, emptyList(), bari, taranto)
        val done = saved("done", now - 3 * day, listOf(now - day), naples, bari)
        val forgotten = saved("old", now - (AutoData.KEEP_DAYS + 1) * day, emptyList(), naples, taranto)
        val routes = AutoData.keptRoutes(listOf(upcoming, done, forgotten), open = null, now = now)
        assertEquals(listOf(listOf(bari, taranto)), routes)
        // The ride still on screen keeps its data too.
        assertEquals(2, AutoData.keptRoutes(listOf(upcoming), open = listOf(naples, bari), now = now).size)
    }

    @Test
    fun homeIsWhereMostRidesStart() {
        assertNull(AutoData.home(listOf(bari)))
        assertNull(AutoData.home(listOf(bari, naples)))
        val home = assertNotNull(AutoData.home(listOf(bari, LatLon(41.2, 16.6), naples)))
        assertEquals(41, floor(home.lat).toInt())
        assertEquals(16, floor(home.lon).toInt())
    }

    @Test
    fun sampleKeepsEnds() {
        val line = (0 until 1000).map { LatLon(40.0 + it / 1000.0, 16.0) }
        val s = AutoData.sample(line, 60)
        assertEquals(60, s.size)
        assertEquals(line.first(), s.first())
        assertEquals(line.last(), s.last())
        assertEquals(line.take(5), AutoData.sample(line.take(5), 60))
    }

    @Test
    fun areaIdsOfADownload() {
        val part = CellsDownload(italy, italy.packs.take(2), wipe = false, area = "it")
        assertEquals(listOf("it"), part.areaIds())
        val across = AreasDownload(listOf(part, CellsDownload(italy, emptyList(), wipe = false, area = "alps", release = "routing-alps")), emptyList())
        assertEquals(listOf("it"), across.areaIds())
    }
}
