package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.dateText
import io.github.nanunic9379.rideplan.personal.rideDayText
import io.github.nanunic9379.rideplan.resources.ride_day_clear
import io.github.nanunic9379.rideplan.resources.ride_day_none
import io.github.nanunic9379.rideplan.resources.ride_day_set
import io.github.nanunic9379.rideplan.resources.weather_day
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.personal.monthLong
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.cameras_on_ride
import io.github.nanunic9379.rideplan.resources.closure_allow
import io.github.nanunic9379.rideplan.resources.closure_avoid
import io.github.nanunic9379.rideplan.resources.closure_avoiding
import io.github.nanunic9379.rideplan.resources.closure_closed
import io.github.nanunic9379.rideplan.resources.closure_date
import io.github.nanunic9379.rideplan.resources.closure_date_change
import io.github.nanunic9379.rideplan.resources.closure_day
import io.github.nanunic9379.rideplan.resources.closure_on_closed
import io.github.nanunic9379.rideplan.resources.closure_on_outside
import io.github.nanunic9379.rideplan.resources.closure_on_partly
import io.github.nanunic9379.rideplan.resources.closure_osm
import io.github.nanunic9379.rideplan.resources.closure_partly_period
import io.github.nanunic9379.rideplan.resources.closure_period
import io.github.nanunic9379.rideplan.resources.closure_title
import io.github.nanunic9379.rideplan.resources.closure_unknown
import io.github.nanunic9379.rideplan.resources.closure_unnamed
import io.github.nanunic9379.rideplan.resources.ztl_active
import io.github.nanunic9379.rideplan.resources.ztl_allowed
import io.github.nanunic9379.rideplan.resources.ztl_avoid
import io.github.nanunic9379.rideplan.resources.ztl_map_title
import io.github.nanunic9379.rideplan.resources.ztl_note
import io.github.nanunic9379.rideplan.resources.ztl_outside
import io.github.nanunic9379.rideplan.resources.ztl_time
import io.github.nanunic9379.rideplan.resources.ztl_time_change
import io.github.nanunic9379.rideplan.resources.ztl_title
import io.github.nanunic9379.rideplan.resources.ztl_unknown
import io.github.nanunic9379.rideplan.resources.ztl_unnamed
import io.github.nanunic9379.rideplan.resources.closure_where
import io.github.nanunic9379.rideplan.resources.menu_done
import io.github.nanunic9379.rideplan.resources.speed_camera_marker_title
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.resources.speed_camera_marker_details
import io.github.nanunic9379.rideplan.resources.speed_camera_limit
import io.github.nanunic9379.rideplan.resources.speed_camera_direction
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.route.AvoidedRoad
import io.github.nanunic9379.rideplan.route.CameraOnRide
import io.github.nanunic9379.rideplan.route.ClosedOn
import io.github.nanunic9379.rideplan.route.ClosureOnRide
import io.github.nanunic9379.rideplan.route.ClosureRule
import io.github.nanunic9379.rideplan.route.DayRange
import io.github.nanunic9379.rideplan.route.MonthDay
import io.github.nanunic9379.rideplan.route.RoadNotes
import io.github.nanunic9379.rideplan.route.RoadNotesAlong
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.SpeedCamera
import io.github.nanunic9379.rideplan.route.Ztl
import io.github.nanunic9379.rideplan.route.ZtlAlong
import io.github.nanunic9379.rideplan.route.ZtlMap
import io.github.nanunic9379.rideplan.route.ZtlOnRide
import io.github.nanunic9379.rideplan.route.ZtlTime
import io.github.nanunic9379.rideplan.route.ZtlVehicle
import io.github.nanunic9379.rideplan.route.ZtlVerdict
import io.github.nanunic9379.rideplan.personal.is24HourClock
import io.github.nanunic9379.rideplan.personal.localMinutesOfDay
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.foundation.layout.padding
import io.github.nanunic9379.rideplan.route.routable
import io.github.nanunic9379.rideplan.route.unrouted
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import kotlin.time.Clock

/** Closures and cameras found along a line (#13). */
internal data class NotesOnRide(
    val closures: List<ClosureOnRide>,
    val cameras: List<CameraOnRide>,
    /** ZTL zones and roads on the ride (#287); empty also when the file has no ZTL data. */
    val ztl: List<ZtlOnRide> = emptyList(),
) {
    val isEmpty: Boolean get() = closures.isEmpty() && cameras.isEmpty() && ztl.isEmpty()
}
/**
 * The road notes along [line], computed off the main thread; null while loading and when the
 * phone has no road-notes file (then nothing is said, never "no closures").
 */
