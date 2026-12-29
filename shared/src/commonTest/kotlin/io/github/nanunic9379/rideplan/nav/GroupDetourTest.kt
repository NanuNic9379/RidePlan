package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import io.github.nanunic9379.rideplan.route.Curves
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.RoutingRegion
import io.github.nanunic9379.rideplan.route.ValhallaRoute
import io.github.nanunic9379.rideplan.route.routed
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Group ride detours (#407): go to a rider or take the fastest way, then back to the group route. */
class GroupDetourTest {
    private val mPerDegLat = 6371008.8 * PI / 180
    private val mPerDegLon = mPerDegLat * cos(45.0 * PI / 180)
    private fun at(north: Double, east: Double = 0.0) = LatLon(45.0 + north / mPerDegLat, 9.0 + east / mPerDegLon)

    private val region = RoutingRegion("test", listOf(8.0, 44.0, 10.0, 46.0), "test.tar.gz", 1, 1, "ab", "2026-11-22T21:00:00Z", "3.9.2")
    private val planned = RouteOptions(curves = Curves.MAX, avoidTowns = true, avoidTolls = true, noMotorways = true)

    /** A road along [points], ending at its last stop, as the phone would compute it. */
    private fun road(stops: List<Stop>, points: List<LatLon>, options: RouteOptions): Ride {
        val last = points.lastIndex
        val km = (1..last).sumOf { distanceKm(points[it - 1], points[it]) }
        return Ride("road", emptyList(), stops, Ride.Source.GOOGLE_LINK).routed(
            ValhallaRoute.Result(points, km, km * 60, listOf(Maneuver(1, "Go.", 0, last, km = km, seconds = km * 60), Maneuver(4, "You have arrived.", last, last))),
            region, options,
        )
    }

    /** 6 km north, then 2 km east to the bar. */
    private val shape = (0..60).map { at(it * 100.0) } + (1..20).map { at(6000.0, it * 100.0) }
    private val ride = road(listOf(Stop("Home", shape.first()), Stop("Bar", shape.last())), shape, planned)

    /** Points every 25 m on the straight line from [a] to [b]. */
    private fun straight(a: LatLon, b: LatLon): List<LatLon> {
        val n = max(1, (distanceKm(a, b) * 1000 / 25).roundToInt())
        return (0..n).map { i -> LatLon(a.lat + (b.lat - a.lat) * i / n, a.lon + (b.lon - a.lon) * i / n) }
    }

    private class Call(val from: LatLon, val stops: List<Stop>, val options: RouteOptions)

    private inner class DetourPlatform : NavigationPlatform {
        var onFix: ((Fix) -> Unit)? = null
        var fail = false
        /** The road is not ready until this is completed. */
        var computing: CompletableDeferred<Unit>? = null
        val calls = mutableListOf<Call>()
        val spoken = mutableListOf<String>()
        override suspend fun requestLocation() = true
        override fun startLocation(onFix: (Fix) -> Unit) { this.onFix = onFix }
        override fun stopLocation() { onFix = null }
        override fun speak(text: String) { spoken += text }
        override fun stopSpeaking() = Unit
        override fun keepScreenOn(on: Boolean) = Unit
        override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? {
            calls += Call(from, stops, options)
            if (fail) return null
            computing?.await()
            return road(listOf(Stop(null, from)) + stops, straight(from, stops.last().point), options)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L

    @AfterTest
    fun cancelScope() = scope.cancel()

    private fun session(p: DetourPlatform) = NavigationSession(
        ride, p, scope,
        say = { a -> if (a is Announcement.Arrived) "reached ${a.stop.stop.name}" else null },
        clock = { now },
    ).also { it.start() }

    private fun fix(p: DetourPlatform, point: LatLon, advanceMs: Long = 1000) {
        now += advanceMs
        p.onFix!!(Fix(point, now, speedMps = 20.0, accuracyM = 5.0))
    }

    private fun along(p: DetourPlatform, points: List<LatLon>) = points.forEach { fix(p, it) }

    // The rules

    @Test
    fun aDetourKeepsTheBikeAndTheAvoidsButNotTheLongWayRound() {
        val o = GroupDetour.options(planned.copy(mode = RidingMode.entries.first()))
        assertEquals(Curves.NORMAL, o.curves)
        assertFalse(o.avoidTowns)
        assertNull(o.mode)
        assertTrue(o.avoidTolls)
        assertTrue(o.noMotorways)
    }

    @Test
    fun aDetourGoesToTheRiderOrToTheFinish() {
        val stops = listOf(Stop("Home", at(0.0)), Stop("Lunch", at(1000.0)), Stop("Bar", at(2000.0)))
        assertEquals(listOf(Stop("Marco", at(5.0))), GroupDetour.stops(Detour.ToRider("m", "Marco", at(5.0)), stops))
        assertEquals(listOf(stops.last()), GroupDetour.stops(Detour.Fastest, stops))
    }

    @Test
    fun aMovingRiderIsFollowedOnlyWhenWorthIt() {
        assertTrue(GroupDetour.shouldFollow(null, at(0.0), 0, 0))
        // Moved far, but the last road is too recent.
        assertFalse(GroupDetour.shouldFollow(at(0.0), at(500.0), 0, GroupDetour.FOLLOW_EVERY_MS - 1))
        // Old enough, but hardly moved.
        assertFalse(GroupDetour.shouldFollow(at(0.0), at(100.0), 0, GroupDetour.FOLLOW_EVERY_MS))
        assertTrue(GroupDetour.shouldFollow(at(0.0), at(200.0), 0, GroupDetour.FOLLOW_EVERY_MS))
    }

    @Test
    fun aRiderIsReachedWhenClose() {
        assertTrue(GroupDetour.reached(at(0.0), at(70.0)))
        assertFalse(GroupDetour.reached(at(0.0), at(100.0)))
    }

    // In the session

    @Test
    fun goingToARiderPutsTheGroupRouteOnHoldAndReachingThemBringsItBack() {
        val p = DetourPlatform()
        val s = session(p)
        along(p, (0..20).map { at(it * 25.0) })
        val marco = at(500.0, 600.0)
        s.goToRider("m", "Marco", marco)
        assertEquals(Detour.ToRider("m", "Marco", marco), s.detour)
        assertEquals(listOf(Stop("Marco", marco)), p.calls.single().stops)
        assertEquals(Curves.NORMAL, p.calls.single().options.curves)
        assertTrue(p.calls.single().options.avoidTolls)
        assertEquals(marco, s.ride.line.last())
        // The group's gaps stay on the planned route.
        assertSame(ride, s.plannedRoute.ride)
        along(p, straight(at(500.0), marco))
        assertNull(s.detour)
        assertFalse(s.arrived)
        assertTrue("reached Marco" in p.spoken)
        assertSame(ride, s.ride)
        s.close()
    }

    @Test
    fun backToGroupRouteByHand() {
        val p = DetourPlatform()
        val s = session(p)
        along(p, (0..20).map { at(it * 25.0) })
        s.goToRider("m", "Marco", at(500.0, 2000.0))
        along(p, straight(at(500.0), at(500.0, 300.0)))
        assertIs<Detour.ToRider>(s.detour)
        s.resumeGroupRoute()
        assertNull(s.detour)
        assertSame(ride, s.ride)
        s.close()
    }

    @Test
    fun noRoadDataKeepsTheGroupRoute() {
        val p = DetourPlatform().apply { fail = true }
        val s = session(p)
        along(p, (0..20).map { at(it * 25.0) })
        s.takeFastestWay()
        assertNull(s.detour)
        assertTrue(s.detourFailed)
        assertFalse(s.rerouting)
        assertSame(ride, s.ride)
        s.dismissDetourFailed()
        assertFalse(s.detourFailed)
        s.close()
    }

    @Test
    fun aRoadGivenUpWhileItIsComputedIsNoFailure() {
        val p = DetourPlatform().apply { computing = CompletableDeferred() }
        val s = session(p)
        along(p, (0..20).map { at(it * 25.0) })
        s.goToRider("m", "Marco", at(500.0, 600.0))
        assertTrue(s.rerouting)
        // Another rider instead: still computing, for them.
        s.goToRider("a", "Anna", at(500.0, 900.0))
        assertTrue(s.rerouting)
        assertFalse(s.detourFailed)
        s.resumeGroupRoute()
        assertFalse(s.rerouting)
        assertFalse(s.detourFailed)
        assertNull(s.detour)
        assertSame(ride, s.ride)
        // The long pause comes while a road is computed.
        s.takeFastestWay()
        s.stop()
        assertFalse(s.rerouting)
        assertFalse(s.detourFailed)
        s.close()
    }

    @Test
    fun goThereKeepsRidingToWithoutAnySecondRoad() {
        val p = DetourPlatform().apply { fail = true }
        val s = session(p)
        along(p, (0..20).map { at(it * 25.0) })
        s.ridingToMember("g:m", "Alex")
        assertEquals(RideTarget("g:m", "Alex"), s.ridingTo)
        assertTrue(p.calls.isEmpty())
        assertFalse(s.detourFailed)
        assertNull(s.detour)
        val u = s.update!!
        assertEquals(io.github.nanunic9379.rideplan.live.RidingToYou.memberOf("g:m"), s.ridingToMember(u)?.memberId)
        s.close()
    }

    @Test
    fun ridingToSurvivesAFailedDetourRoute() {
        val p = DetourPlatform().apply { fail = true }
        val s = session(p)
        along(p, (0..20).map { at(it * 25.0) })
        s.ridingToMember("g:m", "Alex")
        s.goToRider("g:m", "Alex", at(500.0, 600.0))
        assertNull(s.detour)
        assertFalse(s.detourFailed)
        assertNotNull(s.ridingToMember(s.update!!))
        s.close()
    }

    @Test
    fun ridingToEndsWithTheNavigation() {
        val p = DetourPlatform()
        val s = session(p)
        along(p, (0..20).map { at(it * 25.0) })
        s.ridingToMember("g:m", "Alex")
        s.stop()
        assertNull(s.ridingTo)
        s.close()
    }

    @Test
    fun theRoadFollowsAMovingRiderAtAReasonablePace() {
        val p = DetourPlatform()
        val s = session(p)
        along(p, (0..20).map { at(it * 25.0) })
        s.goToRider("m", "Marco", at(500.0, 2000.0))
        // Moved, but the road is just computed: only the target changes.
        s.moveDetourTarget("m", at(800.0, 2000.0))
        assertEquals(1, p.calls.size)
        assertEquals(at(800.0, 2000.0), (s.detour as Detour.ToRider).target)
        // Another rider's position changes nothing.
        s.moveDetourTarget("x", at(900.0, 2000.0))
        // Half a minute later, still waiting where the detour starts.
        fix(p, at(500.0), GroupDetour.FOLLOW_EVERY_MS)
        s.moveDetourTarget("m", at(1000.0, 2000.0))
        assertEquals(2, p.calls.size)
        assertEquals(listOf(Stop("Marco", at(1000.0, 2000.0))), p.calls.last().stops)
        assertEquals(at(1000.0, 2000.0), s.ride.line.last())
        s.close()
    }

    @Test
    fun theFastestWayLeadsToTheRealFinish() {
        val p = DetourPlatform()
        val s = session(p)
        along(p, (0..20).map { at(it * 25.0) })
        s.takeFastestWay()
        assertEquals(Detour.Fastest, s.detour)
        assertEquals(listOf(Stop("Bar", shape.last())), p.calls.single().stops)
        along(p, straight(at(500.0), shape.last()))
        assertTrue(s.arrived)
        s.close()
    }
}
