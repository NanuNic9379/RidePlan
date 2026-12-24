package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.fix_chip_cold
import io.github.nanunic9379.rideplan.resources.fix_chip_cold_stays
import io.github.nanunic9379.rideplan.resources.fix_confirm_short
import io.github.nanunic9379.rideplan.resources.fix_short_body
import io.github.nanunic9379.rideplan.resources.fix_short_title
import io.github.nanunic9379.rideplan.resources.fix_short_taken
import io.github.nanunic9379.rideplan.resources.fix_chip_sunset
import io.github.nanunic9379.rideplan.resources.fix_confirm_leave
import io.github.nanunic9379.rideplan.resources.fix_confirm_pack
import io.github.nanunic9379.rideplan.resources.fix_gear_gloves
import io.github.nanunic9379.rideplan.resources.fix_gear_layer
import io.github.nanunic9379.rideplan.resources.fix_gear_visor
import io.github.nanunic9379.rideplan.resources.fix_intro
import io.github.nanunic9379.rideplan.resources.fix_keep
import io.github.nanunic9379.rideplan.resources.fix_leave_body
import io.github.nanunic9379.rideplan.resources.fix_leave_title
import io.github.nanunic9379.rideplan.resources.fix_moved
import io.github.nanunic9379.rideplan.resources.fix_pack_body
import io.github.nanunic9379.rideplan.resources.fix_pack_title
import io.github.nanunic9379.rideplan.resources.fix_title
import io.github.nanunic9379.rideplan.resources.fix_undo
import io.github.nanunic9379.rideplan.resources.sheet_after_sunset
import io.github.nanunic9379.rideplan.resources.tl_chip_cold
import io.github.nanunic9379.rideplan.resources.tl_chip_dark
import io.github.nanunic9379.rideplan.resources.tl_chip_daylight
import io.github.nanunic9379.rideplan.resources.tl_chip_ice
import io.github.nanunic9379.rideplan.resources.tl_chip_temp
import io.github.nanunic9379.rideplan.resources.tl_cold_line
import io.github.nanunic9379.rideplan.resources.tl_dark_last
import io.github.nanunic9379.rideplan.resources.tl_daylight
import io.github.nanunic9379.rideplan.resources.tl_ice_line
import io.github.nanunic9379.rideplan.resources.tl_leave
import io.github.nanunic9379.rideplan.resources.tl_light_all
import io.github.nanunic9379.rideplan.resources.tl_no_forecast
import io.github.nanunic9379.rideplan.resources.tl_segment
import io.github.nanunic9379.rideplan.resources.tl_segment_times
import io.github.nanunic9379.rideplan.resources.tl_segments
import io.github.nanunic9379.rideplan.resources.tl_sub
import io.github.nanunic9379.rideplan.resources.tl_sunset
import io.github.nanunic9379.rideplan.resources.tl_temp
import io.github.nanunic9379.rideplan.resources.tl_title
import io.github.nanunic9379.rideplan.resources.warn_along
import io.github.nanunic9379.rideplan.resources.warn_arrive
import io.github.nanunic9379.rideplan.resources.warn_before_leave
import io.github.nanunic9379.rideplan.resources.warn_chip_cold
import io.github.nanunic9379.rideplan.resources.warn_chip_dark_by
import io.github.nanunic9379.rideplan.resources.warn_chip_daylight
import io.github.nanunic9379.rideplan.resources.warn_chip_ice
import io.github.nanunic9379.rideplan.resources.warn_chip_light_left
import io.github.nanunic9379.rideplan.resources.warn_chip_lowest
import io.github.nanunic9379.rideplan.resources.warn_cold_body
import io.github.nanunic9379.rideplan.resources.warn_cold_loading
import io.github.nanunic9379.rideplan.resources.warn_cold_title
import io.github.nanunic9379.rideplan.resources.warn_cold_unchecked
import io.github.nanunic9379.rideplan.resources.warn_cold_unchecked_far
import io.github.nanunic9379.rideplan.resources.warn_cold_unchecked_far_title
import io.github.nanunic9379.rideplan.resources.warn_cold_unchecked_offline
import io.github.nanunic9379.rideplan.resources.warn_cold_unchecked_weather
import io.github.nanunic9379.rideplan.resources.warn_dark_after_sunset
import io.github.nanunic9379.rideplan.resources.warn_dark_before_sunset
import io.github.nanunic9379.rideplan.resources.warn_day
import io.github.nanunic9379.rideplan.resources.warn_day_fix_body
import io.github.nanunic9379.rideplan.resources.warn_day_fix_button
import io.github.nanunic9379.rideplan.resources.warn_day_fix_title
import io.github.nanunic9379.rideplan.resources.warn_day_note
import io.github.nanunic9379.rideplan.resources.warn_day_times
import io.github.nanunic9379.rideplan.resources.warn_fix
import io.github.nanunic9379.rideplan.resources.warn_footer
import io.github.nanunic9379.rideplan.resources.warn_ice_body
import io.github.nanunic9379.rideplan.resources.warn_ice_title
import io.github.nanunic9379.rideplan.resources.warn_leave
import io.github.nanunic9379.rideplan.resources.warn_no_signal
import io.github.nanunic9379.rideplan.resources.warn_no_times_body
import io.github.nanunic9379.rideplan.resources.warn_no_times_title
import io.github.nanunic9379.rideplan.resources.warn_set_start
import io.github.nanunic9379.rideplan.resources.warn_sunset_after
import io.github.nanunic9379.rideplan.resources.warn_sunset_soon
import io.github.nanunic9379.rideplan.resources.weather_about
import io.github.nanunic9379.rideplan.resources.weather_loading
import io.github.nanunic9379.rideplan.resources.weather_retry
import io.github.nanunic9379.rideplan.resources.weather_updated_days
import io.github.nanunic9379.rideplan.resources.weather_updated_hours
import io.github.nanunic9379.rideplan.resources.weather_updated_min
import io.github.nanunic9379.rideplan.resources.weather_updated_now
import io.github.nanunic9379.rideplan.ride.ColdStatus
import io.github.nanunic9379.rideplan.ride.DaySegment
import io.github.nanunic9379.rideplan.ride.DayVerdict
import io.github.nanunic9379.rideplan.ride.LeaveEarlier
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideWeather
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ride.ShorterOffer
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ride.StopWeather
import io.github.nanunic9379.rideplan.ride.SunsetWatch
import io.github.nanunic9379.rideplan.ride.WarnThresholds
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val DAY_MILLIS = 86_400_000L
private const val MINUTE_MILLIS = 60_000L

