package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.ride.stopTags
import io.github.nanunic9379.rideplan.resources.open_link_label
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.weather_advice_cold
import io.github.nanunic9379.rideplan.resources.weather_advice_ice
import io.github.nanunic9379.rideplan.resources.weather_advice_rain
import io.github.nanunic9379.rideplan.resources.weather_chip_cold
import io.github.nanunic9379.rideplan.resources.weather_chip_gusts
import io.github.nanunic9379.rideplan.resources.weather_chip_ice
import io.github.nanunic9379.rideplan.resources.weather_chip_rain
import io.github.nanunic9379.rideplan.resources.weather_day
import io.github.nanunic9379.rideplan.resources.weather_default_start
import io.github.nanunic9379.rideplan.resources.weather_credit
import io.github.nanunic9379.rideplan.resources.weather_footer
import io.github.nanunic9379.rideplan.resources.weather_label_elevation
import io.github.nanunic9379.rideplan.resources.weather_label_gusts
import io.github.nanunic9379.rideplan.resources.weather_label_rain
import io.github.nanunic9379.rideplan.resources.weather_label_temperature
import io.github.nanunic9379.rideplan.resources.weather_label_wind
import io.github.nanunic9379.rideplan.resources.weather_loading
import io.github.nanunic9379.rideplan.resources.weather_next_day
import io.github.nanunic9379.rideplan.resources.weather_none
import io.github.nanunic9379.rideplan.resources.weather_prev_day
import io.github.nanunic9379.rideplan.resources.weather_rain
import io.github.nanunic9379.rideplan.resources.weather_rain_chance_mm
import io.github.nanunic9379.rideplan.resources.weather_rain_mm
import io.github.nanunic9379.rideplan.resources.weather_retry
import io.github.nanunic9379.rideplan.resources.weather_stale
import io.github.nanunic9379.rideplan.resources.weather_sum_dry
import io.github.nanunic9379.rideplan.resources.weather_sum_rain
import io.github.nanunic9379.rideplan.resources.weather_sum_wind
import io.github.nanunic9379.rideplan.resources.weather_sum_wind_at
import io.github.nanunic9379.rideplan.resources.weather_title
import io.github.nanunic9379.rideplan.resources.weather_turn_off
import io.github.nanunic9379.rideplan.resources.weather_unavailable
import io.github.nanunic9379.rideplan.resources.weather_updated_days
import io.github.nanunic9379.rideplan.resources.weather_updated_hours
import io.github.nanunic9379.rideplan.resources.weather_updated_min
import io.github.nanunic9379.rideplan.resources.weather_updated_now
import io.github.nanunic9379.rideplan.ride.DayPlan
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideForecast
import io.github.nanunic9379.rideplan.ride.RideWeather
import io.github.nanunic9379.rideplan.ride.RouteWeather
import io.github.nanunic9379.rideplan.route.RouteIndex
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ride.StopWeather
import io.github.nanunic9379.rideplan.ride.SunsetWatch
import io.github.nanunic9379.rideplan.ride.Timetable
import io.github.nanunic9379.rideplan.ride.WeatherAdvice
import io.github.nanunic9379.rideplan.ride.WeatherChip
import io.github.nanunic9379.rideplan.ride.WeatherGroup
import io.github.nanunic9379.rideplan.ride.WeatherReading
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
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
    /** The days of the ride with their own clocks (#231); the times of [samples] come from them. */
    val days: List<DayPlan> = emptyList(),
    /** The phone's midnight of the first ride day, in UTC epoch millis. */
    val firstMidnight: Long = 0L,
) {
    /** The kept forecast, when it was asked for exactly this ride, day and times. */
    fun current(forecast: RideForecast?): RideForecast? = forecast?.takeIf { it.key == key }
}

