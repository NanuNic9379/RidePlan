package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.profile.civilDate
import kotlin.time.Clock

private const val DAY_MILLIS = 86_400_000L
private const val MINUTE_MILLIS = 60_000L

/**
 * The "Long for one day" proposal of the Ride plan card, from the split engine ([SplitSuggestion]) with the layers of
 * the ride day: the start and pauses of the [Timetable] and the sunset of [SolarTimes] mid-ride. Reads the phone's
 * clock, so it lives here and not in the pure engine. Null when there is nothing to propose.
 */
internal fun rideSplitProposal(ride: Ride, prefs: SplitPrefs, darkLeadMinutes: Int): SplitProposal? {
    if (!prefs.enabled || ride.line.size < 2) return null
    val now = Clock.System.now().toEpochMilliseconds()
    val offset = localUtcOffsetMinutes(now)
    val today = RideWeather.localDay(now, offset)
    val day = ride.date?.takeIf { it >= today } ?: today
    val midnight = RideWeather.midnightOf(day, offset)
    val month = civilDate(midnight + offset * MINUTE_MILLIS + DAY_MILLIS / 2).second
    val table = Timetable.of(ride)
    val start = table.rows.firstOrNull()?.let { it.departure ?: it.arrival }?.mod(StopPlan.MINUTES_PER_DAY) ?: Timetable.DAY_START_MIN
    val middle = ride.line.getOrNull(ride.line.size / 2)
    val sunset = middle?.let { SolarTimes.sunset(midnight + DAY_MILLIS / 2, it) }?.let { SunsetWatch.clockMinutes(it, offset) }
    val ctx = SplitContext(
        startMinutes = start,
        pauseMinutes = table.pauseMinutes,
        sunsetMinutes = sunset,
        month = month,
        marginMinutes = maxOf(SplitSuggestion.SUNSET_MARGIN_MINUTES, darkLeadMinutes),
    )
    return SplitSuggestion.evaluate(ride, prefs, ctx)
}