/**
 * What the ride sheet's warnings card shows (#231): the verdict of every day, why the cold check
 * says what it says ([status]) and the figures to draw. Built by [rememberSheetWarnings] from the
 * ride, the forecast and the settings; plain data from there on, so the card previews without a phone.
 */
internal class SheetWarnings(
    val sunsetOn: Boolean,
    val coldOn: Boolean,
    val status: ColdStatus,
    val verdicts: List<DayVerdict>,
    val ride: Ride,
    val thresholds: WarnThresholds,
    val forecast: List<StopWeather>,
    val offsetMinutes: Int,
    /** The phone's midnight of the first day, in UTC epoch millis. */
    val firstMidnight: Long,
    /** The minutes the cold check assumes the ride starts at, when no stop has a time. */
    val assumedStartMinutes: Int?,
    /** First day the ride can be checked for the cold, when it is too far ahead. */
    val checkableFromDay: Int?,
    val forecastAgeMinutes: Long?,
    /** The shorter variant that fixes the day, by day (#768); empty when the rider turned it off or none helps. */
    val shorter: Map<Int, ShorterOffer> = emptyMap(),
) {
    val hasTimes: Boolean get() = verdicts.firstOrNull()?.plan?.hasTimes == true
    val coldKnown: Boolean get() = status == ColdStatus.CHECKED || status == ColdStatus.KEPT
    val multiDay: Boolean get() = verdicts.size > 1
    val visible: Boolean get() = sunsetOn || coldOn
}

/** What the card's buttons do. The day is 1-based. */
internal class WarnActions(
    val onFix: (day: Int) -> Unit,
    val onAlong: (day: Int) -> Unit,
    val onSetStart: () -> Unit,
    val onRetry: () -> Unit,
)

private enum class ChipKind { NEUTRAL, COLD, WARN, OK }

