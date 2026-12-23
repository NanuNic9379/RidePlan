package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.log.HeadlineFacts
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.OutingCompare
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.ReportWords
import io.github.nanunic9379.rideplan.log.RideReport
import io.github.nanunic9379.rideplan.log.RideReportDoc
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RideReportMode
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.compare_average
import io.github.nanunic9379.rideplan.resources.compare_curves
import io.github.nanunic9379.rideplan.resources.compare_duration
import io.github.nanunic9379.rideplan.resources.compare_max_lean
import io.github.nanunic9379.rideplan.resources.curve_decel_none
import io.github.nanunic9379.rideplan.resources.curve_duration
import io.github.nanunic9379.rideplan.resources.curve_entry
import io.github.nanunic9379.rideplan.resources.curve_exit
import io.github.nanunic9379.rideplan.resources.curve_max_lean
import io.github.nanunic9379.rideplan.resources.curve_origin_calculated
import io.github.nanunic9379.rideplan.resources.curve_origin_estimated
import io.github.nanunic9379.rideplan.resources.curve_origin_measured
import io.github.nanunic9379.rideplan.resources.curve_origins
import io.github.nanunic9379.rideplan.resources.curve_seconds
import io.github.nanunic9379.rideplan.resources.curve_slowest
import io.github.nanunic9379.rideplan.resources.lean_after
import io.github.nanunic9379.rideplan.resources.lean_before
import io.github.nanunic9379.rideplan.resources.lean_brake
import io.github.nanunic9379.rideplan.resources.lean_brake_value
import io.github.nanunic9379.rideplan.resources.lean_chart_lean
import io.github.nanunic9379.rideplan.resources.lean_chart_speed
import io.github.nanunic9379.rideplan.resources.lean_corrections
import io.github.nanunic9379.rideplan.resources.lean_disclaimer
import io.github.nanunic9379.rideplan.resources.lean_distribution
import io.github.nanunic9379.rideplan.resources.lean_inside
import io.github.nanunic9379.rideplan.resources.lean_left
import io.github.nanunic9379.rideplan.resources.lean_mean
import io.github.nanunic9379.rideplan.resources.lean_no
import io.github.nanunic9379.rideplan.resources.lean_no_curves
import io.github.nanunic9379.rideplan.resources.lean_right
import io.github.nanunic9379.rideplan.resources.lean_trail
import io.github.nanunic9379.rideplan.resources.lean_yes
import io.github.nanunic9379.rideplan.resources.outing_average
import io.github.nanunic9379.rideplan.resources.outing_curve_number
import io.github.nanunic9379.rideplan.resources.outing_distance
import io.github.nanunic9379.rideplan.resources.outing_max
import io.github.nanunic9379.rideplan.resources.outing_moving
import io.github.nanunic9379.rideplan.resources.outing_total
import io.github.nanunic9379.rideplan.resources.report_close
import io.github.nanunic9379.rideplan.resources.report_create
import io.github.nanunic9379.rideplan.resources.report_existing_open
import io.github.nanunic9379.rideplan.resources.report_existing_regenerate
import io.github.nanunic9379.rideplan.resources.report_existing_text
import io.github.nanunic9379.rideplan.resources.report_existing_title
import io.github.nanunic9379.rideplan.resources.report_failed
import io.github.nanunic9379.rideplan.resources.report_folder
import io.github.nanunic9379.rideplan.resources.report_folder_none
import io.github.nanunic9379.rideplan.resources.report_keep_summary
import io.github.nanunic9379.rideplan.resources.report_keep_text
import io.github.nanunic9379.rideplan.resources.report_keep_toggle
import io.github.nanunic9379.rideplan.resources.report_making
import io.github.nanunic9379.rideplan.resources.report_mode_always
import io.github.nanunic9379.rideplan.resources.report_mode_ask
import io.github.nanunic9379.rideplan.resources.report_mode_never
import io.github.nanunic9379.rideplan.resources.report_no
import io.github.nanunic9379.rideplan.resources.report_options
import io.github.nanunic9379.rideplan.resources.report_pdf_chart_decel
import io.github.nanunic9379.rideplan.resources.report_pdf_curve_coordinates
import io.github.nanunic9379.rideplan.resources.report_pdf_curve_coordinates_none
import io.github.nanunic9379.rideplan.resources.report_pdf_curves
import io.github.nanunic9379.rideplan.resources.report_pdf_decel_value
import io.github.nanunic9379.rideplan.resources.report_pdf_end
import io.github.nanunic9379.rideplan.resources.report_pdf_footer
import io.github.nanunic9379.rideplan.resources.report_pdf_legend_decel
import io.github.nanunic9379.rideplan.resources.report_pdf_legend_estimates
import io.github.nanunic9379.rideplan.resources.report_pdf_legend_lean
import io.github.nanunic9379.rideplan.resources.report_pdf_legend_missing
import io.github.nanunic9379.rideplan.resources.report_pdf_legend_speed
import io.github.nanunic9379.rideplan.resources.report_pdf_legend_time
import io.github.nanunic9379.rideplan.resources.report_pdf_legend_title
import io.github.nanunic9379.rideplan.resources.report_pdf_no_lean
import io.github.nanunic9379.rideplan.resources.report_pdf_page
import io.github.nanunic9379.rideplan.resources.report_pdf_planned
import io.github.nanunic9379.rideplan.resources.report_pdf_side_value
import io.github.nanunic9379.rideplan.resources.report_pdf_start
import io.github.nanunic9379.rideplan.resources.report_pdf_summary
import io.github.nanunic9379.rideplan.resources.report_pdf_track
import io.github.nanunic9379.rideplan.resources.report_preview
import io.github.nanunic9379.rideplan.resources.report_question_detail
import io.github.nanunic9379.rideplan.resources.report_question_text
import io.github.nanunic9379.rideplan.resources.report_question_title
import io.github.nanunic9379.rideplan.resources.report_ready_text
import io.github.nanunic9379.rideplan.resources.report_ready_title
import io.github.nanunic9379.rideplan.resources.report_ready_cloud
import io.github.nanunic9379.rideplan.resources.report_folder_error_title
import io.github.nanunic9379.rideplan.resources.report_folder_error_text
import io.github.nanunic9379.rideplan.resources.report_folder_error_hint
import io.github.nanunic9379.rideplan.resources.report_folder_error_later
import io.github.nanunic9379.rideplan.resources.report_folder_error_choose
import io.github.nanunic9379.rideplan.resources.report_save_what
import io.github.nanunic9379.rideplan.resources.report_save_pdf
import io.github.nanunic9379.rideplan.resources.report_save_pdf_note
import io.github.nanunic9379.rideplan.resources.report_save_gpx
import io.github.nanunic9379.rideplan.resources.report_save_gpx_note
import io.github.nanunic9379.rideplan.resources.report_save_zip
import io.github.nanunic9379.rideplan.resources.report_save_zip_note
import io.github.nanunic9379.rideplan.resources.report_cloud_title
import io.github.nanunic9379.rideplan.resources.report_cloud_share
import io.github.nanunic9379.rideplan.resources.report_cloud_sync
import io.github.nanunic9379.rideplan.resources.report_save
import io.github.nanunic9379.rideplan.resources.report_settings_note
import io.github.nanunic9379.rideplan.resources.report_settings_title
import io.github.nanunic9379.rideplan.resources.report_share
import io.github.nanunic9379.rideplan.resources.ride_duration
import io.github.nanunic9379.rideplan.resources.ride_duration_min
import io.github.nanunic9379.rideplan.resources.surface_value
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Reveal
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** A ride just marked as done whose report is still to be decided (#344). */
data class PendingReport(val rideId: String, val day: Long, val track: OutingTrack)

/** The words of the PDF, from the string resources, in the app language. */
@Composable
fun reportWords(): ReportWords {
    val sideValue = stringResource(Res.string.report_pdf_side_value, 9001, 9002, 9003)
    val curve = stringResource(Res.string.outing_curve_number, 9001)
    val after = stringResource(Res.string.lean_after, "\u0001")
    val brakeValue = stringResource(Res.string.lean_brake_value, "\u0001", "\u0002")
    val before = stringResource(Res.string.lean_before, "\u0001")
    val inside = stringResource(Res.string.lean_inside, "\u0001")
    val none = stringResource(Res.string.curve_decel_none, "\u0001")
    val seconds = stringResource(Res.string.curve_seconds, "\u0001")
    val hours = stringResource(Res.string.ride_duration, "\u0001", "\u0002")
    val minutes = stringResource(Res.string.ride_duration_min, "\u0001")
    val page = stringResource(Res.string.report_pdf_page, 9001, 9002)
    val decel = stringResource(Res.string.report_pdf_decel_value, "\u0001")
    val legendSpeed = stringResource(Res.string.report_pdf_legend_speed, "\u0001")
    // Templates filled later: the report is built off the main thread, outside composition.
    fun String.fill(vararg v: String) = v.foldIndexed(this) { i, s, x -> s.replace("${'\u0001' + i}", x) }
    return ReportWords(
        title = stringResource(Res.string.report_question_title),
        summary = stringResource(Res.string.report_pdf_summary),
        distance = stringResource(Res.string.outing_distance),
        moving = stringResource(Res.string.outing_moving),
        total = stringResource(Res.string.outing_total),
        average = stringResource(Res.string.outing_average),
        top = stringResource(Res.string.outing_max),
        curves = stringResource(Res.string.report_pdf_curves),
        left = stringResource(Res.string.lean_left),
        right = stringResource(Res.string.lean_right),
        sideValue = { a, b, c -> sideValue.replace("9001", "$a").replace("9002", "$b").replace("9003", "$c") },
        sideNone = "–",
        distribution = stringResource(Res.string.lean_distribution),
        disclaimer = stringResource(Res.string.lean_disclaimer),
        origins = stringResource(Res.string.curve_origins),
        track = stringResource(Res.string.report_pdf_track),
        start = stringResource(Res.string.report_pdf_start),
        end = stringResource(Res.string.report_pdf_end),
        planned = stringResource(Res.string.report_pdf_planned),
        noLean = stringResource(Res.string.report_pdf_no_lean),
        curvesTitle = stringResource(Res.string.report_pdf_curves),
        noCurves = stringResource(Res.string.lean_no_curves),
        curve = { n -> curve.replace("9001", "$n") },
        after = { after.fill(it) },
        estimated = stringResource(Res.string.curve_origin_estimated),
        measured = stringResource(Res.string.curve_origin_measured),
        calculated = stringResource(Res.string.curve_origin_calculated),
        maxLean = stringResource(Res.string.curve_max_lean),
        meanLean = stringResource(Res.string.lean_mean),
        corrections = stringResource(Res.string.lean_corrections),
        duration = stringResource(Res.string.curve_duration),
        entry = stringResource(Res.string.curve_entry),
        slowest = stringResource(Res.string.curve_slowest),
        exit = stringResource(Res.string.curve_exit),
        brake = stringResource(Res.string.lean_brake),
        brakeValue = { v, w -> brakeValue.fill(v, w) },
        brakeBefore = { before.fill(it) },
        brakeInside = { inside.fill(it) },
        brakeNone = { none.fill(it) },
        trail = stringResource(Res.string.lean_trail),
        yes = stringResource(Res.string.lean_yes),
        no = stringResource(Res.string.lean_no),
        seconds = { seconds.fill(it) },
        hours = { h, m -> hours.fill(h, m) },
        minutes = { minutes.fill(it) },
        chartLean = stringResource(Res.string.lean_chart_lean),
        chartSpeed = stringResource(Res.string.lean_chart_speed),
        chartDecel = stringResource(Res.string.report_pdf_chart_decel),
        decel = { decel.fill(it) },
        legendTitle = stringResource(Res.string.report_pdf_legend_title),
        legendLean = stringResource(Res.string.report_pdf_legend_lean),
        legendSpeed = { legendSpeed.fill(it) },
        legendDecel = stringResource(Res.string.report_pdf_legend_decel),
        legendTime = stringResource(Res.string.report_pdf_legend_time),
        legendEstimates = stringResource(Res.string.report_pdf_legend_estimates),
        legendMissing = stringResource(Res.string.report_pdf_legend_missing),
        page = { n, of -> page.replace("9001", "$n").replace("9002", "$of") },
        footer = stringResource(Res.string.report_pdf_footer),
        curveCoordinatesTitle = stringResource(Res.string.report_pdf_curve_coordinates),
        curveCoordinatesNone = stringResource(Res.string.report_pdf_curve_coordinates_none),
    )
}

/** Builds the content of the report of [track] on the ride [rideId], in the app language and units. */
@Composable
private fun rememberReport(store: ProfileStore, rideId: String, day: Long, track: OutingTrack): (suspend () -> RideReportDoc)? {
    val saved = store.data.rides.firstOrNull { it.id == rideId } ?: return null
    val words = reportWords()
    val units = LocalUnits.current
    val comma = decimalComma()
    val name = title(saved)
    // The surface only when the rider set it (#296 D1): the report says nothing it was not told.
    val surface = saved.surface(day)?.let { stringResource(Res.string.surface_value, stringResource(surfaceText(it))) }
    val subtitle = listOfNotNull(dateText(day), saved.bikeName(day, store.data.bikes), surface, saved.riddenNotes[day]).joinToString(" · ")
    val planned = saved.shape
    val zones = store.data.privateZones
    return {
        withContext(Dispatchers.Default) { RideReport.build(track, name, subtitle, planned, units, comma, words, zones) }
    }
}

/** The file name of a report: the app, the day and the ride. */
@Composable
private fun reportName(store: ProfileStore, rideId: String, day: Long): String {
    val saved = store.data.rides.firstOrNull { it.id == rideId }
    val (d, m, y) = civilDate(day)
    val iso = "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
    return RideReport.fileName(saved?.let { title(it) }.orEmpty(), iso)
}

private sealed interface ReportStep {
    data object Checking : ReportStep
    data object Ask : ReportStep
    data object Existing : ReportStep
    data object Making : ReportStep
    data class Ready(val file: ReportFile) : ReportStep
    data object Failed : ReportStep
}

/**
 * The end-of-ride question (#344) for [pending], or the report made at once when the rider chose
 * "Always": then it goes to their folder with a notification; if that folder cannot be used any
 * more, the question comes back. [onDone] when it is over.
 */
@Composable
fun RideReportHost(store: ProfileStore, actions: RideReportActions, pending: PendingReport, onDone: () -> Unit) {
    val settings = store.data.settings
    val build = rememberReport(store, pending.rideId, pending.day, pending.track)
    val name = reportName(store, pending.rideId, pending.day)
    if (build == null) { LaunchedEffect(pending) { onDone() }; return }
    var asking by remember(pending) { mutableStateOf(settings.rideReport != RideReportMode.ALWAYS) }
    var existing by remember(pending) { mutableStateOf(false) }
    var autoRegenerate by remember(pending) { mutableStateOf(false) }
    // The folder could not be used (#761): the error first, then the "Report ready" dialog for this ride.
    var folderError by remember(pending) { mutableStateOf(false) }
    var fallback by remember(pending) { mutableStateOf<ReportFile?>(null) }
    var retry by remember(pending) { mutableIntStateOf(0) }
    val rideName = store.data.rides.firstOrNull { it.id == pending.rideId }?.let { title(it) }.orEmpty()
    val zones = store.data.privateZones
    val wantGpx = settings.reportGpx
    val wantZip = settings.reportZip
    suspend fun extras(): ReportExtras = withContext(Dispatchers.Default) {
        ReportExtras.build(name, rideName.ifEmpty { ReportExtras.baseName(name) }, pending.track.decoded(), zones, wantGpx, wantZip)
    }
    suspend fun save(file: ReportFile) {
        val saved = runCatching { actions.saveToFolder(file, extras()) }.getOrDefault(false)
        if (saved) onDone() else { fallback = file; folderError = true }
    }
    suspend fun makeAndSave() {
        val file = runCatching { actions.create(build(), name, pending.rideId, pending.day) }.getOrNull()
        if (file != null) save(file) else asking = true
    }
    if (!asking) {
        LaunchedEffect(pending) {
            if (runCatching { actions.existingInFolder(name) }.getOrDefault(false)) existing = true else makeAndSave()
        }
        LaunchedEffect(pending, autoRegenerate) { if (autoRegenerate) makeAndSave() }
        LaunchedEffect(pending, retry) { if (retry > 0) fallback?.let { save(it) } }
        if (existing) ExistingReportDialog(actions, name, onDone) { existing = false; autoRegenerate = true }
        if (folderError) FolderErrorDialog(
            onLater = { folderError = false; asking = true },
            onChoose = {
                actions.pickFolder { pick ->
                    if (pick == FolderPick.CHOSEN) { folderError = false; retry++ }
                }
            },
        )
        return
    }
    ReportDialog(
        actions = actions,
        build = build,
        name = name,
        rideId = pending.rideId,
        day = pending.day,
        keepDefault = settings.keepRideSummary,
        preview = remember(pending) { OutingCompare.facts(pending.track) },
        onKeep = { keep ->
            store.update { it.attachTrack(pending.rideId, pending.day, RideReport.stored(pending.track, keep)) }
        },
        onDone = onDone,
        ready = fallback,
    )
}

/** "PDF report" on an outing page (#344): made at once, then saved or shared. */
@Composable
fun OutingReportDialog(store: ProfileStore, actions: RideReportActions, rideId: String, day: Long, track: OutingTrack, onDone: () -> Unit) {
    val build = rememberReport(store, rideId, day, track)
    if (build == null) { LaunchedEffect(Unit) { onDone() }; return }
    ReportDialog(
        actions, build, reportName(store, rideId, day), rideId, day,
        keepDefault = null, preview = remember(track) { OutingCompare.facts(track) }, onKeep = {}, onDone = onDone,
    )
}

/**
 * Ask → making → ready (save or share). [keepDefault] null skips the question: the report is
 * made at once and there is no summary to keep.
 */
@Composable
private fun ReportDialog(
    actions: RideReportActions,
    build: suspend () -> RideReportDoc,
    name: String,
    rideId: String,
    day: Long,
    keepDefault: Boolean?,
    preview: HeadlineFacts?,
    onKeep: (Boolean) -> Unit,
    onDone: () -> Unit,
    /** The report already made when the folder failed (#761): the dialog opens on "Report ready". */
    ready: ReportFile? = null,
) {
    var options by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf<ReportStep>(if (ready != null) ReportStep.Ready(ready) else ReportStep.Checking) }
    var keep by remember { mutableStateOf(keepDefault ?: false) }
    val scope = rememberCoroutineScope()
    fun make() {
        step = ReportStep.Making
        scope.launch {
            val file = runCatching { actions.create(build(), name, rideId, day) }.getOrNull()
            step = if (file != null) ReportStep.Ready(file) else ReportStep.Failed
        }
    }
    fun regenerateExisting() {
        step = ReportStep.Making
        scope.launch {
            val file = runCatching { actions.create(build(), name, rideId, day) }.getOrNull()
            if (file != null && actions.saveToFolder(file, ReportExtras.NONE)) onDone()
            else step = if (file != null) ReportStep.Ready(file) else ReportStep.Failed
        }
    }
    LaunchedEffect(Unit) {
        if (ready != null) return@LaunchedEffect
        if (runCatching { actions.existingInFolder(name) }.getOrDefault(false)) step = ReportStep.Existing
        else if (keepDefault == null) make() else step = ReportStep.Ask
    }
    fun answer(create: Boolean) {
        if (keepDefault != null && keep != keepDefault) onKeep(keep)
        if (create) make() else onDone()
    }
    when (val s = step) {
        ReportStep.Checking -> AlertDialog(
            onDismissRequest = {}, title = { Text(stringResource(Res.string.report_question_title)) },
            text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CircularProgressIndicator(Modifier.size(28.dp)); Text(stringResource(Res.string.report_making))
            } }, confirmButton = {},
        )
        ReportStep.Existing -> ExistingReportDialog(actions, name, onDone) { regenerateExisting() }
        ReportStep.Ask -> AlertDialog(
            onDismissRequest = { answer(false) },
            title = { Text(stringResource(Res.string.report_question_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(Res.string.report_question_text), style = MaterialTheme.typography.bodyLarge)
                    // A preview of what goes in the report; the options stay one tap away (#522).
                    if (preview != null) ReportPreview(preview)
                    Text(stringResource(Res.string.report_question_detail), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (keepDefault != null) {
                        if (!options) {
                            TextButton(onClick = { options = true }, Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.report_options)) }
                        } else {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = Touch.Min)
                                    .toggleable(value = keep, role = Role.Checkbox, onValueChange = { keep = it }),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = keep, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                                Text(stringResource(Res.string.report_keep_summary), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { answer(true) }, Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.report_create))
                }
            },
            dismissButton = {
                TextButton(onClick = { answer(false) }, Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.report_no)) }
            },
        )
        ReportStep.Making -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(Res.string.report_question_title)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Text(stringResource(Res.string.report_making))
                }
            },
            confirmButton = {},
        )
        is ReportStep.Ready -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text(stringResource(Res.string.report_ready_title)) },
            text = { ReadyText() },
            confirmButton = {
                ReportActionColumn {
                    Button(onClick = { actions.share(s.file); onDone() }, Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                        Text(stringResource(Res.string.report_share))
                    }
                    OutlinedButton(onClick = { actions.save(s.file); onDone() }, Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                        Text(stringResource(Res.string.report_save))
                    }
                    TextButton(onClick = onDone, Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.report_close)) }
                }
            },
        )
        ReportStep.Failed -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text(stringResource(Res.string.report_question_title)) },
            text = { Text(stringResource(Res.string.report_failed)) },
            confirmButton = {
                TextButton(onClick = onDone, Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.report_close)) }
            },
        )
    }
}

