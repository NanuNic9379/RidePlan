package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.log.HeadlineFacts
import io.github.nanunic9379.rideplan.log.OutingCompare
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.Sketch
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.compare_average
import io.github.nanunic9379.rideplan.resources.compare_curves
import io.github.nanunic9379.rideplan.resources.compare_duration
import io.github.nanunic9379.rideplan.resources.compare_hide
import io.github.nanunic9379.rideplan.resources.compare_legend_other
import io.github.nanunic9379.rideplan.resources.compare_legend_this
import io.github.nanunic9379.rideplan.resources.compare_max_lean
import io.github.nanunic9379.rideplan.resources.compare_note
import io.github.nanunic9379.rideplan.resources.compare_other
import io.github.nanunic9379.rideplan.resources.compare_pick
import io.github.nanunic9379.rideplan.resources.compare_sketch_description
import io.github.nanunic9379.rideplan.resources.compare_this
import io.github.nanunic9379.rideplan.resources.outing_average
import io.github.nanunic9379.rideplan.resources.outing_curve_number
import io.github.nanunic9379.rideplan.resources.outing_distance
import io.github.nanunic9379.rideplan.resources.outing_max
import io.github.nanunic9379.rideplan.resources.report_compare_title
import io.github.nanunic9379.rideplan.resources.report_generated_on
import io.github.nanunic9379.rideplan.resources.outing_point_none
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.Brand
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The two line styles of the comparison: they differ in width and dashes, not only in colour. */
private class CompareStyle(val color: Color, val widthDp: Float, val dashed: Boolean)

@Composable
private fun thisStyle() = CompareStyle(Brand.Orange, 5f, dashed = false)

@Composable
private fun otherStyle() = CompareStyle(if (darkSurface()) Brand.Sky else Color(0xFF1F6FA8), 2.5f, dashed = true)

/**
 * Two outings of the same ride side by side (#296 E3): pick another recorded outing, see both
 * roads on one sketch (this one thick and solid, the other thin and dashed, so they stay apart
 * without colour) and the headline figures next to each other. Nothing here grades either one.
 */
@Composable
internal fun OutingCompareSection(store: ProfileStore, rideId: String, day: Long, track: OutingTrack, points: List<TrackPoint>) {
    if (points.size < 2) return
    val candidates = remember(store.data.tracks, rideId, day) { OutingCompare.candidates(store.data.tracks, rideId, day) }
    if (candidates.isEmpty()) return
    var otherDay by rememberSaveable(rideId, day) { mutableStateOf<Long?>(null) }
    val other = candidates.firstOrNull { it.day == otherDay }

    // The page title (#519) names the comparison already.
    Muted(stringResource(Res.string.compare_pick))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        candidates.forEach { o ->
            FilterChip(selected = o.day == otherDay, onClick = { otherDay = if (otherDay == o.day) null else o.day }, label = { Text(dateText(o.day)) })
        }
    }
    if (other == null) return

    val otherPoints = remember(other) { other.decoded() }
    val mine = thisStyle()
    val theirs = otherStyle()
    CompareSketch(points, otherPoints, mine, theirs, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StyleLegend(mine, stringResource(Res.string.compare_legend_this, dateText(day)))
        StyleLegend(theirs, stringResource(Res.string.compare_legend_other, dateText(other.day)))
    }
    val a = remember(track) { OutingCompare.facts(track) }
    val b = remember(other) { OutingCompare.facts(other) }
    FactsTable(a, b, dateText(day), dateText(other.day))
    Muted(stringResource(Res.string.compare_note))
    TextButton(onClick = { otherDay = null }, modifier = Modifier.heightIn(min = Touch.Min)) {
        Text(stringResource(Res.string.compare_hide))
    }
}

