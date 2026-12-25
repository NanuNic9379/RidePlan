package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LazyPiecesTest {
    /** A road going east along the equator; 1 degree is about 111 km. */
    private fun east(km: Int) = (0..km).map { LatLon(0.0, it / 111.32) }

    private fun pack(id: String, lon0: Double, lon1: Double) =
        RoutingPack(id, 2, listOf(lon0, -0.5, lon1, 0.5), "$id.zip", 1, 1, "x")

    @Test
    fun stopsFallAlongTheTrackInOrder() {
        val road = east(300)
        val km = LazyPieces.stopKms(road, listOf(road[0], road[100], road[300]))
        assertEquals(0.0, km[0], 0.5)
        assertEquals(100.0, km[1], 1.0)
        assertEquals(300.0, km[2], 1.0)
    }

    @Test
    fun aLoopKeepsTheOrderOfItsStops() {
        val out = east(100)
        val loop = out + out.reversed()
        val km = LazyPieces.stopKms(loop, listOf(loop.first(), loop[100], loop.last()))
        assertTrue(km[1] in 99.0..101.0)
        assertTrue(km[2] > 190.0)
    }

    @Test
    fun piecesEndAtTheStopsAndTheTrackEnd() {
        assertEquals(listOf(120.0, 300.0, 400.0), LazyPieces.pieceEnds(listOf(0.0, 120.0, 300.0, 400.0), 400.0))
        assertEquals(listOf(50.0), LazyPieces.pieceEnds(emptyList(), 50.0))
    }

    @Test
    fun departureTakesTheFirstPieceAndTheSecondOnlyWhenTheFirstIsShort() {
        assertEquals(0.0, LazyPieces.departureEndKm(emptyList()))
        assertEquals(300.0, LazyPieces.departureEndKm(listOf(300.0, 500.0)))
        assertEquals(150.0, LazyPieces.departureEndKm(listOf(150.0, 500.0)))
        assertEquals(400.0, LazyPieces.departureEndKm(listOf(100.0, 400.0, 900.0)))
        assertEquals(100.0, LazyPieces.departureEndKm(listOf(100.0)))
    }

    @Test
    fun lookaheadIsAtLeast150KmAlongTheRoute() {
        val ends = listOf(100.0, 400.0, 900.0)
        // Before leaving: the departure pieces (400), further than 150 ahead.
        assertEquals(400.0, LazyPieces.windowEndKm(0.0, ends))
        // On the road: 150 km ahead of the rider.
        assertEquals(650.0, LazyPieces.windowEndKm(500.0, ends))
        // Charging on an unmetered network: 400 km ahead.
        assertEquals(900.0, LazyPieces.windowEndKm(500.0, ends, prefetch = true))
    }

    @Test
    fun theWindowLimitsWhichStretchIsNext() {
        val s = BackgroundData.stretches(east(400))
        val window = LazyPieces.windowEndKm(0.0, listOf(100.0, 400.0).let { listOf(300.0, 400.0) })
        val next = BackgroundData.next(s, emptySet(), 0.0, metered = false, onMobile = true, windowEndKm = window)
        assertEquals(0, next?.index)
        val allNear = s.filter { it.fromKm <= window }.map { it.index }.toSet()
        assertNull(BackgroundData.next(s, allNear, 0.0, metered = false, onMobile = true, windowEndKm = window))
        // Without a window (the switch off) the rest is still fetched.
        assertTrue(BackgroundData.next(s, allNear, 0.0, metered = false, onMobile = true) != null)
    }

    @Test
    fun aCellFarBehindIsFreeable() {
        assertTrue(LazyPieces.freeable(lastKm = 100.0, progressKm = 200.0, ended = false, shared = false, pinned = false))
    }

    @Test
    fun aCellWithin50KmBehindStaysForATurnaround() {
        assertFalse(LazyPieces.freeable(lastKm = 160.0, progressKm = 200.0, ended = false, shared = false, pinned = false))
        // Ride ended: every ridden cell goes.
        assertTrue(LazyPieces.freeable(lastKm = 160.0, progressKm = 200.0, ended = true, shared = false, pinned = false))
    }

    @Test
    fun sharedOrPinnedCellsAreKeptEvenWhenTheRideEnded() {
        assertFalse(LazyPieces.freeable(10.0, 500.0, ended = true, shared = true, pinned = false))
        assertFalse(LazyPieces.freeable(10.0, 500.0, ended = true, shared = false, pinned = true))
        assertFalse(LazyPieces.freeable(null, 500.0, ended = true, shared = false, pinned = false))
    }

    @Test
    fun riddenListsOnlyHeldPacksNotSharedNotPinnedAndBehind() {
        val road = east(400)
        val cells = RoutingCells("b", "d", "v", listOf(
            pack("l2-a", -0.1, 0.9),   // km 0..100: behind
            pack("l2-b", 1.0, 2.0),    // km 111..222: behind, but shared
            pack("l2-c", 2.0, 3.0),    // km 222..334: pinned
            pack("l2-d", 3.0, 3.6),    // km 334..400: ahead
            pack("l2-e", -0.1, 0.9).let { it.copy(id = "l2-notheld") },
        ), format = 2)
        val held = setOf("l2-a", "l2-b", "l2-c", "l2-d")
        val out = LazyPieces.ridden(cells, road, held, keep = setOf("l2-b"), progressKm = 390.0, ended = false, pinned = setOf("l2-c"))
        assertEquals(listOf("l2-a"), out.map { it.id })
        // At the end of the ride only shared, pinned and unheld stay.
        val end = LazyPieces.ridden(cells, road, held, keep = setOf("l2-b"), progressKm = 400.0, ended = true, pinned = setOf("l2-c"))
        assertEquals(listOf("l2-a", "l2-d"), end.map { it.id })
    }

    @Test
    fun aLoopKeepsTheCellsTheReturnLegStillNeeds() {
        val out = east(200)
        val loop = out + out.reversed()
        val cells = RoutingCells("b", "d", "v", listOf(pack("l2-start", -0.1, 0.5)), format = 2)
        // Halfway round the loop (km 200) the start cell is ahead again at km ~400.
        val mid = LazyPieces.ridden(cells, loop, setOf("l2-start"), emptySet(), progressKm = 200.0, ended = false)
        assertTrue(mid.isEmpty())
    }

    @Test
    fun ledgerReleasesOnlyTheNavigationHold() {
        val a = PackRef("it", "p1")
        val ledger = AutoDataLedger().fetched("it", listOf("p1", "p2"), AutoData.NAVIGATION)
            .hold(AutoData.savedHolder("r1"), listOf(a))
        val after = ledger.releaseFrom(AutoData.NAVIGATION, listOf(a))
        assertEquals(1, after.count(a))
        assertEquals(1, after.count(PackRef("it", "p2")))
        assertEquals(0, ledger.releaseFrom(AutoData.NAVIGATION, listOf(PackRef("it", "p2"))).count(PackRef("it", "p2")))
    }
}
