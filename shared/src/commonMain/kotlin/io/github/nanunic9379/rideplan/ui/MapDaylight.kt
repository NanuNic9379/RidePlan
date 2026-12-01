package io.github.nanunic9379.rideplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.profile.MapColors
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Clock

/**
 * The map follows daylight, not the app theme: light by day, dark from civil dusk to civil dawn
 * (sun more than 6 degrees below the horizon) where the rider is. The app chrome keeps its theme.
 */
object MapDaylight {
    /** Civil twilight: below this the sky is dark enough for headlights and a dark map. */
    const val CIVIL_TWILIGHT_DEGREES = -6.0

    /**
     * Half-width of the band around [CIVIL_TWILIGHT_DEGREES] where the map keeps its current
     * colours, so a jittery position or a rounding at the crossing cannot make it flicker.
     * 0.25 degrees is one or two minutes of sun at mid latitudes.
     */
    const val HYSTERESIS_DEGREES = 0.25

    /** How often the map checks the sun again, so it switches during a ride. */
    const val RECHECK_MILLIS = 60_000L

    /**
     * Whether the map should be dark. [previousDark] is what the map shows now (null on the first
     * check); [fallbackDark] is the app theme, used when no position is known.
     */
    fun isDark(
        mode: MapColors,
        epochMillis: Long,
        position: LatLon?,
        fallbackDark: Boolean,
        previousDark: Boolean? = null,
    ): Boolean = when (mode) {
        MapColors.LIGHT -> false
        MapColors.DARK -> true
        MapColors.DAYLIGHT -> {
            if (position == null) fallbackDark
            else {
                val elevation = solarElevationDegrees(epochMillis, position)
                when (previousDark) {
                    true -> elevation < CIVIL_TWILIGHT_DEGREES + HYSTERESIS_DEGREES
                    false -> elevation < CIVIL_TWILIGHT_DEGREES - HYSTERESIS_DEGREES
                    null -> elevation < CIVIL_TWILIGHT_DEGREES
                }
            }
        }
    }

    /** Below this zoom the map centre is a whole region, not a place to read the sun from. */
    const val MIN_CENTRE_ZOOM = 5.0

    /**
     * Where to read the sun: the phone's position, else the centre of the map when it shows a
     * place (not the world overview), else the start of the ride; null when none is known.
     */
    fun position(device: LatLon?, centre: LatLon?, centreZoom: Double, rideStart: LatLon?): LatLon? =
        device ?: centre?.takeIf { centreZoom >= MIN_CENTRE_ZOOM } ?: rideStart

    /** Whether the sun is below civil twilight at [position] and UTC [epochMillis]. */
    fun isCivilNight(epochMillis: Long, position: LatLon): Boolean =
        solarElevationDegrees(epochMillis, position) < CIVIL_TWILIGHT_DEGREES

    /**
     * Height of the centre of the sun above the horizon, in degrees, without refraction
     * (NOAA's low-precision formulas, well under a minute of error around twilight).
     */
    fun solarElevationDegrees(epochMillis: Long, position: LatLon): Double {
        // Fractional days: a Long divided by a Long would drop the time of day.
        val julianDay = epochMillis.toDouble() / MILLIS_PER_DAY + JULIAN_UNIX_EPOCH
        val days = julianDay - JULIAN_J2000
        val centuries = days / DAYS_PER_CENTURY
        val meanLongitude = normalizeDegrees(280.46646 + centuries * (36_000.76983 + 0.0003032 * centuries))
        val meanAnomaly = (357.52911 + centuries * (35_999.05029 - 0.0001537 * centuries)).toRadians()
        val equationOfCenter =
            sin(meanAnomaly) * (1.914602 - centuries * (0.004817 + 0.000014 * centuries)) +
                sin(2.0 * meanAnomaly) * (0.019993 - 0.000101 * centuries) +
                sin(3.0 * meanAnomaly) * 0.000289
        val omega = (125.04 - 1_934.136 * centuries).toRadians()
        val apparentLongitude = (meanLongitude + equationOfCenter - 0.00569 - 0.00478 * sin(omega)).toRadians()
        val meanObliquity = 23.0 + (26.0 + (21.448 - centuries * (46.815 + centuries * (0.00059 - centuries * 0.001813))) / 60.0) / 60.0
        val obliquity = (meanObliquity + 0.00256 * cos(omega)).toRadians()
        val declination = asin(sin(obliquity) * sin(apparentLongitude))
        val rightAscension = atan2(cos(obliquity) * sin(apparentLongitude), cos(apparentLongitude))
        val greenwichSidereal = normalizeDegrees(
            280.46061837 + 360.98564736629 * days +
                0.000387933 * centuries * centuries - centuries * centuries * centuries / 38_710_000.0,
        )
        val hourAngle = (greenwichSidereal + position.lon).toRadians() - rightAscension
        val latitude = position.lat.toRadians()
        val sinElevation = sin(latitude) * sin(declination) + cos(latitude) * cos(declination) * cos(hourAngle)
        return asin(sinElevation.coerceIn(-1.0, 1.0)) * 180.0 / PI
    }

    private fun normalizeDegrees(degrees: Double): Double = ((degrees % 360.0) + 360.0) % 360.0
    private fun Double.toRadians(): Double = this * PI / 180.0

    private const val MILLIS_PER_DAY = 86_400_000.0
    private const val JULIAN_UNIX_EPOCH = 2_440_587.5
    private const val JULIAN_J2000 = 2_451_545.0
    private const val DAYS_PER_CENTURY = 36_525.0
}

/**
 * Whether the map is dark now, checked again every minute so it turns at dusk and dawn during a
 * ride. [position] is read at each check: the rider, else the map centre, else the ride start.
 */
@Composable
fun rememberDarkMap(mode: MapColors, appDark: Boolean, position: () -> LatLon?): Boolean {
    val where by rememberUpdatedState(position)
    var dark by remember(mode, appDark) {
        mutableStateOf(MapDaylight.isDark(mode, Clock.System.now().toEpochMilliseconds(), where(), appDark))
    }
    LaunchedEffect(mode, appDark) {
        if (mode != MapColors.DAYLIGHT) return@LaunchedEffect
        // A first look soon after opening, once the position or the map centre is known.
        var wait = FIRST_CHECK_MILLIS
        while (true) {
            delay(wait)
            wait = MapDaylight.RECHECK_MILLIS
            dark = MapDaylight.isDark(mode, Clock.System.now().toEpochMilliseconds(), where(), appDark, previousDark = dark)
        }
    }
    return dark
}

private const val FIRST_CHECK_MILLIS = 5_000L