@Composable
private fun WarnChip(text: String, kind: ChipKind = ChipKind.NEUTRAL) {
    val c = MaterialTheme.colorScheme
    val (bg, fg, line) = when (kind) {
        ChipKind.NEUTRAL -> Triple(c.surfaceContainerHigh, c.onSurface, c.outlineVariant)
        ChipKind.COLD -> Triple(c.tertiaryContainer, c.onTertiaryContainer, c.tertiary)
        ChipKind.WARN -> Triple(c.primaryContainer, c.onPrimaryContainer, c.primary)
        ChipKind.OK -> Triple(c.secondaryContainer, c.onSecondaryContainer, c.secondary)
    }
    Surface(shape = Radius.Control, color = bg, contentColor = fg, border = BorderStroke(1.dp, line)) {
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun WarnRow(icon: ImageVector, tint: Color, title: String, body: String, textColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = textColor)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = textColor)
        }
    }
}

/** "About 0 °C": the forecast is never exact, and the road may be higher or lower than its grid point. */
@Composable
private fun aboutTemp(c: Double): String = stringResource(Res.string.weather_about, temperatureText(c))

@Composable
private fun coldTitleBody(m: SheetWarnings, cold: RideWeather.Cold): Pair<String, String> {
    val name = stopName(m.ride, cold.stop)
    val time = "~" + StopPlan.timeText(SunsetWatch.clockMinutes(cold.at, m.offsetMinutes), is24HourClock())
    return if (cold.ice) {
        stringResource(Res.string.warn_ice_title, name) to stringResource(Res.string.warn_ice_body, aboutTemp(cold.tempC), time)
    } else {
        stringResource(Res.string.warn_cold_title, name) to stringResource(Res.string.warn_cold_body, aboutTemp(cold.tempC), time)
    }
}

@Composable
private fun sunsetTitleBody(m: SheetWarnings, v: DayVerdict): Pair<String, String> {
    val h24 = is24HourClock()
    val dark = v.dark!!
    val sunset = StopPlan.timeText(SunsetWatch.clockMinutes(dark.sunsetMillis, m.offsetMinutes), h24)
    val arrive = v.arriveMillis?.let { StopPlan.timeText(SunsetWatch.clockMinutes(it, m.offsetMinutes), h24) }.orEmpty()
    val name = stopName(m.ride, dark.stopIndex.takeIf { it >= 0 } ?: m.ride.stops.lastIndex)
    val minutes = v.darkMinutes ?: 0
    val body = if (minutes > 0) stringResource(Res.string.warn_sunset_after, name, arrive, minutes)
    else stringResource(Res.string.warn_sunset_soon, name, arrive, -minutes)
    return stringResource(Res.string.sheet_after_sunset, sunset) to body
}

/**
 * The ride sheet's warnings (#231), grouped in one card: arriving after sunset and cold or ice,
 * "Fix it" for what can be changed, "Along the route" for the timeline. A multi-day trip gets one
 * verdict per day. Offline, no forecast, a ride too far ahead and a ride without times each say so
 * in a line instead of staying silent.
 */
@Composable
internal fun SheetWarningsCard(m: SheetWarnings, actions: WarnActions, modifier: Modifier = Modifier) {
    if (!m.visible) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (m.multiDay) MultiDayCards(m, actions) else SingleDayCard(m, actions)
        Text(
            stringResource(Res.string.warn_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, extra: String?, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Surface(shape = Radius.Card, color = c.surfaceContainer, modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (extra != null) Text(extra, style = MaterialTheme.typography.bodySmall, color = c.primary)
        }
    }
}

/** The rows that say what the cold check could not do, or the offline note. */
@Composable
private fun ColdInfoRows(m: SheetWarnings, actions: WarnActions) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (m.status) {
        ColdStatus.WEATHER_OFF -> WarnRow(AppIcons.Cloud, muted, stringResource(Res.string.warn_cold_unchecked), stringResource(Res.string.warn_cold_unchecked_weather))
        ColdStatus.TOO_FAR -> WarnRow(
            AppIcons.Calendar, muted, stringResource(Res.string.warn_cold_unchecked_far_title),
            stringResource(Res.string.warn_cold_unchecked_far, RideWeather.HORIZON_DAYS, m.checkableFromDay?.let { dateText(it * DAY_MILLIS) }.orEmpty()),
        )
        ColdStatus.UNAVAILABLE -> WarnRow(AppIcons.Wifi, muted, stringResource(Res.string.warn_cold_unchecked), stringResource(Res.string.warn_cold_unchecked_offline))
        ColdStatus.LOADING -> WarnRow(AppIcons.Cloud, muted, stringResource(Res.string.warn_cold_loading), stringResource(Res.string.weather_loading))
        ColdStatus.KEPT -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                stringResource(Res.string.warn_no_signal, m.forecastAgeMinutes?.let { updatedAgo(it) }.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = actions.onRetry, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) { Text(stringResource(Res.string.weather_retry)) }
        }
        else -> {}
    }
}

