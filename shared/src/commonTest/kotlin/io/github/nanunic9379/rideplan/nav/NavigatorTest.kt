package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.cockpit.EtaInfo
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.RoutingRegion
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.route.ValhallaRoute
import io.github.nanunic9379.rideplan.route.routed
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Test roads near 45°N, 9°E. [north] and [east] are metres from the origin, so positions
 * along the road are easy to read.
 */
class NavigatorTest {
    private val mPerDegLat = 6371008.8 * PI / 180
    private val mPerDegLon = mPerDegLat * cos(45.0 * PI / 180)

    private fun at(north: Double, east: Double = 0.0) = LatLon(45.0 + north / mPerDegLat, 9.0 + east / mPerDegLon)

    private val region = RoutingRegion("test", listOf(8.0, 44.0, 10.0, 46.0), "test.tar.gz", 1, 1, "ab", "2026-11-22T21:00:00Z", "3.9.2")

    /** 3 km north (points every 100 m), right turn, 2 km east: 5 km in all. */
    private val lShape: List<LatLon> = (0..30).map { at(it * 100.0) } + (1..20).map { at(3000.0, it * 100.0) }

    private val depart = Maneuver(1, "Head north.", 0, 30, km = 3.0, seconds = 300.0, verbalPost = "Continue for 3 kilometers.")
    private val right = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.", verbalPost = "Continue for 2 kilometers.")
    private val arrive = Maneuver(4, "You have arrived.", 50, 50)

    private fun routedRide(
        shape: List<LatLon> = lShape,
        stops: List<Stop> = listOf(Stop("Home", shape.first()), Stop("Bar", shape.last())),
        maneuvers: List<Maneuver> = listOf(depart, right, arrive),
        seconds: Double = 500.0,
    ): Ride = Ride("test", emptyList(), stops, Ride.Source.GOOGLE_LINK)
        .routed(ValhallaRoute.Result(shape, 5.0, seconds, maneuvers), region)

    private fun fix(p: LatLon, t: Long, speed: Double = 20.0) = Fix(p, t * 1000, speedMps = speed, accuracyM = 5.0)

    /** Rides the line from [from] to [to] metres in steps of [step], one fix per second. */
    private fun Navigator.ride(points: (Double) -> LatLon, from: Double, to: Double, step: Double = 50.0, t0: Long = 0): List<NavUpdate> {
        val out = ArrayList<NavUpdate>()
        var d = from
        var t = t0
        while (d <= to + 1e-6) {
            out += update(fix(points(d), t++))
            d += step
        }
        return out
    }

    /** The point [d] metres along [lShape]. */
    private fun onL(d: Double) = if (d <= 3000) at(d) else at(3000.0, d - 3000)

    private fun near(expected: Double, actual: Double, tolerance: Double = 3.0) =
        assertTrue(abs(expected - actual) <= tolerance, "expected $expected ± $tolerance, was $actual")

    // RouteLine

    @Test
    fun lineLengthAndSnap() {
        val line = RouteLine(lShape)
        near(5000.0, line.length)
        val s = assertNotNull(line.snap(at(1000.0, 20.0)))
        near(1000.0, s.along)
        near(20.0, s.offset, 0.5)
        // Within a window only that part of the line counts.
        val w = assertNotNull(line.snap(at(3000.0, 1500.0), from = 0.0, to = 1000.0))
        assertTrue(w.along <= 1100)
        assertNull(RouteLine(listOf(at(0.0))).snap(at(0.0)))
    }

    @Test
    fun lineBearing() {
        val line = RouteLine(lShape)
        near(0.0, line.bearingAt(500.0), 0.5)
        near(90.0, line.bearingAt(4000.0), 0.5)
        near(180.0, RouteLine.bearing(at(100.0), at(0.0)), 0.5)
        near(270.0, RouteLine.bearing(at(0.0, 100.0), at(0.0)), 0.5)
    }

    @Test
    fun firstNearKeepsTheFirstPass() {
        // Out and back on the same road: 2 km north, then back.
        val line = RouteLine((0..20).map { at(it * 100.0) } + (19 downTo 0).map { at(it * 100.0) })
        near(4000.0, line.length)
        near(500.0, assertNotNull(line.firstNear(at(500.0, 10.0), 30.0)).along)
        near(3500.0, assertNotNull(line.firstNear(at(500.0, 10.0), 30.0, from = 2100.0)).along)
        assertNull(line.firstNear(at(500.0, 500.0), 30.0))
        // Never before [from]: at the turning point the pass ahead wins.
        near(2050.0, assertNotNull(line.snap(at(1950.0), from = 1980.0)).along)
    }

