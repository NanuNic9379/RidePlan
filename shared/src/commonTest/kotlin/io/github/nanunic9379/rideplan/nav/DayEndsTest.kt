package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.DayCap
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.RoutingRegion
import io.github.nanunic9379.rideplan.route.ValhallaRoute
import io.github.nanunic9379.rideplan.route.routed
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Arrival at the end of a day of a multi-day ride (#821). */
class DayEndsTest {
    private val mPerDegLat = 6371008.8 * PI / 180
    private val mPerDegLon = mPerDegLat * cos(45.0 * PI / 180)
    private fun at(north: Double) = LatLon(45.0 + north / mPerDegLat, 9.0)
    private val region = RoutingRegion("test", listOf(8.0, 44.0, 10.0, 46.0), "test.tar.gz", 1, 1, "ab", "2026-11-22T21:00:00Z", "3.9.2")

    /** 30 km north, a point every 100 m; 3000 s of riding: 100 s a km. */
    private val shape = (0..300).map { at(it * 100.0) }

    private fun ride(stops: List<Stop>, cap: DayCap? = null): Ride =
        Ride("t", emptyList(), stops, Ride.Source.GOOGLE_LINK, dayCap = cap)
            .routed(ValhallaRoute.Result(shape, 30.0, 3000.0, emptyList()), region)

    private val threeDays = ride(
        listOf(Stop("A", at(0.0)), Stop("B", at(10_000.0), overnight = true), Stop("C", at(20_000.0), overnight = true), Stop("D", at(30_000.0))),
    )

    private fun ends(r: Ride) = DayEnds.of(NavRoute(r), r)

    @Test
    fun overnightStopsAreDayEndsAndTheFinishIsNot() {
        val e = ends(threeDays).ends
        assertEquals(listOf(1, 2), e.map { it.day })
        assertTrue(e.all { it.days == 3 })
        assertTrue(abs(e[0].alongM - 10_000.0) < 50.0)
        assertTrue(abs(e[1].alongM - 20_000.0) < 50.0)
    }

    @Test
    fun tomorrowIsTheRidingTimeOfTheNextDay() {
        val e = ends(threeDays).ends
        // 10 km at 100 s a km.
        assertTrue(abs(assertNotNull(e[0].nextSeconds) - 1000.0) < 20.0)
        assertTrue(abs(assertNotNull(e[1].nextSeconds) - 1000.0) < 20.0)
    }

    @Test
    fun aRideWithoutDaysHasNoDayEnds() {
        val plain = ride(listOf(Stop("A", at(0.0)), Stop("B", at(15_000.0)), Stop("D", at(30_000.0))))
        assertTrue(ends(plain).isEmpty)
    }

    @Test
    fun aDayCapMakesDayEndsToo() {
        val capped = ride(listOf(Stop("A", at(0.0)), Stop("D", at(30_000.0))), cap = DayCap(DayCap.Unit.KM, 12.0))
        val e = ends(capped).ends
        assertEquals(2, e.size)
        assertTrue(e.all { it.days == 3 })
    }

    @Test
    fun arrivalOnlyNearTheEndAndNeverWhileMoving() {
        val e = ends(threeDays)
        val end = e.ends[0].alongM
        assertNull(e.arrived(end - 2000.0, RideMotion.STOPPED, 0))
        assertNull(e.arrived(end, RideMotion.MOVING, 0))
        assertEquals(1, e.arrived(end - 30.0, RideMotion.STOPPED, 0)?.day)
        assertEquals(1, e.arrived(end, RideMotion.SLOW, 0)?.day)
    }

    @Test
    fun aDayEndIsShownOnce() {
        val e = ends(threeDays)
        assertNull(e.arrived(e.ends[0].alongM, RideMotion.STOPPED, 1))
        assertEquals(2, e.arrived(e.ends[1].alongM, RideMotion.STOPPED, 1)?.day)
    }

    @Test
    fun startingOnDayTwoLooksForTheRoadFromWhereDayTwoBegins() {
        val nav = Navigator(NavRoute(threeDays), startAlongM = 9_700.0)
        val u = nav.update(Fix(at(10_100.0), 0, speedMps = 0.0, accuracyM = 5.0))
        assertTrue(u.onRoute)
        assertTrue(abs(u.alongM - 10_100.0) < 60.0)
    }
}
