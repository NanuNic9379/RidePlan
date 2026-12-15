package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.log.ChartPalette
import io.github.nanunic9379.rideplan.log.ChartMarks
import io.github.nanunic9379.rideplan.log.CurveNote
import io.github.nanunic9379.rideplan.log.CurveSheet
import io.github.nanunic9379.rideplan.log.CurveStat
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.Origin
import io.github.nanunic9379.rideplan.log.TrackCodec
import io.github.nanunic9379.rideplan.log.TrackLayout
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.TonalAction
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.curve_axis_decel
import io.github.nanunic9379.rideplan.resources.curve_chart_description
import io.github.nanunic9379.rideplan.resources.curve_chart_note
import io.github.nanunic9379.rideplan.resources.curve_decel_none
import io.github.nanunic9379.rideplan.resources.curve_duration
import io.github.nanunic9379.rideplan.resources.curve_hide_details
import io.github.nanunic9379.rideplan.resources.curve_show_details
import io.github.nanunic9379.rideplan.resources.curve_entry
import io.github.nanunic9379.rideplan.resources.curve_exit
import io.github.nanunic9379.rideplan.resources.curve_key_decel
import io.github.nanunic9379.rideplan.resources.curve_key_line
import io.github.nanunic9379.rideplan.resources.curve_key_values
import io.github.nanunic9379.rideplan.resources.curve_lateral
import io.github.nanunic9379.rideplan.resources.curve_lateral_value
import io.github.nanunic9379.rideplan.resources.curve_mark_decel
import io.github.nanunic9379.rideplan.resources.curve_mark_entry
import io.github.nanunic9379.rideplan.resources.curve_mark_exit
import io.github.nanunic9379.rideplan.resources.curve_mark_slowest
import io.github.nanunic9379.rideplan.resources.curve_marks_missing
import io.github.nanunic9379.rideplan.resources.curve_max_lean
import io.github.nanunic9379.rideplan.resources.curve_next
import io.github.nanunic9379.rideplan.resources.curve_not_saved
import io.github.nanunic9379.rideplan.resources.curve_note_gps
import io.github.nanunic9379.rideplan.resources.curve_note_gps_gap
import io.github.nanunic9379.rideplan.resources.curve_note_sensors
import io.github.nanunic9379.rideplan.resources.curve_note_short
import io.github.nanunic9379.rideplan.resources.curve_origin_calculated
import io.github.nanunic9379.rideplan.resources.curve_origin_estimated
import io.github.nanunic9379.rideplan.resources.curve_origin_measured
import io.github.nanunic9379.rideplan.resources.curve_origins
import io.github.nanunic9379.rideplan.resources.curve_previous
import io.github.nanunic9379.rideplan.resources.curve_quality_good
import io.github.nanunic9379.rideplan.resources.curve_seconds
import io.github.nanunic9379.rideplan.resources.curve_section_chart
import io.github.nanunic9379.rideplan.resources.curve_section_curve
import io.github.nanunic9379.rideplan.resources.curve_section_recording
import io.github.nanunic9379.rideplan.resources.curve_section_speed
import io.github.nanunic9379.rideplan.resources.curve_side
import io.github.nanunic9379.rideplan.resources.curve_slowest
import io.github.nanunic9379.rideplan.resources.lean_before
import io.github.nanunic9379.rideplan.resources.lean_brake
import io.github.nanunic9379.rideplan.resources.lean_brake_value
import io.github.nanunic9379.rideplan.resources.lean_chart_lean
import io.github.nanunic9379.rideplan.resources.lean_chart_speed
import io.github.nanunic9379.rideplan.resources.lean_corrections
import io.github.nanunic9379.rideplan.resources.lean_inside
import io.github.nanunic9379.rideplan.resources.lean_left
import io.github.nanunic9379.rideplan.resources.lean_mean
import io.github.nanunic9379.rideplan.resources.lean_no
import io.github.nanunic9379.rideplan.resources.lean_physics
import io.github.nanunic9379.rideplan.resources.lean_reopen
import io.github.nanunic9379.rideplan.resources.lean_reopen_never
import io.github.nanunic9379.rideplan.resources.lean_reopen_value
import io.github.nanunic9379.rideplan.resources.lean_right
import io.github.nanunic9379.rideplan.resources.lean_trail
import io.github.nanunic9379.rideplan.resources.lean_yes
import io.github.nanunic9379.rideplan.resources.outing_curve_number
import io.github.nanunic9379.rideplan.resources.outing_point_lean_left
import io.github.nanunic9379.rideplan.resources.outing_point_lean_right
import io.github.nanunic9379.rideplan.resources.outing_show_on_track
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Brand
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/**
 * The sheet of one curve (#296 C1-C2): every figure with its unit and where it comes from, a chart
 * of lean, speed and deceleration with the entry, slowest point, exit and strongest slowing down
 * marked, and how well the curve was recorded. Plain words, no grades: it describes, never judges.
 */