@Composable
internal fun rememberWeatherPlan(saved: SavedRide, ride: Ride, table: Timetable, now: Long, zones: List<PrivateZone>): WeatherPlan {
    val offset = localUtcOffsetMinutes(now)
    val today = RideWeather.localDay(now, offset)
    val day = RideWeather.rideDay(saved.date, today)
    return remember(saved, table, today, zones) {
        val midnight = RideWeather.midnightOf(day, localUtcOffsetMinutes(RideWeather.midnightOf(day, offset)))
        val assumed = !table.hasTimes
        val times = if (!assumed) table else {
            val first = ride.stops.first()
            val started = ride.copy(stops = listOf(first.copy(plan = (first.plan ?: StopPlan()).copy(time = RideWeather.DEFAULT_START_MINUTES))) + ride.stops.drop(1))
            Timetable.of(started, saved.km, saved.seconds?.toDouble(), saved.legSeconds)
        }
        val todayMidnight = RideWeather.midnightOf(today, offset)
        val days = DayPlan.of(if (assumed) ride.copy(stops = listOf(ride.stops.first().let { f -> f.copy(plan = (f.plan ?: StopPlan()).copy(time = RideWeather.DEFAULT_START_MINUTES)) }) + ride.stops.drop(1)) else ride, times)
        val minutes = days.fold(emptyMap<Int, Int?>()) { acc, d -> acc + d.minutes }
        // The road itself, to ask about the weather between the stops too (PR 9): only with a route line.
        val index = saved.shape.takeIf { it.size >= 2 && (saved.routeShape != null || saved.track.size >= 4) }?.let { RouteIndex(it) }
        val stopAlong = index?.let { ix -> ride.stops.map { ix.alongOf(it.point)?.alongM } }
        val between = if (index != null) RouteWeather.samples(index, ride.stops, minutes, midnight, zones) else emptyList()
        val samples = RideWeather.reachable(RideWeather.samplesAt(minutes, ride.stops, midnight, zones, alongs = { i -> stopAlong?.getOrNull(i) }) + between, todayMidnight)
        WeatherPlan(today, day, offset, samples, RideWeather.key(day, samples), assumed, days, midnight)
    }
}

/** "4 °C", or "39 °F" for riders in miles. */
@Composable
internal fun temperatureText(c: Double): String =
    if (LocalUnits.current == Units.MILES) "${(c * 9 / 5 + 32).roundToInt()}\u00A0°F" else "${c.roundToInt()}\u00A0°C"

/** "4–14 °C", or "39–57 °F" for riders in miles; one figure when both round the same. */
@Composable
private fun temperatureRange(minC: Double, maxC: Double): String {
    val miles = LocalUnits.current == Units.MILES
    fun shown(c: Double) = (if (miles) c * 9 / 5 + 32 else c).roundToInt()
    val unit = if (miles) "°F" else "°C"
    val lo = shown(minC)
    val hi = shown(maxC)
    return if (lo == hi) "$lo $unit" else "$lo–$hi $unit"
}

@Composable
internal fun heightText(m: Double): String =
    if (LocalUnits.current == Units.MILES) "${(m / 0.3048).roundToInt()} ft" else "${m.roundToInt()} m"

@Composable
internal fun stopName(ride: Ride, index: Int): String =
    ride.stops.getOrNull(index)?.name?.substringBefore(',')?.takeIf { it.isNotBlank() } ?: stopRole(index, stopTags(ride.stops))

/** Millimetres with one decimal at most, no locale: "0", "1.2". */
private fun mmText(mm: Double): String {
    val tenths = (mm * 10).roundToInt()
    return if (tenths % 10 == 0) (tenths / 10).toString() else "${tenths / 10}.${tenths % 10}"
}

/** The icon of a sky group; a cloud when the forecast has no weather code. */
private fun weatherIcon(group: WeatherGroup?): ImageVector = when (group) {
    WeatherGroup.CLEAR -> AppIcons.Sun
    WeatherGroup.PARTLY_CLOUDY -> AppIcons.PartlyCloudy
    WeatherGroup.CLOUDY, null -> AppIcons.Cloud
    WeatherGroup.FOG -> AppIcons.Fog
    WeatherGroup.RAIN -> AppIcons.Rain
    WeatherGroup.SNOW -> AppIcons.Snowflake
    WeatherGroup.STORM -> AppIcons.Bolt
}

@Composable
private fun updatedText(minutes: Long): String = when {
    minutes < 1 -> stringResource(Res.string.weather_updated_now)
    minutes < 60 -> stringResource(Res.string.weather_updated_min, minutes.toInt())
    minutes < 48 * 60 -> stringResource(Res.string.weather_updated_hours, (minutes / 60).toInt())
    else -> stringResource(Res.string.weather_updated_days, (minutes / (24 * 60)).toInt())
}

/** What the forecast request of the ride sheet is doing, shared by the weather card and the warnings card (#231). */
@androidx.compose.runtime.Stable
internal class WeatherFetchState {
    var loading by mutableStateOf<String?>(null)
    var failedKey by mutableStateOf<String?>(null)
    var attempt by mutableStateOf(0)
}

