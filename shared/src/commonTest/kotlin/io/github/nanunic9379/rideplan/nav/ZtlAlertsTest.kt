package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.Ztl
import io.github.nanunic9379.rideplan.route.ZtlNearbyWatch
import io.github.nanunic9379.rideplan.route.ZtlOnRide
import io.github.nanunic9379.rideplan.route.ZtlTime
import io.github.nanunic9379.rideplan.route.ZtlVehicle
import io.github.nanunic9379.rideplan.route.ZtlVerdict
import io.github.nanunic9379.rideplan.route.ZtlWatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What the ZTL banner (nav/ZtlAlerts.kt) relies on, tested on its logic: the on-route [ZtlWatch], the
 * off-route [ZtlNearbyWatch] and the set of zones the voice has already named. Current behaviour.
 */
class ZtlAlertsTest {
    private fun tue(h: Int, m: Int = 0) = ZtlTime(5, 2, h * 60 + m)

    private fun onRide(id: String, fromKm: Double, toKm: Double, vararg tags: Pair<String, String>) =
        ZtlOnRide(Ztl(id, tags = mapOf(*tags)), fromKm, toKm, LatLon(0.0, 0.0), emptyList())

    /** The banner's rule for a spoken alert: the watch says "announce" and the zone was not named before. */
    private fun spoken(announced: MutableSet<String>, ahead: ZtlWatch.Ahead?): Boolean =
        ahead != null && ahead.announce && announced.add(ahead.zone.zone.id)

    // --- dedupe ---

    @Test
    fun aZoneIsSpokenOnceWhileTheRiderApproachesAndEntersIt() {
        val announced = HashSet<String>()
        val watch = ZtlWatch(listOf(onRide("a", 2.0, 2.4, "access" to "no")))
        val spokenAt = listOf(1_400.0, 1_600.0, 1_800.0, 1_950.0, 2_100.0, 2_300.0)
            .map { spoken(announced, watch.update(it, tue(9))) }
        assertEquals(listOf(false, true, false, false, false, false), spokenAt)
    }

    @Test
    fun piecesOfOneZoneWithinHalfAKilometreAreSpokenOnce() {
        val watch = ZtlWatch(listOf(onRide("a", 2.0, 2.1, "access" to "no"), onRide("b", 2.3, 2.4, "access" to "no")))
        assertTrue(assertNotNull(watch.update(1_700.0, tue(9))).announce)
        assertFalse(assertNotNull(watch.update(2_250.0, tue(9))).announce)
    }

    @Test
    fun twoZonesMoreThanSameKmApartAreSpokenSeparately() {
        val watch = ZtlWatch(listOf(onRide("a", 2.0, 2.1, "access" to "no"), onRide("b", 4.0, 4.1, "access" to "no")))
        assertTrue(assertNotNull(watch.update(1_700.0, tue(9))).announce)
        assertNull(watch.update(2_500.0, tue(9)))
        assertTrue(assertNotNull(watch.update(3_700.0, tue(9))).announce)
    }

    @Test
    fun theSetKeepsARouteZoneSilentOnTheDetourAndTheOtherWayRound() {
        val announced = HashSet<String>()
        val route = ZtlWatch(listOf(onRide("a", 2.0, 2.4, "access" to "no")))
        assertTrue(spoken(announced, route.update(1_700.0, tue(9))))
        // A wrong turn: the nearby watch sees the same zone and must not say it again.
        val zone = Ztl("a", ring = listOf(LatLon(0.0, 0.0), LatLon(0.0, 0.004), LatLon(0.004, 0.004), LatLon(0.004, 0.0), LatLon(0.0, 0.0)), tags = mapOf("access" to "no"))
        val nearby = ZtlNearbyWatch(listOf(zone), ZtlVehicle.MOTORCYCLE, 500.0, announced)
        val near = assertNotNull(nearby.update(LatLon(-0.002, 0.002), 0.0, tue(9)))
        assertFalse(near.announce)
    }

    // --- re-arming ---

    @Test
    fun aWatchDoesNotReArmAfterTheRiderLeavesAndComesBack() {
        val watch = ZtlWatch(listOf(onRide("a", 2.0, 2.4, "access" to "no")))
        assertTrue(assertNotNull(watch.update(1_700.0, tue(9))).announce)
        assertNull(watch.update(2_600.0, tue(9)))      // passed it
        assertNull(watch.update(1_000.0, tue(9)))      // a U-turn, far again
        assertFalse(assertNotNull(watch.update(1_700.0, tue(9))).announce)
    }

