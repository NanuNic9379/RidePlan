package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.route.AvoidedRoad
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.RoutingRegion
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.ValhallaRoute
import io.github.nanunic9379.rideplan.route.routed
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Rerouting under bad conditions, on a fake clock (the fix times and the session clock are the same
 * counter): GPS gaps, a reroute that fails and the minimum time between two attempts, so that a
 * rider off the road never starts a storm of requests.
 */
class NavigationRerouteTest {
    private val mPerDegLat = 6371008.8 * PI / 180
    private val mPerDegLon = mPerDegLat * cos(45.0 * PI / 180)
    private fun at(north: Double, east: Double = 0.0) = LatLon(45.0 + north / mPerDegLat, 9.0 + east / mPerDegLon)

    private val region = RoutingRegion("test", listOf(8.0, 44.0, 10.0, 46.0), "test.tar.gz", 1, 1, "ab", "2026-11-22T21:00:00Z", "3.9.2")
    private val retryMs = (NavConfig().rerouteRetrySeconds * 1000).toLong()
    private val awayMs = (NavConfig().offRouteSeconds * 1000).toLong()

    private fun road(stops: List<Stop>, points: List<LatLon>): Ride {
        val last = points.lastIndex
        val km = (1..last).sumOf { distanceKm(points[it - 1], points[it]) }
        return Ride("road", emptyList(), stops, Ride.Source.GOOGLE_LINK).routed(
            ValhallaRoute.Result(points, km, km * 60, listOf(Maneuver(1, "Go.", 0, last, km = km, seconds = km * 60), Maneuver(4, "You have arrived.", last, last))),
            region, RouteOptions(),
        )
    }

    /** 6 km north, a point every 100 m. */
    private val shape = (0..60).map { at(it * 100.0) }
    private val ride = road(listOf(Stop("Home", shape.first()), Stop("Bar", shape.last())), shape)

    /** On the road at 3 km, and 400 m beside it. */
    private val onRoad = at(3000.0)
    private val away = at(3000.0, 400.0)

