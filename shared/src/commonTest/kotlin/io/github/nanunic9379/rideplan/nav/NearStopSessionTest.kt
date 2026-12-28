package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** A stop reached only nearby, in a navigation (#1001). */
class NearStopSessionTest {
    private fun at(m: Double, off: Double = 0.0) = LatLon(44.0 + m / 111_195.0, 11.0 + off / 80_000.0)

    private val stops = listOf(
        Stop("Start", at(0.0)), Stop(null, at(4_900.0), Stop.Kind.VIA), Stop("Vieste", at(5_000.0)), Stop("Peschici", at(10_000.0)), Stop("End", at(15_000.0)),
    )

    private fun road(s: List<Stop>) = Ride(
        "r", (0..150).map { at(it * 100.0) }.filter { it.lat >= s.first().point.lat }, s, Ride.Source.GOOGLE_LINK,
        route = RouteInfo(regionId = "t", osmDate = "", engine = "", km = 15.0, seconds = 900.0, options = RouteOptions()),
    )

    private inner class Phone : NavigationPlatform {
        var onFix: ((Fix) -> Unit)? = null
        var fail = false
        var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        val asked = mutableListOf<List<String?>>()
        override suspend fun requestLocation() = true
        override fun startLocation(onFix: (Fix) -> Unit) { this.onFix = onFix }
        override fun stopLocation() { onFix = null }
        override fun speak(text: String) = Unit
        override fun stopSpeaking() = Unit
        override fun keepScreenOn(on: Boolean) = Unit
        override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? {
            asked += stops.map { it.name }
            gate?.await()
            return if (fail) null else road(listOf(Stop(null, from)) + stops)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L

    @AfterTest
    fun cancelScope() = scope.cancel()

    private fun parkedBefore(phone: Phone, on: Boolean = true, waitS: Int = 60): NavigationSession {
        val s = NavigationSession(road(stops), phone, scope, say = { null }, clock = { now }, autoNextStop = on, nextStopWaitS = waitS).also { it.start() }
        (0..47).forEach { fix(phone, at(it * 100.0), 20.0) }
        return s
    }

    private fun fix(p: Phone, point: LatLon, speed: Double) {
        now += 1000
        p.onFix!!(Fix(point, now, speedMps = speed, accuracyM = 5.0))
    }

    @Test
    fun parkedNearTheStopNavigationGoesOnToTheNextOne() {
        val p = Phone()
        val s = parkedBefore(p)
        repeat(20) { fix(p, at(4_700.0), 0.0) }
        val near = assertNotNull(s.nearStop)
        assertEquals("Vieste", near.mark.stop.name)
        assertEquals("Peschici", near.next)
        repeat(60) { fix(p, at(4_700.0), 0.0) }
        assertNull(s.nearStop)
        // The road is computed once, without the stop and the point before it.
        assertEquals(listOf(listOf<String?>("Peschici", "End")), p.asked)
        assertEquals("Peschici", s.navigator.nextStop?.stop?.name)
    }

    @Test
    fun theWaitIsTheOneChosen() {
        val p = Phone()
        val s = parkedBefore(p, waitS = 120)
        repeat(20) { fix(p, at(4_700.0), 0.0) }
        assertEquals(120, s.nearStop?.seconds)
        repeat(60) { fix(p, at(4_700.0), 0.0) }
        assertNotNull(s.nearStop)
        repeat(60) { fix(p, at(4_700.0), 0.0) }
        assertEquals("Peschici", s.navigator.nextStop?.stop?.name)
    }

    @Test
    fun theNewRoadKnowsWhatWasRiddenBefore() {
        val p = Phone()
        val s = parkedBefore(p)
        repeat(20) { fix(p, at(4_700.0), 0.0) }
        s.leaveNearStop()
        val before = RouteLine(s.riddenBefore.points)
        assertEquals(4_700.0, before.length, 20.0)
        assertEquals(at(4_700.0).lat, before.points.last().lat, 0.0002)
    }

    @Test
    fun withoutANewRoadTheStopIsStillLeftBehind() {
        val p = Phone().also { it.fail = true }
        val s = parkedBefore(p)
        repeat(20) { fix(p, at(4_700.0), 0.0) }
        s.leaveNearStop()
        assertEquals("Peschici", s.navigator.nextStop?.stop?.name)
        assertEquals(listOf("Peschici", "End"), s.navigator.remainingStops().map { it.name })
    }

    @Test
    fun switchedOffOrHeldBackNothingHappens() {
        val off = Phone()
        val s = parkedBefore(off, on = false)
        repeat(100) { fix(off, at(4_700.0), 0.0) }
        assertNull(s.nearStop)
        assertEquals("Vieste", s.navigator.nextStop?.stop?.name)
        val held = Phone()
        val h = parkedBefore(held)
        repeat(20) { fix(held, at(4_700.0), 0.0) }
        h.keepNearStop()
        repeat(100) { fix(held, at(4_700.0), 0.0) }
        assertEquals("Vieste", h.navigator.nextStop?.stop?.name)
    }

    @Test
    fun aRoadStillBeingComputedDoesNotBringTheStopBack() {
        val p = Phone()
        val s = parkedBefore(p)
        repeat(12) { fix(p, at(4_700.0), 0.0) }
        assertNotNull(s.nearStop)
        p.gate = kotlinx.coroutines.CompletableDeferred()
        // Off the road: a new road to all the stops is asked for, then the rider goes on.
        repeat(6) { fix(p, at(4_700.0, 200.0), 0.0) }
        s.leaveNearStop()
        p.gate!!.complete(Unit)
        assertEquals(listOf<String?>("Peschici", "End"), p.asked.last())
        assertEquals("Peschici", s.navigator.nextStop?.stop?.name)
        assertEquals(listOf("Peschici", "End"), s.navigator.route.ride.stops.drop(1).map { it.name })
    }
}
