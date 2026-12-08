package io.github.nanunic9379.rideplan.ride

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Reference times from timeanddate.com (2026 sun tables) converted to UTC, as in MapDaylightTest;
 * the tables round to the minute: two minutes of tolerance.
 */
@OptIn(ExperimentalTime::class)
class SolarTimesTest {
    private val rome = LatLon(41.8933, 12.4829)
    private val auckland = LatLon(-36.8485, 174.7633)
    private val tromso = LatLon(69.6492, 18.9553)

    private fun utc(text: String): Long = Instant.parse(text).toEpochMilliseconds()

    private fun assertWithin(expected: String, actual: Long?, what: String) {
        assertNotNull(actual, what)
        val minutes = abs(actual - utc(expected)) / 60_000.0
        assertTrue(minutes <= 2.0, "$what: expected $expected, off by $minutes minutes")
    }

    @Test
    fun romeSummerSolstice() {
        val day = utc("2026-06-21T00:00:00Z")
        assertWithin("2026-06-21T03:34:00Z", SolarTimes.sunrise(day, rome), "sunrise")
        assertWithin("2026-06-21T18:48:00Z", SolarTimes.sunset(day, rome), "sunset")
    }

    @Test
    fun romeWinterSolstice() {
        val day = utc("2026-12-21T00:00:00Z")
        assertWithin("2026-12-21T06:34:00Z", SolarTimes.sunrise(day, rome), "sunrise")
        assertWithin("2026-12-21T15:41:00Z", SolarTimes.sunset(day, rome), "sunset")
    }

    @Test
    fun anyInstantOfTheDayGivesTheSameSunset() {
        val morning = SolarTimes.sunset(utc("2026-06-21T00:05:00Z"), rome)
        val evening = SolarTimes.sunset(utc("2026-06-21T23:55:00Z"), rome)
        assertEquals(morning, evening)
    }

    @Test
    fun southernHemisphereAcrossTheDateLine() {
        // Auckland, 20 March: the sunset of the local evening falls on the next UTC day.
        val day = utc("2026-03-20T00:00:00Z")
        assertWithin("2026-03-20T06:33:00Z", SolarTimes.sunset(day, auckland), "sunset")
        assertWithin("2026-03-19T18:23:00Z", SolarTimes.sunrise(day, auckland), "sunrise")
    }

    @Test
    fun noSunsetInThePolarDayOrNight() {
        assertNull(SolarTimes.sunset(utc("2026-06-21T00:00:00Z"), tromso))
        assertNull(SolarTimes.sunrise(utc("2026-06-21T00:00:00Z"), tromso))
        assertNull(SolarTimes.sunset(utc("2026-12-21T00:00:00Z"), tromso))
        assertNull(SolarTimes.sunsetOfNight(utc("2026-12-21T22:00:00Z"), tromso))
    }

    @Test
    fun darkOnlyBetweenSunsetAndSunrise() {
        assertFalse(SolarTimes.isDark(utc("2026-12-21T15:30:00Z"), rome))
        assertTrue(SolarTimes.isDark(utc("2026-12-21T15:55:00Z"), rome))
        assertTrue(SolarTimes.isDark(utc("2026-12-21T06:20:00Z"), rome))
        assertFalse(SolarTimes.isDark(utc("2026-12-21T06:50:00Z"), rome))
    }

    @Test
    fun sunsetOfNightIsTheEveningBefore() {
        val sunset = SolarTimes.sunset(utc("2026-12-21T00:00:00Z"), rome)
        // Tonight at 20:00 UTC and tomorrow's small hours name the same sunset.
        assertEquals(sunset, SolarTimes.sunsetOfNight(utc("2026-12-21T20:00:00Z"), rome))
        assertEquals(sunset, SolarTimes.sunsetOfNight(utc("2026-12-22T03:00:00Z"), rome))
        assertNull(SolarTimes.sunsetOfNight(utc("2026-12-21T11:00:00Z"), rome))
    }
}