@Composable
internal fun rememberNotesOnRide(line: List<LatLon>, totalKm: Double?, load: (suspend () -> RoadNotes?)?): NotesOnRide? {
    val notes by produceState<NotesOnRide?>(null, line, totalKm, load) {
        value = null
        if (load == null || line.size < 2) return@produceState
        value = try {
            val file = load() ?: return@produceState
            withContext(Dispatchers.Default) {
                NotesOnRide(
                    RoadNotesAlong.closures(line, file.closures, totalKm),
                    RoadNotesAlong.allowed(RoadNotesAlong.cameras(line, file.cameras, totalKm)),
                    file.ztl?.let { ZtlAlong.onRide(line, it, totalKm) }.orEmpty(),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    return notes
}

/** The parts of the road notes: the "things to know" cards show each one in its own card. */
internal enum class RoadPart { CLOSURES, ZTL, CAMERAS }

/**
 * Seasonal closures and speed cameras in the ride sheet (#13): "According to OpenStreetMap,
 * Passo X is closed from November to May", checked against the ride date (today unless the
 * rider picks another), with a route that avoids the closed road; then the number of fixed
 * cameras (only where warnings are allowed).
 */
@Composable
internal fun RoadNotesSection(state: RideScreenState, actions: RouteActions?, parts: Set<RoadPart> = RoadPart.entries.toSet()) {
    val ride = state.ride ?: return
    val load = actions?.roadNotes ?: return
    if (state.plan != null) return
    val notes = if (ride.straightLines) null else rememberNotesOnRide(ride.line, ride.lengthKm, load)
    val closures = notes?.closures.orEmpty().takeIf { RoadPart.CLOSURES in parts }.orEmpty()
    val cameras = notes?.cameras.orEmpty().takeIf { RoadPart.CAMERAS in parts }.orEmpty()
    val ztl = notes?.ztl.orEmpty().takeIf { RoadPart.ZTL in parts }.orEmpty()
    // The roads the route avoids belong with the closures that made the rider avoid them.
    val avoided = ride.avoid.takeIf { RoadPart.CLOSURES in parts }.orEmpty()
    if (closures.isEmpty() && cameras.isEmpty() && ztl.isEmpty() && avoided.isEmpty()) return
    val canRoute = ride.routable && state.route == RouteState.Idle
    val language = Locale.current.language
    val reroute = { fresh: Ride ->
        state.stopsEdited = true
        actions.editStops(fresh.unrouted())
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (closures.isNotEmpty() || avoided.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                Text(stringResource(Res.string.closure_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            }
        }
        // The ride's day (#79), chosen in the ride day row above; today until the rider picks one.
        val dayMillis = ride.date?.let { it * DAY_MILLIS } ?: today()
        var minute by remember(ride.stops) { mutableStateOf(localMinutesOfDay()) }
        var pickingTime by remember { mutableStateOf(false) }
        val h24 = is24HourClock()
        val date = dateText(dayMillis)
        if (pickingTime) RideTimePicker(minute, h24, onDismiss = { pickingTime = false }) { minute = it; pickingTime = false }
        if ((closures.isNotEmpty() || ztl.isNotEmpty()) && ride.date == null) {
            Text(stringResource(Res.string.closure_date, date), style = MaterialTheme.typography.bodyMedium, color = muted)
        }
        if (closures.isNotEmpty()) {
            val (d, m, _) = civilDate(dayMillis)
            val day = MonthDay(m, d)
            closures.forEach { c ->
                ClosureRow(c, language, day, date, onAvoid = if (canRoute) ({ reroute(ride.copy(avoid = ride.avoid + c.avoided(language))) }) else null)
            }
        }
        if (ztl.isNotEmpty()) {
            val clock = StopPlan.timeText(minute, h24)
            val at = ZtlTime.of(dayMillis, minute)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Warning, contentDescription = null, tint = ZtlColor, modifier = Modifier.size(20.dp))
                Text(
                    stringResource(Res.string.ztl_title),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 8.dp).semantics { heading() },
                )
            }
            Text(stringResource(Res.string.ztl_note), style = MaterialTheme.typography.bodySmall, color = muted)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.ztl_time, clock), style = MaterialTheme.typography.bodyMedium, color = muted, modifier = Modifier.weight(1f))
                TextButton(onClick = { pickingTime = true }, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(stringResource(Res.string.ztl_time_change))
                }
            }
            ztl.forEach { z ->
                ZtlRow(z, language, at, date, clock, onAvoid = if (canRoute && z.avoidable) ({ reroute(ride.copy(avoid = ride.avoid + z.avoided(language))) }) else null)
            }
        }
        avoided.forEach { a ->
            AvoidedRow(a, onAllow = if (canRoute || ride.straightLines) ({ reroute(ride.copy(avoid = ride.avoid - a)) }) else null)
        }
        if (cameras.isNotEmpty()) {
            CameraSummary(cameras)
        }
    }
}

