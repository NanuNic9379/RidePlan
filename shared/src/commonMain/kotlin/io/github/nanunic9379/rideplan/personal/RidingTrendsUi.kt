package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.profile.HistoryFilter
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RideFilter
import io.github.nanunic9379.rideplan.profile.RideStats
import io.github.nanunic9379.rideplan.profile.RidingTrends
import io.github.nanunic9379.rideplan.profile.SideTrend
import io.github.nanunic9379.rideplan.profile.TrendBucket
import io.github.nanunic9379.rideplan.profile.TrendSpan
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.profile.showRidingTrends
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.lean_left
import io.github.nanunic9379.rideplan.resources.lean_right
import io.github.nanunic9379.rideplan.resources.trends_based_on
import io.github.nanunic9379.rideplan.resources.trends_changes_text
import io.github.nanunic9379.rideplan.resources.trends_changes_title
import io.github.nanunic9379.rideplan.resources.trends_chart_description
import io.github.nanunic9379.rideplan.resources.trends_curves_text
import io.github.nanunic9379.rideplan.resources.trends_curves_title
import io.github.nanunic9379.rideplan.resources.trends_disclaimer
import io.github.nanunic9379.rideplan.resources.trends_high_text
import io.github.nanunic9379.rideplan.resources.trends_high_title
import io.github.nanunic9379.rideplan.resources.trends_latest
import io.github.nanunic9379.rideplan.resources.trends_latest_sides
import io.github.nanunic9379.rideplan.resources.trends_left_out
import io.github.nanunic9379.rideplan.resources.trends_missing
import io.github.nanunic9379.rideplan.resources.trends_months
import io.github.nanunic9379.rideplan.resources.trends_none
import io.github.nanunic9379.rideplan.resources.trends_off
import io.github.nanunic9379.rideplan.resources.trends_one_month
import io.github.nanunic9379.rideplan.resources.trends_one_week
import io.github.nanunic9379.rideplan.resources.trends_set_aside
import io.github.nanunic9379.rideplan.resources.trends_slowing_text
import io.github.nanunic9379.rideplan.resources.trends_slowing_title
import io.github.nanunic9379.rideplan.resources.trends_switch
import io.github.nanunic9379.rideplan.resources.trends_switch_text
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.trends_title
import io.github.nanunic9379.rideplan.resources.trends_typical_text
import io.github.nanunic9379.rideplan.resources.trends_typical_title
import io.github.nanunic9379.rideplan.resources.trends_weeks
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Riding trends over weeks or months (#296): curves analysed, high and typical lean on each
 * side, slowing down while leaned and lean changes, each with a small chart. To look back and
 * learn: no score, no verdict, nothing while riding. Worked out on the phone from the outings'
 * lean summaries and never shared. Its switch is at the top of the page.
 */
@Composable
fun RidingTrendsPage(store: ProfileStore, rides: RideScreenState) {
    val settings = store.data.settings
    val on = settings.showRidingTrends
    var span by remember { mutableStateOf(TrendSpan.WEEK) }
    var filter by remember { mutableStateOf(HistoryFilter()) }
    val all = remember(store.data) { RideStats.outings(store.data) }
    val bikes = remember(store.data) { RideFilter.bikes(store.data) }
    val result = remember(all, filter, span, on) { if (on) RidingTrends.of(all, filter, span) else null }
    SubPage(stringResource(Res.string.trends_title), onBack = { rides.back() }) {
        RowGroup {
            SwitchRow(AppIcons.Chart, stringResource(Res.string.trends_switch), stringResource(Res.string.trends_switch_text), on) { v ->
                store.update { it.copy(settings = it.settings.copy(ridingTrends = v)) }
            }
        }
        if (result == null) {
            Muted(stringResource(Res.string.trends_off))
            return@SubPage
        }
        NoteCard(
            AppIcons.Info,
            stringResource(Res.string.trends_disclaimer),
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurface,
        )
        ChoiceGrid(
            listOf(stringResource(Res.string.trends_weeks), stringResource(Res.string.trends_months)),
            TrendSpan.entries.indexOf(span),
        ) { span = TrendSpan.entries[it] }
        HistoryFilters(bikes, filter) { filter = it }
        val buckets = result.buckets
        when {
            buckets.isEmpty() -> Muted(stringResource(Res.string.trends_none))
            !result.enough -> Muted(stringResource(if (span == TrendSpan.WEEK) Res.string.trends_one_week else Res.string.trends_one_month))
        }
        if (buckets.isNotEmpty()) {
            Text(pluralStringResource(Res.plurals.trends_based_on, result.outings, result.outings), style = MaterialTheme.typography.bodyMedium)
        }
        if (result.enough) {
            val labels = buckets.map { periodLabel(it.start, span) }
            RowGroup {
                MetricBlock(
                    stringResource(Res.string.trends_curves_title), stringResource(Res.string.trends_curves_text),
                    labels, listOf(buckets.map { it.curves.toDouble() }), { "${it.roundToInt()}" }, bars = true,
                )
                GroupDivider()
                SidesBlock(
                    stringResource(Res.string.trends_high_title),
                    stringResource(Res.string.trends_high_text, RidingTrends.MIN_SIDE_CURVES),
                    labels, buckets, SideTrend::high,
                )
                GroupDivider()
                SidesBlock(
                    stringResource(Res.string.trends_typical_title), stringResource(Res.string.trends_typical_text),
                    labels, buckets, SideTrend::typical,
                )
                GroupDivider()
                MetricBlock(
                    stringResource(Res.string.trends_slowing_title), stringResource(Res.string.trends_slowing_text),
                    labels, listOf(buckets.map { it.leanedSlowing }), { "${(it * 100).roundToInt()}%" },
                )
                GroupDivider()
                val comma = decimalComma()
                MetricBlock(
                    stringResource(Res.string.trends_changes_title), stringResource(Res.string.trends_changes_text),
                    labels, listOf(buckets.map { it.corrections }), { oneDecimal(it, comma) },
                )
            }
        }
        if (result.leftOut > 0) Muted(pluralStringResource(Res.plurals.trends_left_out, result.leftOut, result.leftOut))
        if (result.setAside > 0) {
            Muted(pluralStringResource(Res.plurals.trends_set_aside, result.setAside, result.setAside, RidingTrends.MAX_PLAUSIBLE_LEAN))
        }
    }
}

/** Left and right of one lean figure: two series, told apart by shape as well as colour. */
@Composable
private fun SidesBlock(title: String, text: String, labels: List<String>, buckets: List<TrendBucket>, value: (SideTrend) -> Int?) {
    MetricBlock(
        title, text, labels,
        listOf(buckets.map { b -> value(b.left)?.toDouble() }, buckets.map { b -> value(b.right)?.toDouble() }),
        { "${it.roundToInt()}°" },
    )
}

/**
 * One figure: its title, what it means, the chart and the latest value. [series] holds one list
 * (or two: left and right) with a value per period, null where the period cannot tell.
 */
@Composable
private fun MetricBlock(
    title: String,
    text: String,
    labels: List<String>,
    series: List<List<Double?>>,
    label: (Double) -> String,
    bars: Boolean = false,
) {
    // The explanation sits behind the (i) (#522): the last value and the chart come first.
    var info by remember { mutableStateOf(false) }
    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            title = { Text(title) },
            text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { info = false }) { Text(stringResource(Res.string.close)) } },
        )
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            InfoButton(title) { info = true }
        }
        val values = series.flatten().filterNotNull()
        if (values.isEmpty()) {
            Muted(stringResource(Res.string.trends_missing))
            return@Column
        }
        val latest = series.map { s -> s.lastOrNull { it != null }?.let(label) ?: "–" }
        val latestLine = if (series.size == 2) {
            stringResource(Res.string.trends_latest_sides, latest[0], latest[1])
        } else stringResource(Res.string.trends_latest, latest[0])
        val description = stringResource(Res.string.trends_chart_description, title, labels.first(), labels.last()) + ". " + latestLine
        val first = MaterialTheme.colorScheme.primary
        val second = MaterialTheme.colorScheme.tertiary
        Text(latestLine, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 12.dp))
        TrendLines(series, labels, label, first, second, bars, Modifier.padding(end = 12.dp).semantics { contentDescription = description })
        if (series.size == 2) Legend(first, second)
    }
}

