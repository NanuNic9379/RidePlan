package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.log.CurvePassage
import io.github.nanunic9379.rideplan.log.CurveSheet
import io.github.nanunic9379.rideplan.log.CurveStat
import io.github.nanunic9379.rideplan.log.OutingCompare
import io.github.nanunic9379.rideplan.log.OutingFacts
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.curve_history_chart_decel
import io.github.nanunic9379.rideplan.resources.curve_history_chart_description
import io.github.nanunic9379.rideplan.resources.curve_history_chart_ends
import io.github.nanunic9379.rideplan.resources.curve_history_chart_from
import io.github.nanunic9379.rideplan.resources.curve_history_chart_lean
import io.github.nanunic9379.rideplan.resources.curve_history_chart_speed
import io.github.nanunic9379.rideplan.resources.curve_history_columns
import io.github.nanunic9379.rideplan.resources.curve_history_decel_low
import io.github.nanunic9379.rideplan.resources.curve_history_found
import io.github.nanunic9379.rideplan.resources.curve_history_passages
import io.github.nanunic9379.rideplan.resources.curve_history_this
import io.github.nanunic9379.rideplan.resources.curve_history_title
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The same curve over time (#296 E4): every recorded passage of the ride through it, oldest
 * first, with its greatest lean, slowest speed and deceleration into it. From
 * [OutingCompare.MIN_PASSAGES_LIST] passages a list, from [OutingCompare.MIN_PASSAGES_CHART] a
 * small chart of each figure. It describes, it never scores: no "better", no red.
 */
@Composable
internal fun CurveHistorySection(curve: CurveStat, track: OutingTrack, tracks: List<OutingTrack>) {
    val passages = remember(curve, track, tracks) { OutingCompare.passages(curve, track, tracks) }
    if (!OutingCompare.listable(passages)) return
    val units = LocalUnits.current
    SectionLabel(stringResource(Res.string.curve_history_title))
    Note(
        pluralStringResource(Res.plurals.curve_history_passages, passages.size, passages.size) + ". " +
            stringResource(Res.string.curve_history_found, OutingFacts.SAME_CURVE_M.roundToInt()),
    )
    Note(stringResource(Res.string.curve_history_columns))
    RowGroup {
        passages.forEachIndexed { i, p ->
            if (i > 0) GroupDivider()
            PassageRow(p, units)
        }
    }
    if (!OutingCompare.chartable(passages)) {
        Note(stringResource(Res.string.curve_history_chart_from, OutingCompare.MIN_PASSAGES_CHART))
        return
    }
    val current = passages.indexOfFirst { it.current }
    val line = MaterialTheme.colorScheme.primary
    val speedUnit = if (units == Units.MILES) "mph" else "km/h"
    val description = stringResource(Res.string.curve_history_chart_description)
    Column(Modifier.fillMaxWidth().semantics { contentDescription = description }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(stringResource(Res.string.curve_history_chart_lean))
        MiniTrend(passages.map { it.maxLean.toDouble() }, current, line) { "${it.roundToInt()}°" }
        FieldLabel(stringResource(Res.string.curve_history_chart_speed, speedUnit))
        MiniTrend(passages.map { Measures.speed(it.minKmh.toDouble(), units).toDouble() }, current, line) { "${it.roundToInt()}" }
        FieldLabel(stringResource(Res.string.curve_history_chart_decel))
        MiniTrend(passages.map { it.decel }, current, line) { "${(it * 10).roundToInt() / 10.0}" }
    }
    Note(stringResource(Res.string.curve_history_chart_ends))
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun PassageRow(p: CurvePassage, units: Units) {
    val decel = if (p.decel >= CurveSheet.MIN_BRAKE) "${p.decel} m/s²"
    else stringResource(Res.string.curve_history_decel_low, "${CurveSheet.MIN_BRAKE}")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(dateText(p.day), style = MaterialTheme.typography.bodyLarge)
            if (p.current) {
                Text(stringResource(Res.string.curve_history_this), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            "${p.maxLean}° · ${Measures.speedText(p.minKmh.toDouble(), units)} · $decel",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/**
 * One figure per passage, evenly spaced from oldest (left) to newest (right), joined by a thin
 * line; the lowest and highest value written at the side. The passage of this outing has a ring.
 */
@Composable
private fun MiniTrend(values: List<Double>, current: Int, color: Color, label: (Double) -> String) {
    val text = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val paper = MaterialTheme.colorScheme.surface
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        val style = TextStyle(color = ink, fontSize = 11.sp)
        val lo = values.min()
        val hi = values.max()
        val loText = text.measure(label(lo), style)
        val hiText = text.measure(label(hi), style)
        val gutter = maxOf(loText.size.width, hiText.size.width) + 8.dp.toPx()
        val r = 4.dp.toPx()
        val top = r * 2
        val bottom = size.height - r * 2
        val left = gutter + r * 2
        val right = size.width - r * 2
        fun y(v: Double) = if (hi == lo) (top + bottom) / 2 else (bottom - (v - lo) / (hi - lo) * (bottom - top)).toFloat()
        fun x(i: Int) = if (values.size == 1) (left + right) / 2 else left + i * (right - left) / (values.size - 1)
        drawText(hiText, topLeft = Offset(0f, y(hi) - hiText.size.height / 2f))
        if (hi != lo) drawText(loText, topLeft = Offset(0f, y(lo) - loText.size.height / 2f))
        for (v in listOf(lo, hi).distinct()) {
            drawLine(grid, Offset(left, y(v)), Offset(right, y(v)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
        }
        val path = Path().apply { values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        values.forEachIndexed { i, v ->
            val c = Offset(x(i), y(v))
            if (i == current) {
                drawCircle(paper, r * 1.6f, c)
                drawCircle(color, r * 1.6f, c, style = Stroke(2.dp.toPx()))
            }
            drawCircle(color, r, c)
        }
    }
}
