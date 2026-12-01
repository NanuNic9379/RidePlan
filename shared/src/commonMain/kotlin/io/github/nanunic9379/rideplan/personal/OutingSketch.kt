package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.log.LeanScale
import io.github.nanunic9379.rideplan.log.StrokeKind
import io.github.nanunic9379.rideplan.log.TrackDrawing
import io.github.nanunic9379.rideplan.log.TrackLayout
import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.log.TrackView
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.Sketch
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.outing_about
import io.github.nanunic9379.rideplan.resources.outing_legend_direction
import io.github.nanunic9379.rideplan.resources.outing_legend_lean_caption
import io.github.nanunic9379.rideplan.resources.outing_legend_no_lean
import io.github.nanunic9379.rideplan.resources.outing_legend_planned
import io.github.nanunic9379.rideplan.resources.outing_legend_real
import io.github.nanunic9379.rideplan.resources.outing_curve_number
import io.github.nanunic9379.rideplan.resources.outing_open_curve
import io.github.nanunic9379.rideplan.resources.outing_point_altitude
import io.github.nanunic9379.rideplan.resources.outing_point_lean
import io.github.nanunic9379.rideplan.resources.outing_point_lean_left
import io.github.nanunic9379.rideplan.resources.outing_point_lean_right
import io.github.nanunic9379.rideplan.resources.outing_point_none
import io.github.nanunic9379.rideplan.resources.outing_point_speed
import io.github.nanunic9379.rideplan.resources.outing_point_time
import io.github.nanunic9379.rideplan.resources.outing_point_title
import io.github.nanunic9379.rideplan.resources.outing_sketch_description
import io.github.nanunic9379.rideplan.resources.outing_sketch_hint
import io.github.nanunic9379.rideplan.resources.outing_whole_track
import io.github.nanunic9379.rideplan.resources.outing_zoom_in
import io.github.nanunic9379.rideplan.resources.outing_zoom_out
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Brand
import io.github.nanunic9379.rideplan.ui.Choice
import io.github.nanunic9379.rideplan.ui.ChoiceBar
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource

internal val PlannedGrey = Color(0xFF9E9AA7)

/** True on the dark theme: the lean colours have one palette for each. */
@Composable
internal fun darkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** The colour of a lean band ([LeanScale]) on the current theme. */
@Composable
internal fun bandColor(band: Int): Color = Color(LeanScale.argb(band, darkSurface()))

/** Zoom and position of the sketch; the page keeps it so "Show on the track" can move it. */
@Stable
internal class SketchState {
    var view by mutableStateOf(TrackView())
    var width = 0f
    var height = 0f

    /** Bumped on every "Show on the track", so asking again for the same curve frames it again. */
    var framing by mutableStateOf(0)
        private set

    fun frameAgain() {
        framing++
    }

    fun transform(zoom: Float, pan: Offset, centroid: Offset) {
        view = view.zoomed(zoom, centroid.x, centroid.y, width, height).panned(pan.x, pan.y, width, height)
    }

    fun zoomBy(factor: Float) {
        view = view.zoomed(factor, width / 2, height / 2, width, height)
    }

    fun whole() {
        view = TrackView()
    }
}

/**
 * The outing sketch (#296 B1-B4), drawn offline on a Canvas with no map tiles: the planned ride in
 * grey, the road ridden coloured by lean, arrows for the direction, start and end. Tap the line to
 * pick a point; pinch, drag (once zoomed) or use the buttons to zoom. [focus] is a range of ridden
 * points to frame and highlight (a curve), with its number in [marker].
 */