    /**
     * 3 km north, 200 m east, 3 km south: the bar is by the way back, and the way out passes 200 m from it.
     * The ride passes through a point at 500 m, where the area changes: the arrival of that leg stays there (#1029).
     */
    @Test
    fun aStopIsAtTheEndOfItsLegWhenAPassThroughPointHasAnArrivalToo() {
        val shape = (0..30).map { at(it * 100.0) } + (30 downTo 0).map { at(it * 100.0, 200.0) }
        val stops = listOf(
            Stop("Home", shape.first()),
            Stop(null, at(500.0), kind = Stop.Kind.VIA),
            Stop("Bar", at(1000.0, 200.0)),
            Stop("Lake", shape.last()),
        )
        val maneuvers = listOf(
            depart, arrive.copy(beginIndex = 5, endIndex = 5),
            depart.copy(beginIndex = 5, endIndex = 51), arrive.copy(beginIndex = 51, endIndex = 51),
            depart.copy(beginIndex = 51, endIndex = 61), arrive.copy(beginIndex = 61, endIndex = 61),
        )
        val marks = NavRoute(routedRide(shape, stops, maneuvers)).stops
        near(500.0, marks[0].along)
        near(5200.0, marks[1].along)
        near(6200.0, marks[2].along)
        assertEquals(listOf(false, true, true), marks.map { it.arrival })
    }

    /** The same stop twice in a ride: each one keeps the end of its own leg. */
    @Test
    fun aStopVisitedTwiceKeepsBothPlacesNextToAPassThroughArrival() {
        val shape = (0..20).map { at(it * 100.0) } + (19 downTo 0).map { at(it * 100.0) } + (1..20).map { at(it * 100.0) }
        val bar = Stop("Bar", at(1000.0))
        val stops = listOf(Stop("Home", at(0.0)), bar, Stop(null, at(2000.0), kind = Stop.Kind.VIA), bar, Stop("Lake", at(2000.0)))
        val ends = listOf(10, 20, 30, 60)
        val maneuvers = ends.flatMapIndexed { i, end ->
            listOf(depart.copy(beginIndex = ends.getOrElse(i - 1) { 0 }, endIndex = end), arrive.copy(beginIndex = end, endIndex = end))
        }
        val marks = NavRoute(routedRide(shape, stops, maneuvers)).stops
        listOf(1000.0, 2000.0, 3000.0, 6000.0).forEachIndexed { i, along -> near(along, marks[i].along) }
    }

    /** Through a village, a loop back to its bar, and on: with or without another pass-through point later. */
    @Test
    fun aStopWhereAPassThroughPointIsTooIsAtItsOwnPass() {
        val shape = (0..20).map { at(it * 100.0) } + (19 downTo 10).map { at(it * 100.0) } + (9 downTo 0).map { at(it * 100.0) } + (1..40).map { at(0.0, it * 100.0) }
        val village = at(1000.0)
        fun via(p: LatLon) = Stop(null, p, kind = Stop.Kind.VIA)
        val ends = listOf(10, 30, 80)
        val maneuvers = ends.flatMapIndexed { i, end ->
            listOf(depart.copy(beginIndex = ends.getOrElse(i - 1) { 0 }, endIndex = end), arrive.copy(beginIndex = end, endIndex = end))
        }
        val home = Stop("Home", shape.first())
        val lake = Stop("Lake", shape.last())
        for (later in listOf(emptyList(), listOf(via(at(0.0, 2000.0))))) {
            val marks = NavRoute(routedRide(shape, listOf(home, via(village), Stop("Bar", village)) + later + lake, maneuvers)).stops
            near(1000.0, marks[0].along)
            near(3000.0, marks[1].along)
            near(8000.0, marks.last().along)
        }
    }

    // Navigator

    @Test
    fun startsWithTheFirstInstruction() {
        val nav = Navigator(NavRoute(routedRide()))
        val u = nav.update(fix(at(0.0), 0))
        assertTrue(u.onRoute)
        val start = u.announcements.single() as Announcement.Start
        assertEquals(depart, start.maneuver)
        near(5000.0, start.remainingM)
        assertEquals(right, u.next?.maneuver)
        near(3000.0, assertNotNull(u.distanceToNextM))
        near(5000.0, u.remainingM)
    }

