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
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.profile.HistoryFigures
import io.github.nanunic9379.rideplan.profile.HistoryFilter
import io.github.nanunic9379.rideplan.profile.MetricTrend
import io.github.nanunic9379.rideplan.profile.MonthHistory
import io.github.nanunic9379.rideplan.profile.Outing
import io.github.nanunic9379.rideplan.profile.SurfaceFilter
import io.github.nanunic9379.rideplan.profile.TechniqueMetric
import io.github.nanunic9379.rideplan.profile.TechniqueTrend
import io.github.nanunic9379.rideplan.profile.TechniqueTrendResult
import io.github.nanunic9379.rideplan.profile.TrendVerdict
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.filter_any
import io.github.nanunic9379.rideplan.resources.filter_bike
import io.github.nanunic9379.rideplan.resources.history_curves
import io.github.nanunic9379.rideplan.resources.history_curves_missing
import io.github.nanunic9379.rideplan.resources.history_lean_title
import io.github.nanunic9379.rideplan.resources.history_none
import io.github.nanunic9379.rideplan.resources.history_outings
import io.github.nanunic9379.rideplan.resources.history_partial
import io.github.nanunic9379.rideplan.resources.history_scope
import io.github.nanunic9379.rideplan.resources.history_time_missing
import io.github.nanunic9379.rideplan.resources.stats_time
import io.github.nanunic9379.rideplan.resources.surface_title
import io.github.nanunic9379.rideplan.resources.surface_unknown
import io.github.nanunic9379.rideplan.resources.trend_based_on
import io.github.nanunic9379.rideplan.resources.trend_bike_unknown
import io.github.nanunic9379.rideplan.resources.trend_braking_text
import io.github.nanunic9379.rideplan.resources.trend_braking_title
import io.github.nanunic9379.rideplan.resources.trend_chart_description
import io.github.nanunic9379.rideplan.resources.trend_chart_ends
import io.github.nanunic9379.rideplan.resources.trend_consistency_text
import io.github.nanunic9379.rideplan.resources.trend_consistency_title
import io.github.nanunic9379.rideplan.resources.trend_improving
import io.github.nanunic9379.rideplan.resources.trend_intro
import io.github.nanunic9379.rideplan.resources.trend_left_out
import io.github.nanunic9379.rideplan.resources.trend_metric_missing
import io.github.nanunic9379.rideplan.resources.trend_needed
import io.github.nanunic9379.rideplan.resources.trend_rule
import io.github.nanunic9379.rideplan.resources.trend_scope
import io.github.nanunic9379.rideplan.resources.trend_smooth_text
import io.github.nanunic9379.rideplan.resources.trend_smooth_title
import io.github.nanunic9379.rideplan.resources.trend_speed_text
import io.github.nanunic9379.rideplan.resources.trend_speed_title
import io.github.nanunic9379.rideplan.resources.trend_stable
import io.github.nanunic9379.rideplan.resources.trend_unclear
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.trend_verdict
import io.github.nanunic9379.rideplan.resources.trend_worsening
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The bike and road surface filters shared by the month-by-month history and the technique trend (#296 E5). */
@Composable
internal fun HistoryFilters(bikes: List<String>, filter: HistoryFilter, onChange: (HistoryFilter) -> Unit) {
    Note(stringResource(Res.string.history_scope))
    if (bikes.isNotEmpty()) {
        FieldLabel(stringResource(Res.string.filter_bike))
        val choices = listOf(null) + bikes
        ChoiceGrid(
            choices.map { it ?: stringResource(Res.string.filter_any) },
            choices.indexOfFirst { if (it == null) filter.bike == null else filter.bike.equals(it, ignoreCase = true) },
        ) { onChange(filter.copy(bike = choices[it])) }
    }
    FieldLabel(stringResource(Res.string.surface_title))
    ChoiceGrid(
        SurfaceFilter.entries.map { f ->
            when (f) {
                SurfaceFilter.ANY -> stringResource(Res.string.filter_any)
                SurfaceFilter.UNSPECIFIED -> stringResource(Res.string.surface_unknown)
                else -> stringResource(surfaceText(f.surface))
            }
        },
        SurfaceFilter.entries.indexOf(filter.surface),
    ) { onChange(filter.copy(surface = SurfaceFilter.entries[it])) }
}

/**
 * Month by month (#296 E5): outings, distance, riding time, curves and the greatest lean of each
 * curve in the bands of the lean scale. A figure the recordings cannot give is said to be missing,
 * never shown as 0, and a partial one says how many outings it comes from.
 */
@Composable
internal fun HistorySection(months: List<MonthHistory>) {
    if (months.isEmpty()) {
        Note(stringResource(Res.string.history_none))
        return
    }
    RowGroup {
        months.forEachIndexed { i, m ->
            if (i > 0) GroupDivider()
            MonthBlock(m)
        }
    }
}

@Composable
private fun MonthBlock(m: MonthHistory) {
    val f = m.figures
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${monthLong(m.month)} ${m.year}", style = MaterialTheme.typography.titleMedium)
        Text(
            pluralStringResource(Res.plurals.history_outings, f.outings, f.outings) + " · " + distanceText(f.km),
            style = MaterialTheme.typography.bodyMedium,
        )
        Note(
            f.ridingS?.let { stringResource(Res.string.stats_time, durationText(it.toDouble())) + partial(f.timedOutings, f) }
                ?: stringResource(Res.string.history_time_missing),
        )
        Note(
            f.curves?.let { pluralStringResource(Res.plurals.history_curves, it, it) + partial(f.leanOutings, f) }
                ?: stringResource(Res.string.history_curves_missing),
        )
        val bands = f.leanBands
        if (bands != null && bands.sum() > 0) {
            FieldLabel(stringResource(Res.string.history_lean_title))
            Distribution(bands)
        }
    }
}