@Composable
fun CurveSheetPage(store: ProfileStore, rides: RideScreenState, rideId: String, day: Long, number: Int) {
    val track = store.data.track(rideId, day)
    val curves = remember(track?.lean) { TrackLayout.numbered(track?.lean?.curves.orEmpty()) }
    val c = curves.getOrNull(number - 1)
    if (track == null || c == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val units = LocalUnits.current
    var explain by remember { mutableStateOf<Explain?>(null) }
    // Lean and speed first (#522): the chart, the sources and the other passages are one tap away.
    var details by remember(rideId, day, number) { mutableStateOf(false) }
    explain?.let { ExplainDialog(it) { explain = null } }
    val hasRoad = remember(track) { track.decoded().size >= 2 }
    // Previous and next replace this sheet, so back still goes to the outing.
    fun go(n: Int) { rides.stack = rides.stack.dropLast(1) + Dest.Curve(rideId, day, n) }

    SubPage(stringResource(Res.string.outing_curve_number, number), onBack = { rides.back() }) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { go(number - 1) }, enabled = number > 1, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(AppIcons.Back, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(stringResource(Res.string.curve_previous))
            }
            TextButton(onClick = { go(number + 1) }, enabled = number < curves.size, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(Res.string.curve_next))
                Spacer(Modifier.size(6.dp))
                Icon(AppIcons.Chevron, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        if (hasRoad) {
            TonalAction(AppIcons.Map, stringResource(Res.string.outing_show_on_track), {
                // Back to the outing, past its curves and lean pages (#519), which frames this curve on its map once.
                val at = rides.stack.indexOfLast { it is Dest.Outing && it.rideId == rideId && it.day == day }
                rides.stack = (if (at >= 0) rides.stack.take(at + 1) else rides.stack.dropLast(1)).map {
                    if (it is Dest.Outing && it.rideId == rideId && it.day == day) it.copy(focus = number) else it
                }
            }, Modifier.fillMaxWidth())
        }

        SectionLabel(stringResource(Res.string.curve_section_curve))
        RowGroup {
            Figure(stringResource(Res.string.curve_side), stringResource(if (c.right) Res.string.lean_right else Res.string.lean_left), Origin.ESTIMATED.takeIf { details })
            GroupDivider()
            Figure(stringResource(Res.string.curve_duration), stringResource(Res.string.curve_seconds, "${c.durS}".dec()), Origin.ESTIMATED.takeIf { details })
            GroupDivider()
            Figure(stringResource(Res.string.curve_max_lean), "${c.absLean}°", Origin.ESTIMATED.takeIf { details })
            GroupDivider()
            Figure(stringResource(Res.string.lean_mean), "${abs(c.meanLean)}°".dec(), Origin.ESTIMATED.takeIf { details })
            GroupDivider()
            Figure(stringResource(Res.string.lean_physics), "${abs(c.physicsLean)}°".dec(), Origin.CALCULATED.takeIf { details }) { explain = Explain.PHYSICS }
            GroupDivider()
            Figure(stringResource(Res.string.lean_corrections), "${c.corrections}", Origin.ESTIMATED.takeIf { details }) { explain = Explain.CORRECTIONS }
        }

        SectionLabel(stringResource(Res.string.curve_section_speed))
        RowGroup {
            Figure(stringResource(Res.string.curve_entry), Measures.speedText(c.entryKmh.toDouble(), units), Origin.MEASURED.takeIf { details })
            GroupDivider()
            Figure(stringResource(Res.string.curve_slowest), Measures.speedText(c.apexKmh.toDouble(), units), Origin.MEASURED.takeIf { details })
            GroupDivider()
            Figure(stringResource(Res.string.curve_exit), Measures.speedText(c.exitKmh.toDouble(), units), Origin.MEASURED.takeIf { details })
            GroupDivider()
            val brake = if (c.brake >= CurveSheet.MIN_BRAKE) {
                val at = c.brakeAt ?: 0.0
                stringResource(
                    Res.string.lean_brake_value,
                    "${c.brake}".dec(),
                    if (at < 0) stringResource(Res.string.lean_before, "${-at}".dec()) else stringResource(Res.string.lean_inside, "$at".dec()),
                )
            } else stringResource(Res.string.curve_decel_none, "${CurveSheet.MIN_BRAKE}".dec())
            Figure(stringResource(Res.string.lean_brake), brake, Origin.CALCULATED.takeIf { details }) { explain = Explain.BRAKE }
            GroupDivider()
            val lateral = c.lateral
            Figure(
                stringResource(Res.string.curve_lateral),
                lateral?.let { stringResource(Res.string.curve_lateral_value, "$it".dec(), "${CurveSheet.inG(it)}".dec()) } ?: "–",
                Origin.CALCULATED.takeIf { details },
                note = if (lateral == null) stringResource(Res.string.curve_not_saved) else null,
            ) { explain = Explain.LATERAL }
            GroupDivider()
            Figure(stringResource(Res.string.lean_trail), stringResource(if (c.trailBraking) Res.string.lean_yes else Res.string.lean_no), Origin.CALCULATED.takeIf { details }) { explain = Explain.TRAIL }
            GroupDivider()
            Figure(
                stringResource(Res.string.lean_reopen),
                c.reopenS?.let { stringResource(Res.string.lean_reopen_value, "$it".dec()) } ?: stringResource(Res.string.lean_reopen_never),
                Origin.CALCULATED.takeIf { details },
            ) { explain = Explain.REOPEN }
        }

        DetailsToggle(stringResource(if (details) Res.string.curve_hide_details else Res.string.curve_show_details)) { details = !details }
        if (details) {
            Text(stringResource(Res.string.curve_origins), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionLabel(stringResource(Res.string.curve_section_chart))
            CurveCharts(c, units)

            RecordingOfCurve(c, track) { explain = Explain.CURVE_QUALITY }

            // Every passage through this curve on the ride's recorded outings (#296 E4).
            CurveHistorySection(c, track, store.data.tracks)
        }
    }
}

/** A decimal written with the language's separator (5,5 in it/de/es/fr). */
@Composable
private fun String.dec(): String = if (decimalComma()) replace('.', ',') else this

/** One figure: its name, where it comes from, its value with the unit, and an (i) when it has one. */
@Composable
private fun Figure(label: String, value: String, origin: Origin?, note: String? = null, info: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            // The (i) sits right after the label, so the values stay in one column at the row end.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
                if (info != null) InfoButton(label, info)
            }
            if (origin != null) Text(origin.label(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 220.dp))
    }
}