    @Test
    fun turnAnnouncedAtRoadSpeedDistances() {
        val nav = Navigator(NavRoute(routedRide()))
        val turns = nav.ride(::onL, 0.0, 2950.0).flatMap { it.announcements }.filterIsInstance<Announcement.Turn>()
        // At 72 km/h: about 800 m, 300 m and "now" (6 s ahead), each once.
        assertEquals(listOf(Stage.FAR, Stage.NEAR, Stage.NOW), turns.map { it.stage })
        assertTrue(turns.all { it.maneuver == right })
        assertTrue(turns[0].distanceM in 750..800, "${turns[0].distanceM}")
        assertTrue(turns[1].distanceM in 250..300, "${turns[1].distanceM}")
    }

    @Test
    fun announceDistancesGrowWithSpeed() {
        assertEquals(AnnounceDistances(2000.0, 800.0, 180.0), AnnounceDistances.forSpeed(30.0))
        assertEquals(AnnounceDistances(800.0, 300.0, 120.0), AnnounceDistances.forSpeed(20.0))
        assertEquals(AnnounceDistances(400.0, 150.0, 40.0), AnnounceDistances.forSpeed(5.0))
    }

    @Test
    fun spokenDistances() {
        assertEquals(1000, Navigator.spokenDistance(1234.0))
        assertEquals(1000, Navigator.spokenDistance(960.0))
        assertEquals(950, Navigator.spokenDistance(940.0))
        assertEquals(250, Navigator.spokenDistance(274.0))
        assertEquals(50, Navigator.spokenDistance(12.0))
        assertEquals(3000, Navigator.spokenDistance(2600.0))
    }

    @Test
    fun afterTheTurnContinueAndNextManeuver() {
        val nav = Navigator(NavRoute(routedRide()))
        val all = nav.ride(::onL, 0.0, 3100.0)
        val after = all.last()
        assertEquals(arrive, after.next?.maneuver)
        near(1900.0, assertNotNull(after.distanceToNextM))
        near(90.0, assertNotNull(after.bearing), 0.5)
        assertTrue(all.flatMap { it.announcements }.filterIsInstance<Announcement.Continue>().any { it.text == "Continue for 2 kilometers." && (it.distanceM ?: 0.0) > 1000 })
    }

    /**
     * Off the road with no bearing from the receiver (#221): the heading for the new route is the
     * direction the rider moves in (west here), not the old route's (north).
     */
    @Test
    fun offRouteBearingFollowsTheMovement() {
        val nav = Navigator(NavRoute(routedRide()))
        nav.ride(::onL, 0.0, 1000.0)
        var last: NavUpdate? = null
        for (i in 1..10) last = nav.update(fix(at(1000.0, -100.0 * i), 20L + i))
        val off = assertNotNull(last)
        assertTrue(off.offRoute)
        near(270.0, assertNotNull(off.bearing), 1.0)
    }

    @Test
    fun arrivalAtTheFinish() {
        val nav = Navigator(NavRoute(routedRide()))
        val all = nav.ride(::onL, 0.0, 5000.0)
        val arrivals = all.flatMap { it.announcements }.filterIsInstance<Announcement.Arrived>()
        assertEquals(1, arrivals.size)
        assertTrue(arrivals.single().stop.finish)
        assertTrue(all.last().finished)
        // The arrival maneuver is announced ahead but never as "now": the stop says it.
        val toArrival = all.flatMap { it.announcements }.filterIsInstance<Announcement.Turn>().filter { it.maneuver == arrive }
        assertFalse(toArrival.any { it.stage == Stage.NOW })
        assertTrue(toArrival.isNotEmpty())
    }

    @Test
    fun remainingTimeFromManeuvers() {
        val nav = Navigator(NavRoute(routedRide()))
        val u = nav.ride(::onL, 0.0, 1500.0).last()
        near(350.0, assertNotNull(u.remainingSeconds), 1.0)
        near(3500.0, u.remainingM)
    }

