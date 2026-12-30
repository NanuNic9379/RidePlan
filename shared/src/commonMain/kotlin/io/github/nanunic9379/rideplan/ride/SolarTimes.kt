package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.ui.MapDaylight
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Sunrise and sunset computed on the phone, no network (#231): the instant the sun's centre
 * crosses the horizon (-0.833 degrees, which counts the radius of the disc and the refraction),
 * found on the NOAA solar position that already drives the daylight map ([MapDaylight]).
 * Everything is in UTC epoch milliseconds; the caller adds the phone's UTC offset to show a clock.
 */
object SolarTimes {
    /** Sun's centre at this height above the geometric horizon = the top edge touches it. */
    const val HORIZON_DEGREES = -0.833

    private const val HOUR_MILLIS = 3_600_000L
    private const val MINUTE_MILLIS = 60_000L
    private const val ONE_HOUR_DEGREES = 15.0
    private const val PHONE_ZONE_DEGREES = 3 * ONE_HOUR_DEGREES
    private const val DAY_MILLIS = 24 * HOUR_MILLIS

    /** Search precision: well under the minute a clock shows. */
    private const val PRECISION_MILLIS = 1_000L

    /**
     * The sunset of the UTC calendar day of [dayMillis] at [position]: the evening after the
     * solar noon of that date there. Null in the polar day or night (the sun does not cross).
     */
    fun sunset(dayMillis: Long, position: LatLon): Long? {
        val noon = solarNoonApprox(dayMillis, position)
        return crossing(noon, noon + DAY_MILLIS / 2, position)
    }

    /** The sunrise before the solar noon of the date of [dayMillis]; null in the polar day or night. */
    fun sunrise(dayMillis: Long, position: LatLon): Long? {
        val noon = solarNoonApprox(dayMillis, position)
        return crossing(noon - DAY_MILLIS / 2, noon, position)
    }

    /**
     * Minutes the clock at [place] is ahead of the phone's ([offsetMinutes]), for a ride that leaves from
     * [start]: whole hours of solar time from the longitude. 0 around the phone's zone (a start within three
     * hours of it, a place within one hour of the start), so a ride at home reads the phone's clock.
     */
    fun clockShiftMinutes(place: LatLon, start: LatLon, offsetMinutes: Int): Int {
        fun wrap(degrees: Double) = (degrees + 540.0).mod(360.0) - 180.0
        val fromPhone = wrap(start.lon - offsetMinutes / 4.0)
        val away = wrap(place.lon - start.lon)
        val degrees = (if (abs(fromPhone) > PHONE_ZONE_DEGREES) fromPhone else 0.0) +
            (if (abs(away) > ONE_HOUR_DEGREES) away else 0.0)
        return (degrees / ONE_HOUR_DEGREES).roundToInt() * 60
    }

    /** [sunset] on a clock [shiftMinutes] ahead of the phone's, as an instant the phone shows as that clock. */
    fun sunsetOnClock(dayMillis: Long, position: LatLon, shiftMinutes: Int): Long? =
        sunset(dayMillis, position)?.plus(shiftMinutes * MINUTE_MILLIS)

    /** [sunsetOfNight] for [clockMillis] on a clock [shiftMinutes] ahead of the phone's, on that same clock. */
    fun sunsetOfNightOnClock(clockMillis: Long, position: LatLon, shiftMinutes: Int): Long? =
        sunsetOfNight(clockMillis - shiftMinutes * MINUTE_MILLIS, position)?.plus(shiftMinutes * MINUTE_MILLIS)

    /** True while the sun is below the horizon at [position] and UTC [epochMillis]. */
    fun isDark(epochMillis: Long, position: LatLon): Boolean =
        MapDaylight.solarElevationDegrees(epochMillis, position) < HORIZON_DEGREES

    /**
     * The sunset that put the sun down for the night [epochMillis] is in: the latest one at or
     * before it, tonight's or yesterday's. Null when the sun is up then, and in polar regions.
     */
    fun sunsetOfNight(epochMillis: Long, position: LatLon): Long? {
        if (!isDark(epochMillis, position)) return null
        val day = epochMillis.floorDiv(DAY_MILLIS) * DAY_MILLIS
        return listOf(day, day - DAY_MILLIS).firstNotNullOfOrNull { d ->
            sunset(d, position)?.takeIf { it <= epochMillis }
        }
    }

    /** Local solar noon of the date, to the hour: noon UTC shifted by the longitude. */
    private fun solarNoonApprox(dayMillis: Long, position: LatLon): Long {
        val day = dayMillis.floorDiv(DAY_MILLIS) * DAY_MILLIS
        return day + DAY_MILLIS / 2 - (position.lon / 15.0 * HOUR_MILLIS).toLong()
    }

    /**
     * The instant between [from] and [to] where the sun crosses the horizon, by bisection; the
     * elevation is monotonic over the half day between a solar noon and the midnight next to it.
     * Null when the sun is on the same side at both ends.
     */
    private fun crossing(from: Long, to: Long, position: LatLon): Long? {
        val below = { t: Long -> MapDaylight.solarElevationDegrees(t, position) < HORIZON_DEGREES }
        val fromDark = below(from)
        if (fromDark == below(to)) return null
        var lo = from
        var hi = to
        while (hi - lo > PRECISION_MILLIS) {
            val mid = lo + (hi - lo) / 2
            if (below(mid) == fromDark) lo = mid else hi = mid
        }
        return hi
    }
}