/** " (from 2 of 3 outings)" when a figure does not cover every outing of the month. */
@Composable
private fun partial(from: Int, f: HistoryFigures): String =
    if (from < f.outings) " (" + stringResource(Res.string.history_partial, from, f.outings) + ")" else ""

/**
 * The technique trend (#296): per metric, the value of each outing with its trend line and a
 * plain verdict. Only from good recordings, like with like, and only once there are enough.
 * Computed off the main thread: matching curves across outings takes a moment.
 */
@Composable
internal fun TechniqueTrendSection(outings: List<Outing>, filter: HistoryFilter) {
    val result by produceState<TechniqueTrendResult?>(null, outings, filter) {
        value = withContext(Dispatchers.Default) { TechniqueTrend.of(outings, filter) }
    }
    val r = result
    // The verdicts come first (#522); what the trend is and what it uses follow them.
    if (r == null || r.needed > 0) {
        Note(stringResource(Res.string.trend_intro))
        Note(stringResource(Res.string.trend_scope))
    }
    if (r == null) return
    if (r.needed > 0) {
        Text(
            pluralStringResource(Res.plurals.trend_needed, r.needed, r.needed, r.qualifying, TechniqueTrend.MIN_OUTINGS),
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    Text(
        pluralStringResource(
            Res.plurals.trend_based_on, r.qualifying, r.qualifying,
            r.bike ?: stringResource(Res.string.trend_bike_unknown),
            stringResource(surfaceText(r.surface)),
        ),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (r.leftOut > 0) Note(pluralStringResource(Res.plurals.trend_left_out, r.leftOut, r.leftOut))
    RowGroup {
        r.metrics.forEachIndexed { i, m ->
            if (i > 0) GroupDivider()
            MetricBlock(m)
        }
    }
    Note(stringResource(Res.string.trend_intro))
    Note(stringResource(Res.string.trend_scope))
    Note(stringResource(Res.string.trend_chart_ends))
    Note(stringResource(Res.string.trend_rule))
}

@Composable
private fun MetricBlock(m: MetricTrend) {
    val title = stringResource(metricTitle(m.metric))
    // What the figure means is behind the (i) (#522): the title, the verdict and the chart come first.
    var info by remember { mutableStateOf(false) }
    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            title = { Text(title) },
            text = { Text(stringResource(metricText(m.metric)), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { info = false }) { Text(stringResource(Res.string.close)) } },
        )
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            InfoButton(title) { info = true }
        }
        val fit = m.fit
        val verdict = m.verdict
        if (fit == null || verdict == null) {
            Note(pluralStringResource(Res.plurals.trend_metric_missing, m.missing, m.missing))
            return@Column
        }
        val comma = decimalComma()
        val label = { v: Double -> metricValue(m.metric, v, comma) }
        val verdictLine = stringResource(Res.string.trend_verdict, stringResource(verdictText(verdict)))
        val description = stringResource(
            Res.string.trend_chart_description, title,
            label(fit.at(0)), label(fit.at(m.points.size - 1)), verdictLine,
        )
        Text(verdictLine, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 12.dp))
        TrendChart(m.points.map { it.value }, fit::at, label, Modifier.padding(end = 12.dp).semantics { contentDescription = description })
    }
}

