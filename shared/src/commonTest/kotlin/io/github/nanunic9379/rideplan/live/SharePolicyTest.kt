package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharePolicyTest {
    private fun kmh(v: Double) = v / 3.6

    @Test
    fun intervalIsSlowWhenStoppedAndFastWhenFast() {
        assertEquals(SharePolicy.MAX_INTERVAL_MS, SharePolicy.intervalMs(null, null, connected = true))
        assertEquals(SharePolicy.MAX_INTERVAL_MS, SharePolicy.intervalMs(0.0, null, connected = true))
        assertEquals(SharePolicy.MAX_INTERVAL_MS, SharePolicy.intervalMs(8.0, null, connected = true))
        assertEquals(SharePolicy.MIN_INTERVAL_MS, SharePolicy.intervalMs(90.0, null, connected = true))
        assertEquals(SharePolicy.MIN_INTERVAL_MS, SharePolicy.intervalMs(140.0, null, connected = true))
        val mid = SharePolicy.intervalMs(50.0, null, connected = true)
        assertTrue(mid in (SharePolicy.MIN_INTERVAL_MS + 1) until SharePolicy.MAX_INTERVAL_MS, "$mid")
        // Faster never means a longer wait.
        var last = Long.MAX_VALUE
        for (v in 0..150 step 5) {
            val i = SharePolicy.intervalMs(v.toDouble(), null, connected = true)
            assertTrue(i <= last && i in SharePolicy.MIN_INTERVAL_MS..SharePolicy.MAX_INTERVAL_MS)
            last = i
        }
    }

    @Test
    fun aTurnBringsTheIntervalDownWhileMoving() {
        assertEquals(SharePolicy.MIN_INTERVAL_MS, SharePolicy.intervalMs(40.0, 90.0, connected = true))
        assertTrue(SharePolicy.intervalMs(40.0, 10.0, connected = true) > SharePolicy.MIN_INTERVAL_MS)
        // Turning on the spot (a car park) is not a reason to send more.
        assertEquals(SharePolicy.MAX_INTERVAL_MS, SharePolicy.intervalMs(5.0, 90.0, connected = true))
    }

    @Test
    fun withoutConnectionItThrottlesToTheMaximum() {
        assertEquals(SharePolicy.MAX_INTERVAL_MS, SharePolicy.intervalMs(120.0, 90.0, connected = false))
    }

    @Test
    fun turnIsTheSmallestAngle() {
        assertEquals(20.0, SharePolicy.turn(350.0, 10.0))
        assertEquals(20.0, SharePolicy.turn(10.0, 350.0))
        assertEquals(180.0, SharePolicy.turn(0.0, 180.0))
        assertEquals(0.0, SharePolicy.turn(720.0, 0.0))
    }

    @Test
    fun stopsAtArrivalAndAfterEightHours() {
        assertNull(SharePolicy.stopReason(0, 60_000, arrived = false))
        assertEquals(ShareStop.ARRIVED, SharePolicy.stopReason(0, 60_000, arrived = true))
        assertNull(SharePolicy.stopReason(1_000, 1_000 + SharePolicy.MAX_DURATION_MS - 1, arrived = false))
        assertEquals(ShareStop.MAX_TIME, SharePolicy.stopReason(1_000, 1_000 + SharePolicy.MAX_DURATION_MS, arrived = false))
        assertEquals(8 * 3600_000L, SharePolicy.MAX_DURATION_MS)
    }

    private val home = PrivateZone("h", "Home", 45.0, 9.0, 500)

    @Test
    fun nothingInsideAPrivateZone() {
        assertFalse(SharePolicy.allowed(LatLon(45.0, 9.0), listOf(home)))
        assertFalse(SharePolicy.allowed(LatLon(45.003, 9.0), listOf(home))) // about 330 m
        assertTrue(SharePolicy.allowed(LatLon(45.01, 9.0), listOf(home))) // about 1.1 km
        assertTrue(SharePolicy.allowed(LatLon(45.0, 9.0), emptyList()))
    }

    @Test
    fun scheduleSendsFirstFixThenWaitsForTheInterval() {
        val s = ShareSchedule()
        val p = LatLon(45.1, 9.1)
        val first = s.next(Fix(p, 0, speedMps = kmh(50.0), bearing = 10.0), 0, emptyList(), connected = true)
        assertNotNull(first)
        assertEquals(50.0, first.speedKmh!!, 1e-9)
        assertFalse(first.stopped)
        assertNull(s.next(Fix(p, 1_000, speedMps = kmh(50.0), bearing = 12.0), 1_000, emptyList(), connected = true))
        val wait = SharePolicy.intervalMs(50.0, 0.0, connected = true)
        assertNull(s.next(Fix(p, wait - 1, speedMps = kmh(50.0), bearing = 12.0), wait - 1, emptyList(), connected = true))
        assertNotNull(s.next(Fix(p, wait, speedMps = kmh(50.0), bearing = 12.0), wait, emptyList(), connected = true))
    }

    @Test
    fun scheduleSendsSoonerAtAJunction() {
        val s = ShareSchedule()
        val p = LatLon(45.1, 9.1)
        assertNotNull(s.next(Fix(p, 0, speedMps = kmh(30.0), bearing = 0.0), 0, emptyList(), connected = true))
        val t = SharePolicy.MIN_INTERVAL_MS
        assertNull(s.next(Fix(p, t, speedMps = kmh(30.0), bearing = 5.0), t, emptyList(), connected = true))
        assertNotNull(s.next(Fix(p, t, speedMps = kmh(30.0), bearing = 90.0), t, emptyList(), connected = true))
    }

    @Test
    fun insideAZoneOnlyTheCityGridGoesOutWithNoSpeedOrHeading() {
        for (precision in SharePrecision.entries) {
            val s = ShareSchedule(precision)
            val inside = Fix(LatLon(45.001234, 9.002345), 0, speedMps = kmh(40.0), bearing = 80.0)
            val out = s.next(inside, 0, listOf(home), connected = true)!!
            assertEquals(RoomSharePolicy.snap(45.001234), out.lat)
            assertEquals(RoomSharePolicy.snap(9.002345), out.lon)
            assertNull(out.speedKmh)
            assertNull(out.headingDeg)
            assertFalse(out.stopped)
            assertTrue(s.inPrivateZone)
            assertTrue(s.areaOnly)
            // The next area waits for the city interval.
            assertNull(s.next(inside, 120_000, listOf(home), connected = true))
            assertNotNull(s.next(inside, RoomSharePolicy.CITY_INTERVAL_MS, listOf(home), connected = true))
        }
    }

    @Test
    fun nothingSettingSendsNothingInsideAZone() {
        val s = ShareSchedule()
        val inside = Fix(LatLon(45.0, 9.0), 0, speedMps = kmh(40.0))
        assertNull(s.next(inside, 0, listOf(home), connected = true, inZone = PrivateZoneShare.NOTHING))
        assertTrue(s.inPrivateZone)
        assertFalse(s.areaOnly)
    }

    @Test
    fun outsideAZoneTheChosenPrecisionApplies() {
        val exact = ShareSchedule(SharePrecision.EXACT).next(Fix(LatLon(45.02, 9.0), 0, speedMps = kmh(40.0), bearing = 10.0), 0, listOf(home), connected = true)!!
        assertEquals(45.02, exact.lat)
        assertNotNull(exact.speedKmh)
        val city = ShareSchedule(SharePrecision.CITY).next(Fix(LatLon(45.02, 9.0), 0, speedMps = kmh(40.0)), 0, listOf(home), connected = true)!!
        assertEquals(RoomSharePolicy.snap(45.02), city.lat)
        assertNull(city.speedKmh)
    }

    @Test
    fun scheduleHoldsBackFixesInPrivateZones() {
        val s = ShareSchedule()
        val inside = Fix(LatLon(45.0, 9.0), 0, speedMps = kmh(40.0))
        assertNull(s.next(inside, 0, listOf(home), connected = true, inZone = PrivateZoneShare.NOTHING))
        assertTrue(s.inPrivateZone)
        assertNull(s.next(inside.copy(timeMs = 120_000), 120_000, listOf(home), connected = true, inZone = PrivateZoneShare.NOTHING))
        val outside = s.next(Fix(LatLon(45.02, 9.0), 121_000, speedMps = kmh(40.0)), 121_000, listOf(home), connected = true)
        assertNotNull(outside)
        assertFalse(s.inPrivateZone)
    }

    @Test
    fun stoppedFlagUnderWalkingPace() {
        val s = ShareSchedule()
        val fix = s.next(Fix(LatLon(45.1, 9.1), 0, speedMps = 0.3), 0, emptyList(), connected = true)
        assertNotNull(fix)
        assertTrue(fix.stopped)
        val unknown = ShareSchedule().next(Fix(LatLon(45.1, 9.1), 0), 0, emptyList(), connected = true)
        assertNotNull(unknown)
        assertNull(unknown.speedKmh)
    }

    private fun pos(id: String, at: Long, lat: Double = 45.0) = FriendPosition(id, id.uppercase(), lat, 9.0, 40, false, at)

    @Test
    fun feedKeepsTheNewestPositionOfEachRider() {
        val l = LatestPositions()
        assertEquals(listOf("a"), l.add(pos("a", 1)).map { it.id })
        assertEquals(listOf("a", "b"), l.add(pos("b", 2)).map { it.id })
        val updated = l.add(pos("a", 3, lat = 46.0))
        assertEquals(setOf("a", "b"), updated.map { it.id }.toSet())
        assertEquals(46.0, updated.first { it.id == "a" }.lat)
        // An older position arriving late does not move the rider back.
        val late = l.add(pos("a", 2, lat = 44.0))
        assertEquals(46.0, late.first { it.id == "a" }.lat)
    }

    @Test
    fun feedForgetsTheOldestRiderBeyondTheLimit() {
        val l = LatestPositions(maxFriends = 2)
        l.add(pos("a", 1))
        l.add(pos("b", 2))
        assertEquals(listOf("b", "c"), l.add(pos("c", 3)).map { it.id })
    }
}
