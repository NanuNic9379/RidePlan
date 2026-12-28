package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.ride.stopTagText
import io.github.nanunic9379.rideplan.ride.stopTags
import io.github.nanunic9379.rideplan.ride.StopTag
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.detail_stop_finish
import io.github.nanunic9379.rideplan.resources.detail_stop_n
import io.github.nanunic9379.rideplan.resources.detail_stop_start
import io.github.nanunic9379.rideplan.resources.plan_clear
import io.github.nanunic9379.rideplan.resources.plan_none
import io.github.nanunic9379.rideplan.resources.plan_note
import io.github.nanunic9379.rideplan.resources.plan_pause
import io.github.nanunic9379.rideplan.resources.plan_save
import io.github.nanunic9379.rideplan.resources.ok
import io.github.nanunic9379.rideplan.resources.plan_time
import io.github.nanunic9379.rideplan.resources.sheet_elevation
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.plan_time_clear
import io.github.nanunic9379.rideplan.resources.plan_time_set
import io.github.nanunic9379.rideplan.resources.purpose_coffee
import io.github.nanunic9379.rideplan.resources.purpose_fuel
import io.github.nanunic9379.rideplan.resources.purpose_lunch
import io.github.nanunic9379.rideplan.resources.purpose_meeting
import io.github.nanunic9379.rideplan.resources.purpose_photo
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.sheet_after_sunset
import io.github.nanunic9379.rideplan.resources.sheet_finish
import io.github.nanunic9379.rideplan.resources.sheet_hint
import io.github.nanunic9379.rideplan.resources.sheet_late
import io.github.nanunic9379.rideplan.resources.sheet_pause
import io.github.nanunic9379.rideplan.resources.sheet_private
import io.github.nanunic9379.rideplan.resources.sheet_rough
import io.github.nanunic9379.rideplan.resources.sheet_share
import io.github.nanunic9379.rideplan.resources.sheet_title
import io.github.nanunic9379.rideplan.resources.sheet_toll
import io.github.nanunic9379.rideplan.resources.sheet_totals
import io.github.nanunic9379.rideplan.resources.sheet_unpaved
import io.github.nanunic9379.rideplan.resources.closure_avoiding
import io.github.nanunic9379.rideplan.resources.closure_unnamed
import io.github.nanunic9379.rideplan.resources.sheet_updated_note
import io.github.nanunic9379.rideplan.resources.sheet_version
import io.github.nanunic9379.rideplan.resources.update_added
import io.github.nanunic9379.rideplan.resources.update_ok
import io.github.nanunic9379.rideplan.resources.update_removed
import io.github.nanunic9379.rideplan.resources.update_snack
import io.github.nanunic9379.rideplan.resources.update_replanned
import io.github.nanunic9379.rideplan.resources.old_route_distance
import io.github.nanunic9379.rideplan.resources.update_title
import io.github.nanunic9379.rideplan.resources.update_unnamed
import io.github.nanunic9379.rideplan.resources.version_note_add
import io.github.nanunic9379.rideplan.resources.version_note_hint
import io.github.nanunic9379.rideplan.resources.version_note_title
import io.github.nanunic9379.rideplan.ride.KnowCard
import io.github.nanunic9379.rideplan.ride.RideSheet
import io.github.nanunic9379.rideplan.ride.RideUpdate
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ride.SunsetWatch
import io.github.nanunic9379.rideplan.ride.RiderPace
import io.github.nanunic9379.rideplan.ride.Timetable
import io.github.nanunic9379.rideplan.profile.RideStats
import io.github.nanunic9379.rideplan.ride.formatKm
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.route.durationFormatter
import io.github.nanunic9379.rideplan.ui.largeText
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * "Updated from v2 to v3" (#11): what changed when a newer version of the ride replaced
 * the one you had. Shown until you tap "Got it".
 */
@Composable
fun RideUpdateCard(store: ProfileStore, saved: SavedRide) {
    val update = saved.update ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        NoteCard(
            AppIcons.Refresh,
            updateDetails(update),
            container = MaterialTheme.colorScheme.secondaryContainer,
            content = MaterialTheme.colorScheme.onSecondaryContainer,
            title = stringResource(Res.string.update_title, update.from, update.to),
        )
        io.github.nanunic9379.rideplan.ride.OldRoute.distanceChange(update)?.let { (new, old) ->
            Text(
                stringResource(Res.string.old_route_distance, distanceText(new), distanceText(old)),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        TextButton(onClick = { store.update { it.dismissUpdate(saved.id) } }, modifier = Modifier.heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.update_ok))
        }
    }
}