    @Test
    fun offRouteAfterSomeSecondsThenRetryAndBack() {
        val nav = Navigator(NavRoute(routedRide()))
        nav.ride(::onL, 0.0, 1000.0, t0 = 0) // t = 0..20 s
        val away = at(1000.0, 200.0)
        val first = nav.update(fix(away, 30))
        assertFalse(first.onRoute)
        assertFalse(first.offRoute) // one fix is not enough
        assertFalse(nav.update(fix(away, 33)).offRoute)
        val off = nav.update(fix(away, 36))
        assertTrue(off.offRoute)
        assertTrue(off.reroute)
        assertEquals(listOf<Announcement>(Announcement.OffRoute(canReroute = true)), off.announcements)
        assertFalse(nav.update(fix(away, 40)).reroute) // computing: wait
        assertTrue(nav.update(fix(away, 56)).reroute) // still away: try again
        // Towards the remaining stops: here only the finish.
        assertEquals(listOf("Bar"), nav.remainingStops().map { it.name })
        val back = nav.update(fix(at(1050.0, 5.0), 60))
        assertTrue(back.onRoute)
        assertFalse(back.offRoute)
        assertTrue(Announcement.BackOnRoute in back.announcements)
    }

    @Test
    fun noisyFixDoesNotLeaveTheRoad() {
        val nav = Navigator(NavRoute(routedRide()))
        nav.ride(::onL, 0.0, 1000.0)
        // 40 m off with 5 m accuracy: still on the road (45 m + accuracy).
        assertTrue(nav.update(fix(at(1050.0, 40.0), 100)).onRoute)
    }

    @Test
    fun outAndBackLoopFollowsTheRightPass() {
        val shape = (0..20).map { at(it * 100.0) } + (19 downTo 0).map { at(it * 100.0) }
        val stops = listOf(Stop("Home", at(0.0)), Stop("Top", at(2000.0)), Stop("Home", at(0.0)))
        val ride = routedRide(shape, stops, maneuvers = emptyList(), seconds = 400.0)
        val nav = Navigator(NavRoute(ride))
        fun onLoop(d: Double) = if (d <= 2000) at(d) else at(4000 - d)
        // At the start the finish (same place) is not reached.
        val first = nav.update(fix(at(0.0), 0))
        assertTrue(first.announcements.none { it is Announcement.Arrived })
        val all = nav.ride(::onLoop, 50.0, 4000.0, t0 = 1)
        // On the way back the position stays on the second pass.
        near(3500.0, all.first { abs(it.alongM - 3500) < 30 }.alongM)
        assertTrue(all.zipWithNext().all { (a, b) -> b.alongM >= a.alongM - 1 })
        val arrived = all.flatMap { it.announcements }.filterIsInstance<Announcement.Arrived>().map { it.stop }
        assertEquals(listOf("Top", "Home"), arrived.map { it.stop.name })
        assertTrue(arrived.last().finish)
        assertTrue(all.last().finished)
        // Time left in proportion to the route when there are no maneuvers.
        near(0.0, assertNotNull(all.last().remainingSeconds), 1.0)
    }

    @Test
    fun remainingStopsSkipWhatIsBehind() {
        val shape = (0..40).map { at(it * 100.0) }
        val stops = listOf(Stop("A", at(0.0)), Stop("B", at(1000.0)), Stop("C", at(2000.0), Stop.Kind.PASS), Stop("D", at(4000.0)))
        val nav = Navigator(NavRoute(routedRide(shape, stops, maneuvers = emptyList())))
        assertEquals(listOf("B", "C", "D"), nav.route.stops.map { it.stop.name })
        assertEquals(listOf(true, false, true), nav.route.stops.map { it.arrival })
        nav.ride(::at, 0.0, 1500.0)
        assertEquals(listOf("C", "D"), nav.remainingStops().map { it.name })
    }

    @Test
    fun canSkipTheNextStopOnATrackWithoutRerouting() {
        val shape = (0..40).map { at(it * 100.0) }
        val stops = listOf(
            Stop("Start", at(0.0)),
            Stop("Coffee", at(1000.0), Stop.Kind.STOP),
            Stop("Lunch", at(2500.0), Stop.Kind.STOP),
            Stop("Finish", at(4000.0)),
        )
        val nav = Navigator(NavRoute(Ride("test", shape, stops, Ride.Source.GPX)))
        assertFalse(nav.route.canReroute)
        nav.update(fix(at(0.0), 0))
        assertEquals("Coffee", nav.nextStop?.stop?.name)
        assertEquals("Coffee", nav.skipNextStop()?.stop?.name)
        assertEquals("Lunch", nav.nextStop?.stop?.name)

        val arrivals = nav.ride(::at, 0.0, 4000.0, step = 100.0, t0 = 1)
            .flatMap { it.announcements }
            .filterIsInstance<Announcement.Arrived>()
        assertEquals(listOf("Lunch", "Finish"), arrivals.map { it.stop.stop.name })
    }