/** A warning line of the ride sheet, as the sunset one (#231). */
@Composable
internal fun SheetWarningLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Weather along the ride (#167) as its own card on the ride sheet: a summary, warning chips and
 * the forecast at each stop at the time the sheet expects the group there. It loads by itself as
 * the sheet opens and refreshes when [RideWeather.shouldFetch] says it is stale (#520); the rider
 * turns it off in Settings. The last forecast stays with the ride for reading it without signal.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RideWeatherSection(
    store: ProfileStore,
    saved: SavedRide,
    ride: Ride,
    plan: WeatherPlan,
    fetch: suspend (String) -> String,
    state: WeatherFetchState,
    coldC: Double = RideWeather.COLD_C,
) {
    // The request being loaded ("key#attempt"), and the key whose last try failed: tagged so a
    // cancelled request cannot clear the state of the one that replaced it. They live in [state]
    // so the warnings card of the sheet (#231) knows whether the forecast is on its way.
    var loading by state::loading
    var failedKey by state::failedKey
    var attempt by state::attempt
    var detail by remember(saved.id) { mutableStateOf<Int?>(null) }
    val request = "${plan.key}#$attempt"
    val latestForecast by rememberUpdatedState(saved.forecast)
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    val h24 = is24HourClock()
    val units = LocalUnits.current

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
            val route = series?.let { RideWeather.pickRoute(samples, it) }.orEmpty()
            if (stops.isEmpty()) failedKey = plan.key
            else {
                failedKey = null
                store.update { it.setForecast(saved.id, RideForecast(store.time(), plan.day, plan.key, stops, route)) }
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

    val kept = saved.forecast
    val current = plan.current(kept)
    val shown = current?.stops.orEmpty()
    Surface(shape = Radius.Card, color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.weather_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (kept != null) {
                    Text(
                        updatedText(WeatherReading.ageMinutes(kept.fetchedAt, store.time())),
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { store.update { it.setRideDate(saved.id, plan.day - 1, store.time()) } },
                    enabled = plan.day > plan.today,
                ) { Icon(AppIcons.Back, contentDescription = stringResource(Res.string.weather_prev_day)) }
                Text(
                    stringResource(Res.string.weather_day, dateText(plan.day * DAY_MILLIS)),
                    style = MaterialTheme.typography.bodyLarge,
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
            } else if (loading == request) {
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
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                    TextButton(
                        onClick = { failedKey = null; attempt++ },
                        modifier = Modifier.heightIn(min = Touch.Min),
                    ) { Text(stringResource(Res.string.weather_retry)) }
                }
            }
            if (kept != null && current == null && loading != request) {
                Text(stringResource(Res.string.weather_stale), style = MaterialTheme.typography.bodyMedium, color = colors.error)
            }
            WeatherSummaryLines(ride, shown, units)
            val chips = WeatherReading.chips(shown, coldC)
            if (chips.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips.forEach { WarningChip(it) }
                }
            }
            if (kept != null && kept.stops.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    kept.stops.forEach { w -> WeatherStopCard(ride, w, plan.offsetMinutes, h24, units, coldC) { detail = w.stop } }
                }
            }
            TextButton(
                onClick = { store.update { it.copy(settings = it.settings.copy(weatherForecast = false)) } },
                modifier = Modifier.heightIn(min = Touch.Min),
            ) { Text(stringResource(Res.string.weather_turn_off)) }
        }
    }
    val open = detail?.let { index -> kept?.stops?.firstOrNull { it.stop == index } }
    if (open != null) WeatherDetailSheet(ride, open, plan.offsetMinutes, h24, units, coldC) { detail = null }
}

/** "Dry, 4–14 °C" and "Wind up to 35 km/h", or the rain variant. */
@Composable
private fun WeatherSummaryLines(ride: Ride, stops: List<StopWeather>, units: Units) {
    val summary = WeatherReading.summary(stops) ?: return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(weatherIcon(summary.group), contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            val rainStop = summary.rainStop
            Text(
                if (rainStop != null) stringResource(Res.string.weather_sum_rain, stopName(ride, rainStop))
                else stringResource(Res.string.weather_sum_dry, temperatureRange(summary.tempMinC, summary.tempMaxC)),
                style = MaterialTheme.typography.titleMedium,
            )
            val speed = Measures.speedText(summary.windKmh, units)
            val windName = summary.windStop?.let { stopName(ride, it) }?.takeIf { it.length <= WeatherReading.SHORT_NAME }
            Text(
                if (windName != null) stringResource(Res.string.weather_sum_wind_at, speed, windName) else stringResource(Res.string.weather_sum_wind, speed),
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )
        }
    }
}