@Composable
private fun Origin.label(): String = stringResource(
    when (this) {
        Origin.MEASURED -> Res.string.curve_origin_measured
        Origin.CALCULATED -> Res.string.curve_origin_calculated
        Origin.ESTIMATED -> Res.string.curve_origin_estimated
    },
)

/** Colours of the three traces: readable on both themes, none of them a warning red; the light ones are the PDF report's ([ChartPalette]). */
@Composable
private fun traceColors(): Triple<Color, Color, Color> {
    val dark = darkSurface()
    return Triple(
        MaterialTheme.colorScheme.primary,
        if (dark) Brand.Sky else Color(ChartPalette.SPEED),
        if (dark) Color(0xFFB9A6F2) else Color(ChartPalette.DECEL),
    )
}

/**
 * Lean (°, right above zero), speed and deceleration from the GPS speed through the curve, on a
 * shared time axis in seconds from the entry, with the four markers. Below it, the key values as
 * text, so the chart is not the only way to read them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurveCharts(c: CurveStat, units: Units) {
    val lean = remember(c) { TrackCodec.decodeSeries(c.leanSeries) }
    val kmh = remember(c) { TrackCodec.decodeSeries(c.kmhSeries) }
    val n = minOf(lean.size, kmh.size)
    if (n < 2) {
        Text("–", style = MaterialTheme.typography.bodyLarge)
        return
    }
    val marks = remember(c) { CurveSheet.marks(c, kmh, n) }
    val decel = remember(c) { CurveSheet.deceleration(kmh.take(n)) }
    val speed = kmh.take(n).map { Measures.speed(it.toDouble(), units).toDouble() }
    val speedUnit = if (units == Units.MILES) "mph" else "km/h"
    val (leanColor, speedColor, decelColor) = traceColors()
    val showBrake = c.brake >= CurveSheet.MIN_BRAKE
    val shown = marks?.let { if (showBrake) it else it.copy(brake = null) }
    val entry = shown?.entry ?: 0

    val leanMax = maxOf(20.0, ceil((lean.take(n).maxOfOrNull { abs(it) } ?: 0) / 10.0) * 10)
    val sLo = floor((speed.minOrNull() ?: 0.0) / 10) * 10
    val sHi = maxOf(sLo + 10, ceil((speed.maxOrNull() ?: 0.0) / 10) * 10)
    val dMax = maxOf(1.0, ceil(decel.filterNotNull().maxOfOrNull { abs(it) } ?: 0.0))

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val description = stringResource(Res.string.curve_chart_description)
        Column(Modifier.semantics { contentDescription = description }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FieldLabel(stringResource(Res.string.lean_chart_lean) + " (°)")
            Panel(lean.take(n).map { it.toDouble() }, -leanMax, leanMax, listOf(-leanMax, 0.0, leanMax), { "${it.roundToInt()}°" }, leanColor, shown, entry, zero = true, tags = true, height = 132)
            FieldLabel(stringResource(Res.string.lean_chart_speed) + " ($speedUnit)")
            Panel(speed, sLo, sHi, listOf(sLo, (sLo + sHi) / 2, sHi), { "${it.roundToInt()}" }, speedColor, shown, entry, zero = false, tags = false, height = 96)
            FieldLabel(stringResource(Res.string.curve_axis_decel))
            Panel(decel, -dMax, dMax, listOf(-dMax, 0.0, dMax), { "${it.roundToInt()}" }, decelColor, shown, entry, zero = true, tags = false, height = 96, seconds = true)
        }
        Text(stringResource(Res.string.curve_chart_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (shown == null) {
            Text(stringResource(Res.string.curve_marks_missing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        // The markers, numbered as on the chart.
        val names = markNames(shown)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            names.forEachIndexed { i, (_, name) ->
                Text("${i + 1} · $name", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FieldLabel(stringResource(Res.string.curve_key_values), Modifier.padding(top = 8.dp))
        names.forEachIndexed { i, (index, name) ->
            val label = "${i + 1} · $name"
            val at = "${(CurveSheet.secondsFromEntry(index, entry) * 10).roundToInt() / 10.0}"
            val line = if (index == shown.brake) {
                stringResource(Res.string.curve_key_decel, label, at.dec(), "${c.brake}".dec())
            } else {
                val l = lean[index]
                val leanText = when {
                    l > 0 -> stringResource(Res.string.outing_point_lean_right, l)
                    l < 0 -> stringResource(Res.string.outing_point_lean_left, -l)
                    else -> "0°"
                }
                stringResource(Res.string.curve_key_line, label, at, leanText, Measures.speedText(kmh[index].toDouble(), units))
            }
            Text(line, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The markers in time order of their meaning: entry, slowest, exit, strongest slowing down. */
