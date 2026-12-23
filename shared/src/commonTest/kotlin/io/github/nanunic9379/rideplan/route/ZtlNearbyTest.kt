package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [ZtlNearbyWatch] (#287) as it behaves now: dedupe, re-arming, hours and the edge of the radius. */
class ZtlNearbyTest {
    private val rider = LatLon(43.77, 11.25)
    private val mPerDeg = 111_320.0

    private fun square(lat: Double, lon: Double, half: Double) =
        listOf(LatLon(lat - half, lon - half), LatLon(lat - half, lon + half), LatLon(lat + half, lon + half), LatLon(lat + half, lon - half), LatLon(lat - half, lon - half))

    /** A square zone whose near (south) edge is [edgeM] north of [rider]. */
    private fun zoneAt(id: String, edgeM: Double, vararg tags: Pair<String, String>): Ztl {
        val half = 0.002
        return Ztl(id, ring = square(rider.lat + edgeM / mPerDeg + half, rider.lon, half), tags = mapOf(*tags))
    }

    private fun tue(h: Int, m: Int = 0) = ZtlTime(5, 2, h * 60 + m)

    // --- dedupe ---

    @Test
    fun aZoneIsAnnouncedOnceNoMatterHowManyFixesSeeIt() {
        val watch = ZtlNearbyWatch(listOf(zoneAt("a", 300.0, "access" to "no")), warnM = 500.0)
        val first = assertNotNull(watch.update(rider, 0.0, tue(9)))
        assertTrue(first.announce)
        repeat(5) { assertFalse(assertNotNull(watch.update(rider, 0.0, tue(9))).announce) }
    }

    @Test
    fun twoZonesAreAnnouncedOneEach() {
        val shared = HashSet<String>()
        val a = zoneAt("a", 300.0, "access" to "no")
        val west = LatLon(rider.lat, rider.lon - 0.01)
        val east = LatLon(rider.lat, rider.lon + 0.01)
        // The second zone is the first one moved 0.01 degrees west.
        val b = Ztl("b", ring = a.ring.map { LatLon(it.lat, it.lon - 0.01) }, tags = a.tags)
        val watch = ZtlNearbyWatch(listOf(a, b), warnM = 500.0, announced = shared)
        assertTrue(assertNotNull(watch.update(rider, 0.0, tue(9))).announce)
        assertTrue(assertNotNull(watch.update(west, 0.0, tue(9))).announce)
        assertFalse(assertNotNull(watch.update(rider, 0.0, tue(9))).announce)
        assertEquals(setOf("a", "b"), shared)
        assertNull(watch.update(east, 0.0, tue(9)))
    }

    @Test
    fun insideAZoneNeverAnnouncesAgainAndDoesNotMarkItAsNamed() {
        val shared = HashSet<String>()
        val zone = zoneAt("a", -100.0, "access" to "no")
        val watch = ZtlNearbyWatch(listOf(zone), warnM = 500.0, announced = shared)
        val inside = assertNotNull(watch.update(rider, 0.0, tue(9)))
        assertTrue(inside.inside)
        assertFalse(inside.announce)
        assertTrue(shared.isEmpty())
    }

    // --- re-arming ---

    @Test
    fun leavingAndComingBackDoesNotAnnounceAgainWhileTheSetIsKept() {
        val shared = HashSet<String>()
        val watch = ZtlNearbyWatch(listOf(zoneAt("a", 300.0, "access" to "no")), warnM = 500.0, announced = shared)
        assertTrue(assertNotNull(watch.update(rider, 0.0, tue(9))).announce)
        // Turned away: nothing to show.
        assertNull(watch.update(rider, 180.0, tue(9)))
        // Turned back: the zone is shown again but not said again.
        assertFalse(assertNotNull(watch.update(rider, 0.0, tue(9))).announce)
    }

    @Test
    fun aNewWatchWithAFreshSetAnnouncesAgainAndOneWithTheOldSetStaysQuiet() {
        val zones = listOf(zoneAt("a", 300.0, "access" to "no"))
        val shared = hashSetOf<String>()
        assertTrue(assertNotNull(ZtlNearbyWatch(zones, warnM = 500.0, announced = shared).update(rider, 0.0, tue(9))).announce)
        // A new route makes a new watch; the banner keeps the set, so the voice stays quiet.
        assertFalse(assertNotNull(ZtlNearbyWatch(zones, warnM = 500.0, announced = shared).update(rider, 0.0, tue(9))).announce)
        // A new set (new zone file) starts over.
        assertTrue(assertNotNull(ZtlNearbyWatch(zones, warnM = 500.0).update(rider, 0.0, tue(9))).announce)
    }

    // --- the radius ---

    @Test
    fun theWarningReachesJustInsideTheRadiusButNotJustOutside() {
        val inside = ZtlNearbyWatch(listOf(zoneAt("a", 480.0, "access" to "no")), warnM = 500.0)
        assertEquals(480.0, assertNotNull(inside.update(rider, 0.0, tue(9))).distanceM, ZtlNearbyWatch.STEP_M)
        val outside = ZtlNearbyWatch(listOf(zoneAt("a", 540.0, "access" to "no")), warnM = 500.0)
        assertNull(outside.update(rider, 0.0, tue(9)))
    }

    @Test
    fun theDistanceReportedIsAMultipleOfTheStep() {
        val near = assertNotNull(ZtlNearbyWatch(listOf(zoneAt("a", 250.0, "access" to "no")), warnM = 500.0).update(rider, 0.0, tue(9)))
        assertEquals(0.0, near.distanceM % ZtlNearbyWatch.STEP_M, 1e-6)
        assertTrue(near.distanceM in 250.0..(250.0 + ZtlNearbyWatch.STEP_M))
    }

    @Test
    fun aRestrictedRoadCountsInsideWithinFifteenMetres() {
        fun road(offsetM: Double) = Ztl(
            "w",
            line = listOf(LatLon(rider.lat + offsetM / mPerDeg, rider.lon - 0.01), LatLon(rider.lat + offsetM / mPerDeg, rider.lon + 0.01)),
            tags = mapOf("access" to "no"),
        )
        val on = assertNotNull(ZtlNearbyWatch(listOf(road(ZtlNearbyWatch.ON_ROAD_M - 3))).update(rider, null, tue(9)))
        assertTrue(on.inside)
        assertNull(ZtlNearbyWatch(listOf(road(ZtlNearbyWatch.ON_ROAD_M + 3))).update(rider, null, tue(9)))
    }

    @Test
    fun withoutACourseOnlyInsideIsReported() {
        val ahead = ZtlNearbyWatch(listOf(zoneAt("a", 100.0, "access" to "no")), warnM = 500.0)
        assertNull(ahead.update(rider, null, tue(9)))
        val inside = ZtlNearbyWatch(listOf(zoneAt("a", -100.0, "access" to "no")), warnM = 500.0)
        assertTrue(assertNotNull(inside.update(rider, null, tue(9))).inside)
    }

    // --- the time window ---

    @Test
    fun aWindowAcrossMidnightIsActiveOnBothSides() {
        val night = zoneAt("a", 200.0, "access:conditional" to "no @ (22:00-02:00)")
        fun at(h: Int, m: Int = 0) = ZtlNearbyWatch(listOf(night), warnM = 500.0).update(rider, 0.0, tue(h, m))
        assertNotNull(at(22, 0))
        assertNotNull(at(23, 59))
        assertNotNull(at(0, 0))
        assertNotNull(at(1, 59))
        assertNull(at(12))
        assertNull(at(21, 59))
    }

    @Test
    fun aNightWindowOfASingleDayContinuesPastMidnightIntoTheNextDay() {
        val friNight = zoneAt("a", 200.0, "access:conditional" to "no @ (Fr 22:00-06:00)")
        fun at(day: Int, h: Int) = ZtlNearbyWatch(listOf(friNight), warnM = 500.0).update(rider, 0.0, ZtlTime(5, day, h * 60))
        assertNotNull(at(5, 23))
        assertNotNull(at(6, 3))
        assertNull(at(6, 23))
        assertNull(at(5, 3))
    }

    /** Midnight UTC of a day counted from 1970-01-01, plus [minutesUtc]. */
    private fun utc(epochDay: Long, minutesUtc: Int) = epochDay * 86_400_000L + minutesUtc * 60_000L

    @Test
    fun theWindowFollowsTheLocalClockAcrossTheSpringDstChange() {
        // 2026-03-29 (a Sunday): at 01:00 UTC Rome goes from 01:59 to 03:00.
        val sunday = 20_541L
        val night = zoneAt("a", 200.0, "access:conditional" to "no @ (Sa 22:00-06:00)")
        fun verdict(utcMinute: Int, localMinute: Int): Boolean =
            ZtlNearbyWatch(listOf(night), warnM = 500.0).update(rider, 0.0, ZtlTime.now(utc(sunday, utcMinute), localMinute)) != null
        assertTrue(verdict(30, 90))      // 00:30 UTC = 01:30 CET, still the Saturday night
        assertTrue(verdict(90, 210))     // 01:30 UTC = 03:30 CEST, the hour after the jump
        assertFalse(verdict(5 * 60 + 30, 7 * 60 + 30)) // 05:30 UTC = 07:30 CEST, the window is over
        // The night before the change: Saturday 23:30 CET.
        assertTrue(ZtlNearbyWatch(listOf(night), warnM = 500.0).update(rider, 0.0, ZtlTime.now(utc(sunday - 1, 22 * 60 + 30), 23 * 60 + 30)) != null)
    }

    @Test
    fun theWindowFollowsTheLocalClockAcrossTheAutumnDstChange() {
        // 2026-10-25 (a Sunday): at 01:00 UTC Rome goes back from 02:59 to 02:00, so 02:30 happens twice.
        val sunday = 20_751L
        val night = zoneAt("a", 200.0, "access:conditional" to "no @ (Sa 22:00-06:00)")
        fun active(utcMinute: Int, localMinute: Int) =
            ZtlNearbyWatch(listOf(night), warnM = 500.0).update(rider, 0.0, ZtlTime.now(utc(sunday, utcMinute), localMinute)) != null
        assertTrue(active(30, 150))  // 00:30 UTC = 02:30 CEST
        assertTrue(active(90, 150))  // 01:30 UTC = 02:30 CET: the same local minute, the same answer
        assertFalse(active(6 * 60, 7 * 60))
    }

    @Test
    fun hoursAreReadOnTheLocalDayNotTheUtcDay() {
        // 23:30 UTC on a Tuesday is already Wednesday 01:30 in Rome in summer.
        val tuesday = 20_585L
        val wedMorning = zoneAt("a", 200.0, "access:conditional" to "no @ (We 00:00-06:00)")
        assertNotNull(ZtlNearbyWatch(listOf(wedMorning), warnM = 500.0).update(rider, 0.0, ZtlTime.now(utc(tuesday, 23 * 60 + 30), 90)))
    }

    // --- what is skipped ---

    @Test
    fun zoneOpenToMotorcyclesOrWithoutGeometryIsSkippedAndWarnZeroTurnsOff() {
        val open = zoneAt("o", 200.0, "access" to "no", "motorcycle" to "yes")
        assertNull(ZtlNearbyWatch(listOf(open), warnM = 500.0).update(rider, 0.0, tue(9)))
        assertNull(ZtlNearbyWatch(listOf(Ztl("empty", tags = mapOf("access" to "no")))).update(rider, 0.0, tue(9)))
        assertNull(ZtlNearbyWatch(listOf(zoneAt("a", 100.0, "access" to "no")), warnM = 0.0).update(rider, 0.0, tue(9)))
    }
}