/** What the report will hold, from the outing's headline figures; a missing one is left out, never shown as 0. */
@Composable
private fun ReportPreview(f: HeadlineFacts) {
    val units = LocalUnits.current
    val lines = listOfNotNull(
        f.durationS?.let { stringResource(Res.string.compare_duration) to durationText(it.toDouble()) },
        f.averageMovingKmh?.let { stringResource(Res.string.compare_average) to Measures.speedText(it, units) },
        f.maxLean?.let { stringResource(Res.string.compare_max_lean) to "$it°" },
        f.curveCount?.let { stringResource(Res.string.compare_curves) to "$it" },
    )
    if (lines.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(Res.string.report_preview), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        lines.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** "Report ready": the text, with the line that points Google Drive and Dropbox to Share (#761). */
@Composable
private fun ReadyText() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(Res.string.report_ready_text), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(Res.string.report_ready_cloud), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Android would not let the app use the chosen folder, or the write failed (#761). */
@Composable
internal fun FolderErrorText() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(Res.string.report_folder_error_text), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(Res.string.report_folder_error_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun FolderErrorDialog(onLater: () -> Unit, onChoose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(stringResource(Res.string.report_folder_error_title)) },
        text = { FolderErrorText() },
        confirmButton = {
            ReportActionColumn {
                Button(onClick = onChoose, Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.report_folder_error_choose))
                }
                TextButton(onClick = onLater, Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.report_folder_error_later)) }
            }
        },
    )
}

