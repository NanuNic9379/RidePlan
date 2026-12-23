package io.github.nanunic9379.rideplan.ride

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
class SunsetWatchTest {
    private val start = LatLon(41.8933, 12.4829)
    private val finish = LatLon(42.5, 12.5)
    private val cet = 60

    // 21 December in Rome: the sun sets at 15:41 UTC, 16:41 on the phone's clock.
    private val now = Instant.parse("2026-12-21T07:00:00Z").toEpochMilliseconds()
    private val midnight = SunsetWatch.localMidnight(now, cet)
    private val planned = StopPlan(time = 8 * 60)
    private val ride = Ride("Evening", emptyList(), listOf(Stop(null, start, plan = planned), Stop(null, finish)), Ride.Source.PLANNED)

    private fun utc(text: String) = Instant.parse(text).toEpochMilliseconds()

    private fun after(ridingHours: Double) = Timetable.of(ride, km = 100.0, seconds = ridingHours * 3600)

    @Test
    fun phoneMidnightAndClock() {
        assertEquals(utc("2026-12-20T23:00:00Z"), midnight)
        assertEquals(8 * 60, SunsetWatch.clockMinutes(utc("2026-12-21T07:00:00Z"), cet))
        // A phone behind UTC: the evening of the day before.
        assertEquals(22 * 60, SunsetWatch.clockMinutes(utc("2026-12-21T03:00:00Z"), -300))
        assertEquals(utc("2026-12-20T05:00:00Z"), SunsetWatch.localMidnight(utc("2026-12-21T03:00:00Z"), -300))
    }

    @Test
    fun sheetWarnsWhenTheFinishIsAfterSunset() {
        // Leaving at 08:00, nine hours of riding: 17:00 local, after the 16:41 sunset.
        val warning = SunsetWatch.forSheet(after(9.0), ride.stops, midnight)
        assertNotNull(warning)
        assertEquals(1, warning.stopIndex)
        val clock = SunsetWatch.clockMinutes(warning.sunsetMillis, cet)
        assertTrue(abs(clock - (16 * 60 + 41)) <= 2, "sunset on the clock: $clock")
    }

    @Test
    fun sheetStaysQuietInDaylight() {
        // Seven hours: 15:00 local, an hour and a half before sunset.
        assertNull(SunsetWatch.forSheet(after(7.0), ride.stops, midnight))
    }

    @Test
    fun sheetStaysQuietWithoutAnyTime() {
        val untimed = Ride("Untimed", emptyList(), listOf(Stop(null, start), Stop(null, finish)), Ride.Source.PLANNED)
        assertNull(SunsetWatch.forSheet(Timetable.of(untimed, km = 100.0, seconds = 9 * 3600.0), untimed.stops, midnight))
    }

    @Test
    fun navigationWarnsWhenTheEtaPassesSunset() {
        val at = utc("2026-12-21T14:00:00Z")
        val sunset = SunsetWatch.forNavigation(at, utc("2026-12-21T16:30:00Z"), start, finish)
        assertNotNull(sunset)
        assertTrue(abs(sunset - utc("2026-12-21T15:41:00Z")) <= 2 * 60_000L)
        assertNull(SunsetWatch.forNavigation(at, utc("2026-12-21T15:00:00Z"), start, finish))
    }

    @Test
    fun navigationHasNothingToSayOnceItIsDark() {
        assertNull(SunsetWatch.forNavigation(utc("2026-12-21T16:30:00Z"), utc("2026-12-21T17:30:00Z"), start, finish))
    }

    @Test
    fun navigationWarningDoesNotFlickerAroundTheSunset() {
        val at = utc("2026-12-21T14:00:00Z")
        val almost = utc("2026-12-21T15:38:00Z")
        assertNull(SunsetWatch.forNavigation(at, almost, start, finish))
        assertNotNull(SunsetWatch.forNavigation(at, almost, start, finish, shown = true))
    }
}

@OptIn(ExperimentalTime::class)
class SunsetWatchDaysTest {
    private val rome = LatLon(41.8933, 12.4829)
    private val cet = 60
    private val now = Instant.parse("2026-12-21T07:00:00Z").toEpochMilliseconds()
    private val midnight = SunsetWatch.localMidnight(now, cet)

    private val ride = Ride(
        "Two days", emptyList(),
        listOf(
            Stop("A", rome, plan = StopPlan(time = 8 * 60)),
            Stop("B", LatLon(42.0, 12.5), overnight = true),
            Stop("C", LatLon(42.5, 12.5)),
        ),
        Ride.Source.PLANNED,
    )

    @Test
    fun theSecondDayIsJudgedOnItsOwnDate() {
        // Day 1: 08:00 to 13:00. Day 2: 09:00 plus nine hours is 18:00, after that day's sunset.
        val table = Timetable.of(ride, km = 300.0, seconds = 14 * 3600.0, legs = listOf(5 * 3600.0, 9 * 3600.0))
        val warning = assertNotNull(SunsetWatch.forSheet(table, ride.stops, midnight))
        assertEquals(2, warning.stopIndex)
        // The sunset of 22 December, not of the first day.
        assertTrue(warning.sunsetMillis > midnight + StopPlan.MINUTES_PER_DAY * 60_000L)
    }

    @Test
    fun theSecondMorningIsInDaylight() {
        val table = Timetable.of(ride, km = 300.0, seconds = 8 * 3600.0, legs = listOf(5 * 3600.0, 3 * 3600.0))
        assertNull(SunsetWatch.forSheet(table, ride.stops, midnight))
    }
}