/** Camera summary in the route details, with an expandable list of individual positions. */
@Composable
internal fun PlanCameraSummary(ride: Ride, load: (suspend () -> RoadNotes?)?) {
    val notes = if (ride.straightLines) null else rememberNotesOnRide(ride.line, ride.lengthKm, load)
    CameraSummary(notes?.cameras.orEmpty())
}

@Composable
private fun CameraSummary(cameras: List<CameraOnRide>) {
    if (cameras.isEmpty()) return
    var showDetails by remember(cameras) { mutableStateOf(false) }
    TextButton(onClick = { showDetails = true }) {
        Text(pluralStringResource(Res.plurals.cameras_on_ride, cameras.size, cameras.size), style = MaterialTheme.typography.bodyMedium)
    }
    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(pluralStringResource(Res.plurals.cameras_on_ride, cameras.size, cameras.size)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cameras.forEachIndexed { index, camera ->
                        Text(
                            listOfNotNull(
                                "${index + 1}. ${distanceText(camera.km)}",
                                camera.camera.maxspeedKmh?.let { "$it km/h" },
                                "${camera.camera.point.lat}, ${camera.camera.point.lon}",
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDetails = false }) { Text(stringResource(Res.string.menu_done)) } },
        )
    }
}

@Composable
private fun ClosureRow(c: ClosureOnRide, language: String, day: MonthDay, date: String, onAvoid: (() -> Unit)?) {
    val name = c.closure.name(language) ?: stringResource(Res.string.closure_unnamed)
    val rule = c.rule
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val warn = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val text = when {
            rule is ClosureRule.Seasonal && rule.closed.isNotEmpty() -> stringResource(Res.string.closure_closed, name, periodsText(rule.closed))
            rule is ClosureRule.Seasonal && rule.partly.isNotEmpty() -> stringResource(Res.string.closure_partly_period, name, periodsText(rule.partly))
            else -> stringResource(Res.string.closure_unknown, name)
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(Res.string.closure_where, distanceText(c.fromKm), distanceText(c.toKm)), style = MaterialTheme.typography.bodyMedium, color = muted)
        when (rule.on(day)) {
            ClosedOn.CLOSED -> Text(stringResource(Res.string.closure_on_closed, date), style = MaterialTheme.typography.bodyMedium, color = warn)
            ClosedOn.PART_OF_DAY -> Text(stringResource(Res.string.closure_on_partly, date), style = MaterialTheme.typography.bodyMedium, color = warn)
            ClosedOn.OUTSIDE -> Text(stringResource(Res.string.closure_on_outside, date), style = MaterialTheme.typography.bodyMedium, color = muted)
            ClosedOn.UNKNOWN -> Unit
        }
        val raw = when (rule) {
            is ClosureRule.Seasonal -> rule.raw
            is ClosureRule.Unreadable -> rule.raw
            ClosureRule.Never -> ""
        }
        if (raw.isNotEmpty()) Text(stringResource(Res.string.closure_osm, raw), style = MaterialTheme.typography.bodySmall, color = muted)
        if (onAvoid != null) {
            OutlinedButton(onClick = onAvoid, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                Text(stringResource(Res.string.closure_avoid))
            }
        }
    }
}

/** The colour of ZTL zones on the map and in the sheet: apart from the red of closures. */
internal val ZtlColor = androidx.compose.ui.graphics.Color(0xFFB45F06)

