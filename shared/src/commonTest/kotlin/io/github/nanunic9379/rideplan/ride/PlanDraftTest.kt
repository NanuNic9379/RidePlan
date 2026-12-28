package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.route.RouteInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PlanDraftTest {
    private val como = LatLon(45.81, 9.08)
    private val menaggio = LatLon(46.02, 9.24)
    private val colico = LatLon(46.13, 9.37)
    private val lecco = LatLon(45.85, 9.39)

    @Test
    fun tapsMakeStartThenStopsAtTheEnd() {
        val d = PlanDraft().withTap(como).withTap(menaggio).withTap(colico)
        assertEquals(listOf(como, menaggio, colico), d.points)
        // Start and finish are stops, the points in between exact pass-throughs.
        assertEquals(listOf(Stop.Kind.STOP, Stop.Kind.VIA, Stop.Kind.STOP), d.stops.map { it.kind })
        assertTrue(d.stops.all { it.name == null })
        // Tapping the last point again (a double tap) adds nothing.
        assertSame(d, d.withTap(colico))
    }

    @Test
    fun aPlaceFoundByNameGoesWhereItAddsTheLeastDetour() {
        // Menaggio lies between Como and Colico: it goes in the middle, with its name.
        val d = PlanDraft().withTap(como).withTap(colico).withPlaceAtBest("Menaggio", menaggio)
        assertEquals(listOf(como, menaggio, colico), d.points)
        assertEquals(listOf(null, "Menaggio", null), d.placeNames)
        // Beyond the last stop: added at the end.
        val e = PlanDraft().withTap(como).withTap(menaggio).withPlaceAtBest("Colico", colico)
        assertEquals(listOf(como, menaggio, colico), e.points)
        // A round trip keeps its finish last.
        val loop = PlanDraft().withTap(como).withTap(colico).withRoundTrip().withPlaceAtBest("Lecco", lecco)
        assertEquals(listOf(como, lecco, colico, como), loop.points)
        // With no start yet it is simply the start; one step back with "Undo last".
        val first = PlanDraft().withPlaceAtBest("Como", como)
        assertEquals(listOf(como), first.points)
        assertEquals(listOf(como, colico), d.undone().points)
    }

    @Test
    fun theChosenBikeGoesToTheRide() {
        val d = PlanDraft(bikeId = "s").withTap(como).withTap(menaggio)
        assertEquals("s", d.ride().bikeId)
        assertNull(PlanDraft().withTap(como).withTap(menaggio).ride().bikeId)
    }

    @Test
    fun aRouteNeedsTwoPoints() {
        val one = PlanDraft().withTap(como)
        assertFalse(one.canFinish)
        assertFalse(one.ride().needsRoute)
        assertFalse(one.canRoundTrip)
        val two = one.withTap(menaggio)
        assertTrue(two.canFinish)
        assertTrue(two.ride().needsRoute)
        assertEquals(Ride.Source.PLANNED, two.ride().source)
    }

    @Test
    fun roundTripAddsTheStartAgain() {
        val d = PlanDraft().withTap(como).withTap(menaggio).withTap(lecco).withRoundTrip()
        assertEquals(listOf(como, menaggio, lecco, como), d.points)
        assertTrue(d.isRoundTrip)
        assertFalse(d.canRoundTrip)
        assertSame(d, d.withRoundTrip())
        assertEquals(Stop.Kind.STOP, d.stops.last().kind)
    }

    @Test
    fun undoGoesBackOneChangeAtATime() {
        val d = PlanDraft().withTap(como).withTap(menaggio).withRoundTrip().withMoved(1, colico)
        assertEquals(listOf(como, colico, como), d.points)
        val u1 = d.undone()
        assertEquals(listOf(como, menaggio, como), u1.points)
        val u2 = u1.undone()
        assertEquals(listOf(como, menaggio), u2.points)
        val empty = u2.undone().undone()
        assertEquals(emptyList(), empty.points)
        assertFalse(empty.canUndo)
        assertSame(empty, empty.undone())
        assertFalse(PlanDraft().canUndo)
    }

    @Test
    fun undoHistoryIsCapped() {
        var d = PlanDraft()
        repeat(PlanDraft.MAX_UNDO + 10) { d = d.withTap(LatLon(45.0 + it / 1000.0, 9.0)) }
        var steps = 0
        while (d.canUndo) { d = d.undone(); steps++ }
        assertEquals(PlanDraft.MAX_UNDO, steps)
        assertEquals(10, d.points.size)
    }

    @Test
    fun myPositionBecomesTheStart() {
        val empty = PlanDraft().withStartHere(como)
        assertEquals(listOf(como), empty.points)
        val later = PlanDraft().withTap(menaggio).withStartHere(como)
        assertEquals(listOf(como, menaggio), later.points)
        assertSame(later, later.withStartHere(como))
        assertEquals(listOf(menaggio), later.undone().points)
    }

    @Test
    fun searchedPlacesKeepNamesThroughDraftEditsAndUndo() {
        val d = PlanDraft().withPlace("Como", como).withPlace("Menaggio", menaggio).withPlace("Colico", colico)
        assertEquals(listOf("Como", "Menaggio", "Colico"), d.stops.map { it.name })
        val moved = d.withReordered(2, 1)
        assertEquals(listOf("Como", "Colico", "Menaggio"), moved.stops.map { it.name })
        assertEquals(listOf("Como", "Menaggio", "Colico"), moved.undone().stops.map { it.name })
    }

    @Test
    fun editsOnTheMapReuseTheStopTools() {
        val d = PlanDraft().withTap(como).withTap(menaggio).withTap(colico)
        assertEquals(listOf(como, colico, menaggio), d.withReordered(2, 1).points)
        // While planning even the start can go.
        assertEquals(listOf(menaggio, colico), d.withRemoved(0).points)
        assertSame(d, d.withRemoved(5))
        assertSame(d, d.withMoved(1, menaggio))
        assertSame(d, d.withReordered(1, 1))
    }

    @Test
    fun nameIsAppliedOnlyWhenDone() {
        val d = PlanDraft().withTap(como).withTap(menaggio).withName("  Lake Como  ")
        assertNull(d.ride().name)
        val routed = d.ride().copy(track = listOf(como, menaggio), route = RouteInfo(30.0, 2400.0, "it", "2026-11-23", "test"))
        val done = d.finished(routed)
        assertEquals("Lake Como", done.name)
        // The route already computed stays.
        assertEquals(routed.track, done.track)
        // No name: the very same ride, so a route still being calculated lands on it.
        val plain = PlanDraft().withTap(como).withTap(menaggio)
        val ride = plain.ride()
        assertSame(ride, plain.finished(ride))
        assertEquals("Como - Menaggio", plain.finished(ride, "Como - Menaggio").name)
        assertEquals("Custom", plain.withName(" Custom ").finished(ride, "Como - Menaggio").name)
        assertEquals(PlanDraft.MAX_NAME, PlanDraft().withName("x".repeat(200)).name.length)
    }

    @Test
    fun aLoopReplacesTheStopsAndOnlyPassesNearItsWaypoints() {
        val start = PlanDraft().withPlace("Como", como)
        val d = start.withLoop(listOf(como, menaggio, colico, lecco, como))
        assertEquals(listOf(como, menaggio, colico, lecco, como), d.points)
        assertEquals(listOf(Stop.Kind.STOP, Stop.Kind.PASS, Stop.Kind.PASS, Stop.Kind.PASS, Stop.Kind.STOP), d.stops.map { it.kind })
        // Start and finish keep the start's name.
        assertEquals(listOf("Como", null, null, null, "Como"), d.stops.map { it.name })
        assertTrue(d.isRoundTrip)
        // One "Undo last" takes the whole loop back.
        assertEquals(start.points, d.undone().points)
        assertTrue(d.undone().passing.isEmpty())
        // Too short to be a loop: nothing changes.
        assertSame(start, start.withLoop(listOf(como, como)))
    }

    @Test
    fun aRemovedWaypointLeavesTheOthersPassing() {
        val d = PlanDraft().withTap(como).withLoop(listOf(como, menaggio, colico, como)).withRemoved(1)
        assertEquals(setOf(colico), d.passing)
        assertEquals(listOf(Stop.Kind.STOP, Stop.Kind.PASS, Stop.Kind.STOP), d.stops.map { it.kind })
    }

    @Test
    fun theStartMoves() {
        assertEquals(listOf(como), PlanDraft().withStart(como).points)
        val d = PlanDraft().withPlace("Como", como).withStart(lecco, "Lecco")
        assertEquals(listOf(lecco), d.points)
        assertEquals("Lecco", d.stops.first().name)
        assertSame(d, d.withStart(lecco))
        assertEquals(listOf(como), d.undone().points)
    }

    @Test
    fun plannedRidesKeepTheirSourceWhenSaved() {
        val ride = PlanDraft().withTap(como).withTap(menaggio).ride()
        assertEquals(Ride.Source.PLANNED, SavedRide.from(ride, "p", 1).toRide().source)
    }

    @Test
    fun aPointCanBeAStopOrOnlyPassedThrough() {
        val d = PlanDraft().withTap(como).withPlace("Menaggio", menaggio).withTap(lecco).withTap(colico)
        assertEquals(listOf(Stop.Kind.STOP, Stop.Kind.STOP, Stop.Kind.VIA, Stop.Kind.STOP), d.stops.map { it.kind })
        val changed = d.withStopHere(1, false).withStopHere(2, true)
        assertEquals(listOf(Stop.Kind.STOP, Stop.Kind.PASS, Stop.Kind.STOP, Stop.Kind.STOP), changed.stops.map { it.kind })
        // It follows the point, and Undo takes it back.
        assertEquals(Stop.Kind.PASS, changed.withReordered(1, 2).stops[2].kind)
        assertEquals(Stop.Kind.VIA, changed.undone().stops[2].kind)
        assertEquals(Stop.Kind.PASS, changed.withMoved(1, LatLon(46.03, 9.25)).stops[1].kind)
        // Start and finish are always stops; the same choice again changes nothing.
        assertEquals(d, d.withStopHere(0, false).withStopHere(3, false).withStopHere(1, true))
        // The other way round leaves an unnamed point where it was: passed exactly there.
        assertEquals(Stop.Kind.VIA, changed.withStopHere(2, false).stops[2].kind)
    }
}
