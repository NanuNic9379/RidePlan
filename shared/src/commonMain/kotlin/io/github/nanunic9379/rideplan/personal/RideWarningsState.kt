package io.github.nanunic9379.rideplan.personal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.ride.ColdStatus
import io.github.nanunic9379.rideplan.ride.DayPlan
import io.github.nanunic9379.rideplan.ride.DaySegment
import io.github.nanunic9379.rideplan.ride.DaySegments
import io.github.nanunic9379.rideplan.ride.DayVerdicts
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideWeather
import io.github.nanunic9379.rideplan.ride.ShorterVariant
import io.github.nanunic9379.rideplan.ride.StopWeather
import io.github.nanunic9379.rideplan.ride.Timetable
import io.github.nanunic9379.rideplan.ride.WarnThresholds
import io.github.nanunic9379.rideplan.ride.WeatherReading

/** The thresholds the rider chose in Settings (#231). */
internal fun thresholdsOf(store: ProfileStore): WarnThresholds =
    store.data.settings.let { WarnThresholds.of(it.coldThresholdC, it.darkLeadMinutes) }

/**
 * Everything the warnings card needs, from the ride, its kept forecast and the settings (#231).
 * Sunset is worked out for the ride's own date (any day, no network); the cold check needs the
 * forecast and says why when it cannot be had. [weatherPlan] is null when "Weather along the
 * ride" is off or the phone cannot fetch.
 */
@Composable
internal fun rememberSheetWarnings(
    store: ProfileStore,
    saved: SavedRide,
    ride: Ride,
    table: Timetable,
    weatherPlan: WeatherPlan?,
    fetchState: WeatherFetchState,
    canFetch: Boolean,
    now: Long,
    pace: Double = 1.0,
): SheetWarnings {
    val settings = store.data.settings
    val thresholds = thresholdsOf(store)
    val offset = localUtcOffsetMinutes(now)
    val today = RideWeather.localDay(now, offset)
    // A date in the past counts as today: nobody plans a ride for yesterday.
    val firstDate = saved.date?.takeIf { it >= today } ?: today
    val midnight = RideWeather.midnightOf(firstDate, localUtcOffsetMinutes(RideWeather.midnightOf(firstDate, offset)))
    val days = remember(saved, table) { DayPlan.of(ride, table) }
    val kept = saved.forecast
    val current = weatherPlan?.current(kept)
    val request = weatherPlan?.let { "${it.key}#${fetchState.attempt}" }
    val status = ColdStatus.of(
        coldOn = settings.coldWarnings,
        weatherOn = settings.weatherForecast,
        canFetch = canFetch && weatherPlan != null,
        rideDay = saved.date ?: today,
        today = today,
        forecastCurrent = current != null,
        loading = request != null && fetchState.loading == request,
        failed = weatherPlan != null && fetchState.failedKey == weatherPlan.key,
        stale = current != null && weatherPlan != null && RideWeather.shouldFetch(current, weatherPlan.key, now, true),
    )
    val forecast: List<StopWeather> = if (status == ColdStatus.CHECKED || status == ColdStatus.KEPT) current?.stops.orEmpty() else emptyList()
    val verdicts = remember(days, forecast, midnight, firstDate, offset, thresholds) {
        DayVerdicts.of(days, ride.stops, midnight, firstDate, offset, forecast, thresholds)
    }
    // Only a ride whose road is rebuilt from its stops can take a variant (a recorded or imported track has no stops to rebuild it from).
    val shorter = remember(verdicts, saved, ride, pace, settings.shorterVariant, settings.sunsetWarnings) {
        if (!settings.shorterVariant || !settings.sunsetWarnings || saved.track.isNotEmpty()) emptyMap() else {
            val basis = ShorterVariant.Basis(saved.km, saved.seconds?.toDouble(), saved.legSeconds)
            verdicts.mapNotNull { v ->
                ShorterVariant.offer(ride, v, basis, pace) { r, t ->
                    DayVerdicts.of(DayPlan.of(r, t), r.stops, midnight, firstDate, offset, emptyList(), thresholds)
                }?.let { v.day to it }
            }.toMap()
        }
    }
    return SheetWarnings(
        sunsetOn = settings.sunsetWarnings,
        coldOn = settings.coldWarnings,
        status = status,
        verdicts = verdicts,
        ride = ride,
        thresholds = thresholds,
        forecast = forecast,
        offsetMinutes = offset,
        firstMidnight = midnight,
        assumedStartMinutes = RideWeather.DEFAULT_START_MINUTES.takeIf { weatherPlan?.assumedStart == true },
        checkableFromDay = (saved.date ?: today).let { ColdStatus.checkableFrom(it) }.takeIf { status == ColdStatus.TOO_FAR },
        forecastAgeMinutes = if (status == ColdStatus.KEPT) kept?.let { WeatherReading.ageMinutes(it.fetchedAt, now) } else null,
        shorter = shorter,
    )
}

/** The segments of [day] for the timeline, from the real times or, with none, the assumed start of the cold check. */
internal fun timelineSegments(
    m: SheetWarnings,
    day: Int,
    saved: SavedRide,
    weatherPlan: WeatherPlan?,
): List<DaySegment> {
    val v = m.verdicts.firstOrNull { it.day == day } ?: return emptyList()
    val plan = if (v.plan.hasTimes) v.plan else weatherPlan?.days?.getOrNull(day - 1) ?: v.plan
    return DaySegments.of(
        plan, m.ride.stops, m.firstMidnight, v.sunsetMillis, Timetable.legKm(m.ride), saved.km, m.forecast, m.thresholds.darkLeadMinutes,
    )
}