/** One ZTL on the ride: what the map data says at the chosen time, always with "check the signs". */
@Composable
private fun ZtlRow(z: ZtlOnRide, language: String, at: ZtlTime, date: String, clock: String, onAvoid: (() -> Unit)?) {
    val name = z.zone.name(language) ?: stringResource(Res.string.ztl_unnamed)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val verdict = z.check(ZtlVehicle.MOTORCYCLE, at)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val text = when (verdict) {
            ZtlVerdict.ACTIVE -> stringResource(Res.string.ztl_active, name, date, clock)
            ZtlVerdict.OUTSIDE_HOURS -> stringResource(Res.string.ztl_outside, name, date, clock)
            ZtlVerdict.ALLOWED -> stringResource(Res.string.ztl_allowed, name)
            ZtlVerdict.UNKNOWN -> stringResource(Res.string.ztl_unknown, name)
        }
        val warn = verdict == ZtlVerdict.ACTIVE || verdict == ZtlVerdict.UNKNOWN
        Text(text, style = MaterialTheme.typography.bodyLarge, color = if (warn) ZtlColor else MaterialTheme.colorScheme.onSurface)
        Text(stringResource(Res.string.closure_where, distanceText(z.fromKm), distanceText(z.toKm)), style = MaterialTheme.typography.bodyMedium, color = muted)
        val raw = z.zone.raw
        if (raw.isNotEmpty()) Text(stringResource(Res.string.closure_osm, raw), style = MaterialTheme.typography.bodySmall, color = muted)
        if (onAvoid != null) {
            OutlinedButton(onClick = onAvoid, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                Text(stringResource(Res.string.ztl_avoid))
            }
        }
    }
}

/** The clock of the ride's departure, 12 or 24 hours as the phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RideTimePicker(minutes: Int, h24: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = h24)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onPick(state.hour * 60 + state.minute) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.menu_done))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

@Composable
private fun AvoidedRow(a: AvoidedRoad, onAllow: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = Touch.Min), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.closure_avoiding, a.name ?: stringResource(Res.string.closure_unnamed)),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        if (onAllow != null) {
            TextButton(onClick = onAllow, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.closure_allow)) }
        }
    }
}

/** "from November to May", "from 15 November to 31 May"; several periods joined by commas. */
@Composable
internal fun periodsText(ranges: List<DayRange>): String = ranges.map { r ->
    if (r.wholeMonths) stringResource(Res.string.closure_period, monthLong(r.from.month), monthLong(r.to.month))
    else stringResource(Res.string.closure_period, dayText(r.from), dayText(r.to))
}.joinToString(", ")

@Composable
private fun dayText(d: MonthDay): String = stringResource(Res.string.closure_day, d.day, monthLong(d.month))

/** Today at midnight UTC, as the date picker counts days. */
private fun today(): Long = Clock.System.now().toEpochMilliseconds().floorDiv(DAY_MILLIS) * DAY_MILLIS

private const val DAY_MILLIS = 86_400_000L

/**
 * The ride day (#79) on the map's ride sheet: "Ride day: Sunday, Nov 30, 2026", chosen or cleared
 * here. It is saved with the ride and travels in its link, QR and GPX file, so the group sees the
 * same day. Not for a plan being drawn or a quick trip: those are not rides of the list.
 */
@Composable
internal fun RideDayRow(state: RideScreenState) {
    val ride = state.ride ?: return
    if (state.plan != null || state.approachTo != null || state.quickTrip) return
    var picking by remember { mutableStateOf(false) }
    if (picking) RideDayPicker(ride.date?.let { it * DAY_MILLIS } ?: today(), onDismiss = { picking = false }) { millis ->
        picking = false
        state.ride = state.ride?.copy(date = millis.floorDiv(DAY_MILLIS).toInt())
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(AppIcons.Calendar, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(
            ride.date?.let { stringResource(Res.string.weather_day, rideDayText(it)) } ?: stringResource(Res.string.ride_day_none),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { picking = true }, modifier = Modifier.heightIn(min = Touch.Min)) {
            Text(stringResource(if (ride.date == null) Res.string.ride_day_set else Res.string.closure_date_change))
        }
    }
    if (ride.date != null) {
        TextButton(onClick = { state.ride = state.ride?.copy(date = null) }, modifier = Modifier.heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.ride_day_clear))
        }
    }
}