/** All generated report PDFs for this ride, compared by outing and report metrics. */
@Composable
internal fun RideReportCompareSection(actions: RideReportActions, rideId: String) {
    var reports by remember(rideId) { mutableStateOf<List<SavedRideReport>>(emptyList()) }
    LaunchedEffect(actions, rideId) {
        reports = withContext(Dispatchers.Default) { runCatching { actions.reportsForRide(rideId) }.getOrDefault(emptyList()) }
    }
    if (reports.isEmpty()) return
    SectionLabel(stringResource(Res.string.report_compare_title))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        reports.forEach { report ->
            Column(
                Modifier.width(190.dp).background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(dateText(report.day), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(report.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                Text(stringResource(Res.string.report_generated_on, report.createdLabel), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text("${stringResource(Res.string.outing_distance)}: ${report.distance}", style = MaterialTheme.typography.bodySmall)
                Text("${stringResource(Res.string.outing_average)}: ${report.average}", style = MaterialTheme.typography.bodySmall)
                Text("${stringResource(Res.string.outing_max)}: ${report.maximum}", style = MaterialTheme.typography.bodySmall)
                Text("${stringResource(Res.string.outing_curve_number)}: ${report.curves}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Muted(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Both roads on one offline drawing, the same scale for both, north up. */
@Composable
private fun CompareSketch(mine: List<TrackPoint>, theirs: List<TrackPoint>, a: CompareStyle, b: CompareStyle, modifier: Modifier) {
    var size by remember { mutableStateOf(0 to 0) }
    val pad = with(LocalDensity.current) { 16.dp.toPx() }
    val lines = remember(mine, theirs, size) {
        Sketch.project(listOf(mine.map { it.point }, theirs.map { it.point }), size.first.toFloat(), size.second.toFloat(), pad)
    }
    val description = stringResource(Res.string.compare_sketch_description)
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .onSizeChanged { size = it.width to it.height }
            .semantics { contentDescription = description },
    ) {
        // The thick solid line underneath, the thin dashed one on top: where they overlap both show.
        drawStyled(lines[0], a)
        drawStyled(lines[1], b)
        lines[0].firstOrNull()?.let {
            val r = 6.dp.toPx()
            drawCircle(Color.White, r, Offset(it.x, it.y))
            drawCircle(ink, r, Offset(it.x, it.y), style = Stroke(2.dp.toPx()))
        }
    }
}

private fun DrawScope.drawStyled(points: List<Sketch.Pt>, style: CompareStyle) {
    if (points.size < 2) return
    val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
    val w = style.widthDp.dp.toPx()
    drawPath(
        path, style.color,
        style = Stroke(
            w,
            cap = if (style.dashed) StrokeCap.Butt else StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = if (style.dashed) PathEffect.dashPathEffect(floatArrayOf(w * 4, w * 2.5f)) else null,
        ),
    )
}

/** A sample of the line as it is drawn, dashes and width included, with what it stands for. */
@Composable
private fun StyleLegend(style: CompareStyle, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.size(width = 32.dp, height = 12.dp)) {
            drawStyled(listOf(Sketch.Pt(0f, size.height / 2), Sketch.Pt(size.width, size.height / 2)), style)
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The headline figures of the two outings in two columns; a missing figure reads "Not available". */
@Composable
private fun FactsTable(a: HeadlineFacts, b: HeadlineFacts, aDate: String, bDate: String) {
    val units = LocalUnits.current
    val none = stringResource(Res.string.outing_point_none)
    @Composable
    fun duration(f: HeadlineFacts) = f.durationS?.let { durationText(it.toDouble()) } ?: none
    fun average(f: HeadlineFacts) = f.averageMovingKmh?.let { Measures.speedText(it, units) } ?: none
    fun lean(f: HeadlineFacts) = f.maxLean?.let { "$it°" } ?: none
    fun curves(f: HeadlineFacts) = f.curveCount?.toString() ?: none
    RowGroup {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            TableRow(
                "",
                stringResource(Res.string.compare_this) + "\n" + aDate,
                stringResource(Res.string.compare_other) + "\n" + bDate,
                header = true,
            )
            TableRow(stringResource(Res.string.compare_duration), duration(a), duration(b))
            TableRow(stringResource(Res.string.compare_average), average(a), average(b))
            TableRow(stringResource(Res.string.compare_max_lean), lean(a), lean(b))
            TableRow(stringResource(Res.string.compare_curves), curves(a), curves(b))
        }
    }
}

@Composable
private fun TableRow(label: String, a: String, b: String, header: Boolean = false) {
    val style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
    val weight = if (header) FontWeight.Medium else null
    // The label takes the width that is left; the two values are fixed columns, right-aligned at the row end.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(a, style = style, fontWeight = weight, textAlign = TextAlign.End, modifier = Modifier.width(92.dp))
        Text(b, style = style, fontWeight = weight, textAlign = TextAlign.End, modifier = Modifier.width(92.dp))
    }
}