@Composable
private fun updatedAgo(minutes: Long): String = when {
    minutes < 1 -> stringResource(Res.string.weather_updated_now)
    minutes < 60 -> stringResource(Res.string.weather_updated_min, minutes.toInt())
    minutes < 48 * 60 -> stringResource(Res.string.weather_updated_hours, (minutes / 60).toInt())
    else -> stringResource(Res.string.weather_updated_days, (minutes / (24 * 60)).toInt())
}

@Composable
private fun SingleDayCard(m: SheetWarnings, actions: WarnActions) {
    val c = MaterialTheme.colorScheme
    val v = m.verdicts.first()
    val h24 = is24HourClock()
    if (m.sunsetOn && m.hasTimes) {
        val leave = v.plan.startMinutes?.let { StopPlan.timeText(it, h24) }
        val arrive = v.arriveMillis?.let { StopPlan.timeText(SunsetWatch.clockMinutes(it, m.offsetMinutes), h24) }
        if (leave != null && arrive != null) {
            val after = v.darkMinutes
            val extra = when {
                after == null -> null
                after > 0 -> stringResource(Res.string.warn_dark_after_sunset, after)
                else -> stringResource(Res.string.warn_dark_before_sunset, -after)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(stringResource(Res.string.warn_leave), leave, null, Modifier.weight(1f))
                StatTile(stringResource(Res.string.warn_arrive), arrive, extra, Modifier.weight(1f))
            }
        }
    }
    val sunsetRow = m.sunsetOn && v.isDark
    val coldRow = m.coldOn && m.coldKnown && v.isCold
    val noTimes = m.sunsetOn && !m.hasTimes
    val info = m.coldOn && (!m.coldKnown || m.status == ColdStatus.KEPT)
    if (!sunsetRow && !coldRow && !noTimes && !info) return
    val hot = sunsetRow || coldRow
    val container = if (hot) c.primaryContainer else c.surfaceContainer
    val onContainer = if (hot) c.onPrimaryContainer else c.onSurface
    Surface(shape = Radius.Card, color = container, contentColor = onContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (hot) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(AppIcons.Warning, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
                    Text(stringResource(Res.string.warn_before_leave), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            if (sunsetRow) sunsetTitleBody(m, v).let { (t, b) -> WarnRow(AppIcons.Moon, c.primary, t, b, onContainer) }
            if (coldRow) coldTitleBody(m, v.cold!!).let { (t, b) -> WarnRow(AppIcons.Snowflake, c.tertiary, t, b, onContainer) }
            if (noTimes) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(Res.string.warn_no_times_title), style = MaterialTheme.typography.titleMedium)
                    m.assumedStartMinutes?.takeIf { m.coldOn }?.let {
                        Text(stringResource(Res.string.warn_no_times_body, StopPlan.timeText(it, h24)), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = actions.onSetStart, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) { Text(stringResource(Res.string.warn_set_start)) }
                }
            }
            if (info) ColdInfoRows(m, actions)
            if (hot) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { actions.onFix(v.day) }, modifier = Modifier.weight(1f).heightIn(min = Touch.Min), shape = Radius.Control) {
                        Text(stringResource(Res.string.warn_fix), maxLines = 1)
                    }
                    OutlinedButton(onClick = { actions.onAlong(v.day) }, modifier = Modifier.weight(1f).heightIn(min = Touch.Min), shape = Radius.Control) {
                        Text(stringResource(Res.string.warn_along), maxLines = 1)
                    }
                }
            } else if (m.hasTimes) {
                OutlinedButton(onClick = { actions.onAlong(v.day) }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.warn_along), maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiDayCards(m: SheetWarnings, actions: WarnActions) {
    val c = MaterialTheme.colorScheme
    val h24 = is24HourClock()
    if (m.coldOn && (!m.coldKnown || m.status == ColdStatus.KEPT)) {
        Surface(shape = Radius.Card, color = c.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) { ColdInfoRows(m, actions) }
        }
    }
    if (m.sunsetOn && !m.hasTimes) {
        Surface(shape = Radius.Card, color = c.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(Res.string.warn_no_times_title), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = actions.onSetStart, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) { Text(stringResource(Res.string.warn_set_start)) }
            }
        }
    }
    m.verdicts.forEach { v ->
        Surface(shape = Radius.Card, color = c.surfaceContainer, modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { actions.onAlong(v.day) }) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Text(stringResource(Res.string.warn_day, v.day), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(dateText(v.dateDay * DAY_MILLIS), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                Text(dayRoute(m.ride, v), style = MaterialTheme.typography.bodyLarge)
                if (m.sunsetOn && v.plan.hasTimes) {
                    val leave = v.plan.startMinutes?.let { StopPlan.timeText(it, h24) }.orEmpty()
                    val arrive = v.arriveMillis?.let { StopPlan.timeText(SunsetWatch.clockMinutes(it, m.offsetMinutes), h24) }.orEmpty()
                    val sunset = v.sunsetMillis?.let { StopPlan.timeText(SunsetWatch.clockMinutes(it, m.offsetMinutes), h24) }.orEmpty()
                    Text(stringResource(Res.string.warn_day_times, leave, arrive, sunset), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (m.sunsetOn && v.plan.hasTimes) {
                        val left = v.lightLeftMinutes
                        when {
                            v.isDark -> WarnChip(stringResource(Res.string.warn_chip_dark_by, (v.darkMinutes ?: 0).coerceAtLeast(0)), ChipKind.WARN)
                            left != null && left < 60 -> WarnChip(stringResource(Res.string.warn_chip_light_left, left), ChipKind.OK)
                            else -> WarnChip(stringResource(Res.string.warn_chip_daylight), ChipKind.OK)
                        }
                    }
                    if (m.coldOn && m.coldKnown) {
                        val cold = v.cold
                        if (cold != null) {
                            val text = stringResource(
                                if (cold.ice) Res.string.warn_chip_ice else Res.string.warn_chip_cold,
                                stopName(m.ride, cold.stop), temperatureText(cold.tempC),
                            )
                            WarnChip(text, ChipKind.COLD)
                        } else v.lowestC?.let { WarnChip(stringResource(Res.string.warn_chip_lowest, temperatureText(it))) }
                    }
                }
            }
        }
    }
    // The day with the most to fix; the earlier one when they tie.
    val worst = m.verdicts.filter { (m.sunsetOn && it.isDark) || (m.coldOn && m.coldKnown && it.isCold) }
        .maxByOrNull { (if (m.sunsetOn && it.isDark) 1 else 0) + (if (m.coldOn && m.coldKnown && it.isCold) 1 else 0) }
    if (worst != null) {
        Surface(shape = Radius.Card, color = c.primaryContainer, contentColor = c.onPrimaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(Res.string.warn_day_fix_title, worst.day) + " " + stringResource(Res.string.warn_day_fix_body),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Button(onClick = { actions.onFix(worst.day) }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.warn_day_fix_button, worst.day))
                }
            }
        }
    }
    Text(stringResource(Res.string.warn_day_note), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun dayRoute(ride: Ride, v: DayVerdict): String {
    val from = v.plan.startIndex?.let { stopName(ride, it) }
    val to = v.plan.endIndex?.let { stopName(ride, it) }
    return listOfNotNull(from, to).joinToString(" → ")
}

// ---------------------------------------------------------------------------------------------
// Suggested actions
// ---------------------------------------------------------------------------------------------

private enum class FixChoice { LEAVE, PACK, SHORTER }

/**
 * "Make this ride work" (#231): the options that fix what the card found. The best one is
 * preselected and each says what it fixes; "Leave earlier" shows the new times before anything
 * changes ([onLeaveEarlier] applies them, and the sheet then offers Undo). "Take the shorter
 * variant" (#768) shows its distance, arrival and what it fixes; [onShorter] applies it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FixSheet(
    m: SheetWarnings,
    day: Int,
    onLeaveEarlier: (minutes: Int, indices: List<Int>) -> Unit,
    onShorter: (ShorterOffer) -> Unit,
    onDismiss: () -> Unit,
) {
    val v = m.verdicts.firstOrNull { it.day == day }
    if (v == null) {
        onDismiss()
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        FixContent(m, v, onLeaveEarlier, onShorter, onDismiss, Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding())
    }
}

@Composable
internal fun FixContent(
    m: SheetWarnings,
    v: DayVerdict,
    onLeaveEarlier: (minutes: Int, indices: List<Int>) -> Unit,
    onShorter: (ShorterOffer) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    val h24 = is24HourClock()
    val shift = v.leaveEarlierMinutes?.takeIf { m.sunsetOn && v.isDark && v.plan.shiftable.isNotEmpty() }
    val packs = m.coldOn && m.coldKnown && v.isCold
    val shorter = m.shorter[v.day]?.takeIf { m.sunsetOn }
    var choice by remember(v.day) {
        mutableStateOf(if (shift != null) FixChoice.LEAVE else if (packs || shorter == null) FixChoice.PACK else FixChoice.SHORTER)
    }
    var gear by remember(v.day) { mutableStateOf(setOf<Int>()) }
    val newStart = if (shift != null) v.plan.startMinutes?.let { StopPlan.timeText(LeaveEarlier.shifted(it, -shift), h24) }.orEmpty() else ""
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(Res.string.fix_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(Res.string.fix_intro), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        if (shift != null) {
            val arriveMillis = v.arriveMillis
            val moved = arriveMillis?.minus(shift * MINUTE_MILLIS)
            val newArrive = moved?.let { StopPlan.timeText(SunsetWatch.clockMinutes(it, m.offsetMinutes), h24) }.orEmpty()
            val before = v.dark?.sunsetMillis?.let { s -> moved?.let { ((s - it) / MINUTE_MILLIS).toInt() } } ?: 0
            FixOption(
                selected = choice == FixChoice.LEAVE,
                title = stringResource(Res.string.fix_leave_title, shift),
                body = stringResource(Res.string.fix_leave_body, newStart, newArrive, before),
                onSelect = { choice = FixChoice.LEAVE },
                chips = { WarnChip(stringResource(Res.string.fix_chip_sunset), ChipKind.OK) },
            )
        }
        if (shorter != null) {
            val arrive = StopPlan.timeText(SunsetWatch.clockMinutes(shorter.arriveMillis, m.offsetMinutes), h24)
            FixOption(
                selected = choice == FixChoice.SHORTER,
                title = stringResource(Res.string.fix_short_title),
                body = stringResource(
                    Res.string.fix_short_body,
                    distanceText(shorter.newKm), distanceText(shorter.currentKm), arrive, durationText(shorter.marginMinutes * 60.0),
                ),
                onSelect = { choice = FixChoice.SHORTER },
                chips = {
                    WarnChip(stringResource(Res.string.fix_chip_sunset), ChipKind.OK)
                    if (shorter.coldStays) WarnChip(stringResource(Res.string.fix_chip_cold_stays), ChipKind.COLD)
                },
            )
        }
        if (packs) {
            FixOption(
                selected = choice == FixChoice.PACK,
                title = stringResource(Res.string.fix_pack_title),
                body = stringResource(Res.string.fix_pack_body),
                onSelect = { choice = FixChoice.PACK },
                chips = { WarnChip(stringResource(Res.string.fix_chip_cold), ChipKind.COLD) },
            ) {
                val items = listOf(Res.string.fix_gear_layer, Res.string.fix_gear_gloves, Res.string.fix_gear_visor)
                items.forEachIndexed { i, res ->
                    val on = i in gear
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Touch.Min).clickable(role = Role.Checkbox) { gear = if (on) gear - i else gear + i },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null)
                        Text(stringResource(res), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        val leaving = choice == FixChoice.LEAVE && shift != null
        val taking = choice == FixChoice.SHORTER && shorter != null
        Button(
            onClick = {
                if (leaving && shift != null) onLeaveEarlier(-shift, v.plan.shiftable)
                if (taking && shorter != null) onShorter(shorter)
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) {
            Text(
                when {
                    leaving -> stringResource(Res.string.fix_confirm_leave, newStart)
                    taking -> stringResource(Res.string.fix_confirm_short)
                    else -> stringResource(Res.string.fix_confirm_pack)
                },
            )
        }
        TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.fix_keep)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixOption(
    selected: Boolean,
    title: String,
    body: String,
    onSelect: () -> Unit,
    chips: @Composable () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = Radius.Card,
        color = if (selected) c.primaryContainer else Color.Transparent,
        contentColor = if (selected) c.onPrimaryContainer else c.onSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClick = onSelect),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(top = 2.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(body, style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
                extra()
            }
        }
    }
}

/** The line shown after the times were moved: what changed, and Undo. */
@Composable
internal fun TimesMovedLine(minutes: Int, onUndo: () -> Unit) = UndoLine(stringResource(Res.string.fix_moved, minutes), onUndo)

/** The line shown after the shorter variant was taken (#768): what the ride is now, and Undo. */
@Composable
internal fun ShorterTakenLine(km: Double, onUndo: () -> Unit) = UndoLine(stringResource(Res.string.fix_short_taken, distanceText(km)), onUndo)

@Composable
private fun UndoLine(text: String, onUndo: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(shape = Radius.Card, color = c.secondaryContainer, contentColor = c.onSecondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.fix_undo)) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Timeline "Along the route"
// ---------------------------------------------------------------------------------------------

/**
 * Along the route (#231): one daylight strip and one temperature line for the day, with the cold
 * and ice thresholds drawn on the chart so a beginner sees why a warning fired, then a row per
 * segment with plain chips.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RouteTimelineSheet(m: SheetWarnings, day: Int, segments: List<DaySegment>, onDismiss: () -> Unit) {
    val v = m.verdicts.firstOrNull { it.day == day }
    if (v == null) {
        onDismiss()
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        TimelineContent(m, v, segments, Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimelineContent(m: SheetWarnings, v: DayVerdict, segments: List<DaySegment>, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val h24 = is24HourClock()
    val clock = { millis: Long -> StopPlan.timeText(SunsetWatch.clockMinutes(millis, m.offsetMinutes), h24) }
    val start = segments.firstOrNull()?.startMillis
    val end = segments.lastOrNull()?.endMillis
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.tl_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(Res.string.tl_sub), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        if (start != null && end != null && end > start) {
            val sunset = v.sunsetMillis
            Surface(shape = Radius.Card, color = c.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(Res.string.tl_daylight), style = MaterialTheme.typography.titleSmall)
                    DaylightStrip(start, end, sunset?.let { it - m.thresholds.darkLeadMinutes * MINUTE_MILLIS }, sunset, clock)
                    val dark = v.darkMinutes?.takeIf { it > 0 && v.isDark }
                    Text(
                        if (dark != null) stringResource(Res.string.tl_dark_last, dark) else stringResource(Res.string.tl_light_all),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                    )
                }
            }
            Surface(shape = Radius.Card, color = c.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(Res.string.tl_temp), style = MaterialTheme.typography.titleSmall)
                    if (m.coldKnown && segments.any { it.tempFromC != null }) TemperatureChart(m.thresholds, segments, start, end)
                    else Text(stringResource(Res.string.tl_no_forecast), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
        }
        Surface(shape = Radius.Card, color = c.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(Res.string.tl_segments), style = MaterialTheme.typography.titleSmall, color = c.primary, fontWeight = FontWeight.Bold)
                segments.forEachIndexed { i, s ->
                    Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(Res.string.tl_segment, stopName(m.ride, s.from), stopName(m.ride, s.to)), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(Res.string.tl_segment_times, clock(s.startMillis), clock(s.endMillis), distanceText(s.km)),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val dark = s.darkFromMillis
                            if (dark != null) WarnChip(stringResource(Res.string.tl_chip_dark, clock(dark)), ChipKind.WARN)
                            else WarnChip(stringResource(Res.string.tl_chip_daylight))
                            val from = s.tempFromC
                            val to = s.tempToC
                            if (m.coldKnown && from != null && to != null) {
                                val min = minOf(from, to)
                                WarnChip(stringResource(Res.string.tl_chip_temp, plainTemp(from), temperatureText(to)), if (min <= m.thresholds.coldC) ChipKind.COLD else ChipKind.NEUTRAL)
                                if (min <= RideWeather.ICE_C) WarnChip(stringResource(Res.string.tl_chip_ice), ChipKind.COLD)
                                else if (min <= m.thresholds.coldC) WarnChip(stringResource(Res.string.tl_chip_cold), ChipKind.COLD)
                            }
                        }
                    }
                    if (i < segments.lastIndex) HorizontalDivider(color = c.outlineVariant)
                }
            }
        }
    }
}

/** "5" without the unit, for "5 to 0 °C": the unit follows the second figure. */
@Composable
private fun plainTemp(c: Double): String =
    if (LocalUnits.current == Units.MILES) "${(c * 9 / 5 + 32).roundToInt()}" else "${c.roundToInt()}"

@Composable
private fun DaylightStrip(start: Long, end: Long, darkFrom: Long?, sunset: Long?, clock: (Long) -> String) {
    val c = MaterialTheme.colorScheme
    val light = c.primary.copy(alpha = 0.35f)
    val dusk = c.onSurfaceVariant.copy(alpha = 0.55f)
    val night = c.onSurface.copy(alpha = 0.8f)
    val frac = { t: Long -> ((t - start).toFloat() / (end - start)).coerceIn(0f, 1f) }
    val darkAt = darkFrom?.let(frac)
    val description = stringResource(Res.string.tl_leave, clock(start)) + ", " + sunset?.let { stringResource(Res.string.tl_sunset, clock(it)) }.orEmpty() + ", " + clock(end)
    Column(Modifier.semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            val barTop = 6.dp.toPx()
            val barH = 22.dp.toPx()
            val brush = if (darkAt != null && darkAt < 1f) {
                Brush.horizontalGradient(0f to light, darkAt.coerceAtLeast(0.01f) to light, (darkAt + (1f - darkAt) * 0.2f).coerceAtMost(1f) to dusk, 1f to night)
            } else Brush.horizontalGradient(0f to light, 1f to light)
            drawRoundRect(brush, Offset(0f, barTop), Size(size.width, barH), CornerRadius(barH / 2))
            if (sunset != null && sunset in start..end) {
                val x = size.width * frac(sunset)
                drawLine(c.primary, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(Res.string.tl_leave, clock(start)), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            if (sunset != null && sunset in start..end) {
                Text(stringResource(Res.string.tl_sunset, clock(sunset)), style = MaterialTheme.typography.bodySmall, color = c.primary, fontWeight = FontWeight.Bold)
            }
            Text(clock(end), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun TemperatureChart(th: WarnThresholds, segments: List<DaySegment>, start: Long, end: Long) {
    val c = MaterialTheme.colorScheme
    val points = buildList {
        segments.firstOrNull()?.let { s -> s.tempFromC?.let { add(s.startMillis to it) } }
        segments.forEach { s -> s.tempToC?.let { add(s.endMillis to it) } }
    }
    if (points.isEmpty()) return
    val hi = maxOf(points.maxOf { it.second }, th.coldC + 3.0)
    val lo = minOf(points.minOf { it.second }, RideWeather.ICE_C - 2.0)
    val height = 120f
    val description = points.map { temperatureText(it.second) }.joinToString(", ")
    BoxWithConstraints(Modifier.fillMaxWidth().height(height.dp).semantics { contentDescription = description }) {
        val width = maxWidth.value
        val yOf = { t: Double -> height * (1 - ((t - lo) / (hi - lo)).toFloat()).coerceIn(0.1f, 0.85f) }
        val xOf = { millis: Long -> 12f + (width - 24f) * ((millis - start).toFloat() / (end - start)).coerceIn(0f, 1f) }
        val cold = c.tertiary
        val ink = c.onSurface
        Canvas(Modifier.fillMaxWidth().height(height.dp)) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            val yc = yOf(th.coldC.toDouble()).dp.toPx()
            val yi = yOf(RideWeather.ICE_C).dp.toPx()
            drawLine(cold, Offset(0f, yc), Offset(size.width, yc), strokeWidth = 1.5.dp.toPx(), pathEffect = dash)
            drawLine(cold, Offset(0f, yi), Offset(size.width, yi), strokeWidth = 1.5.dp.toPx())
            val pts = points.map { Offset(xOf(it.first).dp.toPx(), yOf(it.second).dp.toPx()) }
            for (i in 1 until pts.size) drawLine(ink, pts[i - 1], pts[i], strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
            points.forEachIndexed { i, p -> drawCircle(if (p.second <= th.coldC) cold else ink, radius = 5.dp.toPx(), center = pts[i]) }
        }
        Text(
            stringResource(Res.string.tl_cold_line, temperatureText(th.coldC.toDouble())),
            style = MaterialTheme.typography.labelSmall, color = cold,
            modifier = Modifier.align(Alignment.TopEnd).offset(y = (yOf(th.coldC.toDouble()) - 15f).dp),
        )
        Text(
            stringResource(Res.string.tl_ice_line, temperatureText(RideWeather.ICE_C)),
            style = MaterialTheme.typography.labelSmall, color = cold,
            modifier = Modifier.align(Alignment.TopEnd).offset(y = (yOf(RideWeather.ICE_C) + 2f).dp),
        )
        points.forEach { (millis, t) ->
            val dx = (xOf(millis) - 16f).coerceIn(0f, (width - 40f).coerceAtLeast(0f))
            Text(
                temperatureText(t),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.offset(x = dx.dp, y = (yOf(t) - 26f).coerceAtLeast(0f).dp),
            )
        }
    }
}
