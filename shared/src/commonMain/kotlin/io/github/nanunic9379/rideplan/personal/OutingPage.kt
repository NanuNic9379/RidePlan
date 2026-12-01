package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.log.CurveStat
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.LeanSummary
import io.github.nanunic9379.rideplan.log.OutingFacts
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackCodec
import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.Sketch
import io.github.nanunic9379.rideplan.profile.TonalAction
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.lean_after
import io.github.nanunic9379.rideplan.resources.lean_before
import io.github.nanunic9379.rideplan.resources.lean_brake
import io.github.nanunic9379.rideplan.resources.lean_brake_value
import io.github.nanunic9379.rideplan.resources.lean_chart_lean
import io.github.nanunic9379.rideplan.resources.lean_how_button
import io.github.nanunic9379.rideplan.resources.lean_chart_speed
import io.github.nanunic9379.rideplan.resources.lean_corrections
import io.github.nanunic9379.rideplan.resources.lean_curves
import io.github.nanunic9379.rideplan.resources.lean_disclaimer
import io.github.nanunic9379.rideplan.resources.lean_truncated
import io.github.nanunic9379.rideplan.resources.lean_distribution
import io.github.nanunic9379.rideplan.resources.lean_export_csv
import io.github.nanunic9379.rideplan.resources.lean_inside
import io.github.nanunic9379.rideplan.resources.lean_more_changes
import io.github.nanunic9379.rideplan.resources.lean_left
import io.github.nanunic9379.rideplan.resources.lean_mean
import io.github.nanunic9379.rideplan.resources.lean_most
import io.github.nanunic9379.rideplan.resources.lean_no
import io.github.nanunic9379.rideplan.resources.lean_no_curves
import io.github.nanunic9379.rideplan.resources.lean_no_data
import io.github.nanunic9379.rideplan.resources.lean_no_sensors
import io.github.nanunic9379.rideplan.resources.lean_not_mounted
import io.github.nanunic9379.rideplan.resources.lean_off_hint
import io.github.nanunic9379.rideplan.resources.lean_physics
import io.github.nanunic9379.rideplan.resources.lean_reopen
import io.github.nanunic9379.rideplan.resources.lean_reopen_never
import io.github.nanunic9379.rideplan.resources.lean_reopen_value
import io.github.nanunic9379.rideplan.resources.lean_right
import io.github.nanunic9379.rideplan.resources.lean_same_curve
import io.github.nanunic9379.rideplan.resources.lean_side_mean
import io.github.nanunic9379.rideplan.resources.lean_speeds
import io.github.nanunic9379.rideplan.resources.lean_title
import io.github.nanunic9379.rideplan.resources.lean_too_short
import io.github.nanunic9379.rideplan.resources.lean_trail
import io.github.nanunic9379.rideplan.resources.lean_yes
import io.github.nanunic9379.rideplan.resources.outing_about
import io.github.nanunic9379.rideplan.resources.outing_average
import io.github.nanunic9379.rideplan.resources.outing_climb
import io.github.nanunic9379.rideplan.resources.outing_delete_track
import io.github.nanunic9379.rideplan.resources.outing_distance
import io.github.nanunic9379.rideplan.resources.outing_export_gpx
import io.github.nanunic9379.rideplan.resources.outing_legend_lean
import io.github.nanunic9379.rideplan.resources.outing_legend_no_lean
import io.github.nanunic9379.rideplan.resources.outing_legend_planned
import io.github.nanunic9379.rideplan.resources.outing_legend_real
import io.github.nanunic9379.rideplan.resources.outing_max
import io.github.nanunic9379.rideplan.resources.outing_moving
import io.github.nanunic9379.rideplan.resources.outing_open_ride
import io.github.nanunic9379.rideplan.resources.outing_planned_only
import io.github.nanunic9379.rideplan.resources.outing_reached
import io.github.nanunic9379.rideplan.resources.outing_reached_value
import io.github.nanunic9379.rideplan.resources.outing_stops
import io.github.nanunic9379.rideplan.resources.outing_total
import io.github.nanunic9379.rideplan.resources.outing_track_deleted
import io.github.nanunic9379.rideplan.resources.outing_track_size
import io.github.nanunic9379.rideplan.ride.GpxExport
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Brand
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.abs
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * One outing of the log (#299): the road really ridden over the planned one, its figures and,
 * when the sensors were on, curves and lean (#296). Everything here stays on the phone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OutingPage(
    store: ProfileStore,
    rides: RideScreenState,
    actions: ImportActions?,
    rideId: String,
    day: Long,
    undoSnackbar: (String, () -> Unit) -> Unit,
) {
    val saved = store.data.rides.firstOrNull { it.id == rideId && day in it.ridden }
    if (saved == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val track = store.data.track(rideId, day)
    val points = remember(track) { track?.decoded().orEmpty() }
    val deletedMessage = stringResource(Res.string.outing_track_deleted)
    val rideTitle = title(saved)
    SubPage(rideTitle, onBack = { rides.back() }) {
        Text(
            listOfNotNull(dateText(day), saved.riddenWith[day], saved.riddenNotes[day]).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val leanAt = remember(track) { track?.lean?.leanPoints() }
        OutingSketch(saved.shape, points.map { it.point }, leanAt, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
        if (track == null) {
            NoteCard(
                AppIcons.Info,
                stringResource(Res.string.outing_planned_only),
                container = MaterialTheme.colorScheme.surfaceContainerHigh,
                content = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            Legend(byLean = leanAt != null, gaps = leanAt?.any { it == null } == true)
            Figures(saved, track, points)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val share = actions?.shareFiles
                if (share != null) {
                    TonalAction(AppIcons.Share, stringResource(Res.string.outing_export_gpx), {
                        val name = "$rideTitle ${isoDate(day)}"
                        OutingFacts.exportRide(name, points, store.data.privateZones)?.let { ride ->
                            share(listOf(GpxExport.fileName(ride, name) to GpxExport.write(ride, name)))
                        }
                    }, Modifier.weight(1f))
                }
                TonalAction(AppIcons.Delete, stringResource(Res.string.outing_delete_track), {
                    store.update { it.deleteTrack(rideId, day) }
                    undoSnackbar(deletedMessage) { store.update { it.attachTrack(rideId, day, track) } }
                }, Modifier.weight(1f))
            }
            Text(
                stringResource(Res.string.outing_track_size, points.size, maxOf(1, (track.points.length + 999) / 1000)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val lean = track?.lean
        if (lean != null) {
            LeanSection(lean, others = store.data.tracks.filter { it.rideId == rideId && it.day != day }, csv = actions?.shareFiles?.let { share ->
                { share(listOf("$rideTitle ${isoDate(day)} curves.csv".replace(Regex("""[\\/:*?"<>|]"""), " ") to OutingFacts.curvesCsv(lean))) }
            })
        } else if (track != null && !store.data.settings.leanStats) {
            Text(stringResource(Res.string.lean_off_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // How far the figures can be trusted (#296 A4): outings recorded before it have none.
        track?.quality?.let { QualitySection(it, track.summary.totalS, lean?.status) }
        TextButton(onClick = { rides.open(io.github.nanunic9379.rideplan.ride.Dest.RideDetail(rideId)) }, modifier = Modifier.heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.outing_open_ride))
        }
    }
}

private fun isoDate(millis: Long): String {
    val (d, m, y) = io.github.nanunic9379.rideplan.profile.civilDate(millis)
    return "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}

/** Lean colour: calm blue when upright, orange, then deep red past 35°. */
internal fun leanColor(deg: Int): Color {
    val a = abs(deg)
    return when {
        a < 10 -> Brand.Sky
        a < 25 -> lerp(Brand.Sky, Brand.Orange, (a - 10) / 15f)
        else -> lerp(Brand.Orange, DeepRed, ((a - 25) / 15f).coerceAtMost(1f))
    }
}

private val DeepRed = Color(0xFFB3261E)
private val PlannedGrey = Color(0xFF9E9AA7)

/**
 * The planned ride in grey, dashed, with the road really ridden on top (coloured by lean, if known).
 * Where lean was recorded but a point has none, that stretch is dotted: no data, not 0°.
 */
@Composable
private fun OutingSketch(planned: List<LatLon>, real: List<LatLon>, lean: List<Int?>?, modifier: Modifier) {
    val dark = MaterialTheme.colorScheme.onSurface
    val noLean = MaterialTheme.colorScheme.outline
    Canvas(modifier.background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)) {
        val (p, r) = Sketch.project(listOf(planned, real), size.width, size.height, 16.dp.toPx())
        val w = 4.dp.toPx()
        for (i in 1 until p.size) {
            drawLine(PlannedGrey, Offset(p[i - 1].x, p[i - 1].y), Offset(p[i].x, p[i].y), w * 0.75f, StrokeCap.Round,
                pathEffect = if (real.size >= 2) PathEffect.dashPathEffect(floatArrayOf(w * 2, w * 1.5f)) else null)
        }
        for (i in 1 until r.size) {
            val deg = lean?.getOrNull(i)
            if (lean != null && deg == null) {
                drawLine(noLean, Offset(r[i - 1].x, r[i - 1].y), Offset(r[i].x, r[i].y), w * 0.75f, StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, w * 1.5f)))
            } else {
                drawLine(deg?.let(::leanColor) ?: Brand.Orange, Offset(r[i - 1].x, r[i - 1].y), Offset(r[i].x, r[i].y), w, StrokeCap.Round)
            }
        }
        val ends = r.ifEmpty { p }
        if (ends.size >= 2) {
            val radius = w * 1.25f
            drawCircle(Color.White, radius, Offset(ends.first().x, ends.first().y))
            drawCircle(dark, radius, Offset(ends.first().x, ends.first().y), style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.5f))
            drawCircle(dark, radius, Offset(ends.last().x, ends.last().y))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(byLean: Boolean, gaps: Boolean) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        LegendItem(Brand.Orange, stringResource(if (byLean) Res.string.outing_legend_lean else Res.string.outing_legend_real))
        if (gaps) LegendItem(MaterialTheme.colorScheme.outline, stringResource(Res.string.outing_legend_no_lean), dotted = true)
        LegendItem(PlannedGrey, stringResource(Res.string.outing_legend_planned))
    }
}

@Composable
private fun LegendItem(color: Color, text: String, dotted: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (dotted) {
            Row(Modifier.width(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(3) { Box(Modifier.size(3.dp).background(color, RoundedCornerShape(1.5.dp))) }
            }
        } else {
            Box(Modifier.size(width = 16.dp, height = 4.dp).background(color, RoundedCornerShape(2.dp)))
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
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
        maxItemsInEachRow = 2,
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
private fun LeanSection(lean: LeanSummary, others: List<OutingTrack>, csv: (() -> Unit)?) {
    SectionLabel(stringResource(Res.string.lean_title))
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
    var explain by remember { mutableStateOf<Explain?>(null) }
    explain?.let { ExplainDialog(it) { explain = null } }
    TextButton(onClick = { explain = Explain.HOW }, modifier = Modifier.heightIn(min = Touch.Min)) {
        Icon(AppIcons.Info, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.lean_how_button))
    }
    // The sensors keep at most 6 hours: say so rather than let the rest look like a straight road.
    lean.leanUntilS?.let { Muted(stringResource(Res.string.lean_truncated, durationText(it.toDouble()))) }
    if (lean.curves.isEmpty()) {
        Muted(stringResource(Res.string.lean_no_curves))
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SideCard(stringResource(Res.string.lean_left), lean.left, Modifier.weight(1f))
        SideCard(stringResource(Res.string.lean_right), lean.right, Modifier.weight(1f))
    }
    if (lean.bucketsS.sum() > 0) {
        SectionLabel(stringResource(Res.string.lean_distribution))
        Distribution(lean.bucketsS)
    }
    var open by remember(lean) { mutableStateOf<CurveStat?>(null) }
    SectionLabel(stringResource(Res.string.lean_most))
    RowGroup {
        lean.curves.sortedByDescending { it.absLean }.take(5).forEachIndexed { i, c ->
            if (i > 0) GroupDivider()
            CurveRow(c, open == c) { open = if (open == c) null else c }
            if (open == c) CurveDetail(c, others) { explain = it }
        }
    }
    // A count, not a judgement: curves where the lean came off and went in again at least twice.
    val changing = lean.curves.filter { it.corrections >= 2 }.sortedByDescending { it.corrections }.take(3)
    if (changing.isNotEmpty()) {
        SectionLabel(stringResource(Res.string.lean_more_changes))
        RowGroup {
            changing.forEachIndexed { i, c ->
                if (i > 0) GroupDivider()
                CurveRow(c, open == c) { open = if (open == c) null else c }
                if (open == c) CurveDetail(c, others) { explain = it }
            }
        }
    }
    if (csv != null) TonalAction(AppIcons.Document, stringResource(Res.string.lean_export_csv), csv, Modifier.fillMaxWidth())
}

@Composable
private fun Muted(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SideCard(label: String, curves: List<CurveStat>, modifier: Modifier) {
    Column(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val max = curves.maxOfOrNull { it.absLean }
        Text(max?.let { "$it°" } ?: "–", style = MaterialTheme.typography.headlineSmall)
        if (curves.isNotEmpty()) {
            Text(
                stringResource(Res.string.lean_side_mean, curves.sumOf { it.absLean } / curves.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            pluralStringResource(Res.plurals.lean_curves, curves.size, curves.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Distribution(buckets: List<Int>) {
    val total = buckets.sum().coerceAtLeast(1)
    val labels = listOf("0–10°", "10–20°", "20–30°", "30–40°", "40°+")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        buckets.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(labels[i], style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(56.dp))
                Box(Modifier.weight(1f).height(12.dp)) {
                    val f = s.toFloat() / total
                    if (f > 0) Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(leanColor(i * 10 + 5), RoundedCornerShape(3.dp)))
                }
                Text("${(s * 100f / total).roundToInt()}%", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(40.dp))
            }
        }
    }
}

@Composable
private fun CurveRow(c: CurveStat, open: Boolean, onClick: () -> Unit) {
    val units = LocalUnits.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(24.dp).background(leanColor(c.absLean), RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f)) {
            Text(
                "${stringResource(if (c.right) Res.string.lean_right else Res.string.lean_left)} · ${c.absLean}°",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                listOf(c.entryKmh, c.apexKmh, c.exitKmh).joinToString(" → ") { Measures.speed(it.toDouble(), units).toString() } +
                    " " + (if (units == Units.MILES) "mph" else "km/h") + " · " + stringResource(Res.string.lean_after, durationText(c.t.toDouble())),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp).rotate(if (open) 90f else 0f))
    }
}

@Composable
private fun CurveDetail(c: CurveStat, others: List<OutingTrack>, explain: (Explain) -> Unit) {
    val units = LocalUnits.current
    val lean = remember(c) { TrackCodec.decodeSeries(c.leanSeries) }
    val kmh = remember(c) { TrackCodec.decodeSeries(c.kmhSeries) }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CurveChart(lean, kmh, Modifier.fillMaxWidth().height(120.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendItem(Brand.Orange, stringResource(Res.string.lean_chart_lean))
            LegendItem(Brand.Sky, stringResource(Res.string.lean_chart_speed))
        }
        Detail(stringResource(Res.string.lean_physics), "${abs(c.physicsLean)}°") { explain(Explain.PHYSICS) }
        Detail(stringResource(Res.string.lean_mean), "${c.meanLean}°")
        Detail(stringResource(Res.string.lean_speeds), listOf(c.entryKmh, c.apexKmh, c.exitKmh).joinToString(" → ") { Measures.speedText(it.toDouble(), units) })
        if (c.brake >= 0.5) {
            val at = c.brakeAt ?: 0.0
            Detail(
                stringResource(Res.string.lean_brake),
                stringResource(Res.string.lean_brake_value, "${c.brake}", if (at < 0) stringResource(Res.string.lean_before, "${-at}") else stringResource(Res.string.lean_inside, "$at")),
            ) { explain(Explain.BRAKE) }
        }
        Detail(stringResource(Res.string.lean_trail), stringResource(if (c.trailBraking) Res.string.lean_yes else Res.string.lean_no)) { explain(Explain.TRAIL) }
        Detail(stringResource(Res.string.lean_reopen), c.reopenS?.let { stringResource(Res.string.lean_reopen_value, "$it") } ?: stringResource(Res.string.lean_reopen_never)) { explain(Explain.REOPEN) }
        Detail(stringResource(Res.string.lean_corrections), "${c.corrections}") { explain(Explain.CORRECTIONS) }
        val before = remember(c, others) { OutingFacts.sameCurve(c, others) }
        if (before.isNotEmpty()) {
            Text(stringResource(Res.string.lean_same_curve), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            before.forEach { (day, other) -> Detail(dateText(day), "${other.absLean}° · ${Measures.speedText(other.apexKmh.toDouble(), units)}") }
        }
    }
}

/** A label and its value; [info] adds the (i) that explains how it is calculated (#296 A3). */
@Composable
internal fun Detail(label: String, value: String, info: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
        if (info != null) InfoButton(label, info)
    }
}

/** Lean (orange, around a zero line) and speed (scaled to its own range) through the curve. */
@Composable
private fun CurveChart(lean: List<Int>, kmh: List<Int>, modifier: Modifier) {
    val speedColor = Brand.Sky
    val axis = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)) {
        val n = maxOf(lean.size, kmh.size)
        if (n < 2) return@Canvas
        val pad = 8.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        fun x(i: Int) = pad + w * i / (n - 1)
        val mid = pad + h / 2
        drawLine(axis, Offset(pad, mid), Offset(pad + w, mid), 1.dp.toPx())
        val maxLean = maxOf(30, lean.maxOfOrNull { abs(it) } ?: 0).toFloat()
        for (i in 1 until lean.size) {
            drawLine(Brand.Orange, Offset(x(i - 1), mid - lean[i - 1] / maxLean * h / 2), Offset(x(i), mid - lean[i] / maxLean * h / 2), 2.5.dp.toPx(), StrokeCap.Round)
        }
        // A steady speed sits in the middle, not on the floor.
        val min = (kmh.minOrNull() ?: 0).toFloat()
        val max = (kmh.maxOrNull() ?: 0).toFloat()
        val spread = maxOf(10f, max - min)
        val lo = (min + max) / 2 - spread / 2
        val hi = lo + spread
        fun y(v: Int) = pad + h - (v - lo) / (hi - lo) * h
        for (i in 1 until kmh.size) {
            drawLine(speedColor, Offset(x(i - 1), y(kmh[i - 1])), Offset(x(i), y(kmh[i])), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