@Composable
private fun markNames(m: ChartMarks): List<Pair<Int, String>> = listOfNotNull(
    m.entry to stringResource(Res.string.curve_mark_entry),
    m.apex to stringResource(Res.string.curve_mark_slowest),
    m.exit to stringResource(Res.string.curve_mark_exit),
    m.brake?.let { it to stringResource(Res.string.curve_mark_decel) },
)

/**
 * One trace on its own axis from [lo] to [hi], with [ticks] labelled on the left. Missing values
 * leave a gap in the line. Markers are vertical lines: entry and exit solid, slowest dashed,
 * strongest slowing down dotted; [tags] numbers them at the top. [seconds] draws the time axis.
 */
@Composable
private fun Panel(
    values: List<Double?>,
    lo: Double,
    hi: Double,
    ticks: List<Double>,
    tickText: (Double) -> String,
    color: Color,
    marks: ChartMarks?,
    entry: Int,
    zero: Boolean,
    tags: Boolean,
    height: Int,
    seconds: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.labelSmall.copy(color = ink)
    val back = MaterialTheme.colorScheme.surfaceContainerLow
    val total = height + if (seconds) 18 else 0
    Canvas(Modifier.fillMaxWidth().height(total.dp)) {
        val left = 36.dp.toPx()
        val right = 8.dp.toPx()
        val top = if (tags) 16.dp.toPx() else 6.dp.toPx()
        val plotH = height.dp.toPx() - top - 6.dp.toPx()
        val w = size.width - left - right
        val count = values.size
        fun x(i: Int) = left + w * i / (count - 1).coerceAtLeast(1)
        fun y(v: Double) = top + plotH * (1 - ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f))
        drawRect(back, Offset(left, top), androidx.compose.ui.geometry.Size(w, plotH))
        for (t in ticks) {
            val yy = y(t)
            drawLine(axis, Offset(left, yy), Offset(left + w, yy), if (zero && t == 0.0) 1.5.dp.toPx() else 0.5.dp.toPx())
            label(measurer, tickText(t), small, Offset(left - 4.dp.toPx(), yy), alignRight = true)
        }
        if (marks != null) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
            val dot = PathEffect.dashPathEffect(floatArrayOf(1.5.dp.toPx(), 3.dp.toPx()))
            val list = listOfNotNull(marks.entry to null, marks.apex to dash, marks.exit to null, marks.brake?.let { it to dot })
            var lastTagX = Float.NEGATIVE_INFINITY
            var row = 0
            list.forEachIndexed { k, (i, effect) ->
                if (i !in 0 until count) return@forEachIndexed
                val xx = x(i)
                drawLine(ink, Offset(xx, top), Offset(xx, top + plotH), 1.dp.toPx(), StrokeCap.Butt, effect)
                if (tags) {
                    row = if (abs(xx - lastTagX) < 12.dp.toPx()) row + 1 else 0
                    lastTagX = xx
                    label(measurer, "${k + 1}", small, Offset(xx + 2.dp.toPx() + row * 9.dp.toPx(), top - 8.dp.toPx()), alignRight = false)
                }
            }
        }
        for (run in CurveSheet.runs(values)) {
            if (run.first == run.last) {
                drawCircle(color, 2.dp.toPx(), Offset(x(run.first), y(values[run.first]!!)))
                continue
            }
            val path = Path()
            for (i in run) {
                val p = Offset(x(i), y(values[i]!!))
                if (i == run.first) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        if (seconds && count > 1) {
            val span = (count - 1).toDouble() / io.github.nanunic9379.rideplan.log.LeanAnalysis.CHART_HZ
            val step = when { span <= 8 -> 1; span <= 16 -> 2; span <= 40 -> 5; else -> 10 }
            val first = ceil(CurveSheet.secondsFromEntry(0, entry) / step).toInt() * step
            var s = first
            while (s <= CurveSheet.secondsFromEntry(count - 1, entry)) {
                val i = entry + s * io.github.nanunic9379.rideplan.log.LeanAnalysis.CHART_HZ
                val xx = x(i)
                drawLine(axis, Offset(xx, top + plotH), Offset(xx, top + plotH + 3.dp.toPx()), 1.dp.toPx())
                label(measurer, if (s == 0) "0 s" else "$s", small, Offset(xx, top + plotH + 11.dp.toPx()), alignRight = false, center = true)
                s += step
            }
        }
    }
}