/** The differences of an update, one per line: the leader's note first. */
@Composable
fun updateDetails(update: RideUpdate): String {
    val unnamed = stringResource(Res.string.update_unnamed)
    fun names(list: List<String>) = list.joinToString(", ") { it.substringBefore(',').ifBlank { unnamed } }
    return listOfNotNull(
        update.note.ifBlank { null },
        update.added.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.update_added, names(it)) },
        update.removed.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.update_removed, names(it)) },
        update.replanned.takeIf { it > 0 }?.let { stringResource(Res.string.update_replanned, it) },
    ).joinToString("\n")
}

/**
 * The ride sheet (#10) and the version (#11) on the ride page: the stops where the group
 * stops, with what, when and how long; tap one to plan it. "Share ride sheet" sends it as text.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RideSheetSection(
    store: ProfileStore,
    saved: SavedRide,
    shareText: ((String) -> Unit)?,
    fetchWeather: (suspend (String) -> String)? = null,
    /** Elevation gain and highest point (#84), already null when the numbers are off or not covered; shared only with "Include in shared text". */
    elevation: io.github.nanunic9379.rideplan.ride.ElevationStats? = null,
    /** Called after the stops of the ride were replaced or restored (#768): the map shows the ride again. */
    onStopsReplaced: () -> Unit = {},
) {
    val ride = remember(saved) { saved.toRide() }
    val pace = remember(store.data.rides, store.data.tracks, store.data.settings.riderPace) {
        RiderPace.factor(store.data.settings.riderPace, RideStats.outings(store.data))
    }
    val table = remember(saved, pace) { Timetable.of(ride, saved.km, saved.seconds?.toDouble(), saved.legSeconds, paceFactor = pace) }
    // Toll and unpaved km (#85): only for a route computed on the phone, and the rider can turn them off.
    val roadMix = store.data.settings.roadMixOnSheet
    val tollKm = saved.tollKm.takeIf { roadMix }
    val unpavedKm = saved.unpavedKm.takeIf { roadMix }
    var editing by remember { mutableStateOf<Int?>(null) }
    var noting by remember { mutableStateOf(false) }
    val now = store.time()

    editing?.let { i ->
        val stop = ride.stops.getOrNull(i)
        if (stop == null) editing = null else StopPlanDialog(
            title = stopRole(i, stopTags(ride.stops)) + (stop.name?.let { " · " + it.substringBefore(',') } ?: ""),
            initial = stop.plan,
            onDismiss = { editing = null },
            onSave = { plan -> editing = null; store.update { it.setStopPlan(saved.id, i, plan, now) } },
        )
    }
    if (noting) VersionNoteDialog(saved.version?.note.orEmpty(), onDismiss = { noting = false }) { note ->
        noting = false
        store.update { it.setVersionNote(saved.id, note, now) }
    }

    SectionLabel(stringResource(Res.string.sheet_title))
    saved.version?.let { v ->
        Text(
            stringResource(Res.string.sheet_version, v.number, dateText(v.updatedAt.takeIf { it > 0 } ?: saved.savedAt)),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (v.note.isNotBlank()) Text(v.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    TextButton(onClick = { noting = true }, modifier = Modifier.heightIn(min = Touch.Min)) {
        Icon(AppIcons.Edit, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(stringResource(Res.string.version_note_add))
    }
    Text(stringResource(Res.string.sheet_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val tags = remember(ride.stops) { stopTags(ride.stops) }
    Column {
        ride.stops.forEachIndexed { i, stop ->
            if (i != 0 && i != ride.stops.lastIndex && stop.plan == null && stop.kind != Stop.Kind.STOP) return@forEachIndexed
            SheetRow(i, tags, stop, table.rows[i]) { editing = i }
        }
    }
    val totals = stringResource(Res.string.sheet_totals, durationText(table.ridingSeconds), durationText(table.totalSeconds))
    Text(
        listOfNotNull(totals, table.finish?.let { stringResource(Res.string.sheet_finish, "~" + StopPlan.timeText(it, is24HourClock())) }).joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
    )
    // The warnings of the ride (#231) are one card above "Things to know": arriving after sunset
    // and cold or ice, for each day of a multi-day trip. The weather has its own card (#167) below,
    // loading as soon as the sheet opens, only where the phone can fetch a forecast and the rider
    // has not turned it off.
    val weather = fetchWeather.takeIf { store.data.settings.weatherForecast }
    val weatherPlan = if (weather != null) rememberWeatherPlan(saved, ride, table, now, store.data.privateZones) else null
    val fetchState = remember(saved.id) { WeatherFetchState() }
    val warnings = rememberSheetWarnings(store, saved, ride, table, weatherPlan, fetchState, fetchWeather != null, now, pace)
    var fixDay by remember(saved.id) { mutableStateOf<Int?>(null) }
    var alongDay by remember(saved.id) { mutableStateOf<Int?>(null) }
    var moved by remember(saved.id) { mutableStateOf<Pair<List<Int>, Int>?>(null) }
    var tookShorter by remember(saved.id) { mutableStateOf<Pair<SavedRide, Double>?>(null) }
    moved?.let { (indices, minutes) ->
        TimesMovedLine(-minutes) {
            store.update { it.shiftStopTimes(saved.id, indices, -minutes, store.time()) }
            moved = null
        }
    }
    tookShorter?.let { (before, km) ->
        ShorterTakenLine(km) {
            store.update { it.undoShorterVariant(before, store.time()) }
            tookShorter = null
            onStopsReplaced()
        }
    }
    SheetWarningsCard(
        warnings,
        WarnActions(
            onFix = { fixDay = it },
            onAlong = { alongDay = it },
            onSetStart = { editing = 0 },
            onRetry = {
                fetchState.failedKey = null
                fetchState.attempt++
            },
        ),
    )
    fixDay?.let { day ->
        FixSheet(warnings, day, onLeaveEarlier = { minutes, indices ->
            store.update { it.shiftStopTimes(saved.id, indices, minutes, store.time()) }
            moved = indices to minutes
            tookShorter = null
        }, onShorter = { offer ->
            val before = saved
            store.update { it.takeShorterVariant(saved.id, offer.variant.id, store.time()) }
            tookShorter = before to offer.newKm
            moved = null
            onStopsReplaced()
        }, onDismiss = { fixDay = null })
    }
    alongDay?.let { day ->
        RouteTimelineSheet(warnings, day, timelineSegments(warnings, day, saved, weatherPlan), onDismiss = { alongDay = null })
    }
    val labels = sheetLabels()
    val roadsLine = RideSheet.roadsLine(labels, saved.km, tollKm, unpavedKm)
    if (roadsLine != null) {
        var knowOpen by remember(saved.id) { mutableStateOf(false) }
        KnowCard(0, onKnow = { knowOpen = !knowOpen })
        Column(
            Modifier.then(if (knowOpen) Modifier else Modifier.layout { measurable, constraints ->
                measurable.measure(constraints)
                layout(0, 0) {}
            }),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(roadsLine, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (weather != null && weatherPlan != null) RideWeatherSection(store, saved, ride, weatherPlan, weather, fetchState, thresholdsOf(store).coldC.toDouble())
    if (table.roughSpeed && table.hasTimes) {
        Text(stringResource(Res.string.sheet_rough, Measures.speedText(Timetable.ROUGH_KMH, LocalUnits.current)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (shareText != null) {
        val name = title(saved)
        val zones = store.data.privateZones
        val day = saved.date?.let { rideDayText(it) }
        OutlinedButton(
            onClick = {
                shareText(
                    RideSheet.text(
                        ride, name, labels, saved.km, saved.seconds?.toDouble(), zones,
                        legs = saved.legSeconds, tollKm = tollKm, unpavedKm = unpavedKm, day = day,
                        elevation = elevation.takeIf { store.data.settings.elevationInText },
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) {
            Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.sheet_share))
        }
    }
}

@Composable
private fun SheetRow(index: Int, tags: List<StopTag>, stop: Stop, row: Timetable.Row, onClick: () -> Unit) {
    val plan = stop.plan
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val h24 = is24HourClock()
    // With large text (#118) the time goes above the stop: a column wide enough for "~10:30 AM"
    // would leave the name a few letters a line.
    val large = largeText()
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Min).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        val time = @Composable { modifier: Modifier ->
            Text(
                row.arrival?.let { (if (row.estimated) "~" else "") + StopPlan.timeText(it, h24) } ?: "--:--",
                style = MaterialTheme.typography.titleMedium,
                color = if (row.estimated) muted else MaterialTheme.colorScheme.primary,
                modifier = modifier,
            )
        }
        if (!large) time(Modifier.width(if (h24) 64.dp else 96.dp))
        Column(Modifier.weight(1f)) {
            if (large) time(Modifier)
            val head = listOfNotNull(plan?.purpose?.takeIf { tags[index].letter == null }?.let { purposeText(it) }, stopRole(index, tags)).joinToString(" · ")
            Text(head, style = MaterialTheme.typography.titleMedium)
            stop.name?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            val extra = listOfNotNull(
                plan?.pauseMinutes?.takeIf { it > 0 && index != tags.lastIndex }?.let { stringResource(Res.string.sheet_pause, it) },
                if (row.late) stringResource(Res.string.sheet_late) else null,
                plan?.note?.ifBlank { null },
            )
            if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = muted)
        }
        Icon(AppIcons.Edit, contentDescription = null, tint = muted, modifier = Modifier.padding(top = 4.dp).size(20.dp))
    }
}

@Composable
internal fun stopRole(index: Int, tags: List<StopTag>): String = when {
    index == 0 -> stringResource(Res.string.detail_stop_start)
    index == tags.lastIndex -> stringResource(Res.string.detail_stop_finish)
    else -> stopTagText(tags[index])
}

@Composable
fun purposeText(p: StopPlan.Purpose): String = stringResource(
    when (p) {
        StopPlan.Purpose.MEETING -> Res.string.purpose_meeting
        StopPlan.Purpose.FUEL -> Res.string.purpose_fuel
        StopPlan.Purpose.COFFEE -> Res.string.purpose_coffee
        StopPlan.Purpose.LUNCH -> Res.string.purpose_lunch
        StopPlan.Purpose.PHOTO -> Res.string.purpose_photo
    },
)

/** The translated words of the shared sheet. */
@Composable
private fun sheetLabels(): RideSheet.Labels {
    val purposes = StopPlan.Purpose.entries.associateWith { purposeText(it) }
    val pause = stringResource(Res.string.sheet_pause, 999)
    val totals = stringResource(Res.string.sheet_totals, "\u0001", "\u0002")
    val updated = stringResource(Res.string.sheet_updated_note, "\u0001")
    val stopN = stringResource(Res.string.detail_stop_n, 999)
    val toll = stringResource(Res.string.sheet_toll, "\u0001")
    val unpaved = stringResource(Res.string.sheet_unpaved, "\u0001", "\u0002")
    val avoiding = stringResource(Res.string.closure_avoiding, "\u0001")
    val distanceUnit = distanceUnit()
    val duration = durationFormatter()
    val units = LocalUnits.current
    val elevationLine = stringResource(Res.string.sheet_elevation, "\u0001", "\u0002")
    val language = androidx.compose.ui.text.intl.Locale.current.language
    val km = { k: Double -> formatKm(units.of(k)) }
    val h24 = is24HourClock()
    return RideSheet.Labels(
        title = { v -> v?.let { "v$it" }.orEmpty() },
        distance = { k -> km(k) + " " + distanceUnit },
        duration = { s -> duration((s / 60).toLong().toInt()) },
        totals = { r, t -> totals.replace("\u0001", r).replace("\u0002", t) },
        purpose = { purposes.getValue(it) },
        pause = { m -> pause.replace("999", m.toString()) },
        stop = { n -> stopN.replace("999", n.toString()) },
        privatePlace = stringResource(Res.string.sheet_private),
        start = stringResource(Res.string.detail_stop_start),
        finish = stringResource(Res.string.detail_stop_finish),
        approx = "~",
        late = "(" + stringResource(Res.string.sheet_late) + ")",
        updated = { n -> updated.replace("\u0001", n) },
        clock = { m -> StopPlan.timeText(m, h24) },
        toll = { d -> toll.replace("\u0001", d) },
        unpaved = { d, p -> unpaved.replace("\u0001", d).replace("\u0002", p) },
        avoiding = { road -> avoiding.replace("\u0001", road) },
        unnamedRoad = stringResource(Res.string.closure_unnamed),
        elevation = { e ->
            elevationLine
                .replace("\u0001", io.github.nanunic9379.rideplan.ride.Elevation.gainText(e.gainM, units == Units.MILES, language))
                .replace("\u0002", io.github.nanunic9379.rideplan.ride.Elevation.lengthText(e.maxM, units == Units.MILES, language))
        },
    )
}

/** What the group does at a stop (#10): purpose, time, pause and a short note. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StopPlanDialog(title: String, initial: StopPlan?, onDismiss: () -> Unit, onSave: (StopPlan?) -> Unit) {
    var purpose by remember { mutableStateOf(initial?.purpose) }
    var time by remember { mutableStateOf(initial?.time) }
    var picking by remember { mutableStateOf(false) }
    val h24 = is24HourClock()
    var pause by remember { mutableStateOf(initial?.pauseMinutes ?: 0) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Pin, contentDescription = null) },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val purposes = listOf(null) + StopPlan.Purpose.entries
                ChoiceGrid(
                    purposes.map { p -> p?.let { purposeText(it) } ?: stringResource(Res.string.plan_none) },
                    purposes.indexOf(purpose),
                    onSelect = { purpose = purposes[it] },
                    minCellHeight = Touch.Glove,
                )
                // A tap on a clock, not typing with gloves (#82).
                Text(stringResource(Res.string.plan_time), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f).heightIn(min = Touch.Glove), shape = Radius.Control) {
                        Text(time?.let { StopPlan.timeText(it, h24) } ?: stringResource(Res.string.plan_time_set))
                    }
                    if (time != null) {
                        TextButton(onClick = { time = null }, modifier = Modifier.heightIn(min = Touch.Glove)) {
                            Text(stringResource(Res.string.plan_time_clear))
                        }
                    }
                }
                Text(stringResource(Res.string.plan_pause), style = MaterialTheme.typography.labelLarge)
                ChoiceGrid(
                    StopPlan.PAUSES.map { m -> if (m == 0) "0" else "$m min" },
                    StopPlan.PAUSES.indexOf(pause),
                    onSelect = { pause = StopPlan.PAUSES[it] },
                    minCellHeight = Touch.Glove,
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(StopPlan.MAX_NOTE) },
                    label = { Text(stringResource(Res.string.plan_note)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (initial != null) {
                    TextButton(onClick = { onSave(null) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                        Text(stringResource(Res.string.plan_clear))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(StopPlan(purpose, time, pause, note).normalized()) },
                modifier = Modifier.heightIn(min = Touch.Min),
            ) { Text(stringResource(Res.string.plan_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
        },
    )
    if (picking) {
        StopTimePicker(time ?: DEFAULT_TIME, h24, onDismiss = { picking = false }) { time = it; picking = false }
    }
}

/** A meeting time when none is set yet: the usual Sunday start. */
private const val DEFAULT_TIME = 8 * 60 + 30

/** The clock to set a stop time (#82), 12 or 24 hours as the phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StopTimePicker(minutes: Int, h24: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = h24)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onPick(state.hour * 60 + state.minute) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
        },
    )
}

/** The leader's line about the current version (#11). */
@Composable
private fun VersionNoteDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Edit, contentDescription = null) },
        title = { Text(stringResource(Res.string.version_note_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(io.github.nanunic9379.rideplan.ride.RideVersion.MAX_NOTE) },
                placeholder = { Text(stringResource(Res.string.version_note_hint)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.plan_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
        },
    )
}

/** The snackbar text when [saved] was just replaced by a newer version at [now] (#11); null otherwise. */
suspend fun updateNotice(saved: SavedRide?, now: Long): String? {
    val update = saved?.update?.takeIf { it.at == now } ?: return null
    return listOfNotNull(getString(Res.string.update_snack, update.to), update.note.ifBlank { null }).joinToString(": ")
}