    @Test
    fun stopsPlacedOnLegEnds() {
        // Two legs: the first arrival maneuver marks the intermediate stop.
        val ms = listOf(
            Maneuver(1, "Head north.", 0, 10), Maneuver(5, "You have arrived at B.", 10, 10),
            Maneuver(1, "Head north.", 10, 30), Maneuver(4, "You have arrived.", 30, 30),
        )
        val shape = (0..30).map { at(it * 100.0) }
        // The stop is 150 m off the road: it is still placed where its leg ends.
        val stops = listOf(Stop("A", at(0.0)), Stop("B", at(1000.0, 150.0)), Stop("C", at(3000.0)))
        val route = NavRoute(routedRide(shape, stops, ms))
        near(1000.0, route.stops[0].along)
        near(3000.0, route.stops[1].along)
        assertTrue(route.hasInstructions && route.canReroute)
    }

    @Test
    fun gpxTrackIsFollowedWithoutInstructions() {
        val ride = Ride("gpx", lShape, emptyList(), Ride.Source.GPX)
        val route = NavRoute(ride)
        assertFalse(route.hasInstructions)
        assertFalse(route.canReroute)
        val nav = Navigator(route)
        val start = nav.update(fix(at(0.0), 0))
        assertEquals(Announcement.Start(null, route.line.length), start.announcements.single())
        assertNull(start.next)
        assertNull(start.remainingSeconds)
        val u = nav.ride(::onL, 50.0, 2000.0, t0 = 1).last()
        near(3000.0, u.remainingM)
        val away = at(2000.0, 300.0)
        nav.update(fix(away, 100))
        val off = nav.update(fix(away, 106))
        assertTrue(off.offRoute)
        assertFalse(off.reroute)
        assertEquals(listOf<Announcement>(Announcement.OffRoute(canReroute = false)), off.announcements)
        assertFalse(nav.update(fix(away, 140)).reroute)
    }

    @Test
    fun speedFromPositionsWhenTheGpsGivesNone() {
        val nav = Navigator(NavRoute(routedRide()))
        nav.update(Fix(at(0.0), 0))
        val u = nav.update(Fix(at(100.0), 5000))
        near(20.0, assertNotNull(u.speedMps), 0.2)
    }

    @Test
    fun aReportedZeroLosesToClearMovement() {
        // #300: a receiver that says 0 while riding 20 m/s held the map at the slowest zoom.
        val nav = Navigator(NavRoute(routedRide()))
        nav.update(Fix(at(0.0), 0, speedMps = 0.0, accuracyM = 5.0))
        val u = nav.update(Fix(at(20.0), 1000, speedMps = 0.0, accuracyM = 5.0))
        near(20.0, assertNotNull(u.speedMps), 0.2)
    }

    @Test
    fun aReportedZeroHoldsWhileStandingStill() {
        val nav = Navigator(NavRoute(routedRide()))
        nav.update(Fix(at(0.0), 0, speedMps = 0.0, accuracyM = 10.0))
        val u = nav.update(Fix(at(6.0), 1000, speedMps = 0.0, accuracyM = 10.0))
        assertEquals(0.0, u.speedMps)
    }

    @Test
    fun turnSigns() {
        assertEquals(TurnSign.RIGHT, right.sign)
        assertEquals(TurnSign.ARRIVE, arrive.sign)
        assertTrue(arrive.isArrival)
        assertEquals(TurnSign.ROUNDABOUT, TurnSign.of(26))
        assertEquals(TurnSign.KEEP_LEFT, TurnSign.of(24))
        assertEquals(TurnSign.STRAIGHT, TurnSign.of(8))
    }

    private val dayShape = (0..40).map { at(it * 100.0) }

    private fun tourRide(overnight: Boolean = true) = routedRide(
        dayShape,
        listOf(
            Stop("A", at(0.0)), Stop("B", at(1000.0)), Stop("C", at(2000.0), overnight = overnight), Stop("D", at(4000.0)),
        ),
        maneuvers = emptyList(),
    )

    @Test
    fun firstFixMidTrackSkipsEarlierStopsSilently() {
        val nav = Navigator(NavRoute(tourRide()))
        val first = nav.update(fix(at(2500.0), 0))
        assertTrue(first.announcements.none { it is Announcement.Arrived })
        // Only the finish is left, and it is not among the stops on the way.
        assertTrue(nav.upcomingStops.isEmpty())
        val arrived = nav.ride(::at, 2550.0, 4000.0, t0 = 1).flatMap { it.announcements }.filterIsInstance<Announcement.Arrived>()
        assertEquals(listOf("D"), arrived.map { it.stop.stop.name })
    }

