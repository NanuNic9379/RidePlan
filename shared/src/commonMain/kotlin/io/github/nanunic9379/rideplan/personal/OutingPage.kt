package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.log.CurveSheet
import io.github.nanunic9379.rideplan.log.CurveStat
import io.github.nanunic9379.rideplan.log.LeanScale
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.LeanSummary
import io.github.nanunic9379.rideplan.log.OutingFacts
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.SideStats
import io.github.nanunic9379.rideplan.log.TrackLayout
import io.github.nanunic9379.rideplan.log.UrbanCorners
import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.profile.showRidingTrends
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.curve_compare_few
import io.github.nanunic9379.rideplan.resources.lean_after
import io.github.nanunic9379.rideplan.resources.lean_curves
import io.github.nanunic9379.rideplan.resources.lean_disclaimer
import io.github.nanunic9379.rideplan.resources.lean_distribution
import io.github.nanunic9379.rideplan.resources.lean_export_csv
import io.github.nanunic9379.rideplan.resources.outing_export_points_csv
import io.github.nanunic9379.rideplan.resources.lean_how_button
import io.github.nanunic9379.rideplan.resources.lean_left
import io.github.nanunic9379.rideplan.resources.lean_more_changes
import io.github.nanunic9379.rideplan.resources.lean_most
import io.github.nanunic9379.rideplan.resources.lean_no_curves
import io.github.nanunic9379.rideplan.resources.lean_no_data
import io.github.nanunic9379.rideplan.resources.lean_no_sensors
import io.github.nanunic9379.rideplan.resources.lean_not_mounted
import io.github.nanunic9379.rideplan.resources.lean_partial
import io.github.nanunic9379.rideplan.resources.lean_off_hint
import io.github.nanunic9379.rideplan.resources.lean_right
import io.github.nanunic9379.rideplan.resources.lean_side_mean
import io.github.nanunic9379.rideplan.resources.lean_title
import io.github.nanunic9379.rideplan.resources.lean_too_short
import io.github.nanunic9379.rideplan.resources.lean_truncated
import io.github.nanunic9379.rideplan.resources.trends_open
import io.github.nanunic9379.rideplan.resources.trends_open_text
import io.github.nanunic9379.rideplan.resources.outing_about
import io.github.nanunic9379.rideplan.resources.outing_average
import io.github.nanunic9379.rideplan.resources.outing_climb
import io.github.nanunic9379.rideplan.resources.outing_curve_number
import io.github.nanunic9379.rideplan.resources.outing_delete_track
import io.github.nanunic9379.rideplan.resources.outing_distance
import io.github.nanunic9379.rideplan.resources.outing_export_gpx
import io.github.nanunic9379.rideplan.resources.outing_max
import io.github.nanunic9379.rideplan.resources.outing_moving
import io.github.nanunic9379.rideplan.resources.outing_open_ride
import io.github.nanunic9379.rideplan.resources.outing_unlink
import io.github.nanunic9379.rideplan.resources.outing_unlinked
import io.github.nanunic9379.rideplan.resources.outing_planned_only
import io.github.nanunic9379.rideplan.resources.outing_reached
import io.github.nanunic9379.rideplan.resources.outing_reached_value
import io.github.nanunic9379.rideplan.resources.outing_stops
import io.github.nanunic9379.rideplan.resources.outing_total
import io.github.nanunic9379.rideplan.resources.outing_track_deleted
import io.github.nanunic9379.rideplan.resources.outing_track_size
import io.github.nanunic9379.rideplan.resources.report_outing_button
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.StatsSection
import io.github.nanunic9379.rideplan.profile.Period
import io.github.nanunic9379.rideplan.ride.GpxExport
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.RevealOf
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.resources.outing_replay_title
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.ui.scaledByText
import io.github.nanunic9379.rideplan.ui.largeText
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.IconButton
import io.github.nanunic9379.rideplan.log.OutingCompare
import io.github.nanunic9379.rideplan.profile.MenuItem
import io.github.nanunic9379.rideplan.profile.TonalAction
import io.github.nanunic9379.rideplan.ride.OutingSection
import io.github.nanunic9379.rideplan.resources.menu_more
import io.github.nanunic9379.rideplan.resources.outing_all_figures
import io.github.nanunic9379.rideplan.resources.lean_max_short
import io.github.nanunic9379.rideplan.resources.curve_count_town
import io.github.nanunic9379.rideplan.resources.curve_count_town_text
import io.github.nanunic9379.rideplan.resources.curve_in_town
import io.github.nanunic9379.rideplan.resources.lean_all_curves
import io.github.nanunic9379.rideplan.resources.compare_page_title
import io.github.nanunic9379.rideplan.resources.compare_title
import io.github.nanunic9379.rideplan.resources.quality_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * One outing of the log (#299, #519): the road really ridden over the planned one and three
 * figures. Everything else (all the figures, curves and lean, the comparison, the recording
 * quality) is one tap away, and the files are in the menu. Everything here stays on the phone.
 */
@Composable
fun OutingPage(
    store: ProfileStore,
    rides: RideScreenState,
    actions: ImportActions?,
    rideId: String,
    day: Long,
    focusRequest: Int?,
    undoSnackbar: (String, () -> Unit) -> Unit,
    report: RideReportActions? = null,
) {
    val saved = store.data.rides.firstOrNull { it.id == rideId && day in it.ridden }
    if (saved == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val track = store.data.track(rideId, day)
    val points = remember(track) { track?.decoded().orEmpty() }
    val deletedMessage = stringResource(Res.string.outing_track_deleted)
    val unlinkedMessage = stringResource(Res.string.outing_unlinked)
    val rideTitle = title(saved)
    val leanAt = remember(track) { track?.lean?.leanPoints(points) }
    val lean = track?.lean
    var menu by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    val share = actions?.shareFiles
    SubPage(rideTitle, onBack = { rides.back() }, actions = {
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(Touch.Min)) {
                Icon(AppIcons.More, contentDescription = stringResource(Res.string.menu_more))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (track != null && share != null) {
                    MenuItem(AppIcons.Share, stringResource(Res.string.outing_export_gpx)) {
                        menu = false
                        val name = "$rideTitle ${isoDate(day)}"
                        OutingFacts.exportRide(name, points, store.data.privateZones)?.let { ride ->
                            share(listOf(GpxExport.fileName(ride, name) to GpxExport.write(ride, name)))
                        }
                    }
                    // Per point (#296 E7): seconds from the start, speed, lean, distance; no positions or clock times.
                    if (points.isNotEmpty()) {
                        MenuItem(AppIcons.Document, stringResource(Res.string.outing_export_points_csv)) {
                            menu = false
                            share(listOf(fileSafe("$rideTitle ${isoDate(day)} points.csv") to OutingFacts.pointsCsv(points, leanAt)))
                        }
                    }
                    if (lean != null && lean.status == LeanStatus.OK && lean.curves.isNotEmpty()) {
                        MenuItem(AppIcons.Document, stringResource(Res.string.lean_export_csv)) {
                            menu = false
                            share(listOf(fileSafe("$rideTitle ${isoDate(day)} curves.csv") to OutingFacts.curvesCsv(lean)))
                        }
                    }
                }
                MenuItem(AppIcons.Route, stringResource(Res.string.outing_open_ride)) { menu = false; rides.open(Dest.RideDetail(rideId)) }
                // Recognised by its road as another time done of this ride (#577): a wrong match goes back to a ride of its own.
                if (day in saved.riddenAuto) {
                    MenuItem(AppIcons.Route, stringResource(Res.string.outing_unlink)) {
                        menu = false
                        val before = store.data
                        store.update { d -> d.unlinkOuting(rideId, day)?.first ?: d }
                        undoSnackbar(unlinkedMessage) { store.update { it.copy(rides = before.rides, tracks = before.tracks) } }
                    }
                }
                if (track != null) {
                    MenuItem(AppIcons.Delete, stringResource(Res.string.outing_delete_track)) {
                        menu = false
                        store.update { it.deleteTrack(rideId, day) }
                        undoSnackbar(deletedMessage) { store.update { it.attachTrack(rideId, day, track) } }
                    }
                }
            }
        }
    }) {
        if (reporting && report != null && track != null) OutingReportDialog(store, report, rideId, day, track) { reporting = false }
        Text(
            listOfNotNull(
                dateText(day),
                saved.bikeName(day, store.data.bikes),
                saved.surface(day)?.let { stringResource(surfaceText(it)) },
                saved.riddenNotes[day],
            ).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // In the order they were ridden: "Curve 12" is the twelfth.
        val curves = remember(lean) { TrackLayout.numbered(lean?.curves.orEmpty()) }
        val number: (CurveStat) -> Int = { c -> curves.indexOf(c) + 1 }
        val sketch = remember { SketchState() }
        val replay = rememberReplayState(points, leanAt)
        // Saved, so they are still there when a curve sheet (#296 C1) closes.
        var showPlanned by rememberSaveable { mutableStateOf(true) }
        var replaying by rememberSaveable(track?.startedAt) { mutableStateOf(false) }
        var selected by rememberSaveable(track?.startedAt) { mutableStateOf<Int?>(null) }
        var focusNumber by rememberSaveable(track?.startedAt) { mutableStateOf<Int?>(null) }
        val focus = focusNumber?.let { curves.getOrNull(it - 1) }
        val focusRange = remember(focus, points) { focus?.let { TrackLayout.curveRange(points, it) } }
        val sketchView = remember { BringIntoViewRequester() }
        val scope = rememberCoroutineScope()
        val openCurve: (CurveStat) -> Unit = { c -> rides.open(Dest.Curve(rideId, day, number(c))) }
        // "Show on the road" from a curve sheet: once, then the request is cleared.
        LaunchedEffect(focusRequest) {
            val n = focusRequest ?: return@LaunchedEffect
            if (points.size >= 2 && curves.getOrNull(n - 1) != null) {
                focusNumber = n
                sketch.frameAgain()
                scope.launch { sketchView.bringIntoView() }
            }
            rides.stack = rides.stack.map { if (it is Dest.Outing && it.rideId == rideId && it.day == day) it.copy(focus = null) else it }
        }
        TrackSketch(
            planned = saved.shape,
            real = points.map { it.point },
            lean = leanAt,
            showPlanned = showPlanned || points.size < 2,
            state = sketch,
            selected = selected,
            focus = focusRange,
            marker = focus?.takeIf { it.hasPlace }?.let { number(it) to LatLon(it.lat, it.lon) },
            onSelect = { selected = it },
            onWhole = { focusNumber = null },
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).bringIntoViewRequester(sketchView),
            replay = replay.takeIf { it.available && replaying },
        )
        if (track == null) {
            NoteCard(
                AppIcons.Info,
                stringResource(Res.string.outing_planned_only),
                container = MaterialTheme.colorScheme.surfaceContainerHigh,
                content = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            SketchLegend(
                byLean = leanAt != null,
                gaps = leanAt?.any { it == null } == true,
                hasPlanned = saved.shape.size >= 2 && points.size >= 2,
                showPlanned = showPlanned,
                onPlanned = { showPlanned = !showPlanned },
            )
            RevealOf(replay.takeIf { replaying && it.available }) { ReplayPanel(it) }
            // The point and the curve shown on the road open and close in place (#463).
            RevealOf(selected?.let { i -> points.getOrNull(i)?.let { i to it } }) { (i, p) ->
                val inCurve = TrackLayout.curveAt(p.t, curves)
                PointCard(
                    point = p,
                    lean = leanAt?.getOrNull(i),
                    curve = inCurve?.plus(1),
                    onOpenCurve = { inCurve?.let { openCurve(curves[it]) } },
                    onClose = { selected = null },
                )
            }
            RevealOf(focus) { c -> RowGroup { CurveRow(c, number(c)) { openCurve(c) } } }
            OutingTiles(track)
            if (lean == null && !store.data.settings.leanStats) {
                Text(stringResource(Res.string.lean_off_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutingLinks(store, rides, report, rideId, day, track, points, replay.available, replaying) {
                replaying = !replaying
                if (!replaying) replay.pause()
            }
            // The PDF report (#344): only with the curves kept, made on the phone. A button, not a menu entry: riders looked for it here.
            if (report != null && track.hasReport()) {
                TonalAction(AppIcons.Document, stringResource(Res.string.report_outing_button), { reporting = true }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** Distance, time moving and average: the three figures a rider looks for first. */
@Composable
private fun OutingTiles(track: OutingTrack) {
    val s = track.summary
    val units = LocalUnits.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val cell = Modifier.weight(1f).fillMaxHeight()
        StatTile(distanceNumber(s.km), stringResource(Res.string.outing_distance), cell, unit = distanceUnit())
        StatTile(durationText(s.movingS.toDouble()), stringResource(Res.string.outing_moving), cell)
        StatTile("${Measures.speed(s.averageKmh, units)}", stringResource(Res.string.outing_average), cell, unit = if (units == Units.MILES) "mph" else "km/h")
    }
}

/** The rest of the outing, one row each, so the page stays short. */
@Composable
private fun OutingLinks(
    store: ProfileStore,
    rides: RideScreenState,
    report: RideReportActions?,
    rideId: String,
    day: Long,
    track: OutingTrack,
    points: List<TrackPoint>,
    canReplay: Boolean,
    replaying: Boolean,
    onReplay: () -> Unit,
) {
    val lean = track.lean
    val candidates = remember(store.data.tracks, rideId, day) { OutingCompare.candidates(store.data.tracks, rideId, day) }
    var hasReports by remember(rideId) { mutableStateOf(false) }
    LaunchedEffect(report, rideId) {
        val actions = report ?: return@LaunchedEffect
        hasReports = withContext(Dispatchers.Default) { runCatching { actions.reportsForRide(rideId) }.getOrDefault(emptyList()) }.isNotEmpty()
    }
    val open: (OutingSection) -> Unit = { rides.open(Dest.OutingDetail(rideId, day, it)) }
    RowGroup {
        NavRow(AppIcons.Document, stringResource(Res.string.outing_all_figures), onClick = { open(OutingSection.FIGURES) })
        if (lean != null) {
            GroupDivider()
            val max = lean.curves.maxOfOrNull { it.absLean }?.takeIf { lean.status == LeanStatus.OK }
            NavRow(
                AppIcons.Moto,
                stringResource(Res.string.lean_title),
                trailing = max?.let { stringResource(Res.string.lean_max_short, it) },
                onClick = { open(OutingSection.LEAN) },
            )
        }
        if (canReplay) {
            GroupDivider()
            NavRow(if (replaying) AppIcons.Pause else AppIcons.Play, stringResource(Res.string.outing_replay_title), onClick = onReplay)
        }
        if ((points.size >= 2 && candidates.isNotEmpty()) || hasReports) {
            GroupDivider()
            NavRow(AppIcons.Loop, stringResource(Res.string.compare_title), onClick = { open(OutingSection.COMPARE) })
        }
        // How far the figures can be trusted (#296 A4): outings recorded before it have none.
        track.quality?.let { q ->
            GroupDivider()
            NavRow(
                AppIcons.Info,
                stringResource(Res.string.quality_title),
                trailing = q.gpsLevel(track.summary.totalS)?.let { stringResource(it.label()) },
                onClick = { open(OutingSection.QUALITY) },
            )
        }
    }
}

/**
 * A part of an outing on its own page (#519): all the figures, curves and lean, every curve, the
 * comparison or the recording quality. Nothing here is new: it moved behind a row of the outing.
 */
@Composable
fun OutingDetailPage(
    store: ProfileStore,
    rides: RideScreenState,
    rideId: String,
    day: Long,
    section: OutingSection,
    report: RideReportActions? = null,
) {
    val saved = store.data.rides.firstOrNull { it.id == rideId && day in it.ridden }
    val track = store.data.track(rideId, day)
    if (saved == null || track == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val points = remember(track) { track.decoded() }
    val lean = track.lean
    val curves = remember(lean) { TrackLayout.numbered(lean?.curves.orEmpty()) }
    val number: (CurveStat) -> Int = { c -> curves.indexOf(c) + 1 }
    val openCurve: (CurveStat) -> Unit = { c -> rides.open(Dest.Curve(rideId, day, number(c))) }
    var explain by remember { mutableStateOf<Explain?>(null) }
    explain?.let { ExplainDialog(it) { explain = null } }
    val title = stringResource(
        when (section) {
            OutingSection.FIGURES -> Res.string.outing_all_figures
            OutingSection.LEAN -> Res.string.lean_title
            OutingSection.CURVES -> Res.string.lean_all_curves
            OutingSection.COMPARE -> Res.string.compare_page_title
            OutingSection.QUALITY -> Res.string.quality_title
        },
    )
    SubPage(title, onBack = { rides.back() }, actions = {
        if (section == OutingSection.LEAN && lean?.status == LeanStatus.OK) InfoButton(stringResource(Res.string.lean_how_button)) { explain = Explain.HOW }
    }) {
        when (section) {
            OutingSection.FIGURES -> {
                Figures(saved, track, points)
                // Editable later (#296 D1): the rider may not have answered at the end of the ride.
                RoadSurfacePicker(saved.surface(day)) { s -> store.update { it.setOutingSurface(rideId, day, s) } }
                OutingTyres(store.data.bikes, saved.bikeName(day, store.data.bikes), day)
                // Track mode (#476): the laps, only while the rider keeps track mode on.
                track.circuit?.takeIf { store.data.settings.trackMode }?.let { io.github.nanunic9379.rideplan.track.LapsSection(it) }
                Text(
                    stringResource(Res.string.outing_track_size, points.size, maxOf(1, (track.points.length + 999) / 1000)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutingSection.LEAN -> if (lean != null) LeanSection(
                lean, number, openCurve,
                all = { rides.open(Dest.OutingDetail(rideId, day, OutingSection.CURVES)) },
                countTown = store.data.settings.countTownCorners,
                // The trends over many outings (#296), unless the rider turned them off.
                trends = { rides.open(Dest.StatsDetail(StatsSection.HOW_YOU_RIDE_LEAN, Period.ALL)) }.takeIf { store.data.settings.showRidingTrends },
            )
            OutingSection.CURVES -> AllCurves(curves, openCurve, store.data.settings.countTownCorners) { v ->
                store.update { it.copy(settings = it.settings.copy(countTownCorners = v)) }
            }
            OutingSection.COMPARE -> {
                // Another outing of the same ride next to this one (#296 E3).
                Text(stringResource(Res.string.compare_title), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutingCompareSection(store, rideId, day, track, points)
                report?.let { RideReportCompareSection(it, rideId) }
            }
            OutingSection.QUALITY -> track.quality?.let { QualitySection(it, track.summary.totalS, lean?.status) }
        }
    }
}

/** A file name without the characters some systems refuse. */
private fun fileSafe(name: String) = name.replace(Regex("""[\\/:*?"<>|]"""), " ")

private fun isoDate(millis: Long): String {
    val (d, m, y) = io.github.nanunic9379.rideplan.profile.civilDate(millis)
    return "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Figures(saved: SavedRide, track: OutingTrack, points: List<TrackPoint>) {
    val s = track.summary
    val units = LocalUnits.current
    val reached = remember(saved.id, track) { OutingFacts.stopsReached(saved.stops.map { LatLon(it.lat, it.lon) }, points) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        // One figure a row with large text (#118): two side by side would cut "1 h 23 min" short.
        maxItemsInEachRow = if (largeText()) 1 else 2,
    ) {
        val cell = Modifier.weight(1f)
        Fact(stringResource(Res.string.outing_distance), distanceText(s.km), cell)
        Fact(stringResource(Res.string.outing_moving), durationText(s.movingS.toDouble()), cell)
        Fact(stringResource(Res.string.outing_total), durationText(s.totalS.toDouble()), cell)
        Fact(stringResource(Res.string.outing_average), Measures.speedText(s.averageKmh, units), cell)
        Fact(stringResource(Res.string.outing_max), Measures.speedText(s.maxKmh, units), cell)
        s.climbM?.let { m ->
            val text = if (units == Units.MILES) "${(m / 0.3048).roundToInt()} ft" else "$m m"
            Fact(stringResource(Res.string.outing_climb), stringResource(Res.string.outing_about, text), cell)
        }
        Fact(stringResource(Res.string.outing_stops), "${s.stops}", cell)
        reached?.let { (n, of) -> Fact(stringResource(Res.string.outing_reached), stringResource(Res.string.outing_reached_value, n, of), cell) }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Curves and lean (#296): only after the ride, plainly, with what the numbers are worth. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeanSection(
    lean: LeanSummary,
    number: (CurveStat) -> Int,
    openCurve: (CurveStat) -> Unit,
    all: () -> Unit,
    countTown: Boolean = true,
    trends: (() -> Unit)? = null,
) {
    when (lean.status) {
        LeanStatus.NOT_MOUNTED -> { Muted(stringResource(Res.string.lean_not_mounted)); return }
        LeanStatus.TOO_SHORT -> { Muted(stringResource(Res.string.lean_too_short)); return }
        LeanStatus.NO_SENSORS -> { Muted(stringResource(Res.string.lean_no_sensors)); return }
        LeanStatus.NO_DATA -> { Muted(stringResource(Res.string.lean_no_data)); return }
        LeanStatus.OK -> Unit
    }
    NoteCard(
        AppIcons.Info,
        stringResource(Res.string.lean_disclaimer),
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = MaterialTheme.colorScheme.onSurface,
    )
    // The phone moved during part of the ride: say that the figures cover only the steady stretches (#399).
    if (lean.isPartial) Muted(stringResource(Res.string.lean_partial, distanceText(lean.steadyKm!!), distanceText(lean.rideKm!!)))
    // The sensors keep at most 6 hours: say so rather than let the rest look like a straight road.
    lean.leanUntilS?.let { Muted(stringResource(Res.string.lean_truncated, durationText(it.toDouble()))) }
    if (lean.curves.isEmpty()) {
        Muted(stringResource(Res.string.lean_no_curves))
        return
    }
    val left = remember(lean) { CurveSheet.side(lean.left) }
    val right = remember(lean) { CurveSheet.side(lean.right) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SideCard(stringResource(Res.string.lean_left), left, Modifier.weight(1f))
        SideCard(stringResource(Res.string.lean_right), right, Modifier.weight(1f))
    }
    // With a handful of curves on a side, a difference between the sides means little (#296 C3).
    if (!left.enough || !right.enough) Muted(stringResource(Res.string.curve_compare_few, CurveSheet.MIN_SIDE_CURVES))
    if (lean.bucketsS.sum() > 0) {
        RowGroup {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.lean_distribution), style = MaterialTheme.typography.titleSmall)
                Distribution(lean.bucketsS)
            }
        }
    }
    SectionLabel(stringResource(Res.string.lean_most))
    RowGroup {
        UrbanCorners.counted(lean.curves, countTown).sortedByDescending { it.absLean }.take(3).forEach { c ->
            CurveRow(c, number(c)) { openCurve(c) }
            GroupDivider()
        }
        NavRow(AppIcons.Route, stringResource(Res.string.lean_all_curves), trailing = "${UrbanCorners.counted(lean.curves, countTown).size}", onClick = all)
    }
    if (trends != null) {
        RowGroup { NavRow(AppIcons.Chart, stringResource(Res.string.trends_open), stringResource(Res.string.trends_open_text), onClick = trends) }
    }
}

/** Every curve in the order it was ridden, then those where the lean changed more often. */
@Composable
private fun AllCurves(curves: List<CurveStat>, openCurve: (CurveStat) -> Unit, countTown: Boolean, onCountTown: (Boolean) -> Unit) {
    if (curves.isEmpty()) {
        Muted(stringResource(Res.string.lean_no_curves))
        return
    }
    // A count, not a judgement: curves where the lean came off and went in again at least twice.
    // Corners in town (#508) are tagged where the route knew the limit; the switch counts them or not.
    if (curves.any { it.limitKmh != null }) {
        SettingGroup {
            SettingRow(
                stringResource(Res.string.curve_count_town),
                checked = countTown,
                onChecked = onCountTown,
                explanation = stringResource(Res.string.curve_count_town_text),
            )
        }
    }
    val changing = curves.withIndex().filter { (countTown || !it.value.urban) && it.value.corrections >= 2 }.sortedByDescending { it.value.corrections }.take(3)
    if (changing.isNotEmpty()) {
        SectionLabel(stringResource(Res.string.lean_more_changes))
        RowGroup {
            changing.forEachIndexed { i, (n, c) ->
                if (i > 0) GroupDivider()
                CurveRow(c, n + 1) { openCurve(c) }
            }
        }
        SectionLabel(stringResource(Res.string.lean_all_curves))
    }
    RowGroup {
        curves.forEachIndexed { i, c ->
            if (i > 0) GroupDivider()
            CurveRow(c, i + 1) { openCurve(c) }
        }
    }
}

@Composable
private fun Muted(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SideCard(label: String, side: SideStats, modifier: Modifier) {
    Column(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(side.maxLean?.let { "$it°" } ?: "–", style = MaterialTheme.typography.headlineSmall)
        // The count always next to the average (#296 C3): an average of two curves is not one of twenty.
        val count = pluralStringResource(Res.plurals.lean_curves, side.count, side.count)
        Text(
            side.meanLean?.let { stringResource(Res.string.lean_side_mean, it) + " · " + count } ?: count,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun Distribution(buckets: List<Int>) {
    val total = buckets.sum().coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // The same bands, labels and colours as the track and its legend (#296 B1).
        buckets.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // The label and percentage columns grow with large text (#118), so they never wrap.
                Text(LeanScale.label(i), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(56.dp.scaledByText()))
                Box(Modifier.weight(1f).height(12.dp)) {
                    val f = s.toFloat() / total
                    if (f > 0) Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(bandColor(i), RoundedCornerShape(3.dp)))
                }
                Text("${(s * 100f / total).roundToInt()}%", style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.width(40.dp.scaledByText()))
            }
        }
    }
}

@Composable
private fun CurveRow(c: CurveStat, number: Int, onClick: () -> Unit) {
    val units = LocalUnits.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(24.dp).background(bandColor(LeanScale.band(c.absLean)), RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f)) {
            Text(
                "${stringResource(if (c.right) Res.string.lean_right else Res.string.lean_left)} · ${c.absLean}°" +
                    if (c.urban) " · " + stringResource(Res.string.curve_in_town) else "",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                stringResource(Res.string.outing_curve_number, number) + " · " + listOf(c.entryKmh, c.apexKmh, c.exitKmh).joinToString(" → ") { Measures.speed(it.toDouble(), units).toString() } +
                    " " + (if (units == Units.MILES) "mph" else "km/h") + " · " + stringResource(Res.string.lean_after, durationText(c.t.toDouble())),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** A label and its value; [info] adds the (i) that explains how it is calculated (#296 A3). */
@Composable
internal fun Detail(label: String, value: String, info: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        // The (i) sits right after the label, so the values stay in one right-aligned column.
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f, fill = false))
            if (info != null) InfoButton(label, info)
        }
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
    }
}