    @Test
    fun aNewRouteMakesANewWatchWhichAnnouncesAgainButTheSharedSetKeepsItQuiet() {
        val announced = HashSet<String>()
        val zones = listOf(onRide("a", 2.0, 2.4, "access" to "no"))
        assertTrue(spoken(announced, ZtlWatch(zones).update(1_700.0, tue(9))))
        val rerouted = ZtlWatch(zones).update(1_700.0, tue(9))
        assertTrue(assertNotNull(rerouted).announce)
        assertFalse(spoken(announced, rerouted))
        // A new set, as for a new zone file, speaks again.
        assertTrue(spoken(HashSet(), ZtlWatch(zones).update(1_700.0, tue(9))))
    }

    // --- the radius ---

    @Test
    fun theWarningStartsExactlyAtTheRadius() {
        val watch = ZtlWatch(listOf(onRide("a", 2.0, 2.4, "access" to "no")), warnM = 500.0)
        assertNull(watch.update(1_499.0, tue(9)))
        assertEquals(500.0, assertNotNull(ZtlWatch(listOf(onRide("a", 2.0, 2.4, "access" to "no")), warnM = 500.0).update(1_500.0, tue(9))).distanceM, 1e-9)
    }

    @Test
    fun theZoneStaysShownFifteenMetresAfterItsEndAndThenGoes() {
        val watch = ZtlWatch(listOf(onRide("a", 2.0, 2.4, "access" to "no")))
        assertNotNull(watch.update(2_415.0, tue(9)))
        assertNull(watch.update(2_415.5, tue(9)))
    }

    @Test
    fun aZeroRadiusNeverWarnsBeforeTheEntry() {
        val watch = ZtlWatch(listOf(onRide("a", 2.0, 2.4, "access" to "no")), warnM = 0.0)
        assertNull(watch.update(1_999.0, tue(9)))
        assertTrue(assertNotNull(watch.update(2_000.0, tue(9))).inside)
    }

    // --- the time window ---

    @Test
    fun aWindowAcrossMidnightWarnsOnBothSides() {
        val night = onRide("a", 2.0, 2.4, "access:conditional" to "no @ (22:00-02:00)")
        fun verdict(h: Int, m: Int = 0) = ZtlWatch(listOf(night)).update(1_700.0, tue(h, m))?.verdict
        assertEquals(ZtlVerdict.ACTIVE, verdict(23, 59))
        assertEquals(ZtlVerdict.ACTIVE, verdict(0, 0))
        assertEquals(ZtlVerdict.ACTIVE, verdict(1, 59))
        assertNull(verdict(2, 0))
        assertNull(verdict(21, 59))
    }

    @Test
    fun theWindowFollowsTheLocalClockOnTheDaysTheClockChanges() {
        val night = onRide("a", 2.0, 2.4, "access:conditional" to "no @ (Sa 22:00-06:00)")
        fun warns(epochDay: Long, utcMinute: Int, localMinute: Int) =
            ZtlWatch(listOf(night)).update(1_700.0, ZtlTime.now(epochDay * 86_400_000L + utcMinute * 60_000L, localMinute)) != null
        // 2026-03-29, Rome jumps from 01:59 to 03:00 at 01:00 UTC.
        assertTrue(warns(20_541, 30, 90))
        assertTrue(warns(20_541, 90, 210))
        assertFalse(warns(20_541, 5 * 60 + 30, 7 * 60 + 30))
        // 2026-10-25, back from 02:59 to 02:00: 02:30 happens twice and answers the same.
        assertTrue(warns(20_751, 30, 150))
        assertTrue(warns(20_751, 90, 150))
        assertFalse(warns(20_751, 6 * 60, 7 * 60))
    }

    @Test
    fun aClosedWindowIsSkippedButTheNextZoneStillWarns() {
        val closed = onRide("a", 2.0, 2.4, "access:conditional" to "no @ (Mo-Fr 08:00-18:00)")
        val open = onRide("b", 2.45, 2.8, "access" to "no")
        val watch = ZtlWatch(listOf(closed, open))
        val ahead = assertNotNull(watch.update(1_960.0, tue(22)))
        assertEquals("b", ahead.zone.zone.id)
    }
}