private fun DrawScope.label(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    style: TextStyle,
    at: Offset,
    alignRight: Boolean,
    center: Boolean = false,
) {
    val layout = measurer.measure(text, style)
    val x = when {
        alignRight -> at.x - layout.size.width
        center -> at.x - layout.size.width / 2f
        else -> at.x
    }
    drawText(layout, topLeft = Offset(x.coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f)), at.y - layout.size.height / 2f))
}

/** How well this curve was recorded (#296 C1): about the recording, never the riding. */
@Composable
private fun RecordingOfCurve(c: CurveStat, track: OutingTrack, info: () -> Unit) {
    val q = remember(c, track) { CurveSheet.quality(c, track.quality, track.summary.totalS, track.lean?.status) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { SectionLabel(stringResource(Res.string.curve_section_recording)) }
        InfoButton(stringResource(Res.string.curve_section_recording), info)
    }
    RowGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (q == null) {
                Text("–", style = MaterialTheme.typography.titleSmall)
                Text(stringResource(Res.string.curve_not_saved), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Text(stringResource(q.level.label()), style = MaterialTheme.typography.titleSmall)
            if (q.notes.isEmpty()) {
                Text(stringResource(Res.string.curve_quality_good), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            q.notes.forEach { note ->
                val text = when (note) {
                    CurveNote.GPS_GAP -> stringResource(Res.string.curve_note_gps_gap, "${c.gpsGapS}".dec())
                    CurveNote.SHORT -> stringResource(Res.string.curve_note_short)
                    CurveNote.GPS -> stringResource(Res.string.curve_note_gps)
                    CurveNote.SENSORS -> stringResource(Res.string.curve_note_sensors)
                }
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