/** "● Left  ○ Right" in the colours and shapes of the two series. */
@Composable
private fun Legend(first: Color, second: Color) {
    val text = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val left = stringResource(Res.string.lean_left)
    val right = stringResource(Res.string.lean_right)
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val style = TextStyle(color = ink, fontSize = 12.sp)
        val r = 4.dp.toPx()
        val cy = size.height / 2
        drawCircle(first, r, Offset(r, cy))
        val l = text.measure(left, style)
        drawText(l, topLeft = Offset(r * 3, cy - l.size.height / 2f))
        val x = r * 3 + l.size.width + 16.dp.toPx()
        drawCircle(second, r, Offset(x + r, cy), style = Stroke(1.5.dp.toPx()))
        val rt = text.measure(right, style)
        drawText(rt, topLeft = Offset(x + r * 3, cy - rt.size.height / 2f))
    }
}

/**
 * The periods from oldest (left) to newest (right), the lowest and highest value at the side and
 * the first and last period below. The first series is solid with filled dots (or bars), the
 * second dashed with rings, so they differ by shape too. A period with no value leaves a gap.
 */
@Composable
private fun TrendLines(
    series: List<List<Double?>>,
    labels: List<String>,
    label: (Double) -> String,
    first: Color,
    second: Color,
    bars: Boolean,
    modifier: Modifier = Modifier,
) {
    val text = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth().height(112.dp)) {
        val style = TextStyle(color = ink, fontSize = 11.sp)
        val values = series.flatten().filterNotNull()
        val lo = if (bars) 0.0 else values.min()
        val hi = values.max()
        val loText = text.measure(label(lo), style)
        val hiText = text.measure(label(hi), style)
        val firstText = text.measure(labels.first(), style)
        val lastText = text.measure(labels.last(), style)
        val gutter = maxOf(loText.size.width, hiText.size.width) + 8.dp.toPx()
        val r = 3.5.dp.toPx()
        val top = r * 2
        val bottom = size.height - firstText.size.height - r * 2
        val left = gutter + r * 2
        val right = size.width - r * 2
        val n = labels.size
        fun y(v: Double) = if (hi == lo) (top + bottom) / 2 else (bottom - (v - lo) / (hi - lo) * (bottom - top)).toFloat()
        fun x(i: Int) = if (n == 1) (left + right) / 2 else left + i * (right - left) / (n - 1)
        drawText(hiText, topLeft = Offset(0f, y(hi) - hiText.size.height / 2f))
        if (hi != lo) drawText(loText, topLeft = Offset(0f, y(lo) - loText.size.height / 2f))
        for (v in listOf(lo, hi).distinct()) drawLine(grid, Offset(left, y(v)), Offset(right, y(v)), 1.dp.toPx())
        drawText(firstText, topLeft = Offset(left - r, size.height - firstText.size.height))
        if (n > 1) drawText(lastText, topLeft = Offset(right - lastText.size.width + r, size.height - lastText.size.height))
        series.forEachIndexed { s, points ->
            val color = if (s == 0) first else second
            if (bars) {
                val w = ((right - left) / n * 0.5f).coerceIn(2.dp.toPx(), 16.dp.toPx())
                points.forEachIndexed { i, v ->
                    if (v != null) drawRect(color, Offset(x(i) - w / 2, y(v)), Size(w, bottom - y(v)))
                }
            } else {
                drawSeries(points, ::x, ::y, color, dashed = s == 1, ring = s == 1, r = r)
            }
        }
    }
}

