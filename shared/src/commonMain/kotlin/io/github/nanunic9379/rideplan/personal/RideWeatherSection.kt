package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.weather_cold
import io.github.nanunic9379.rideplan.resources.weather_day
import io.github.nanunic9379.rideplan.resources.weather_default_start
import io.github.nanunic9379.rideplan.resources.weather_fetched
import io.github.nanunic9379.rideplan.resources.weather_gusts
import io.github.nanunic9379.rideplan.resources.weather_height
import io.github.nanunic9379.rideplan.resources.weather_ice
import io.github.nanunic9379.rideplan.resources.weather_loading
import io.github.nanunic9379.rideplan.resources.weather_next_day
import io.github.nanunic9379.rideplan.resources.weather_none
import io.github.nanunic9379.rideplan.resources.weather_prev_day
import io.github.nanunic9379.rideplan.resources.weather_privacy
import io.github.nanunic9379.rideplan.resources.weather_rain
import io.github.nanunic9379.rideplan.resources.weather_retry
import io.github.nanunic9379.rideplan.resources.weather_stale
import io.github.nanunic9379.rideplan.resources.weather_title
import io.github.nanunic9379.rideplan.resources.weather_turn_off
import io.github.nanunic9379.rideplan.resources.weather_unavailable
import io.github.nanunic9379.rideplan.resources.weather_wind
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideForecast
import io.github.nanunic9379.rideplan.ride.RideWeather
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ride.StopWeather
import io.github.nanunic9379.rideplan.ride.SunsetWatch
import io.github.nanunic9379.rideplan.ride.Timetable
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val DAY_MILLIS = 86_400_000L

/**
 * What the forecast of a ride would ask for now (#167): the ride day, the rounded points at
 * their times and the [key] that tells whether the kept forecast still matches the ride.
 * [assumedStart]: no stop has a time, so the times start at [RideWeather.DEFAULT_START_MINUTES].
 */
internal class WeatherPlan(
    val today: Int,
    val day: Int,
    val offsetMinutes: Int,
    val samples: List<RideWeather.Sample>,
    val key: String,
    val assumedStart: Boolean,
) {
    /** The kept forecast, when it was asked for exactly this ride, day and times. */
    fun current(forecast: RideForecast?): RideForecast? = forecast?.takeIf { it.key == key }
}

@Composable
internal fun rememberWeatherPlan(saved: SavedRide, ride: Ride, table: Timetable, now: Long): WeatherPlan {
    val offset = localUtcOffsetMinutes(now)
    val today = RideWeather.localDay(now, offset)
    val day = RideWeather.rideDay(saved.date, today)
    return remember(saved, table, today) {
        val midnight = RideWeather.midnightOf(day, localUtcOffsetMinutes(RideWeather.midnightOf(day, offset)))
        val assumed = !table.hasTimes
        val times = if (!assumed) table else {
            val first = ride.stops.first()
            val started = ride.copy(stops = listOf(first.copy(plan = (first.plan ?: StopPlan()).copy(time = RideWeather.DEFAULT_START_MINUTES))) + ride.stops.drop(1))
            Timetable.of(started, saved.km, saved.seconds?.toDouble(), saved.legSeconds)
        }
        val todayMidnight = RideWeather.midnightOf(today, offset)
        val samples = RideWeather.reachable(RideWeather.samples(times, ride.stops, midnight), todayMidnight)
        WeatherPlan(today, day, offset, samples, RideWeather.key(day, samples), assumed)
    }
}

/** "4 °C", or "39 °F" for riders in miles. */
@Composable
private fun temperatureText(c: Double): String =
    if (LocalUnits.current == Units.MILES) "${(c * 9 / 5 + 32).roundToInt()} °F" else "${c.roundToInt()} °C"

@Composable
private fun heightText(m: Double): String =
    if (LocalUnits.current == Units.MILES) "${(m / 0.3048).roundToInt()} ft" else "${m.roundToInt()} m"

@Composable
private fun stopName(ride: Ride, index: Int): String =
    ride.stops.getOrNull(index)?.name?.substringBefore(',')?.takeIf { it.isNotBlank() } ?: stopRole(index, ride.stops.size)