    private inner class FakePlatform : NavigationPlatform {
        var onFix: ((Fix) -> Unit)? = null
        var fail = false
        /** When set, a reroute waits for it: a request still on its way. */
        var gate: CompletableDeferred<Unit>? = null
        val calls = mutableListOf<Long>()
        override suspend fun requestLocation() = true
        override fun startLocation(onFix: (Fix) -> Unit) { this.onFix = onFix }
        override fun stopLocation() { onFix = null }
        override fun speak(text: String) = Unit
        override fun stopSpeaking() = Unit
        override fun keepScreenOn(on: Boolean) = Unit
        override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? {
            calls += now
            gate?.await()
            if (fail) return null
            return road(listOf(Stop(null, from)) + stops, listOf(from, stops.last().point))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L

    @AfterTest
    fun cancelScope() = scope.cancel()

    private fun session(p: FakePlatform) = NavigationSession(ride, p, scope, say = { null }, clock = { now }).also { it.start() }

    /** One fix [advanceMs] after the last. */
    private fun fix(p: FakePlatform, point: LatLon, advanceMs: Long = 1000) {
        now += advanceMs
        p.onFix!!(Fix(point, now, speedMps = 20.0, accuracyM = 5.0))
    }

    /** One fix a second for [seconds] seconds at [point]. */
    private fun stay(p: FakePlatform, point: LatLon, seconds: Int) = repeat(seconds) { fix(p, point) }

    private fun ridingToTheMiddle(p: FakePlatform) {
        (0..30).forEach { fix(p, at(it * 100.0)) }
    }

    // --- the minimum interval ---

    @Test
    fun theFirstRerouteComesAfterFiveSecondsAwayAndNotBefore() {
        val p = FakePlatform()
        val s = session(p)
        ridingToTheMiddle(p)
        stay(p, away, 5)
        assertEquals(0, p.calls.size, "four seconds away is not off route yet")
        fix(p, away)
        assertEquals(1, p.calls.size)
        assertTrue(s.update!!.offRoute || !s.rerouteFailed)
    }

    @Test
    fun aFailedRerouteIsRetriedOnlyAfterTwentySecondsAndNeverMoreOften() {
        val p = FakePlatform().also { it.fail = true }
        val s = session(p)
        ridingToTheMiddle(p)
        stay(p, away, 6)
        assertEquals(1, p.calls.size)
        assertTrue(s.rerouteFailed)
        assertFalse(s.rerouting)
        val first = p.calls.single()
        // 19 more seconds away, one fix a second: still the single attempt.
        stay(p, away, 19)
        assertEquals(1, p.calls.size)
        fix(p, away)
        assertEquals(2, p.calls.size)
        assertEquals(retryMs, p.calls[1] - first)
        // And the same again: exactly one attempt per 20 s however many fixes arrive.
        stay(p, away, 60)
        assertEquals(5, p.calls.size)
        assertTrue(p.calls.zipWithNext { a, b -> b - a }.all { it >= retryMs }, "${p.calls}")
    }

    @Test
    fun aRerouteStillOnItsWayIsNeverRequestedAgain() {
        val p = FakePlatform().also { it.gate = CompletableDeferred() }
        val s = session(p)
        ridingToTheMiddle(p)
        stay(p, away, 90)
        assertEquals(1, p.calls.size, "no second request while the first one has no answer")
        assertTrue(s.rerouting)
        p.gate!!.complete(Unit)
        assertFalse(s.rerouting)
        assertFalse(s.rerouteFailed)
    }

    @Test
    fun aFailedRerouteSaysSoUntilTheRiderIsBackOnTheRoadThenForgets() {
        val p = FakePlatform().also { it.fail = true }
        val s = session(p)
        ridingToTheMiddle(p)
        stay(p, away, 8)
        assertTrue(s.rerouteFailed)
        fix(p, at(3100.0, 5.0))
        assertFalse(s.rerouteFailed)
        assertFalse(s.update!!.offRoute)
    }

    @Test
    fun aRetryThatSucceedsReplacesTheRouteAndStops() {
        val p = FakePlatform().also { it.fail = true }
        val s = session(p)
        ridingToTheMiddle(p)
        stay(p, away, 6)
        p.fail = false
        stay(p, away, 20)
        assertEquals(2, p.calls.size)
        assertFalse(s.rerouteFailed)
        // On the new road the rider is on route, so nothing more is asked.
        stay(p, away, 60)
        assertEquals(2, p.calls.size)
    }

    @Test
    fun aRerouteThatReturnsOnlyStraightLinesCountsAsFailed() {
        val p = FakePlatform()
        val straight = object : NavigationPlatform by p {
            override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? {
                p.calls += now
                return Ride("straight", emptyList(), listOf(Stop(null, from)) + stops, Ride.Source.GOOGLE_LINK)
            }
        }
        val s = NavigationSession(ride, straight, scope, say = { null }, clock = { now }).also { it.start() }
        ridingToTheMiddle(p)
        stay(p, away, 7)
        assertTrue(s.rerouteFailed)
        assertEquals(1, p.calls.size)
    }

    @Test
    fun aCancelledRerouteIsNotAFailure() {
        val p = FakePlatform()
        val cancelling = object : NavigationPlatform by p {
            override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? {
                p.calls += now
                throw kotlinx.coroutines.CancellationException("reset")
            }
        }
        val s = NavigationSession(ride, cancelling, scope, say = { null }, clock = { now }).also { it.start() }
        ridingToTheMiddle(p)
        stay(p, away, 7)
        assertEquals(1, p.calls.size)
        assertFalse(s.rerouteFailed)
    }

    @Test
    fun rerouteAroundKeepsBothWaysIntoTheSameZone() {
        val p = FakePlatform()
        val seen = mutableListOf<Ride>()
        val watching = object : NavigationPlatform by p {
            override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? {
                seen += ride
                return null
            }
        }
        val s = NavigationSession(ride, watching, scope, say = { null }, clock = { now }).also { it.start() }
        ridingToTheMiddle(p)
        val west = AvoidedRoad("z1", "Centre", listOf(at(4000.0), at(4000.0, 50.0), at(4050.0, 50.0), at(4000.0)))
        val north = AvoidedRoad("z1", "Centre", listOf(at(5000.0), at(5000.0, 50.0), at(5050.0, 50.0), at(5000.0)))
        s.rerouteAround(west)
        s.rerouteAround(north)
        s.rerouteAround(north)
        assertEquals(listOf(west, north), seen.last().avoid)
    }

    // --- GPS gaps ---

    @Test
    fun aLongGapOnTheRoadDoesNotTriggerAReroute() {
        val p = FakePlatform()
        val s = session(p)
        ridingToTheMiddle(p)
        // The tunnel: nothing for two minutes, then a fix further along the road.
        fix(p, at(3600.0), advanceMs = 120_000)
        assertEquals(0, p.calls.size)
        assertFalse(s.update!!.offRoute)
    }

    @Test
    fun aGapThenAFixAwayWaitsForFiveMoreSecondsBeforeRerouting() {
        val p = FakePlatform()
        session(p)
        ridingToTheMiddle(p)
        // The first fix after two minutes is already away: the clock of "away" starts there, not at the gap.
        fix(p, away, advanceMs = 120_000)
        assertEquals(0, p.calls.size)
        fix(p, away, advanceMs = awayMs - 1)
        assertEquals(0, p.calls.size)
        fix(p, away, advanceMs = 1)
        assertEquals(1, p.calls.size)
    }

    @Test
    fun aGapWhileOffRouteGivesOneRetryAndNotOnePerMissedSecond() {
        val p = FakePlatform().also { it.fail = true }
        session(p)
        ridingToTheMiddle(p)
        stay(p, away, 6)
        assertEquals(1, p.calls.size)
        fix(p, away, advanceMs = 300_000)
        assertEquals(2, p.calls.size)
        fix(p, away)
        assertEquals(2, p.calls.size)
    }

    @Test
    fun aFixWithTheSameOrAnEarlierTimeAsksForNothing() {
        val p = FakePlatform().also { it.fail = true }
        session(p)
        ridingToTheMiddle(p)
        stay(p, away, 6)
        assertEquals(1, p.calls.size)
        // A receiver that repeats a timestamp, or sends an old one after a gap.
        repeat(10) { fix(p, away, advanceMs = 0) }
        repeat(10) { fix(p, away, advanceMs = -500) }
        assertEquals(1, p.calls.size)
    }

    @Test
    fun aBadFixInTheMiddleOfTheRoadNeverReroutes() {
        val p = FakePlatform()
        session(p)
        ridingToTheMiddle(p)
        fix(p, away)
        fix(p, onRoad)
        fix(p, away)
        fix(p, onRoad)
        stay(p, onRoad, 30)
        assertEquals(0, p.calls.size)
    }

    // --- a skipped stop ---

    /** 6 km north with a stop at 4 km. */
    private val withStop = Ride("road", emptyList(), listOf(Stop("Home", shape.first()), Stop("Coffee", at(4000.0)), Stop("Bar", shape.last())), Ride.Source.GOOGLE_LINK).routed(
        ValhallaRoute.Result(
            shape, 6.0, 360.0,
            listOf(
                Maneuver(1, "Go.", 0, 40, km = 4.0, seconds = 240.0), Maneuver(4, "You have arrived.", 40, 40),
                Maneuver(1, "Go.", 40, 60, km = 2.0, seconds = 120.0), Maneuver(4, "You have arrived.", 60, 60),
            ),
        ),
        region, RouteOptions(),
    )

    @Test
    fun aSkippedStopStaysSkippedWithoutANewRoad() {
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(withStop, p, scope, say = { null }, clock = { now }).also { it.start() }
        ridingToTheMiddle(p)
        assertEquals("Coffee", s.navigator.nextStop?.stop?.name)
        s.skipNextStop()
        assertTrue(s.rerouteFailed)
        assertEquals(null, s.navigator.nextStop)
        assertEquals(listOf("Bar"), s.navigator.remainingStops().map { it.name })
    }

    @Test
    fun aSkippedStopDoesNotComeBackWithARoadStillBeingComputed() {
        val old = CompletableDeferred<Unit>()
        val p = FakePlatform().also { it.gate = old }
        val s = NavigationSession(withStop, p, scope, say = { null }, clock = { now }).also { it.start() }
        ridingToTheMiddle(p)
        stay(p, away, 6)
        assertTrue(s.rerouting)
        p.gate = null
        s.skipNextStop()
        assertFalse(s.rerouting)
        old.complete(Unit)
        assertEquals(listOf(null, "Bar"), s.ride.stops.map { it.name })
    }

    @Test
    fun theArrivalAtASkippedStopIsNeitherShownNorSaid() {
        val p = FakePlatform().also { it.fail = true }
        val said = mutableListOf<Announcement>()
        val s = NavigationSession(withStop, p, scope, say = { said += it; null }, clock = { now }).also { it.start() }
        ridingToTheMiddle(p)
        s.skipNextStop()
        said.clear()
        (31..45).forEach { fix(p, at(it * 100.0)) }
        assertEquals(6000.0, s.update!!.next!!.along, 5.0)
        assertTrue(said.none { it is Announcement.Arrived }, "$said")
        assertTrue(said.filterIsInstance<Announcement.Turn>().all { it.distanceM > 1000 }, "$said")
    }

    @Test
    fun aStopSkippedBeforeTheRideBeginsStaysOut() {
        val nav = Navigator(NavRoute(withStop), notBegun = true)
        nav.update(Fix(at(-10_000.0), 0, accuracyM = 5.0))
        assertEquals(listOf("Home", "Coffee", "Bar"), nav.remainingStops().map { it.name })
        nav.skipNextStop()
        assertEquals(listOf("Home", "Bar"), nav.remainingStops().map { it.name })
    }

    @Test
    fun aFuelStopJustAddedIsKeptWhenTheNextStopIsSkipped() {
        val p = FakePlatform().also { it.gate = CompletableDeferred() }
        val s = NavigationSession(withStop, p, scope, say = { null }, clock = { now }).also { it.start() }
        ridingToTheMiddle(p)
        s.addFuelStop(StationOnRide(FuelStation(at(5000.0), name = "Pump"), km = 5.0, offKm = 0.0))
        p.gate = null
        s.skipNextStop()
        assertEquals(listOf(null, "Pump", "Bar"), s.ride.stops.map { it.name })
    }

    @Test
    fun aPointToPassThroughBeforeASkippedStopStays() {
        val stops = listOf(Stop("Home", shape.first()), Stop("Pass", at(3500.0), Stop.Kind.VIA), Stop("Coffee", at(4000.0)), Stop("Bar", shape.last()))
        val nav = Navigator(NavRoute(withStop.copy(stops = stops)))
        (0..30).forEach { nav.update(Fix(at(it * 100.0), it * 5_000L, speedMps = 20.0, accuracyM = 5.0)) }
        nav.skipNextStop()
        assertEquals(listOf("Pass", "Bar"), nav.remainingStops().map { it.name })
    }

    @Test
    fun theMinutesOfASkippedStopAreNotInTheTimeLeft() {
        val stops = listOf(
            Stop("Home", shape.first()), Stop("Pass", at(3500.0), Stop.Kind.VIA),
            Stop("Coffee", at(4000.0), plan = StopPlan(pauseMinutes = 60)), Stop("Bar", shape.last()),
        )
        val nav = Navigator(NavRoute(withStop.copy(stops = stops)))
        (0..30).forEach { nav.update(Fix(at(it * 100.0), it * 5_000L, speedMps = 20.0, accuracyM = 5.0)) }
        assertEquals(60, nav.pauseMinutesAhead())
        val before = nav.etaSecondsToFinish(3000.0)!!
        nav.skipNextStop()
        assertEquals(0, nav.pauseMinutesAhead())
        assertEquals(before - 3600, nav.etaSecondsToFinish(3000.0)!!, 1.0)
    }

    @Test
    fun aRoadThatTurnsBackAtASkippedStopStillShowsIt() {
        val points = (0..40).map { at(it * 100.0) } + (39 downTo 0).map { at(it * 100.0) }
        val there = Ride("road", emptyList(), listOf(Stop("Home", points.first()), Stop("Coffee", at(4000.0)), Stop("Bar", points.last())), Ride.Source.GOOGLE_LINK).routed(
            ValhallaRoute.Result(
                points, 8.0, 480.0,
                listOf(
                    Maneuver(1, "Go.", 0, 40, km = 4.0, seconds = 240.0), Maneuver(4, "You have arrived.", 40, 40),
                    Maneuver(1, "Drive back.", 40, 80, km = 4.0, seconds = 240.0), Maneuver(4, "You have arrived.", 80, 80),
                ),
            ),
            region, RouteOptions(),
        )
        val nav = Navigator(NavRoute(there))
        fun ride(m: Int) = nav.update(Fix(at(m.toDouble()), m * 50L, speedMps = 20.0, accuracyM = 5.0))
        (0..30).forEach { ride(it * 100) }
        nav.skipNextStop()
        assertEquals(4000.0, ride(3100).next!!.along, 5.0)
        val said = (32..40).flatMap { ride(it * 100).announcements }.filterIsInstance<Announcement.Turn>()
        assertEquals(Stage.NOW, said.last().stage)
        assertTrue(said.all { it.maneuver.instruction == "Drive back." && it.maneuver.sign == TurnSign.UTURN_LEFT })
    }

    @Test
    fun aTurnAtAStopSkippedCloseToItIsStillSaid() {
        val points = (0..200).map { at(it * 20.0) } + (199 downTo 0).map { at(it * 20.0) }
        val there = Ride("road", emptyList(), listOf(Stop("Home", points.first()), Stop("Coffee", at(4000.0)), Stop("Bar", points.last())), Ride.Source.GOOGLE_LINK).routed(
            ValhallaRoute.Result(
                points, 8.0, 480.0,
                listOf(
                    Maneuver(1, "Go.", 0, 200, km = 4.0, seconds = 240.0), Maneuver(4, "You have arrived.", 200, 200),
                    Maneuver(1, "Drive back.", 200, 400, km = 4.0, seconds = 240.0, streets = listOf("Via Roma")), Maneuver(4, "You have arrived.", 400, 400),
                ),
            ),
            region, RouteOptions(),
        )
        val nav = Navigator(NavRoute(there), turnText = { sign, street -> "$sign $street" })
        fun ride(m: Int) = nav.update(Fix(at(m.toDouble()), m * 50L, speedMps = 20.0, accuracyM = 5.0))
        (0..392).forEach { ride(it * 10) }
        nav.skipNextStop()
        assertEquals(listOf("UTURN_LEFT Via Roma"), ride(3930).announcements.filterIsInstance<Announcement.Turn>().map { it.maneuver.verbalPre })
    }

    /** 5 km with a stop at the end of a side road of 400 m, left at 4.2 km; the finish is where the side road begins. */
    @Test
    fun theFinishIsReachedWithoutRidingToTheSkippedStop() {
        val points = (0..42).map { at(it * 100.0) } + (1..4).map { at(4200.0, it * 100.0) } + (3 downTo 0).map { at(4200.0, it * 100.0) }
        for (way in listOf(emptyList(), listOf(Stop("Pass", at(4200.0, 200.0), Stop.Kind.VIA)))) theFinishAfterTheSideRoad(points, way)
    }

    private fun theFinishAfterTheSideRoad(points: List<LatLon>, way: List<Stop>) {
        val spur = Ride("road", emptyList(), listOf(Stop("Home", points.first())) + way + listOf(Stop("Coffee", at(4200.0, 400.0)), Stop("Bar", points.last())), Ride.Source.GOOGLE_LINK).routed(
            ValhallaRoute.Result(
                points, 5.0, 300.0,
                listOf(
                    Maneuver(1, "Go.", 0, 46, km = 4.6, seconds = 270.0), Maneuver(4, "You have arrived.", 46, 46),
                    Maneuver(1, "Go.", 46, 50, km = 0.4, seconds = 30.0), Maneuver(4, "You have arrived.", 50, 50),
                ),
            ),
            region, RouteOptions(),
        )
        val nav = Navigator(NavRoute(spur))
        (0..30).forEach { nav.update(Fix(at(it * 100.0), it * 5_000L, speedMps = 20.0, accuracyM = 5.0)) }
        nav.skipNextStop()
        val last = (31..42).map { nav.update(Fix(at(it * 100.0), it * 5_000L, speedMps = 20.0, accuracyM = 5.0)) }.last()
        assertTrue(last.finished)
        assertEquals("Bar", last.lastArrival?.stop?.name)
    }

    @Test
    fun aSkippedStopAtTheFinishHidesNeitherTheFinishNorTime() {
        val stops = listOf(Stop("Home", shape.first()), Stop("Hotel", shape.last(), plan = StopPlan(pauseMinutes = 60)), Stop("Bar", shape.last()))
        val nav = Navigator(NavRoute(ride.copy(stops = stops)))
        (0..30).forEach { nav.update(Fix(at(it * 100.0), it * 5_000L, speedMps = 20.0, accuracyM = 5.0)) }
        val before = nav.etaSecondsToFinish(3000.0)!!
        nav.skipNextStop()
        assertEquals(before, nav.etaSecondsToFinish(3000.0)!!, 1.0)
        assertEquals(6000.0, nav.update(Fix(at(3100.0), 200_000, speedMps = 20.0, accuracyM = 5.0)).next!!.along, 5.0)
    }

    // --- the fuel range across a gap ---

    @Test
    fun aCoarsePositionWhileParkedBurnsNoFuel() = assertEquals(0.0, leftAfter {
        now += 60_000
        it.onFix!!(Fix(at(1500.0), now, speedMps = 0.0, accuracyM = 400.0))
        fix(it, at(0.0), advanceMs = 60_000)
    }, 0.05)

    @Test
    fun aCoarseFirstPositionStartsNoGap() {
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(ride, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        p.onFix!!(Fix(at(3000.0), now, speedMps = 0.0, accuracyM = 400.0))
        val full = s.rangeLeftKm!!
        fix(p, at(0.0), advanceMs = 90_000)
        fix(p, at(0.0))
        assertEquals(0.0, full - s.rangeLeftKm!!, 0.05)
    }

    @Test
    fun aCoarsePositionAtTheMouthOfATunnelLosesNoKm() = assertEquals(4.2, leftAfter {
        now += 10_000
        it.onFix!!(Fix(at(200.0), now, speedMps = 20.0, accuracyM = 70.0))
        fix(it, at(4200.0), advanceMs = 180_000)
    }, 0.1)

    /** 3 km without GPS, then 4 km on another road 900 m beside, and back: what was ridden, not the planned road. */
    @Test
    fun aRoadLeftAfterATunnelIsNotCharged() = assertEquals(3.1 + 2.0 + 0.9, leftAfter {
        fix(it, at(3000.0, 900.0), advanceMs = 180_000)
        (1..20).forEach { i -> fix(it, at(3000.0 + i * 100, 900.0), advanceMs = 5_000) }
        (1..9).forEach { i -> fix(it, at(5000.0, 900.0 - i * 100), advanceMs = 5_000) }
    }, 0.3)

    /** 3 km of bends beside the road that end near where it was left, then a tunnel of 5 km: only the tunnel is a gap. */
    @Test
    fun aTunnelFarFromTheRoadCountsFromItsMouth() = assertEquals(3.0 + 5.0, leftAfter {
        (1..15).forEach { i -> fix(it, at(0.0, i * 100.0), advanceMs = 5_000) }
        (14 downTo 0).forEach { i -> fix(it, at(0.0, 300.0 + i * 100.0 * 12 / 15), advanceMs = 5_000) }
        fix(it, at(0.0, 5300.0), advanceMs = 240_000)
    }, 0.5)

    /** A new road computed inside the tunnel. */
    @Test
    fun aRoadComputedInATunnelKeepsItsKm() {
        val p = FakePlatform().also { it.gate = CompletableDeferred() }
        val s = NavigationSession(withStop, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        fix(p, at(0.0))
        val full = s.rangeLeftKm!!
        s.skipNextStop()
        p.gate!!.complete(Unit)
        fix(p, at(4000.0), advanceMs = 180_000)
        assertEquals(4.0, full - s.rangeLeftKm!!, 0.05)
    }

    /** The ship sails 150 m beside its line on the map: one position on deck, the next one ashore. */
    @Test
    fun aShipBesideItsLineBurnsNoFuel() {
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(byFerry, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        (0..10).forEach { fix(p, at(it * 100.0), advanceMs = 5_000) }
        val aboard = s.rangeLeftKm!!
        (11..15).forEach { fix(p, at(it * 100.0, 150.0), advanceMs = 5_000) }
        fix(p, at(5000.0), advanceMs = 900_000)
        assertEquals(0.0, aboard - s.rangeLeftKm!!, 0.2)
    }

    /** The ferry is cancelled: the coast road is ridden, with no new road to follow. */
    @Test
    fun aRoadThatLeavesThePortBurnsFuel() {
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(byFerry, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        (0..11).forEach { fix(p, at(it * 100.0), advanceMs = 5_000) }
        val port = s.rangeLeftKm!!
        (1..50).forEach { fix(p, at(1100.0, it * 100.0), advanceMs = 5_000) }
        assertEquals(4.7, port - s.rangeLeftKm!!, 0.3)
    }

    /** A viewpoint at the top of a hairpin of the SP3: the road only goes on. */
    @Test
    fun aHairpinAtASkippedStopIsNoTurn() {
        for ((after, turns) in listOf("SP3" to false, "SP4" to true, null to false)) {
            val up = (0..100).map { at(it * 10.0) }
            val bend = (1..7).map { i -> kotlin.math.PI * i / 8 }.map { a -> at(1000.0 + 10 * kotlin.math.sin(a), 10 - 10 * kotlin.math.cos(a)) }
            val points = up + bend + (100 downTo 0).map { at(it * 10.0, 20.0) }
            val top = 104
            val pass = Ride("road", emptyList(), listOf(Stop("Home", points.first()), Stop("View", points[top]), Stop("Bar", points.last())), Ride.Source.GOOGLE_LINK).routed(
                ValhallaRoute.Result(
                    points, 2.0, 120.0,
                    listOf(
                        Maneuver(1, "Go.", 0, top, km = 1.0, seconds = 60.0, streets = listOfNotNull("SP3".takeIf { after != null })), Maneuver(4, "You have arrived.", top, top),
                        Maneuver(1, "Go on.", top, points.lastIndex, km = 1.0, seconds = 60.0, streets = listOfNotNull(after)), Maneuver(4, "You have arrived.", points.lastIndex, points.lastIndex),
                    ),
                ),
                region, RouteOptions(),
            )
            val nav = Navigator(NavRoute(pass))
            nav.update(Fix(at(0.0), 0, speedMps = 20.0, accuracyM = 5.0))
            nav.skipNextStop()
            val next = nav.update(Fix(at(100.0), 5_000, speedMps = 20.0, accuracyM = 5.0)).next!!.maneuver
            assertEquals(turns, !next.isArrival, after)
            assertTrue(next.sign != TurnSign.UTURN_LEFT)
        }
    }

    /** Two country roads without a name that cross at the stop. */
    @Test
    fun aCornerOfUnnamedRoadsAtASkippedStopIsSaid() {
        val points = (0..40).map { at(it * 25.0) } + (1..40).map { at(1000.0, it * 25.0) }
        val corner = Ride("road", emptyList(), listOf(Stop("Home", points.first()), Stop("Shrine", points[40]), Stop("Bar", points.last())), Ride.Source.GOOGLE_LINK).routed(
            ValhallaRoute.Result(
                points, 2.0, 120.0,
                listOf(
                    Maneuver(1, "Go.", 0, 40, km = 1.0, seconds = 60.0), Maneuver(4, "You have arrived.", 40, 40),
                    Maneuver(1, "Go east.", 40, 80, km = 1.0, seconds = 60.0), Maneuver(4, "You have arrived.", 80, 80),
                ),
            ),
            region, RouteOptions(),
        )
        val nav = Navigator(NavRoute(corner))
        nav.update(Fix(at(0.0), 0, speedMps = 20.0, accuracyM = 5.0))
        nav.skipNextStop()
        assertEquals(TurnSign.RIGHT, nav.update(Fix(at(100.0), 5_000, speedMps = 20.0, accuracyM = 5.0)).next!!.maneuver.sign)
    }

    @Test
    fun aStopSkippedLeavesTheBannerAtOnce() {
        val p = FakePlatform().also { it.fail = true }
        val stops = listOf(Stop("Home", shape.first()), Stop("Coffee", at(4000.0)), Stop("Bar", shape.last()))
        val two = Ride("road", emptyList(), stops, Ride.Source.GOOGLE_LINK).routed(
            ValhallaRoute.Result(
                shape, 6.0, 360.0,
                listOf(
                    Maneuver(1, "Go.", 0, 35, km = 3.5, seconds = 210.0),
                    Maneuver(10, "Turn right.", 35, 40, km = 0.5, seconds = 30.0, verbalPre = "Turn right. Then you will arrive.", verbalPost = "Continue for 500 meters."),
                    Maneuver(4, "You have arrived.", 40, 40), Maneuver(1, "Go.", 40, 60, km = 2.0, seconds = 120.0), Maneuver(4, "You have arrived.", 60, 60),
                ),
            ),
            region, RouteOptions(),
        )
        val s = NavigationSession(two, p, scope, say = { null }, clock = { now }).also { it.start() }
        (0..36).forEach { fix(p, at(it * 100.0)) }
        assertEquals(4000.0, s.update!!.next!!.along, 5.0)
        s.skipNextStop()
        assertEquals(6000.0, s.update!!.next!!.along, 5.0)
        val nav = Navigator(NavRoute(two))
        nav.update(Fix(at(0.0), 0, speedMps = 20.0, accuracyM = 5.0))
        nav.skipNextStop()
        val turn = nav.update(Fix(at(100.0), 5_000, speedMps = 20.0, accuracyM = 5.0)).next!!.maneuver
        assertEquals(null, turn.verbalPre)
        assertEquals("", turn.verbalPost)
    }

    @Test
    fun aRefuellingOnTheWayTellsTheRideItsRecordingWillBe() = kotlinx.coroutines.test.runTest {
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(ride, p, scope, say = { null }, clock = { now }).also { it.start() }
        assertEquals(null, s.refueled(now = 1L))
        (0..40).forEach { fix(p, at(it * 100.0), advanceMs = 5_000) }
        val (began, km) = s.refueled(now = 10_000_000L)!!
        assertEquals(4.0, km, 0.05)
        (41..60).forEach { fix(p, at(it * 100.0), advanceMs = 5_000) }
        // The same ride at a second tank, and in its recording, also when it is saved much later.
        assertEquals(began, s.refueled(now = 99_000_000L)!!.first)
        val track = s.recorded().build(200_000_000L)!!
        assertEquals(began, track.startedAt)
        assertEquals(6.0, track.summary.km, 0.05)
    }

    @Test
    fun theRoadToThePumpIsNotOnTheNewTank() {
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(ride, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        fix(p, at(0.0))
        s.refueled()
        val full = s.rangeLeftKm!!
        fix(p, at(4000.0), advanceMs = 600_000)
        fix(p, at(4100.0))
        assertEquals(0.1, full - s.rangeLeftKm!!, 0.05)
    }

    @Test
    fun aFillUpTakenBackInATunnelStillCountsTheTunnel() {
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(ride, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        fix(p, at(0.0))
        val full = s.rangeLeftKm!!
        s.refueled()
        s.undoRefueled(null)
        fix(p, at(4000.0), advanceMs = 600_000)
        fix(p, at(4100.0))
        assertEquals(4.1, full - s.rangeLeftKm!!, 0.1)
    }

    /** 6 km with a ferry from 1 to 5 km. */
    private val byFerry = Ride("road", emptyList(), ride.stops, Ride.Source.GOOGLE_LINK).routed(
        ValhallaRoute.Result(
            shape, 6.0, 360.0,
            listOf(
                Maneuver(1, "Go.", 0, 10, km = 1.0, seconds = 60.0), Maneuver(28, "Take the ferry.", 10, 50, km = 4.0, seconds = 240.0),
                Maneuver(29, "Go.", 50, 60, km = 1.0, seconds = 60.0), Maneuver(4, "You have arrived.", 60, 60),
            ),
        ),
        region, RouteOptions(),
    )

    @Test
    fun aFerryBurnsNoFuelWithOrWithoutGps() {
        for (gps in listOf(true, false)) {
            val p = FakePlatform().also { it.fail = true }
            val s = NavigationSession(byFerry, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
            fix(p, at(0.0))
            val full = s.rangeLeftKm!!
            for (i in 1..60) if (gps || i !in 11..49) fix(p, at(i * 100.0, if (i == 50) 15.0 else 0.0), advanceMs = if (!gps && i == 50) 600_000 else 5_000)
            assertEquals(2.0, full - s.rangeLeftKm!!, 0.15, "gps $gps")
        }
    }

    /** Ashore 400 m beside the road, a new one is computed before the position is on the old one again. */
    @Test
    fun aFerryBurnsNoFuelWhenTheRoadIsComputedAgainAshore() {
        val p = FakePlatform()
        val s = NavigationSession(byFerry, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        (0..10).forEach { fix(p, at(it * 100.0), advanceMs = 5_000) }
        val aboard = s.rangeLeftKm!!
        fix(p, at(5000.0, 400.0), advanceMs = 600_000)
        repeat(20) { fix(p, at(5000.0, 400.0)) }
        assertTrue(p.calls.isNotEmpty())
        assertEquals(0.0, aboard - s.rangeLeftKm!!, 0.15)
    }

    /** A coarse position does not end the gap on a new road either. */
    @Test
    fun aCoarsePositionOnANewRoadBurnsNoFuel() {
        val p = FakePlatform()
        val s = NavigationSession(ride, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        fix(p, at(0.0))
        val full = s.rangeLeftKm!!
        repeat(20) {
            now += if (it == 0) 180_000 else 1000
            p.onFix!!(Fix(at(3000.0, 900.0), now, speedMps = 0.0, accuracyM = 400.0))
        }
        assertTrue(p.calls.isNotEmpty())
        assertEquals(0.0, full - s.rangeLeftKm!!, 0.05)
    }

    @Test
    fun aNewRoadAfterFillingUpDoesNotCountTheRoadToThePump() {
        val p = FakePlatform()
        val s = NavigationSession(withStop, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        fix(p, at(0.0))
        s.refueled()
        val full = s.rangeLeftKm!!
        s.skipNextStop()
        fix(p, at(4000.0), advanceMs = 600_000)
        fix(p, at(4100.0))
        assertEquals(0.1, full - s.rangeLeftKm!!, 0.05)
    }

    @Test
    fun fillingUpDuringAGapStartsAgainFromAFullTank() {
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(ride, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        fix(p, at(0.0))
        val full = s.rangeLeftKm!!
        fix(p, at(4000.0, 80.0), advanceMs = 180_000)
        s.refueled()
        fix(p, at(4100.0))
        assertEquals(0.13, full - s.rangeLeftKm!!, 0.05)
    }

    private fun leftAfter(gap: (FakePlatform) -> Unit): Double {
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(ride, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        fix(p, at(0.0))
        val full = s.rangeLeftKm!!
        gap(p)
        return full - s.rangeLeftKm!!
    }

    @Test
    fun theKmOfATunnelBurnFuel() = assertEquals(4.0, leftAfter { fix(it, at(4000.0), advanceMs = 180_000) }, 0.05)

    @Test
    fun aJumpThatNobodyCanRideBurnsNoFuel() = assertEquals(0.0, leftAfter { fix(it, at(4000.0)) }, 0.05)

    @Test
    fun aLongJumpBesideTheRoadBurnsNoFuel() = assertEquals(0.0, leftAfter { fix(it, at(4000.0, 900.0), advanceMs = 180_000) }, 0.05)

    @Test
    fun aFirstFixBesideTheRoadAfterATunnelLosesNoKm() = assertEquals(4.1, leftAfter {
        fix(it, at(4000.0, 80.0), advanceMs = 180_000)
        fix(it, at(4100.0))
    }, 0.05)

    /** Out 6 km and back on a street 1.2 km to the east: cutting across is 1.2 km, not the 13 km of the road. */
    @Test
    fun aShortcutDuringAGapBurnsTheStraightLine() {
        val points = (0..60).map { at(it * 100.0) } + (60 downTo 0).map { at(it * 100.0, 1200.0) }
        val loop = road(listOf(Stop("Home", points.first()), Stop("Bar", points.last())), points)
        val p = FakePlatform().also { it.fail = true }
        val s = NavigationSession(loop, p, scope, say = { null }, clock = { now }, rangeBike = Bike(id = "b", name = "Bike", tankLitres = 10.0, kmPerLitre = 20.0)).also { it.start() }
        fix(p, at(0.0))
        val full = s.rangeLeftKm!!
        fix(p, at(0.0, 1200.0), advanceMs = 3_600_000)
        assertEquals(1.2, full - s.rangeLeftKm!!, 0.05)
    }

    // --- the navigator alone: the interval to the millisecond ---

    @Test
    fun theNavigatorAsksAgainExactlyAtTheRetryInterval() {
        val nav = Navigator(NavRoute(ride))
        fun fix(t: Long, point: LatLon) = Fix(point, t, speedMps = 20.0, accuracyM = 5.0)
        nav.update(fix(0, onRoad))
        nav.update(fix(1_000, away))
        val first = nav.update(fix(1_000 + awayMs, away))
        assertTrue(first.reroute)
        val t0 = 1_000 + awayMs
        assertFalse(nav.update(fix(t0 + retryMs - 1, away)).reroute)
        assertTrue(nav.update(fix(t0 + retryMs, away)).reroute)
        assertFalse(nav.update(fix(t0 + retryMs + 1, away)).reroute)
        assertFalse(nav.update(fix(t0 + 2 * retryMs - 1, away)).reroute)
        assertTrue(nav.update(fix(t0 + 2 * retryMs, away)).reroute)
    }

    @Test
    fun aRouteThatCannotBeComputedAgainNeverAsks() {
        val gpx = Ride("track", shape, listOf(Stop("A", shape.first()), Stop("B", shape.last())), Ride.Source.GPX)
        val nav = Navigator(NavRoute(gpx))
        nav.update(Fix(onRoad, 0, speedMps = 20.0, accuracyM = 5.0))
        val asked = (1..200).count { nav.update(Fix(away, it * 1000L, speedMps = 20.0, accuracyM = 5.0)).reroute }
        assertEquals(0, asked)
    }
}
