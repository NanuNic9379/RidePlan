package io.github.nanunic9379.rideplan.ui

import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.MapColors
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.ThemeMode
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Reference times from timeanddate.com (2026 sun tables), converted to UTC. Civil twilight is
 * the sun 6 degrees below the horizon; sunrise and sunset are -0.833 degrees (refraction and
 * the sun's radius). The tables round to the minute: three minutes of tolerance.
 */
@OptIn(ExperimentalTime::class)
class MapDaylightTest {
    private val rome = LatLon(41.8933, 12.4829)
    private val auckland = LatLon(-36.8485, 174.7633)
    private val oslo = LatLon(59.9139, 10.7522)
    private val tromso = LatLon(69.6492, 18.9553)
    private val longyearbyen = LatLon(78.2232, 15.6267)

    private fun utc(text: String): Long = Instant.parse(text).toEpochMilliseconds()
    private fun elevation(text: String, at: LatLon) = MapDaylight.solarElevationDegrees(utc(text), at)

    /** The sun crosses [degrees] going [rising] between three minutes before and after [time]. */
    private fun crosses(time: String, at: LatLon, degrees: Double, rising: Boolean) {
        val before = MapDaylight.solarElevationDegrees(utc(time) - TOLERANCE, at)
        val after = MapDaylight.solarElevationDegrees(utc(time) + TOLERANCE, at)
        if (rising) assertTrue(before < degrees && after > degrees, "$time: $before -> $after around $degrees")
        else assertTrue(before > degrees && after < degrees, "$time: $before -> $after around $degrees")
    }

    @Test
    fun romeSummerSolstice() {
        // Local time CEST (UTC+2): civil dawn 5:00, sunrise 5:34, sunset 20:48, civil dusk 21:23.
        crosses("2026-06-21T03:00:00Z", rome, -6.0, rising = true)
        crosses("2026-06-21T03:34:00Z", rome, SUNRISE, rising = true)
        crosses("2026-06-21T18:48:00Z", rome, SUNRISE, rising = false)
        crosses("2026-06-21T19:23:00Z", rome, -6.0, rising = false)
    }

    @Test
    fun romeWinterSolstice() {
        // Local time CET (UTC+1): civil dawn 7:02, sunrise 7:34, sunset 16:41, civil dusk 17:13.
        crosses("2026-12-21T06:02:00Z", rome, -6.0, rising = true)
        crosses("2026-12-21T06:34:00Z", rome, SUNRISE, rising = true)
        crosses("2026-12-21T15:41:00Z", rome, SUNRISE, rising = false)
        crosses("2026-12-21T16:13:00Z", rome, -6.0, rising = false)
    }

    @Test
    fun aucklandAcrossTheDateLine() {
        // Local time NZDT (UTC+13) on 20 March: dawn and sunrise fall on 19 March in UTC.
        crosses("2026-03-19T17:57:00Z", auckland, -6.0, rising = true)
        crosses("2026-03-19T18:23:00Z", auckland, SUNRISE, rising = true)
        crosses("2026-03-20T06:33:00Z", auckland, SUNRISE, rising = false)
        crosses("2026-03-20T06:58:00Z", auckland, -6.0, rising = false)
    }

    @Test
    fun timeOfDayIsNotDroppedFromTheJulianDay() {
        // Same day, twelve hours apart: an integer day count would give the same height.
        val noon = elevation("2026-03-20T11:00:00Z", rome)
        val midnight = elevation("2026-03-20T23:00:00Z", rome)
        assertTrue(noon > 40 && midnight < -40, "noon $noon, midnight $midnight")
    }

    @Test
    fun osloSummerNightOnlyJustReachesCivilDarkness() {
        // Solar midnight around 23:19 UTC: 90 - 59.9 - 23.4 = 6.65 degrees below the horizon.
        val lowest = elevation("2026-06-20T23:19:00Z", oslo)
        assertTrue(lowest in -6.9..-6.4, "lowest $lowest")
        assertFalse(MapDaylight.isCivilNight(utc("2026-06-20T21:30:00Z"), oslo))
    }

    @Test
    fun midnightSunAndPolarNight() {
        // Tromsø: midnight sun in June, civil twilight only around noon in December.
        assertFalse(MapDaylight.isCivilNight(utc("2026-06-20T22:46:00Z"), tromso))
        assertFalse(MapDaylight.isCivilNight(utc("2026-12-21T10:46:00Z"), tromso))
        assertTrue(MapDaylight.isCivilNight(utc("2026-12-21T22:46:00Z"), tromso))
        // Svalbard: dark all day at the winter solstice, even at noon.
        assertTrue(MapDaylight.isCivilNight(utc("2026-12-21T10:58:00Z"), longyearbyen))
    }

    @Test
    fun theRiderChoiceComesFirst() {
        val night = utc("2026-12-21T22:00:00Z")
        val day = utc("2026-06-21T10:00:00Z")
        assertFalse(MapDaylight.isDark(MapColors.LIGHT, night, rome, fallbackDark = true))
        assertTrue(MapDaylight.isDark(MapColors.DARK, day, rome, fallbackDark = false))
        assertFalse(MapDaylight.isDark(MapColors.DAYLIGHT, day, rome, fallbackDark = true))
        assertTrue(MapDaylight.isDark(MapColors.DAYLIGHT, night, rome, fallbackDark = false))
    }

    @Test
    fun withoutAPositionTheMapFollowsTheAppTheme() {
        val day = utc("2026-06-21T10:00:00Z")
        assertTrue(MapDaylight.isDark(MapColors.DAYLIGHT, day, position = null, fallbackDark = true))
        assertFalse(MapDaylight.isDark(MapColors.DAYLIGHT, day, position = null, fallbackDark = false))
    }

    @Test
    fun theMapDoesNotFlickerAtTheCrossing() {
        // A minute where the sun is just below -6 degrees, inside the hysteresis band.
        val start = utc("2026-06-21T19:10:00Z")
        val inBand = (0 until 40).map { start + it * 60_000L }.firstOrNull {
            MapDaylight.solarElevationDegrees(it, rome) in -6.0 - MapDaylight.HYSTERESIS_DEGREES..<-6.0
        }
        assertNotNull(inBand)
        assertTrue(MapDaylight.isDark(MapColors.DAYLIGHT, inBand, rome, false, previousDark = null))
        assertTrue(MapDaylight.isDark(MapColors.DAYLIGHT, inBand, rome, false, previousDark = true))
        // Still light until the sun is clearly past the line.
        assertFalse(MapDaylight.isDark(MapColors.DAYLIGHT, inBand, rome, false, previousDark = false))
    }

    @Test
    fun positionPrefersThePhoneThenAPlaceOnTheMapThenTheRide() {
        val phone = LatLon(1.0, 1.0)
        val centre = LatLon(2.0, 2.0)
        val rideStart = LatLon(3.0, 3.0)
        assertEquals(phone, MapDaylight.position(phone, centre, 12.0, rideStart))
        assertEquals(centre, MapDaylight.position(null, centre, 12.0, rideStart))
        // The world overview is not a place.
        assertEquals(rideStart, MapDaylight.position(null, centre, 3.0, rideStart))
        assertEquals(null, MapDaylight.position(null, centre, 3.0, null))
    }

    @Test
    fun mapColoursDefaultToDaylightAndOldProfilesStillOpen() {
        assertEquals(MapColors.DAYLIGHT, AppSettings().mapColors)
        val fresh = ProfileData.fresh(0).let { it.copy(settings = it.settings.copy(theme = ThemeMode.DARK)) }
        val encoded = ProfileStore.encode(fresh)
        val old = encoded.replace(""""mapColors":"DAYLIGHT",""", "")
        assertTrue("mapColors" !in old)
        val decoded = ProfileStore.decode(old)
        assertEquals(MapColors.DAYLIGHT, decoded.settings.mapColors)
        assertEquals(ThemeMode.DARK, decoded.settings.theme)
        val chosen = fresh.copy(settings = fresh.settings.copy(mapColors = MapColors.DARK))
        assertEquals(MapColors.DARK, ProfileStore.decode(ProfileStore.encode(chosen)).settings.mapColors)
    }

    private companion object {
        const val TOLERANCE = 3 * 60_000L
        const val SUNRISE = -0.833
    }
}