private fun DrawScope.drawSeries(
    points: List<Double?>,
    x: (Int) -> Float,
    y: (Double) -> Float,
    color: Color,
    dashed: Boolean,
    ring: Boolean,
    r: Float,
) {
    // Lines only between neighbouring periods that both have a value: a gap is not drawn over.
    val path = Path()
    points.forEachIndexed { i, v ->
        if (v == null) return@forEachIndexed
        if (i > 0 && points[i - 1] != null) path.lineTo(x(i), y(v)) else path.moveTo(x(i), y(v))
    }
    drawPath(
        path, color,
        style = Stroke(
            2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round,
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null,
        ),
    )
    points.forEachIndexed { i, v ->
        if (v == null) return@forEachIndexed
        if (ring) drawCircle(color, r, Offset(x(i), y(v)), style = Stroke(1.5.dp.toPx())) else drawCircle(color, r, Offset(x(i), y(v)))
    }
}

/** "2/11" for a week (its Monday), "Nov 26" for a month. */
@Composable
private fun periodLabel(start: Long, span: TrendSpan): String {
    val (d, m, y) = civilDate(start)
    return when (span) {
        TrendSpan.WEEK -> "$d/$m"
        TrendSpan.MONTH -> "${monthShort(m)} ${y % 100}"
    }
}

private fun oneDecimal(x: Double, comma: Boolean): String {
    val text = "${(x * 10).roundToInt() / 10.0}"
    return if (comma) text.replace('.', ',') else text
}

@Composable
private fun Muted(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