    @Test
    fun startingAtTheStartStillAnnouncesEveryStop() {
        val nav = Navigator(NavRoute(tourRide()))
        val arrived = nav.ride(::at, 0.0, 4000.0).flatMap { it.announcements }.filterIsInstance<Announcement.Arrived>()
        assertEquals(listOf("B", "C", "D"), arrived.map { it.stop.stop.name })
    }

    @Test
    fun rerouteFromAFarStartHeadsForTheStopsAheadOfThePhone() {
        val nav = Navigator(NavRoute(tourRide()))
        // 500 m beside the road at km 2.5: never on the track, so no place along it is known.
        val u = nav.update(fix(at(2500.0, 500.0), 0))
        assertFalse(u.onRoute)
        assertEquals(listOf("D"), nav.remainingStops().map { it.name })
        assertEquals(listOf("D"), nav.remainingStops(excludingStopIndex = 1).map { it.name })
    }

    @Test
    fun aLoopNotBegunStartedNextToItsFinalStretchLeadsToTheFirstStops() {
        // 20 km out, 1 km across, 20 km back, ending 600 m east of the start.
        val shape = (0..200).map { at(it * 100.0) } + (1..10).map { at(20_000.0, it * 100.0) } +
            (1..200).map { at(20_000.0 - it * 100, 1000.0) } + listOf(at(0.0, 600.0))
        val ride = routedRide(
            shape, listOf(Stop("Start", at(0.0)), Stop("Far", at(20_000.0)), Stop("Town", at(500.0, 1000.0)), Stop("End", at(0.0, 600.0))),
            maneuvers = emptyList(),
        )
        // Beside the way back, 1.5 km from the start; then right on it.
        for (here in listOf(at(1000.0, 1200.0), at(1000.0, 1000.0))) {
            val fresh = Navigator(NavRoute(ride), notBegun = true)
            assertFalse(fresh.update(fix(here, 0)).onRoute)
            assertEquals(listOf("Far", "Town", "End"), fresh.remainingStops().map { it.name })
            assertTrue((1L..6L).any { fresh.update(fix(here, it)).reroute })
            // Taken up again after some stops: the last part of the ride is what is left.
            val resumed = Navigator(NavRoute(ride))
            resumed.update(fix(here, 0))
            assertEquals(listOf("Town", "End"), resumed.remainingStops().map { it.name })
        }
    }

    @Test
    fun aRideNotBegunStartedByItsFinishLeadsToItsStart() {
        // The first stop in town was removed (#988): the ride starts 30 km away and ends here.
        val shape = (0..300).map { at(30_000.0 - it * 100) }
        val ride = routedRide(shape, listOf(Stop("Mount", at(30_000.0)), Stop("Coast", at(15_000.0)), Stop("Town", at(0.0))), maneuvers = emptyList())
        val nav = Navigator(NavRoute(ride), notBegun = true)
        nav.update(fix(at(300.0, 300.0), 0))
        assertEquals(listOf("Mount", "Coast", "Town"), nav.remainingStops().map { it.name })
        assertEquals(listOf("Mount", "Town"), nav.remainingStops(excludingStopIndex = 1).map { it.name })
        // In the middle of the track it is joined where the rider is, also when not begun.
        val middle = Navigator(NavRoute(ride), notBegun = true)
        middle.update(fix(at(18_000.0, 300.0), 0))
        assertEquals(listOf("Coast", "Town"), middle.remainingStops().map { it.name })
        // At the start nothing changes.
        val begin = Navigator(NavRoute(ride), notBegun = true)
        assertTrue(begin.update(fix(at(30_000.0), 0)).onRoute)
        assertEquals(listOf("Coast", "Town"), begin.remainingStops().map { it.name })
    }

