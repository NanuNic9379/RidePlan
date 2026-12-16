package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.lean_left
import io.github.nanunic9379.rideplan.resources.lean_right
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import org.jetbrains.compose.resources.stringResource

/**
 * The shared look of one trend figure (#593): its title with the (i) that explains it, then what
 * [content] puts under them. Used by the technique trend and the lean trends alike.
 */
@Composable
internal fun TrendFrame(title: String, info: String, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = { Text(info, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(Res.string.close)) } },
        )
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            InfoButton(title) { open = true }
        }
        content()
    }
}

/** What is still missing, as a bar filling up instead of an empty chart. */
@Composable
internal fun TrendProgress(have: Int, need: Int, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator(progress = { (have.toFloat() / need).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
    }
}

/** An (i) that opens [text] in a dialog titled [title]. */
@Composable
internal fun InfoDialog(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } },
    )
}

/** Where the periods and values sit in a chart: the plot area and the value scale. */
internal class TrendPlot(
    val left: Float,
    val right: Float,
    val top: Float,
    val bottom: Float,
    private val n: Int,
    private val lo: Double,
    private val hi: Double,
    /** Lower values drawn higher: for figures where less is better, so the top is always "better". */
    private val flip: Boolean,
) {
    fun x(i: Int): Float = if (n == 1) (left + right) / 2 else left + i * (right - left) / (n - 1)

    fun y(v: Double): Float {
        val t = if (hi == lo) 0.5 else (v - lo) / (hi - lo)
        val u = if (flip) t else 1 - t
        return (top + u * (bottom - top)).toFloat()
    }
}

/**
 * The value of each period as dots joined by a line (or bars), oldest on the left. A grey [band]
 * marks the rider's usual range, the dates sit under the points and the latest one is
 * highlighted. With [axisTop] and [axisBottom] the scale is in words instead of numbers.
 * [onOpen] makes a tap on a point open that outing. A period with no value leaves a gap.
 */
@Composable
internal fun TrendChart(
    series: List<List<Double?>>,
    labels: List<String>,
    valueLabel: (Double) -> String,
    first: Color,
    second: Color,
    modifier: Modifier = Modifier,
    bars: Boolean = false,
    flip: Boolean = false,
    band: ClosedFloatingPointRange<Double>? = null,
    axisTop: String? = null,
    axisBottom: String? = null,
    onOpen: ((Int) -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val bandColor = ink.copy(alpha = 0.16f)
    val style = TextStyle(color = ink, fontSize = 11.sp)
    val density = LocalDensity.current
    val values = series.flatten().filterNotNull()
    val lo = if (bars) 0.0 else min(values.min(), band?.start ?: values.min())
    val hi = max(values.max(), band?.endInclusive ?: values.max())
    val words = axisTop != null
    val dateHeight = measurer.measure("00/00", style).size.height
    val r = with(density) { 3.5.dp.toPx() }
    val gutter = if (words) 0f else with(density) {
        max(measurer.measure(valueLabel(lo), style).size.width, measurer.measure(valueLabel(hi), style).size.width) + 8.dp.toPx()
    }
    val n = labels.size
    fun plot(w: Float, h: Float) = TrendPlot(gutter + r * 2, w - r * 2, r * 2, h - dateHeight - r * 2, n, lo, hi, flip)
    Row(modifier.fillMaxWidth().height(136.dp)) {
        if (words) {
            Column(
                Modifier.width(76.dp).fillMaxHeight().padding(end = 8.dp, bottom = with(density) { dateHeight.toDp() }),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(axisTop.orEmpty(), style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 2)
                Text(axisBottom.orEmpty(), style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 2)
            }
        }
        val tap = if (onOpen == null) Modifier else Modifier.pointerInput(series, labels, dateHeight) {
            detectTapGestures { at ->
                val p = plot(size.width.toFloat(), size.height.toFloat())
                val i = (0 until n).minByOrNull { abs(p.x(it) - at.x) } ?: return@detectTapGestures
                if (abs(p.x(i) - at.x) <= 28.dp.toPx() && series.firstOrNull()?.getOrNull(i) != null) onOpen(i)
            }
        }
        Canvas(Modifier.weight(1f).fillMaxHeight().then(tap)) {
            val p = plot(size.width, size.height)
            band?.let { b ->
                val y1 = p.y(b.start)
                val y2 = p.y(b.endInclusive)
                drawRect(bandColor, Offset(p.left - r, min(y1, y2)), Size(p.right - p.left + 2 * r, max(abs(y2 - y1), 2.dp.toPx())))
            }
            for (v in listOf(lo, hi).distinct()) drawLine(grid, Offset(p.left, p.y(v)), Offset(p.right, p.y(v)), 1.dp.toPx())
            if (!words) {
                val hiText = measurer.measure(valueLabel(hi), style)
                drawText(hiText, topLeft = Offset(0f, p.y(hi) - hiText.size.height / 2f))
                if (hi != lo) {
                    val loText = measurer.measure(valueLabel(lo), style)
                    drawText(loText, topLeft = Offset(0f, p.y(lo) - loText.size.height / 2f))
                }
            }
            // Dates under the points: as many as fit side by side, always ending with the newest.
            val dates = labels.map { measurer.measure(it, style) }
            val slot = (dates.maxOfOrNull { it.size.width } ?: 0) + 8.dp.toPx()
            val spacing = if (n > 1) (p.right - p.left) / (n - 1) else slot
            val step = max(1, ceil(slot / spacing).toInt())
            for (i in (n - 1) downTo 0 step step) {
                val d = dates[i]
                val x = (p.x(i) - d.size.width / 2f).coerceIn(0f, max(0f, size.width - d.size.width))
                drawText(d, topLeft = Offset(x, size.height - d.size.height))
            }
            series.forEachIndexed { s, points ->
                val color = if (s == 0) first else second
                if (bars) {
                    val w = ((p.right - p.left) / n * 0.5f).coerceIn(2.dp.toPx(), 16.dp.toPx())
                    val last = points.indexOfLast { it != null }
                    points.forEachIndexed { i, v ->
                        if (v == null) return@forEachIndexed
                        drawRect(color, Offset(p.x(i) - w / 2, p.y(v)), Size(w, p.bottom - p.y(v)))
                        if (i == last) drawRect(ink, Offset(p.x(i) - w / 2, p.y(v)), Size(w, p.bottom - p.y(v)), style = Stroke(2.dp.toPx()))
                    }
                } else {
                    drawSeries(points, p::x, p::y, color, dashed = s == 1, ring = s == 1, r = r)
                    // The latest outing: a larger dot with a soft halo.
                    val last = points.indexOfLast { it != null }
                    val v = points.getOrNull(last)
                    if (v != null) {
                        drawCircle(color.copy(alpha = 0.25f), r * 2.6f, Offset(p.x(last), p.y(v)))
                        if (s == 1) drawCircle(color, r * 1.4f, Offset(p.x(last), p.y(v)), style = Stroke(2.dp.toPx()))
                        else drawCircle(color, r * 1.4f, Offset(p.x(last), p.y(v)))
                    }
                }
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

/** "● Left  ○ Right" in the colours and shapes of the two series. */
@Composable
internal fun TrendLegend(first: Color, second: Color) {
    val text = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val left = stringResource(Res.string.lean_left)
    val right = stringResource(Res.string.lean_right)
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(18.dp)) {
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