@Composable
private fun ExistingReportDialog(actions: RideReportActions, name: String, onDone: () -> Unit, onRegenerate: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(Res.string.report_existing_title)) },
        text = { Text(stringResource(Res.string.report_existing_text)) },
        confirmButton = {
            ReportActionColumn {
                Button(onClick = { actions.openExisting(name); onDone() }, Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.report_existing_open))
                }
                OutlinedButton(onClick = { actions.shareExisting(name); onDone() }, Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.report_share))
                }
                OutlinedButton(onClick = onRegenerate, Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.report_existing_regenerate))
                }
                TextButton(onClick = onDone, Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.report_close)) }
            }
        },
    )
}

/** Dialog actions stacked full width: primary first, dismiss last; labels wrap instead of squeezing at large font scales. */
@Composable
private fun ReportActionColumn(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** A ride whose report can be made: curves and lean were recorded. */
fun OutingTrack.hasReport(): Boolean = lean?.status == LeanStatus.OK
/**
 * "Ride report" in the settings (#344, #499, #761): a row with the current mode (ask, always or never);
 * its sheet has the modes, the folder and the files for "Always", how to reach a cloud, and whether
 * the summary stays in the app. Only with the lean statistics on, as the report needs the curves.
 */
@Composable
internal fun RideReportSettingRow(store: ProfileStore, actions: RideReportActions, leanOn: Boolean) {
    val s = store.data.settings
    var folder by remember { mutableStateOf(actions.folder()) }
    var refused by remember { mutableStateOf(false) }
    fun set(mode: RideReportMode) = store.update {
        // Turning "Always" on also turns the GPX on (#761); riders who already use it keep what they have.
        val gpx = if (mode == RideReportMode.ALWAYS && it.settings.rideReport != RideReportMode.ALWAYS) true else it.settings.reportGpx
        it.copy(settings = it.settings.copy(rideReport = mode, reportGpx = gpx))
    }
    // "Always" needs a folder first; without one the choice stays where it was.
    fun choose() = actions.pickFolder { pick ->
        folder = actions.folder()
        refused = pick == FolderPick.REFUSED
        if (pick == FolderPick.CHOSEN && folder != null) set(RideReportMode.ALWAYS)
    }
    val modes = RideReportMode.entries
    val labels = listOf(
        stringResource(Res.string.report_mode_ask),
        stringResource(Res.string.report_mode_always),
        stringResource(Res.string.report_mode_never),
    )
    val selected = modes.indexOf(s.rideReport).coerceAtLeast(0)
    if (refused) FolderErrorDialog(onLater = { refused = false }, onChoose = { refused = false; choose() })
    SettingRow(
        SettingEntries.Report,
        value = labels[selected],
        enabled = leanOn,
        facts = listOf(stringResource(Res.string.report_keep_text)),
        options = {
            RideReportOptions(
                labels, selected, s.rideReport == RideReportMode.ALWAYS, folder, s.keepRideSummary && leanOn, s.reportGpx, s.reportZip, leanOn,
                onMode = { i ->
                    val mode = modes[i]
                    when {
                        mode == RideReportMode.ALWAYS && folder == null -> choose()
                        else -> {
                            // Leaving "Always" gives the folder permission back: nothing is written there any more.
                            if (mode != RideReportMode.ALWAYS && s.rideReport == RideReportMode.ALWAYS) { actions.forgetFolder(); folder = null }
                            set(mode)
                        }
                    }
                },
                onFolder = { choose() },
                onKeep = { v -> store.update { it.copy(settings = it.settings.copy(keepRideSummary = v)) } },
                onGpx = { v -> store.update { it.copy(settings = it.settings.copy(reportGpx = v)) } },
                onZip = { v -> store.update { it.copy(settings = it.settings.copy(reportZip = v)) } },
            )
        },
    )
}

/** The body of the "Ride report" sheet: modes, then for "Always" the folder, what to save and how to reach a cloud. */
@Composable
internal fun ColumnScope.RideReportOptions(
    labels: List<String>,
    selected: Int,
    always: Boolean,
    folder: String?,
    keep: Boolean,
    gpx: Boolean,
    zip: Boolean,
    enabled: Boolean,
    onMode: (Int) -> Unit,
    onFolder: () -> Unit,
    onKeep: (Boolean) -> Unit,
    onGpx: (Boolean) -> Unit,
    onZip: (Boolean) -> Unit,
) {
    SettingChoices(labels, selected, enabled = enabled, onSelect = onMode)
    Reveal(always) { Column {
        SettingDivider()
        SettingRow(
            stringResource(Res.string.report_folder),
            value = folder ?: stringResource(Res.string.report_folder_none),
            enabled = enabled,
            onClick = onFolder,
        )
        SettingDivider()
        Text(
            stringResource(Res.string.report_save_what),
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        SettingOptionSwitch(stringResource(Res.string.report_save_pdf), true, enabled = false, description = stringResource(Res.string.report_save_pdf_note)) {}
        SettingOptionSwitch(stringResource(Res.string.report_save_gpx), gpx, enabled = enabled, description = stringResource(Res.string.report_save_gpx_note), onChange = onGpx)
        SettingOptionSwitch(stringResource(Res.string.report_save_zip), zip, enabled = enabled, description = stringResource(Res.string.report_save_zip_note), onChange = onZip)
        CloudTip()
    } }
    SettingDivider()
    SettingOptionSwitch(stringResource(Res.string.report_keep_toggle), keep, enabled = enabled, onChange = onKeep)
}

/** Drive and Dropbox cannot be a folder: Share reaches them; Syncthing or FolderSync can sync the folder (#761). */
@Composable
private fun CloudTip() {
    Card(
        Modifier.fillMaxWidth().padding(12.dp),
        shape = Radius.Card,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.report_cloud_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(Res.string.report_cloud_share), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(Res.string.report_cloud_sync), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The "Ride report" sheet with "Always" on, for the screenshots. */
@Composable
fun RideReportSettingsPreview() {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.report_settings_title), style = MaterialTheme.typography.titleLarge)
        Card(
            Modifier.fillMaxWidth(),
            shape = Radius.Card,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            RideReportOptions(
                listOf(stringResource(Res.string.report_mode_ask), stringResource(Res.string.report_mode_always), stringResource(Res.string.report_mode_never)),
                1, true, "RidePlan", keep = false, gpx = true, zip = false, enabled = true,
                onMode = {}, onFolder = {}, onKeep = {}, onGpx = {}, onZip = {},
            )
        }
    }
}

/** The "Report ready" dialog, for the screenshots. */
@Composable
fun RideReportReadyPreview() = PreviewDialog(stringResource(Res.string.report_ready_title), { ReadyText() }) {
    Button(onClick = {}, Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) { Text(stringResource(Res.string.report_share)) }
    OutlinedButton(onClick = {}, Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) { Text(stringResource(Res.string.report_save)) }
    TextButton(onClick = {}, Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.report_close)) }
}

/** The folder error, for the screenshots. */
@Composable
fun RideReportFolderErrorPreview() = PreviewDialog(stringResource(Res.string.report_folder_error_title), { FolderErrorText() }) {
    Button(onClick = {}, Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) { Text(stringResource(Res.string.report_folder_error_choose)) }
    TextButton(onClick = {}, Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.report_folder_error_later)) }
}

/** What an AlertDialog shows, drawn in place: a dialog window is not part of a screenshot. */
@Composable
private fun PreviewDialog(title: String, text: @Composable () -> Unit, buttons: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp)) {
        Column(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.extraLarge).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            text()
            ReportActionColumn { buttons() }
        }
    }
}