    @Test
    fun theReportedLoopLeadsToItsFirstStopHoweverManyTownStopsAreRemoved() {
        // Barletta - Gargano - Barletta (#988), town centres, straight lines between them.
        val start = Stop("Coast road", LatLon(41.330, 16.258))
        val mount = Stop("Monte Sant'Angelo", LatLon(41.705, 15.961))
        val vieste = Stop("Vieste", LatLon(41.882, 16.171))
        val bay = Stop("Pugnochiuso", LatLon(41.786, 16.184))
        val town = Stop("Barletta", LatLon(41.3215, 16.287))
        val end = Stop("End", LatLon(41.322, 16.276))
        // A fuel station in town, away from the road of the ride.
        val here = LatLon(41.312, 16.283)
        fun asked(vararg stops: Stop): List<String?> {
            val shape = stops.toList().zipWithNext().flatMap { (a, b) ->
                (0 until 200).map { LatLon(a.point.lat + (b.point.lat - a.point.lat) * it / 200, a.point.lon + (b.point.lon - a.point.lon) * it / 200) }
            } + stops.last().point
            val nav = Navigator(NavRoute(routedRide(shape, stops.toList(), maneuvers = emptyList())), notBegun = true)
            assertFalse(nav.update(fix(here, 0)).onRoute)
            return nav.remainingStops().map { it.name }
        }
        assertEquals(listOf("Monte Sant'Angelo", "Vieste", "Pugnochiuso", "Barletta", "End"), asked(start, mount, vieste, bay, town, end))
        assertEquals(listOf("Monte Sant'Angelo", "Vieste", "Pugnochiuso", "Barletta", "End"), asked(mount, vieste, bay, town, end))
        assertEquals(listOf("Monte Sant'Angelo", "Vieste", "Pugnochiuso"), asked(mount, vieste, bay))
    }

    @Test
    fun aRideNotBegunKeepsItsStopsWhenAFuelStopIsAddedAndCanBeJoinedHere() {
        val shape = (0..300).map { at(30_000.0 - it * 100) }
        val ride = routedRide(shape, listOf(Stop("Mount", at(30_000.0)), Stop("Coast", at(15_000.0)), Stop("Town", at(0.0))), maneuvers = emptyList())
        val nav = Navigator(NavRoute(ride), notBegun = true)
        assertFalse(nav.update(fix(at(300.0), 0)).onRoute)
        assertEquals(listOf("Mount", "Coast", "Fuel", "Town"), nav.remainingStopsWith(Stop("Fuel", at(10_000.0)), 20_000.0).map { it.name })
        // No road to the beginning: the ride's own road from here.
        nav.joinHere()
        assertTrue(nav.update(fix(at(300.0), 1)).onRoute)
        assertEquals(listOf("Town"), nav.remainingStops().map { it.name })
    }

    @Test
    fun aRideBegunIsJoinedWhereTheRiderIs() {
        // Paused near the finish of a road from A to B, 7 km away from it: not led back to A.
        val shape = (0..300).map { at(it * 100.0) }
        val ride = routedRide(shape, listOf(Stop("A", at(0.0)), Stop("B", at(30_000.0))), maneuvers = emptyList())
        val nav = Navigator(NavRoute(ride), notBegun = false)
        nav.update(fix(at(28_000.0, 7_000.0), 0))
        assertEquals(listOf("B"), nav.remainingStops().map { it.name })
        // Not begun but beside its middle, however far: the same.
        val far = Navigator(NavRoute(ride), notBegun = true)
        far.update(fix(at(15_000.0, 7_000.0), 0))
        assertEquals(listOf("B"), far.remainingStops().map { it.name })
    }

    @Test
    fun aStreetIntoTownAndBackOutDoesNotSkipTheStopAtItsEnd() {
        // 2 km in, the stop, the same street back, drawn 3 m aside; the bike keeps to the side of the way back.
        val shape = (0..20).map { at(it * 100.0) } + (19 downTo 0).map { at(it * 100.0, 3.0) }
        val ride = routedRide(shape, listOf(Stop("A", at(0.0)), Stop("Town", at(2_000.0)), Stop("B", at(0.0, 3.0))), maneuvers = emptyList())
        val nav = Navigator(NavRoute(ride))
        var t = 0L
        for (m in 0..1_800 step 20) nav.update(fix(at(m.toDouble(), 3.0), t++))
        assertEquals("Town", nav.nextStop?.stop?.name)
        // Parked there: still on its way in.
        repeat(5) { near(1_800.0, nav.update(fix(at(1_800.0, 3.0), t++, speed = 0.0)).alongM, 5.0) }
        // On to the stop, then back out.
        for (m in 1_800..2_000 step 20) nav.update(fix(at(m.toDouble(), 3.0), t++))
        assertNull(nav.nextStop)
        var last: NavUpdate? = null
        for (m in 1_980 downTo 1_500 step 20) last = nav.update(fix(at(m.toDouble(), 3.0), t++))
        near(2_503.0, last!!.alongM, 5.0)
    }