@Composable
internal fun TrackSketch(
    planned: List<LatLon>,
    real: List<LatLon>,
    lean: List<Int?>?,
    showPlanned: Boolean,
    state: SketchState,
    selected: Int?,
    focus: IntRange?,
    marker: Pair<Int, LatLon>?,
    onSelect: (Int) -> Unit,
    onWhole: () -> Unit,
    modifier: Modifier = Modifier,
    replay: ReplayState? = null,
) {
    var size by remember { mutableStateOf(0 to 0) }
    val pad = with(LocalDensity.current) { 16.dp.toPx() }
    val base = remember(planned, real, marker, size) {
        val lines = Sketch.project(listOf(planned, real, listOfNotNull(marker?.second)), size.first.toFloat(), size.second.toFloat(), pad)
        Triple(lines[0], lines[1], lines[2].firstOrNull())
    }
    val margin = with(LocalDensity.current) { 48.dp.toPx() }
    LaunchedEffect(focus, base, state.framing) {
        if (focus != null && base.second.isNotEmpty()) {
            val pts = base.second.subList(focus.first.coerceIn(0, base.second.size), (focus.last + 1).coerceIn(0, base.second.size))
            state.view = TrackView.framing(pts, state.width, state.height, margin)
        }
    }
    val colors = SketchColors(
        planned = PlannedGrey,
        noLean = MaterialTheme.colorScheme.outline,
        plain = Brand.Orange,
        dark = darkSurface(),
        ink = MaterialTheme.colorScheme.onSurface,
        paper = MaterialTheme.colorScheme.surface,
    )
    val text = rememberTextMeasurer()
    val description = stringResource(Res.string.outing_sketch_description)
    val zoomedIn by remember { derivedStateOf { !state.view.whole } }
    val select by rememberUpdatedState(onSelect)
    // Clipped: once zoomed in, the drawing must not spill over the legend and the page.
    Box(modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer)) {
        Canvas(
            Modifier
                .fillMaxSize()
                // Its own layer: redrawing the replay marker on top does not draw the track again.
                .graphicsLayer()
                .onSizeChanged {
                    if (it.width.toFloat() != state.width || it.height.toFloat() != state.height) {
                        state.width = it.width.toFloat()
                        state.height = it.height.toFloat()
                        state.whole()
                    }
                    size = it.width to it.height
                }
                .semantics { contentDescription = description }
                .pointerInput(base) {
                    detectTapGestures { o ->
                        val shown = base.second.map(state.view::apply)
                        TrackLayout.nearest(shown, o.x, o.y, 24.dp.toPx())?.let(select)
                    }
                }
                .pointerInput(Unit) {
                    // Pinch with two fingers; once zoomed in, one finger moves the drawing. At the
                    // whole track one finger is left to the page, which scrolls.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var zoomAll = 1f
                        var panAll = Offset.Zero
                        var moving = false
                        do {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (!moving) {
                                zoomAll *= zoom
                                panAll += pan
                                val spread = abs(1 - zoomAll) * event.calculateCentroidSize(useCurrent = false)
                                if (spread > viewConfiguration.touchSlop || panAll.getDistance() > viewConfiguration.touchSlop) moving = true
                            }
                            // The last event, all fingers up, has no centroid (Offset.Unspecified,
                            // NaN): applied, it turned the view into NaN and the drawing vanished.
                            val centroid = event.calculateCentroid(useCurrent = false)
                            if (moving && fingers > 0 && centroid.isSpecified && (fingers >= 2 || !state.view.whole)) {
                                state.transform(zoom, pan, centroid)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
        ) {
            val d = TrackLayout.draw(
                planned = base.first,
                real = base.second,
                lean = lean,
                view = state.view,
                width = this.size.width,
                height = this.size.height,
                showPlanned = showPlanned,
                highlight = focus,
                markers = listOfNotNull(base.third?.let { p -> marker?.first?.let { it to p } }),
                arrowGap = 72.dp.toPx(),
                // Room for the widest stroke (the halo) and a curve number above its point.
                margin = 32.dp.toPx(),
            )
            drawTrack(d, colors, 4.dp.toPx(), text)
            selected?.let { d.real.getOrNull(it) }?.let { p ->
                val c = Offset(p.x, p.y)
                drawCircle(colors.paper, 9.dp.toPx(), c)
                drawCircle(colors.ink, 9.dp.toPx(), c, style = Stroke(3.dp.toPx()))
            }
        }
        // The replay marker (#296 E1) on a layer of its own: it reads the cursor while drawing, so
        // each frame of the replay redraws this layer only. The track keeps its recorded drawing
        // in its own layer, and nothing is recomposed.
        if (replay != null) {
            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                if (!replay.shown) return@Canvas
                replay.fix?.let { drawReplayMarker(it, base.second, state.view, colors) }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalIconButton(onClick = { state.zoomBy(2f) }, shape = Radius.Control, modifier = Modifier.size(Touch.Min)) {
                Icon(AppIcons.Add, contentDescription = stringResource(Res.string.outing_zoom_in))
            }
            FilledTonalIconButton(onClick = { state.zoomBy(0.5f) }, enabled = zoomedIn, shape = Radius.Control, modifier = Modifier.size(Touch.Min)) {
                Icon(AppIcons.Remove, contentDescription = stringResource(Res.string.outing_zoom_out))
            }
        }
        if (zoomedIn || focus != null) {
            FilledTonalButton(
                onClick = { state.whole(); onWhole() },
                shape = Radius.Control,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).heightIn(min = Touch.Min),
            ) { Text(stringResource(Res.string.outing_whole_track)) }
        }
    }
}

/** The theme colours of the sketch; the lean bands come from [LeanScale]. */
internal class SketchColors(
    val planned: Color,
    val noLean: Color,
    val plain: Color,
    val dark: Boolean,
    val ink: Color,
    val paper: Color,
)

/** Draws a [TrackDrawing] on a Compose canvas; [w] is the width of the ridden line. */
internal fun DrawScope.drawTrack(d: TrackDrawing, colors: SketchColors, w: Float, text: TextMeasurer) {
    fun path(points: List<Sketch.Pt>) = Path().apply {
        points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    }
    // Lines come cut to the view; the phase keeps the dashes where they were on the whole line.
    for (piece in d.planned) {
        drawPath(
            path(piece.points), colors.planned,
            style = Stroke(w * 0.75f, cap = StrokeCap.Round, join = StrokeJoin.Round,
                pathEffect = if (d.real.size >= 2) PathEffect.dashPathEffect(floatArrayOf(w * 2, w * 1.5f), piece.from) else null),
        )
    }
    for (piece in d.highlight) {
        drawPath(path(piece.points), colors.ink.copy(alpha = 0.28f), style = Stroke(w * 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    for (run in d.runs) {
        when (run.kind) {
            StrokeKind.NO_LEAN -> drawPath(
                path(run.points), colors.noLean,
                style = Stroke(w * 0.75f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, w * 1.5f), run.from)),
            )
            StrokeKind.LEAN -> drawPath(
                path(run.points), Color(LeanScale.argb(run.band, colors.dark)),
                style = Stroke(w * LeanScale.widthFactor(run.band), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            StrokeKind.PLAIN -> drawPath(path(run.points), colors.plain, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    for (a in d.arrows) {
        val len = w * 2.4f
        val c = cos(a.angle)
        val s = sin(a.angle)
        val tip = Offset(a.at.x + c * len * 0.6f, a.at.y + s * len * 0.6f)
        val back = Offset(a.at.x - c * len * 0.4f, a.at.y - s * len * 0.4f)
        val half = len * 0.55f
        val arrow = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(back.x - s * half, back.y + c * half)
            lineTo(back.x + s * half, back.y - c * half)
            close()
        }
        drawPath(arrow, colors.paper)
        drawPath(arrow, colors.ink, style = Stroke(w * 0.35f, join = StrokeJoin.Round))
    }
    val radius = w * 1.25f
    d.start?.let {
        drawCircle(Color.White, radius, Offset(it.x, it.y))
        drawCircle(colors.ink, radius, Offset(it.x, it.y), style = Stroke(w * 0.5f))
    }
    d.end?.let { drawCircle(colors.ink, radius, Offset(it.x, it.y)) }
    for (m in d.markers) {
        val label = text.measure("${m.number}", TextStyle(color = colors.paper, fontSize = 12.sp, fontWeight = FontWeight.Bold))
        val r = maxOf(label.size.width, label.size.height) / 2f + w * 0.9f
        // Above the line, so the curve itself stays visible.
        val c = Offset(m.at.x, m.at.y - r - w * 1.5f)
        drawCircle(colors.ink, r, c)
        drawText(label, topLeft = Offset(c.x - label.size.width / 2f, c.y - label.size.height / 2f))
    }
}

/**
 * The legend of the sketch (#296 B1, B3): the lean bands with their limits in degrees, what the
 * colour means, the dotted line without data, the arrows, and "Planned" to show or hide.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SketchLegend(byLean: Boolean, gaps: Boolean, hasPlanned: Boolean, showPlanned: Boolean, onPlanned: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (byLean) {
            Text(stringResource(Res.string.outing_legend_lean_caption), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (byLean) {
                for (band in 0 until LeanScale.bands) LegendItem(bandColor(band), LeanScale.label(band), thickness = (4 * LeanScale.widthFactor(band)).dp)
            } else {
                LegendItem(Brand.Orange, stringResource(Res.string.outing_legend_real))
            }
            if (gaps) LegendItem(MaterialTheme.colorScheme.outline, stringResource(Res.string.outing_legend_no_lean), dotted = true)
            DirectionItem(stringResource(Res.string.outing_legend_direction))
        }
        if (hasPlanned) {
            ChoiceBar(
                listOf(Choice(stringResource(Res.string.outing_legend_planned), showPlanned, onPlanned)),
                multiple = true,
            )
        }
        Text(stringResource(Res.string.outing_sketch_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun LegendItem(color: Color, text: String, dotted: Boolean = false, thickness: Dp = 6.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (dotted) {
            Row(Modifier.width(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(3) { Box(Modifier.size(3.dp).background(color, RoundedCornerShape(1.5.dp))) }
            }
        } else {
            // As thick as the line it stands for: the lean bands grow wider with the lean.
            Box(Modifier.size(width = 16.dp, height = thickness).background(color, RoundedCornerShape(thickness / 2)))
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DirectionItem(text: String) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(width = 16.dp, height = 12.dp)) {
            val arrow = Path().apply {
                moveTo(size.width * 0.9f, size.height / 2)
                lineTo(size.width * 0.2f, size.height * 0.1f)
                lineTo(size.width * 0.2f, size.height * 0.9f)
                close()
            }
            drawPath(arrow, paper)
            drawPath(arrow, ink, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "1:05:23" or "12:04": time from the start of the outing. */
internal fun elapsedText(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = (s % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$sec" else "$m:$sec"
}

/**
 * What the rider sees after tapping the track (#296 B2): time from the start, speed, lean and
 * altitude, each "Not available" when the recording has none, and the curve the point is in.
 */
@Composable
internal fun PointCard(point: TrackPoint, lean: Int?, curve: Int?, onOpenCurve: () -> Unit, onClose: () -> Unit) {
    val units = LocalUnits.current
    val none = stringResource(Res.string.outing_point_none)
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.outing_point_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.close)) }
        }
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Detail(stringResource(Res.string.outing_point_time), elapsedText(point.t))
            Detail(stringResource(Res.string.outing_point_speed), point.kmh?.let { Measures.speedText(it.toDouble(), units) } ?: none)
            Detail(
                stringResource(Res.string.outing_point_lean),
                when {
                    lean == null -> none
                    lean == 0 -> "0°"
                    lean > 0 -> stringResource(Res.string.outing_point_lean_right, lean)
                    else -> stringResource(Res.string.outing_point_lean_left, -lean)
                },
            )
            Detail(
                stringResource(Res.string.outing_point_altitude),
                point.altM?.let { m ->
                    stringResource(Res.string.outing_about, if (units == Units.MILES) "${(m / 0.3048).roundToInt()} ft" else "$m m")
                } ?: none,
            )
        }
        if (curve != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.outing_curve_number, curve), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = onOpenCurve, shape = Radius.Control, modifier = Modifier.heightIn(min = Touch.Min).padding(end = 8.dp)) {
                    Text(stringResource(Res.string.outing_open_curve))
                }
            }
        }
    }
}