private fun metricTitle(m: TechniqueMetric): StringResource = when (m) {
    TechniqueMetric.SMOOTHNESS -> Res.string.trend_smooth_title
    TechniqueMetric.CONSISTENCY -> Res.string.trend_consistency_title
    TechniqueMetric.SPEED_SET_BEFORE -> Res.string.trend_speed_title
    TechniqueMetric.BRAKING_BEFORE_LEAN -> Res.string.trend_braking_title
}

private fun metricText(m: TechniqueMetric): StringResource = when (m) {
    TechniqueMetric.SMOOTHNESS -> Res.string.trend_smooth_text
    TechniqueMetric.CONSISTENCY -> Res.string.trend_consistency_text
    TechniqueMetric.SPEED_SET_BEFORE -> Res.string.trend_speed_text
    TechniqueMetric.BRAKING_BEFORE_LEAN -> Res.string.trend_braking_text
}

private fun verdictText(v: TrendVerdict): StringResource = when (v) {
    TrendVerdict.IMPROVING -> Res.string.trend_improving
    TrendVerdict.STABLE -> Res.string.trend_stable
    TrendVerdict.WORSENING -> Res.string.trend_worsening
    TrendVerdict.UNCLEAR -> Res.string.trend_unclear
}

/** "1.5" corrections, "2.5°" from the usual lean, "92%" of the entry speed or of the curves. */
internal fun metricValue(m: TechniqueMetric, v: Double, comma: Boolean): String {
    fun oneDecimal(x: Double): String {
        val text = "${(x * 10).roundToInt() / 10.0}"
        return if (comma) text.replace('.', ',') else text
    }
    return when (m) {
        TechniqueMetric.SMOOTHNESS -> oneDecimal(v)
        TechniqueMetric.CONSISTENCY -> oneDecimal(v) + "°"
        TechniqueMetric.SPEED_SET_BEFORE, TechniqueMetric.BRAKING_BEFORE_LEAN -> "${(v * 100).roundToInt()}%"
    }
}

/**
 * The value of each outing as a dot, evenly spaced from oldest (left) to newest (right), and the
 * trend line dashed across them. Neutral colours: the dots in the brand colour, the line in the
 * text colour and dashed, so the two differ by shape too. The lowest and highest value at the side.
 */
@Composable
private fun TrendChart(values: List<Double>, line: (Int) -> Double, label: (Double) -> String, modifier: Modifier = Modifier) {
    val text = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val dot = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().height(96.dp)) {
        val style = TextStyle(color = ink, fontSize = 11.sp)
        val ends = listOf(line(0), line(values.size - 1))
        val lo = (values + ends).min()
        val hi = (values + ends).max()
        val loText = text.measure(label(lo), style)
        val hiText = text.measure(label(hi), style)
        val gutter = maxOf(loText.size.width, hiText.size.width) + 8.dp.toPx()
        val r = 3.5.dp.toPx()
        val top = r * 2
        val bottom = size.height - r * 2
        val left = gutter + r * 2
        val right = size.width - r * 2
        fun y(v: Double) = if (hi == lo) (top + bottom) / 2 else (bottom - (v - lo) / (hi - lo) * (bottom - top)).toFloat()
        fun x(i: Int) = if (values.size == 1) (left + right) / 2 else left + i * (right - left) / (values.size - 1)
        drawText(hiText, topLeft = Offset(0f, y(hi) - hiText.size.height / 2f))
        if (hi != lo) drawText(loText, topLeft = Offset(0f, y(lo) - loText.size.height / 2f))
        for (v in listOf(lo, hi).distinct()) {
            drawLine(grid, Offset(left, y(v)), Offset(right, y(v)), 1.dp.toPx())
        }
        val trend = Path().apply {
            moveTo(x(0), y(ends[0]))
            lineTo(x(values.size - 1), y(ends[1]))
        }
        drawPath(
            trend, ink,
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
        )
        values.forEachIndexed { i, v -> drawCircle(dot, r, Offset(x(i), y(v))) }
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