/** The day of the ride: today or later. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RideDayPicker(selected: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val first = remember { today() }
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = selected,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= first
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(enabled = picker.selectedDateMillis != null, onClick = { picker.selectedDateMillis?.let(onPick) }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                Text(stringResource(Res.string.menu_done))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) } },
    ) {
        DatePicker(state = picker)
    }
}

/** Closed stretches drawn over the ride's line and the fixed cameras as dots (#13). */
@Composable
internal fun RoadNotesLayers(ride: Ride, notes: NotesOnRide?) {
    val closed = remember(notes) {
        notes?.closures.orEmpty().filter { it.stretch.size >= 2 }.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { lineJson(it.stretch) }
    }
    val ztl = notes?.ztl.orEmpty()
    // Zone boundaries and restricted roads (#287), and the part of the ride inside them.
    val zoneLines = remember(ztl) {
        ztl.map { it.zone }.distinctBy { it.id }.mapNotNull { z -> (if (z.isArea) z.ring else z.line).takeIf { it.size >= 2 }?.let(::lineJson) }
            .joinToString(",", """{"type":"FeatureCollection","features":[""", "]}")
    }
    val zoneRide = remember(ztl) {
        ztl.filter { it.stretch.size >= 2 }.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { lineJson(it.stretch) }
    }
    val cameras = notes?.cameras.orEmpty()
    val cameraPoints = remember(cameras) { pointsJson(cameras.map { it.camera.point }) }
    val scheme = MaterialTheme.colorScheme
    val closedSource = rememberGeoJsonSource(GeoJsonData.JsonString(closed))
    val camSource = rememberGeoJsonSource(GeoJsonData.JsonString(cameraPoints))
    val zoneSource = rememberGeoJsonSource(GeoJsonData.JsonString(zoneLines))
    val zoneRideSource = rememberGeoJsonSource(GeoJsonData.JsonString(zoneRide))
    LineLayer(id = "ride-ztl-zone", source = zoneSource, color = const(ZtlColor), width = const(2.dp))
    LineLayer(id = "ride-ztl", source = zoneRideSource, color = const(ZtlColor), width = const(5.dp))
    LineLayer(id = "ride-closed", source = closedSource, color = const(scheme.error), width = const(5.dp))
    SymbolLayer(
        id = "ride-cameras",
        source = camSource,
        iconImage = image(rememberVectorPainter(AppIcons.SpeedCameraMarker), size = DpSize(36.dp, 44.dp)),
        iconAnchor = const(SymbolAnchor.Bottom),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
    )
}

/** Details for a fixed speed camera selected on the ride map (#252). */
@Composable
internal fun SpeedCameraInfoDialog(camera: SpeedCamera, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.speed_camera_marker_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.speed_camera_marker_details))
                camera.maxspeedKmh?.let { Text(stringResource(Res.string.speed_camera_limit, it)) }
                camera.direction?.let { Text(stringResource(Res.string.speed_camera_direction, it)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.menu_done)) } },
    )
}

/**
 * Every ZTL in the road-notes file (#287), loaded once from the phone (the same file as the ride
 * notes, never asked for with the rider's position); empty while loading or without the file.
 */
@Composable
internal fun rememberAllZtl(load: (suspend () -> RoadNotes?)?): List<Ztl> {
    val zones by produceState(emptyList<Ztl>(), load) {
        value = try {
            load?.invoke()?.ztl.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    return zones
}

/** Every mapped ZTL as a thin amber line once a town fills the screen, ride or not (#287). */
@Composable
internal fun ZtlZonesLayer(zones: List<Ztl>) {
    if (zones.isEmpty()) return
    val json by produceState(EMPTY_FEATURES, zones) { value = withContext(Dispatchers.Default) { ZtlMap.geoJson(zones) } }
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    LineLayer(id = "map-ztl", source = source, minZoom = ZtlMap.MIN_ZOOM, color = const(ZtlColor), width = const(2.dp))
}

/**
 * A ZTL tapped on the map (#287): its name, what the mapped rules say now, the tags as written,
 * and always "check the signs".
 */
@Composable
internal fun ZtlInfoDialog(zone: Ztl, onDismiss: () -> Unit) {
    val language = Locale.current.language
    val name = zone.name(language) ?: stringResource(Res.string.ztl_unnamed)
    val day = remember { today() }
    val minute = remember { localMinutesOfDay() }
    val date = dateText(day)
    val clock = StopPlan.timeText(minute, is24HourClock())
    val verdict = zone.check(ZtlVehicle.MOTORCYCLE, ZtlTime.of(day, minute))
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Warning, contentDescription = null, tint = ZtlColor) },
        title = { Text(stringResource(Res.string.ztl_map_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val text = when (verdict) {
                    ZtlVerdict.ACTIVE -> stringResource(Res.string.ztl_active, name, date, clock)
                    ZtlVerdict.OUTSIDE_HOURS -> stringResource(Res.string.ztl_outside, name, date, clock)
                    ZtlVerdict.ALLOWED -> stringResource(Res.string.ztl_allowed, name)
                    ZtlVerdict.UNKNOWN -> stringResource(Res.string.ztl_unknown, name)
                }
                Text(text, style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(Res.string.ztl_note), style = MaterialTheme.typography.bodyMedium, color = muted)
                val raw = zone.raw
                if (raw.isNotEmpty()) Text(stringResource(Res.string.closure_osm, raw), style = MaterialTheme.typography.bodySmall, color = muted)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.menu_done)) }
        },
    )
}