@Composable
private fun WarningChip(chip: WeatherChip) {
    val colors = MaterialTheme.colorScheme
    val serious = chip == WeatherChip.ICE
    val icon = when (chip) {
        WeatherChip.ICE, WeatherChip.COLD -> AppIcons.Snowflake
        WeatherChip.GUSTS -> AppIcons.Warning
        WeatherChip.RAIN -> AppIcons.Rain
    }
    val text = stringResource(
        when (chip) {
            WeatherChip.ICE -> Res.string.weather_chip_ice
            WeatherChip.COLD -> Res.string.weather_chip_cold
            WeatherChip.GUSTS -> Res.string.weather_chip_gusts
            WeatherChip.RAIN -> Res.string.weather_chip_rain
        },
    )
    Surface(
        shape = Radius.Control,
        color = if (serious) colors.errorContainer else colors.secondaryContainer,
        contentColor = if (serious) colors.onErrorContainer else colors.onSecondaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** One compact card of the strip: time, place, temperature, rain and wind. Tap for the details. */
@Composable
private fun WeatherStopCard(ride: Ride, w: StopWeather, offsetMinutes: Int, h24: Boolean, units: Units, coldC: Double, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    Surface(shape = Radius.Control, color = colors.surfaceContainerHighest, modifier = Modifier.width(120.dp)) {
        Column(
            Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = Touch.Min).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("~" + StopPlan.timeText(SunsetWatch.clockMinutes(w.at, offsetMinutes), h24), style = MaterialTheme.typography.labelMedium, color = muted)
            Text(stopName(ride, w.stop), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(weatherIcon(WeatherReading.group(w.code)), contentDescription = null, tint = muted, modifier = Modifier.size(18.dp))
                Text(
                    temperatureText(RideWeather.tempAt(w)),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (RideWeather.tempAt(w) <= coldC) colors.error else colors.onSurface,
                    maxLines = 1,
                )
            }
            w.rainChance?.let {
                Text(
                    stringResource(Res.string.weather_rain, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (RideWeather.isRainy(w)) colors.error else muted,
                    maxLines = 1,
                )
            }
            Text(Measures.speedText(w.windKmh, units), style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1)
        }
    }
}

/** The details of one stop: figures, one line of advice where relevant, and where the forecast comes from. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeatherDetailSheet(ride: Ride, w: StopWeather, offsetMinutes: Int, h24: Boolean, units: Units, coldC: Double, onDismiss: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(weatherIcon(WeatherReading.group(w.code)), contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(stopName(ride, w.stop), style = MaterialTheme.typography.titleLarge)
                    Text(
                        "~" + StopPlan.timeText(SunsetWatch.clockMinutes(w.at, offsetMinutes), h24),
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                }
            }
            w.elevationM?.let { DetailLine(stringResource(Res.string.weather_label_elevation), heightText(it)) }
            DetailLine(stringResource(Res.string.weather_label_temperature), temperatureText(RideWeather.tempAt(w)))
            val chance = w.rainChance
            val rain = when {
                chance != null -> stringResource(Res.string.weather_rain_chance_mm, chance, mmText(w.rainMm))
                w.rainMm > 0 -> stringResource(Res.string.weather_rain_mm, mmText(w.rainMm))
                else -> null
            }
            rain?.let { DetailLine(stringResource(Res.string.weather_label_rain), it) }
            DetailLine(stringResource(Res.string.weather_label_wind), Measures.speedText(w.windKmh, units))
            w.gustKmh?.let { DetailLine(stringResource(Res.string.weather_label_gusts), Measures.speedText(it, units)) }
            WeatherReading.advice(w, coldC)?.let {
                Text(
                    stringResource(
                        when (it) {
                            WeatherAdvice.COLD_LAYER -> Res.string.weather_advice_cold
                            WeatherAdvice.ICE -> Res.string.weather_advice_ice
                            WeatherAdvice.RAIN_GEAR -> Res.string.weather_advice_rain
                        },
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                stringResource(Res.string.weather_footer),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(top = 4.dp),
            )
            val weatherUri = androidx.compose.ui.platform.LocalUriHandler.current
            val openLabel = stringResource(Res.string.open_link_label)
            Text(
                stringResource(Res.string.weather_credit),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(bottom = 16.dp)
                    .heightIn(min = Touch.Min).wrapContentHeight(Alignment.CenterVertically)
                    .clickable(role = Role.Button, onClickLabel = openLabel) { runCatching { weatherUri.openUri("https://open-meteo.com/") } },
            )
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}
