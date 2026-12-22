package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomSharePolicyTest {
    private val min = 60_000L
    private val hour = 60 * min

    @Test
    fun endOfDayIsOneMinuteBeforeLocalMidnight() {
        // 18:00 UTC, UTC+2: 20:00 local, so 3 h 59 min to 23:59.
        val eighteenUtc = 18 * hour
        assertEquals(3 * hour + 59 * min, RoomSharePolicy.msToEndOfDay(eighteenUtc, 120))
        // 23:59 local and later in the same minute: nothing left, never negative.
        assertEquals(0L, RoomSharePolicy.msToEndOfDay(23 * hour + 59 * min, 0))
        // West of UTC the local day is the earlier one.
        assertEquals(18 * hour + 59 * min, RoomSharePolicy.msToEndOfDay(10 * hour, -300))
    }

    @Test
    fun durationsHaveAnEndAndTonightIsNotShorterThanHalfAnHour() {
        assertEquals(30 * min, RoomSharePolicy.durationMs(RoomShareDuration.HALF_HOUR, 0, 0))
        assertEquals(hour, RoomSharePolicy.durationMs(RoomShareDuration.ONE_HOUR, 0, 0))
        assertEquals(5 * hour + 59 * min, RoomSharePolicy.durationMs(RoomShareDuration.TONIGHT, 18 * hour, 0))
        // Ten minutes to midnight: still half an hour, and never open-ended.
        assertEquals(RoomSharePolicy.MIN_TONIGHT_MS, RoomSharePolicy.durationMs(RoomShareDuration.TONIGHT, 23 * hour + 50 * min, 0))
        RoomShareDuration.entries.forEach {
            assertTrue(RoomSharePolicy.durationMs(it, 0, 0) <= RoomSharePolicy.MAX_DURATION_MS)
        }
    }

    @Test
    fun prolongRestartsFromNowButNeverShortens() {
        val now = 1_000 * hour
        // 42 min left, +1 h from now: 1 h from now.
        assertEquals(now + hour, RoomSharePolicy.extendedEnd(now + 42 * min, now, hour, 10 * hour))
        // 3 h left: the end is not pulled back to 1 h.
        assertEquals(now + 3 * hour, RoomSharePolicy.extendedEnd(now + 3 * hour, now, hour, 10 * hour))
    }

    @Test
    fun prolongStopsAtTheEndOfTheDay() {
        val now = 1_000 * hour
        assertEquals(now + 20 * min, RoomSharePolicy.extendedEnd(now + 5 * min, now, hour, 20 * min))
        assertTrue(RoomSharePolicy.canExtend(now + 5 * min, now, hour, 20 * min))
        // Already at the cap: nothing more to give.
        assertFalse(RoomSharePolicy.canExtend(now + 20 * min, now, hour, 20 * min))
        // A sharing that started late and runs past midnight keeps its end, it is not cut.
        assertEquals(now + 2 * hour, RoomSharePolicy.extendedEnd(now + 2 * hour, now, hour, 10 * min))
    }

    @Test
    fun noSharingGoesPastTheMaximum() {
        val now = 1_000 * hour
        val end = RoomSharePolicy.extendedEnd(now + hour, now, 100 * hour, 100 * hour)
        assertTrue(end <= now + RoomSharePolicy.MAX_DURATION_MS)
    }

    @Test
    fun expiresExactlyAtTheEnd() {
        assertNull(RoomSharePolicy.stopReason(1_000, 999))
        assertEquals(ShareStop.EXPIRED, RoomSharePolicy.stopReason(1_000, 1_000))
        assertNull(RoomSharePolicy.stopReason(null, 1_000))
    }

    @Test
    fun theAreaIsASnappedPointWithNothingElse() {
        val fix = LiveFix(45.46427, 9.18951, speedKmh = 80.0, headingDeg = 90.0, stopped = false)
        val area = RoomSharePolicy.applyPrecision(fix, SharePrecision.CITY)
        assertNull(area.speedKmh)
        assertNull(area.headingDeg)
        assertTrue(kotlin.math.abs(area.lat - fix.lat) <= RoomSharePolicy.CITY_GRID_DEG)
        assertTrue(kotlin.math.abs(area.lon - fix.lon) <= RoomSharePolicy.CITY_GRID_DEG)
        // Everything within the same cell gives the same point: it cannot be narrowed down.
        assertEquals(area, RoomSharePolicy.applyPrecision(LiveFix(45.46001, 9.18001), SharePrecision.CITY))
        assertEquals(fix, RoomSharePolicy.applyPrecision(fix, SharePrecision.EXACT))
    }

    @Test
    fun theAreaIsSentRarely() {
        val schedule = ShareSchedule(SharePrecision.CITY)
        val fast = 120.0 / 3.6
        assertNotNull(schedule.next(Fix(LatLon(45.0, 9.0), 0, speedMps = fast, bearing = 0.0), 0, emptyList(), connected = true))
        assertNull(schedule.next(Fix(LatLon(45.1, 9.0), 0, speedMps = fast, bearing = 0.0), SharePolicy.MAX_INTERVAL_MS, emptyList(), connected = true))
        assertNotNull(schedule.next(Fix(LatLon(45.2, 9.0), 0, speedMps = fast, bearing = 0.0), RoomSharePolicy.CITY_INTERVAL_MS, emptyList(), connected = true))
    }

    @Test
    fun exactSharingKeepsTheUsualPace() {
        val schedule = ShareSchedule(SharePrecision.EXACT)
        val fast = 120.0 / 3.6
        assertNotNull(schedule.next(Fix(LatLon(45.0, 9.0), 0, speedMps = fast, bearing = 0.0), 0, emptyList(), connected = true))
        assertNotNull(schedule.next(Fix(LatLon(45.1, 9.0), 0, speedMps = fast, bearing = 0.0), SharePolicy.MIN_INTERVAL_MS, emptyList(), connected = true))
    }

    @Test
    fun theSettingsAreOffByDefault() {
        val settings = io.github.nanunic9379.rideplan.profile.AppSettings()
        assertFalse(settings.roomShare)
        assertFalse(settings.roomShareExplained)
        assertEquals(RoomShareDuration.ONE_HOUR, settings.roomShareDuration)
        assertEquals(SharePrecision.EXACT, settings.roomSharePrecision)
    }

    @Test
    fun reminderIsDueFiveMinutesBeforeTheEnd() {
        assertEquals(25 * min, RoomSharePolicy.reminderDelayMs(30 * min))
        assertEquals(1L, RoomSharePolicy.reminderDelayMs(5 * min + 1))
        // Already within the last five minutes (or over): no late reminder.
        assertNull(RoomSharePolicy.reminderDelayMs(5 * min))
        assertNull(RoomSharePolicy.reminderDelayMs(2 * min))
        assertNull(RoomSharePolicy.reminderDelayMs(0))
    }

    @Test
    fun anAreaPositionIsRecognisedAndAnExactOneIsNot() {
        val lat = RoomSharePolicy.snap(45.1234)
        val lon = RoomSharePolicy.snap(9.4321)
        // What travels is rounded to 1e-4 degrees.
        val wireLat = kotlin.math.round(lat * 10_000) / 10_000
        val wireLon = kotlin.math.round(lon * 10_000) / 10_000
        assertTrue(RoomSharePolicy.isApproximate(wireLat, wireLon, null))
        assertFalse(RoomSharePolicy.isApproximate(wireLat, wireLon, 80), "an exact fix carries a speed")
        assertFalse(RoomSharePolicy.isApproximate(45.1234, 9.4321, null))
    }

    @Test
    fun theCircleIsAboutFiveKilometresAroundThePoint() {
        val ring = RoomSharePolicy.circleRing(45.0, 9.0)
        assertEquals(49, ring.size)
        assertEquals(ring.first(), ring.last(), "closed")
        for ((lon, lat) in ring) {
            val dy = (lat - 45.0) * 111_320.0
            val dx = (lon - 9.0) * 111_320.0 * kotlin.math.cos(45.0 * kotlin.math.PI / 180.0)
            assertEquals(5_000.0, kotlin.math.sqrt(dx * dx + dy * dy), 5.0)
        }
    }

    @Test
    fun anApproximateMemberIsLabelledAndHasNoDistance() {
        val f = io.github.nanunic9379.rideplan.live.FriendView(
            "a", "Anna", LatLon(45.025, 9.025), null, false, 120_000, stale = false, straightM = 3_400.0, gapM = null, approximate = true,
        )
        assertEquals("Anna · approximate position · 2 min ago", friendMarkerLabel(f, true, "2 min ago", "3.4 km away", "approximate position"))
        assertEquals("Anna · approximate position", friendMarkerLabel(f, false, "2 min ago", null, "approximate position"))
        // An exact member keeps the old label.
        assertEquals("Anna · 2 min ago · 3.4 km away", friendMarkerLabel(f.copy(approximate = false), true, "2 min ago", "3.4 km away", "approximate position"))
    }
}