/** A warning line of the ride sheet, as the sunset one (#231). */
@Composable
internal fun SheetWarningLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** "Cold at the Stelvio around 17:00: about 4 °C" (#231), from the kept forecast when it still matches. */
@Composable
internal fun ColdWarningLine(plan: WeatherPlan, ride: Ride, forecast: RideForecast?) {
    val cold = RideWeather.cold(plan.current(forecast)?.stops.orEmpty()) ?: return
    val time = StopPlan.timeText(SunsetWatch.clockMinutes(cold.at, plan.offsetMinutes), is24HourClock())
    val res = if (cold.ice) Res.string.weather_ice else Res.string.weather_cold
    SheetWarningLine(AppIcons.Snowflake, stringResource(res, stopName(ride, cold.stop), time, temperatureText(cold.tempC)))
}

/**
 * Weather along the ride (#167) on the ride sheet: the ride day and the forecast at each stop at
 * the time the sheet expects the group there. It loads by itself when shown and refreshes when
 * [RideWeather.shouldFetch] says it is stale (#520); the rider turns it off in Settings. The last
 * forecast stays with the ride for reading it without signal.
 */
@Composable
internal fun RideWeatherSection(
    store: ProfileStore,
    saved: SavedRide,
    ride: Ride,
    plan: WeatherPlan,
    fetch: suspend (String) -> String,
) {
    // The request being loaded ("key#attempt"), and the key whose last try failed: tagged so a
    // cancelled request cannot clear the state of the one that replaced it.
    var loading by remember(saved.id) { mutableStateOf<String?>(null) }
    var failedKey by remember(saved.id) { mutableStateOf<String?>(null) }
    var attempt by remember(saved.id) { mutableStateOf(0) }
    val request = "${plan.key}#$attempt"
    val latestForecast by rememberUpdatedState(saved.forecast)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val h24 = is24HourClock()

    // One request at a time: a new ride, day or times (the day arrows included) or a retry
    // cancels the one under way, and leaving the sheet cancels it too.
    LaunchedEffect(saved.id, plan.key, attempt) {
        if (!RideWeather.shouldFetch(latestForecast, plan.key, store.time(), plan.samples.isNotEmpty())) return@LaunchedEffect
        val samples = plan.samples
        val url = RideWeather.url(samples) ?: return@LaunchedEffect
        val tag = "${plan.key}#$attempt"
        loading = tag
        try {
            val series = RideWeather.parse(fetch(url))
            val stops = series?.let { RideWeather.pick(samples, it) }.orEmpty()
            if (stops.isEmpty()) failedKey = plan.key
            else {
                failedKey = null
                store.update { it.setForecast(saved.id, RideForecast(store.time(), plan.day, plan.key, stops)) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline, a timeout or an odd answer: one quiet line, keep the last forecast.
            failedKey = plan.key
        } finally {
            if (loading == tag) loading = null
        }
    }

    SectionLabel(stringResource(Res.string.weather_title))
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { store.update { it.setRideDate(saved.id, plan.day - 1, store.time()) } },
            enabled = plan.day > plan.today,
        ) { Icon(AppIcons.Back, contentDescription = stringResource(Res.string.weather_prev_day)) }
        Text(
            stringResource(Res.string.weather_day, dateText(plan.day * DAY_MILLIS)),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = { store.update { it.setRideDate(saved.id, plan.day + 1, store.time()) } },
            enabled = plan.day < plan.today + RideWeather.HORIZON_DAYS - 1,
        ) { Icon(AppIcons.Back, contentDescription = stringResource(Res.string.weather_next_day), modifier = Modifier.rotate(180f)) }
    }
    if (plan.assumedStart) {
        Text(
            stringResource(Res.string.weather_default_start, StopPlan.timeText(RideWeather.DEFAULT_START_MINUTES, h24)),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
    }
    if (plan.samples.isEmpty()) {
        Text(stringResource(Res.string.weather_none), style = MaterialTheme.typography.bodyMedium, color = muted)
    } else {
        if (loading == request) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(stringResource(Res.string.weather_loading), style = MaterialTheme.typography.bodyMedium, color = muted)
            }
        } else if (failedKey == plan.key) {
            // One quiet line and a small retry: the forecast never retries by itself in a loop.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Cloud, contentDescription = null, tint = muted, modifier = Modifier.size(16.dp))
                Text(
                    stringResource(Res.string.weather_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                TextButton(
                    onClick = { failedKey = null; attempt++ },
                    modifier = Modifier.heightIn(min = Touch.Min),
                ) { Text(stringResource(Res.string.weather_retry)) }
            }
        }
        Text(stringResource(Res.string.weather_privacy), style = MaterialTheme.typography.bodySmall, color = muted)
    }
    val kept = saved.forecast
    if (kept != null) {
        val current = plan.current(kept)
        val fetched = StopPlan.timeText(SunsetWatch.clockMinutes(kept.fetchedAt, plan.offsetMinutes), h24)
        Text(
            stringResource(Res.string.weather_fetched, dateText(kept.fetchedAt + plan.offsetMinutes * 60_000L), fetched),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
        if (current == null && loading != request) {
            Text(stringResource(Res.string.weather_stale), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        Column {
            kept.stops.forEach { w -> WeatherRow(ride, w, plan.offsetMinutes, h24) }
        }
    }
    TextButton(
        onClick = { store.update { it.copy(settings = it.settings.copy(weatherForecast = false)) } },
        modifier = Modifier.heightIn(min = Touch.Min),
    ) { Text(stringResource(Res.string.weather_turn_off)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeatherRow(ride: Ride, w: StopWeather, offsetMinutes: Int, h24: Boolean) {
    val units = LocalUnits.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val warn = MaterialTheme.colorScheme.error
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            "~" + StopPlan.timeText(SunsetWatch.clockMinutes(w.at, offsetMinutes), h24) + " · " + stopName(ride, w.stop),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                temperatureText(w.tempC),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (w.tempC <= RideWeather.COLD_C) warn else MaterialTheme.colorScheme.onSurface,
            )
            w.rainChance?.let {
                Text(stringResource(Res.string.weather_rain, it), style = MaterialTheme.typography.bodyMedium, color = if (RideWeather.isRainy(w)) warn else muted)
            }
            val wind = stringResource(Res.string.weather_wind, Measures.speedText(w.windKmh, units)) +
                (w.gustKmh?.let { ", " + stringResource(Res.string.weather_gusts, Measures.speedText(it, units)) } ?: "")
            Text(wind, style = MaterialTheme.typography.bodyMedium, color = if (RideWeather.isWindy(w)) warn else muted)
        }
        w.elevationM?.let {
            Text(stringResource(Res.string.weather_height, heightText(it)), style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}