    @Test
    fun turningRoundBeforeTheStopFollowsTheWayBack() {
        val shape = (0..20).map { at(it * 100.0) } + (19 downTo 0).map { at(it * 100.0, 3.0) }
        val nav = Navigator(NavRoute(routedRide(shape, listOf(Stop("A", at(0.0)), Stop("Town", at(2_000.0)), Stop("B", at(0.0, 3.0))), maneuvers = emptyList())))
        var t = 0L
        for (m in 1_000..1_900 step 20) nav.update(fix(at(m.toDouble()), t++))
        var last: NavUpdate? = null
        for (m in 1_880 downTo 1_600 step 20) last = nav.update(fix(at(m.toDouble(), 3.0), t++))
        near(2_403.0, last!!.alongM, 5.0)
    }

    @Test
    fun rerouteAtTheStartKeepsEveryStop() {
        val nav = Navigator(NavRoute(tourRide()))
        nav.update(fix(at(0.0), 0))
        assertEquals(listOf("B", "C", "D"), nav.remainingStops().map { it.name })
    }

    @Test
    fun dayEndIsTheNextOvernightStop() {
        val nav = Navigator(NavRoute(tourRide()))
        nav.update(fix(at(500.0), 0))
        val end = assertNotNull(nav.dayEnd(500.0))
        assertEquals("C", end.stop.stop.name)
        // 500 s for 4 km: 1.5 km to the overnight stop.
        near(187.5, end.seconds, 0.5)
    }

    @Test
    fun dayEndIsNullWithoutAnOvernightStopAhead() {
        assertNull(Navigator(NavRoute(tourRide(overnight = false))).dayEnd(0.0))
        val nav = Navigator(NavRoute(tourRide()))
        nav.ride(::at, 0.0, 2500.0)
        assertNull(nav.dayEnd(2500.0))
    }

    private fun pausedRide(overnight: Boolean = false) = routedRide(
        dayShape,
        listOf(
            Stop("A", at(0.0)),
            Stop("B", at(1000.0), plan = StopPlan(pauseMinutes = 20)),
            Stop("C", at(2000.0), overnight = overnight, plan = StopPlan(pauseMinutes = 30)),
            Stop("D", at(4000.0)),
        ),
        maneuvers = emptyList(),
    )

    @Test
    fun spokenHowFarAgreesWithTheEtaChip() {
        val nav = Navigator(NavRoute(pausedRide()))
        val u = nav.update(fix(at(500.0), 0))
        // The chip: riding time left plus the pauses still to take (the figure EtaInfo carries).
        val chip = EtaInfo(assertNotNull(u.remainingSeconds), nav.pauseMinutesAhead())
        val spoken = assertNotNull(nav.etaSecondsToFinish(u.alongM))
        near(chip.remainingSeconds + chip.pauseMinutes * 60.0, spoken, 0.001)
        // 500 s for 4 km: 437.5 s left, plus 50 minutes of pauses.
        near(437.5 + 50 * 60.0, spoken, 0.5)
    }

    @Test
    fun theEtaFromTheStartIsTheRideSheetsTimeWithStops() {
        // #940: the sheet said "with stops 10 h 33" and the Arrival tile a much shorter time.
        val ride = pausedRide()
        val table = io.github.nanunic9379.rideplan.ride.Timetable.of(ride)
        val nav = Navigator(NavRoute(ride))
        val u = nav.update(fix(at(0.0), 0))
        val chip = EtaInfo(assertNotNull(u.remainingSeconds), nav.pauseMinutesAhead())
        near(table.totalSeconds, chip.totalSeconds, 1.0)
        near(table.totalSeconds, assertNotNull(nav.etaSecondsToFinish(u.alongM)), 1.0)
    }

    @Test
    fun pausesAlreadyTakenLeaveTheEta() {
        val nav = Navigator(NavRoute(pausedRide()))
        nav.ride(::at, 0.0, 1500.0)
        assertEquals(30, nav.pauseMinutesAhead())
        near(312.5 + 30 * 60.0, assertNotNull(nav.etaSecondsToFinish(1500.0)), 0.5)
    }

    @Test
    fun dayEndCountsOnlyThePausesBeforeIt() {
        val nav = Navigator(NavRoute(pausedRide(overnight = true)))
        nav.update(fix(at(500.0), 0))
        val end = assertNotNull(nav.dayEnd(500.0))
        assertEquals(20, end.pauseMinutes)
        near(187.5, end.seconds, 0.5)
    }
}
