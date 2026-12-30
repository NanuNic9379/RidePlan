package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.MobileDownloads
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.SavedStop
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
        val keep = AutoData.keep(local, listOf(listOf(bari, taranto)))
        assertTrue(PackRef("it", cell(16, 41)) in keep)
        // Not on the phone: nothing to keep.
        assertFalse(PackRef("it", cell(17, 40)) in keep)
        // No ride open: nothing is kept, not even a usual area (#521).
        assertTrue(AutoData.keep(listOf(LocalArea("it", italy, italy.packs.map { it.id }.toSet())), emptyList()).isEmpty())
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

    // --- Plan for the background download ---

    private val roomy = 10_000_000_000L

    private fun plan(
        enabled: Boolean = true,
        metered: Boolean = false,
        mobile: MobileDownloads = MobileDownloads.SMALL,
        wifiOnly: Boolean = true,
        missing: Long = 200_000_000,
        free: Long = roomy,
    ) = AutoData.plan(enabled, metered, mobile, wifiOnly, missing, free)

    @Test
    fun nothingMissingIsReadyEvenWithTheSwitchOff() {
        assertEquals(AutoData.Plan.READY, plan(missing = 0))
        assertEquals(AutoData.Plan.READY, plan(enabled = false, missing = 0))
    }

    @Test
    fun switchOffFallsBackToTheManualCard() {
        assertEquals(AutoData.Plan.MANUAL, plan(enabled = false))
        assertEquals(AutoData.Plan.MANUAL, plan(enabled = false, free = 1_000))
    }

    @Test
    fun wifiDownloadsAnySize() {
        assertEquals(AutoData.Plan.DOWNLOAD, plan(missing = 900_000_000))
    }

    @Test
    fun mobileUnderTheThresholdDownloadsOverItWaits() {
        assertEquals(AutoData.Plan.DOWNLOAD, plan(metered = true, missing = AutoData.SMALL_BYTES))
        assertEquals(AutoData.Plan.WAIT_WIFI, plan(metered = true, missing = AutoData.SMALL_BYTES + 1))
        assertEquals(AutoData.Plan.WAIT_WIFI, plan(metered = true, mobile = MobileDownloads.NEVER, missing = 1))
    }

    @Test
    fun wifiOnlyKeepsBigDownloadsOffMobileData() {
        assertEquals(AutoData.Plan.WAIT_WIFI, plan(metered = true, mobile = MobileDownloads.ALWAYS, wifiOnly = true, missing = 500_000_000))
        assertEquals(AutoData.Plan.DOWNLOAD, plan(metered = true, mobile = MobileDownloads.ALWAYS, wifiOnly = false, missing = 500_000_000))
    }

    @Test
    fun noRoomBeatsEveryNetworkRule() {
        assertEquals(AutoData.Plan.NO_SPACE, plan(free = 250_000_000))
        assertEquals(AutoData.Plan.NO_SPACE, plan(metered = true, missing = 500_000_000, free = 300_000_000))
        // Unknown free space is not a reason to refuse.
        assertEquals(AutoData.Plan.DOWNLOAD, plan(free = -1))
    }

    // --- Saved rides keep their data until their day ---

    private fun ride(id: String, date: Int?) = SavedRide(id = id, name = null, savedAt = 0L, km = 0.0, source = "test", stops = emptyList(), date = date)

    @Test
    fun savedRidesKeepDataUntilTheirDayPasses() {
        val rides = listOf(ride("a", 100), ride("b", 99), ride("c", null), ride("d", 500))
        assertEquals(setOf("ride:a", "ride:c", "ride:d"), AutoData.savedHolders(rides, today = 100))
    }

    @Test
    fun appStartKeepsSavedHoldersOnly() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1"), AutoData.savedHolder("a"))
            .hold(AutoData.OPEN_RIDE, listOf(a)).hold(AutoData.NAVIGATION, listOf(a))
        assertEquals(setOf("ride:a"), ledger.releaseAll().packs.single().holders)
    }

    @Test
    fun aNewBuildKeepsWhoNeedsEachPack() {
        // l1-1 is held by ride b, own was downloaded by the rider, l1-9 is not in the new build any more.
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-9"), "ride:b").fetched("alps", listOf("l1-9"), "ride:b")
        val before = setOf("l1-1", "l1-9", "own")
        val next = ledger.replaced("it", before, now = setOf("l1-1", "own", "l1-2", "early"), asked = setOf("l1-1", "l1-2", "own"), holder = "ride:a")
        assertEquals(setOf("ride:a", "ride:b"), next.packs.single { it.area == "it" && it.id == "l1-1" }.holders)
        assertEquals(setOf("l1-1", "l1-2", "early"), next.packs.filter { it.area == "it" }.map { it.id }.toSet())
        assertEquals(1, next.packs.count { it.area == "alps" })
        // The rider asked for it: what they asked for is theirs, the rest stays with who holds it.
        val asked = ledger.replaced("it", before, now = before - "l1-9", asked = setOf("own"), holder = null)
        assertEquals(listOf("l1-1"), asked.packs.filter { it.area == "it" }.map { it.id })
    }

    @Test
    fun passedOrDeletedRidesReleaseTheirPacks() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-2"), AutoData.savedHolder("a"))
            .hold(AutoData.savedHolder("b"), listOf(a))
        val next = ledger.releaseSavedExcept(setOf("ride:b"))
        assertEquals(setOf("ride:b"), next.packs.first { it.id == "l1-1" }.holders)
        assertTrue(next.packs.first { it.id == "l1-2" }.holders.isEmpty())
        // Then the pack no ride needs is removable, the held one is not.
        val gone = AutoData.removable(next, emptySet(), mapOf("it" to setOf("l1-1", "l1-2")))
        assertEquals(listOf(PackRef("it", "l1-2")), gone)
    }

    @Test
    fun arrivalReleasesTheRideAtOnceWhateverItsDay() {
        val installedNow = mapOf("it" to setOf("l1-1"))
        for (date in listOf(100, 500, null)) {
            val ledger = AutoDataLedger().fetched("it", listOf("l1-1"), AutoData.savedHolder("a"))
            // Still held before arrival: nothing to remove.
            assertTrue(AutoData.removable(ledger, emptySet(), installedNow).isEmpty())
            val after = ledger.arrived("a")
            assertEquals(listOf(PackRef("it", "l1-1")), AutoData.removable(after, emptySet(), installedNow), "date $date")
        }
    }

    @Test
    fun stoppingBeforeArrivalKeepsThePacksUntilTheDayAfter() {
        val installedNow = mapOf("it" to setOf("l1-1"))
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1"), AutoData.savedHolder("a"))
        val ride = ride("a", 100)
        // Navigation ended early: only the open-ride holders go, the saved ride's holder stays.
        val stopped = ledger.release(AutoData.NAVIGATION).release(AutoData.OPEN_RIDE)
        // On the day itself, and with no day at all, the packs stay.
        for (today in listOf(99, 100)) {
            val live = AutoData.savedHolders(listOf(ride), today)
            assertTrue(AutoData.removable(stopped.releaseSavedExcept(live), emptySet(), installedNow).isEmpty())
        }
        val undated = AutoData.savedHolders(listOf(ride("a", null)), today = 100_000)
        assertTrue(AutoData.removable(stopped.releaseSavedExcept(undated), emptySet(), installedNow).isEmpty())
        // The day after, they go.
        val live = AutoData.savedHolders(listOf(ride), today = 101)
        assertEquals(listOf(PackRef("it", "l1-1")), AutoData.removable(stopped.releaseSavedExcept(live), emptySet(), installedNow))
    }

    // --- Arrived: not fetched again that day ---

    @Test
    fun arrivedRideIsSkippedForTheDayUntilChanged() {
        val r = ride("a", 100)
        val marks = ArrivalMarks().arrived(r, today = 100)
        assertTrue(marks.skips(r, 100))
        // Another day, or another ride, is not skipped.
        assertFalse(marks.skips(r, 101))
        assertFalse(marks.skips(ride("b", 100), 100))
        // A change of day or of stops makes it a different ride: the mark no longer applies.
        assertFalse(marks.skips(r.copy(date = 101), 100))
        val moved = r.copy(stops = listOf(io.github.nanunic9379.rideplan.profile.SavedStop(null, 1.0, 2.0)))
        assertFalse(marks.skips(moved, 100))
    }

    @Test
    fun arrivalMarksSurviveEncodingAndAreCleaned() {
        val r = ride("a", 100)
        val marks = ArrivalMarks().arrived(r, 100).arrived(ride("gone", 100), 100)
        assertEquals(marks, ArrivalMarks.decode(marks.encode()))
        assertEquals(setOf("a"), marks.pruned(listOf(r), 100).marks.keys)
        assertTrue(marks.pruned(listOf(r), 101).marks.isEmpty())
        assertTrue(ArrivalMarks.decode("junk;;a|x|1").marks.isEmpty())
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
    fun theOpenRidesPacksProtectReleasedPacks() {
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

    // --- One cleanup pass: what goes, what only leaves the ledger ---

    @Test
    fun cleanupDeletesReleasedAndDropsMissing() {
        // l1-7 is in the ledger but not installed: a download killed midway, or deleted by hand.
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-2", "l1-7"), "open").release("open")
        val plan = AutoData.cleanup(ledger, keep = setOf(b), installed = installed)
        assertEquals(listOf(a), plan.delete)
        assertEquals(listOf(PackRef("it", "l1-7")), plan.drop)
    }

    @Test
    fun cleanupLeavesPacksBeingInstalled() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-7"), "open").releaseAll()
        val plan = AutoData.cleanup(ledger, emptySet(), installed, busy = setOf(a, PackRef("it", "l1-7")))
        assertTrue(plan.isEmpty)
    }

    @Test
    fun cleanupIsIdempotent() {
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-7"), "open").fetched("alps", listOf("l1-3"), "open").releaseAll()
        val first = AutoData.cleanup(ledger, emptySet(), installed)
        assertEquals(listOf(a, c), first.delete)
        // After the pass: the deleted packs left the phone and the ledger.
        val after = ledger.forget(first.delete + first.drop)
        val left = mapOf("it" to setOf("l1-2", "l1-9"), "alps" to emptySet<String>())
        assertTrue(AutoData.cleanup(after, emptySet(), left).isEmpty)
        assertTrue(after.packs.isEmpty())
    }

    @Test
    fun heldPacksSurviveACleanupPass() {
        // A navigation (the ride on screen) still holds the pack: nothing goes, nothing is dropped.
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1"), "open")
        assertTrue(AutoData.cleanup(ledger, emptySet(), installed).isEmpty)
    }

    @Test
    fun adoptedPacksAreNeverCleaned() {
        // The rider pressed the download button: the packs are theirs now.
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1", "l1-2"), "open").adopt(listOf(a)).releaseAll()
        assertEquals(listOf(b), AutoData.cleanup(ledger, emptySet(), installed).delete)
        assertEquals(0, ledger.count(a))
    }

    @Test
    fun closingARideFreesWhatNothingNeedsButNotTheRidersOwn() {
        val btCells = italy.touched(listOf(bari, taranto)).map { it.id }
        val naCells = italy.touched(listOf(naples, LatLon(40.9, 14.5))).map { it.id }
        // The rider downloaded one more cell by hand (l1 at 12,37): never in the ledger.
        val own = cell(12, 37)
        val local = listOf(LocalArea("it", italy, (btCells + naCells + own).toSet()))
        val ledger = AutoDataLedger().fetched("it", btCells, "open").fetched("it", naCells, "open").releaseAll()
        val inst = mapOf("it" to local.single().installed)
        fun pass(open: List<LatLon>?) = AutoData.cleanup(ledger, AutoData.keep(local, listOfNotNull(open)), inst)

        // Bari-Taranto still on screen: what it needs stays, the rest goes.
        val gone = pass(listOf(bari, taranto)).delete.map { it.pack }.toSet()
        assertEquals((naCells - btCells.toSet()).toSet(), gone)
        // Nothing open, and saved rides keep nothing (#521): everything fetched by itself goes.
        val all = pass(null).delete.map { it.pack }.toSet()
        assertEquals((btCells + naCells).toSet(), all)
        assertFalse(own in all)
    }

    @Test
    fun navigationPacksGoWhenItEndsEvenIfTheRideStaysOpen() {
        // Fetched ahead for the navigation only: released at its end, nothing of the open ride needs them.
        val ledger = AutoDataLedger().fetched("it", listOf("l1-1"), AutoData.NAVIGATION).fetched("it", listOf("l1-2"), AutoData.OPEN_RIDE)
        val ended = ledger.release(AutoData.NAVIGATION)
        assertEquals(listOf(a), AutoData.removable(ended, emptySet(), installed))
        // A pack both used: it stays for the open ride.
        val shared = ledger.hold(AutoData.NAVIGATION, listOf(b)).release(AutoData.NAVIGATION)
        assertEquals(listOf(a), AutoData.removable(shared, emptySet(), installed))
        assertEquals(1, shared.count(b))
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

    // --- Multi-day trips keep their data to the last day; GPX tracks are planned along the track ---

    private fun trip(id: String, date: Int, overnights: Int) = SavedRide(
        id = id, name = null, savedAt = 0L, km = 0.0, source = "GPX", date = date,
        stops = (0..overnights + 1).map { i ->
            SavedStop(null, 40.0 + i * 0.5, 16.0, overnight = i in 1..overnights)
        },
    )

    @Test
    fun oneDayRideLosesDataAfterItsDay() {
        val ride = trip("a", 100, overnights = 0)
        assertEquals(1, AutoData.days(ride))
        assertEquals(setOf("ride:a"), AutoData.savedHolders(listOf(ride), today = 100))
        assertEquals(emptySet(), AutoData.savedHolders(listOf(ride), today = 101))
    }

    @Test
    fun threeDayRideKeepsDataUntilItsThirdDay() {
        val ride = trip("a", 100, overnights = 2)
        assertEquals(3, AutoData.days(ride))
        assertEquals(102, AutoData.lastDay(ride))
        for (today in 100..102) assertEquals(setOf("ride:a"), AutoData.savedHolders(listOf(ride), today), "day $today")
        assertEquals(emptySet(), AutoData.savedHolders(listOf(ride), today = 103))
    }

    @Test
    fun trackWithTwoStopsIsPlannedAlongTheBend() {
        // Start and end on the same latitude; the track dips 300 km south in between.
        val a = LatLon(40.5, 12.5)
        val b = LatLon(40.5, 17.5)
        val bend = (0..20).map { i ->
            val t = i / 20.0
            LatLon(40.5 - 3.0 * (1 - kotlin.math.abs(2 * t - 1)), 12.5 + 5.0 * t)
        }
        val ride = io.github.nanunic9379.rideplan.ride.Ride(
            "tet", bend, listOf(io.github.nanunic9379.rideplan.ride.Stop(null, a), io.github.nanunic9379.rideplan.ride.Stop(null, b)),
            io.github.nanunic9379.rideplan.ride.Ride.Source.GPX,
        )
        val straight = italy.touched(listOf(a, b)).map { it.id }.toSet()
        val along = italy.touched(AutoData.planPoints(ride)).map { it.id }.toSet()
        assertFalse(cell(15, 37) in straight)
        assertTrue(cell(15, 37) in along)
        assertTrue(cell(12, 40) in along && cell(17, 40) in along)
        // Without a line the stops are used, as before.
        assertEquals(listOf(a, b), AutoData.planPoints(ride.copy(track = emptyList())))
    }

    @Test
    fun navigationDetailsWaitForWifiOnlyWhenAsked() {
        // Wi-Fi only (#898): a metered network holds them back, an unmetered one lets them through.
        assertFalse(AutoData.detailsAllowed(wifiOnly = true, metered = true))
        assertTrue(AutoData.detailsAllowed(wifiOnly = true, metered = false))
        // Without the rule the usual mobile-data limit decides.
        assertTrue(AutoData.detailsAllowed(wifiOnly = false, metered = true))
        assertTrue(AutoData.detailsAllowed(wifiOnly = false, metered = false))
    }

    @Test
    fun detailsWifiOnlyIsOnByDefault() {
        assertTrue(io.github.nanunic9379.rideplan.profile.AppSettings().deferDetailsWifiOnly)
    }

    @Test
    fun detailsStatusPercent() {
        assertEquals(41, RoadDataStatus.Details(38_000_000, 91_000_000).percent)
        assertEquals(0, RoadDataStatus.Details(10, 0).percent)
        assertEquals(100, RoadDataStatus.Details(200, 100).percent)
    }
}
