package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.log.ReplayFix
import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.log.TrackReplay
import io.github.nanunic9379.rideplan.log.TrackView
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.Sketch
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.outing_point_lean
import io.github.nanunic9379.rideplan.resources.outing_point_lean_left
import io.github.nanunic9379.rideplan.resources.outing_point_lean_right
import io.github.nanunic9379.rideplan.resources.outing_point_none
import io.github.nanunic9379.rideplan.resources.outing_point_speed
import io.github.nanunic9379.rideplan.resources.outing_point_time
import io.github.nanunic9379.rideplan.resources.outing_replay_gap
import io.github.nanunic9379.rideplan.resources.outing_replay_pause
import io.github.nanunic9379.rideplan.resources.outing_replay_play
import io.github.nanunic9379.rideplan.resources.outing_replay_resolution
import io.github.nanunic9379.rideplan.resources.outing_replay_scrubber
import io.github.nanunic9379.rideplan.resources.outing_replay_speed
import io.github.nanunic9379.rideplan.resources.outing_replay_title
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * The replay of an outing (#296 E1): the cursor time, whether it plays and how fast. The marker on
 * the sketch reads [fix] while drawing, so a frame of the replay redraws the marker only: the
 * track itself is neither recomposed nor drawn again.
 */
@Stable
internal class ReplayState(private val points: List<TrackPoint>, private val lean: List<Int?>?) {
    /** Times of the first and last saved point. */
    val span: IntRange = TrackReplay.span(points) ?: 0..0

    /** Something to replay: two points at least, with time between them. */
    val available: Boolean get() = points.size >= 2 && span.last > span.first

    var t by mutableDoubleStateOf(span.first.toDouble())
        private set
    var playing by mutableStateOf(false)
        private set

    fun pause() {
        playing = false
    }
    var speed by mutableIntStateOf(TrackReplay.speeds.first())

    /** The marker shows once the rider has played or moved the replay, not before. */
    var shown by mutableStateOf(false)
        private set

    val fix: ReplayFix? get() = TrackReplay.at(points, lean, t)

    fun toggle() {
        // Played to the end: Play starts again from the beginning.
        if (!playing && t >= span.last) t = span.first.toDouble()
        playing = !playing
        shown = true
    }

    fun seek(to: Double) {
        t = to.coerceIn(span.first.toDouble(), span.last.toDouble())
        shown = true
    }

    /** Moves the cursor by [frameS] seconds of real time; stops at the last point. */
    fun step(frameS: Double) {
        t = TrackReplay.advance(t, frameS, speed, span.last)
        if (t >= span.last) playing = false
    }
}

@Composable
internal fun rememberReplayState(points: List<TrackPoint>, lean: List<Int?>?): ReplayState =
    remember(points, lean) { ReplayState(points, lean) }

/**
 * The replay marker, drawn on its own layer over the sketch: [real] is the ridden line projected
 * to the canvas, before [view] (zoom and pan) is applied.
 */
internal fun DrawScope.drawReplayMarker(fix: ReplayFix, real: List<Sketch.Pt>, view: TrackView, colors: SketchColors) {
    val a = real.getOrNull(fix.index) ?: return
    val b = real.getOrNull(fix.index + 1) ?: a
    val p = view.apply(Sketch.Pt(a.x + (b.x - a.x) * fix.fraction, a.y + (b.y - a.y) * fix.fraction))
    val c = Offset(p.x, p.y)
    val r = 8.dp.toPx()
    drawCircle(colors.paper, r + 2.dp.toPx(), c)
    drawCircle(colors.ink, r, c)
    drawCircle(colors.paper, r * 0.4f, c)
    drawCircle(colors.ink, r + 2.dp.toPx(), c, style = Stroke(1.dp.toPx()))
}

/**
 * Play / pause, the time scrubber, 1× 4× 16× and what the recording says at the cursor: time from
 * the start, speed and lean, each "Not available" where there is no value.
 */
@Composable
internal fun ReplayPanel(state: ReplayState) {
    // The clock of the replay. With animations turned off in the system the marker moves in
    // steps, once a second, instead of gliding.
    LaunchedEffect(state, state.playing) {
        if (!state.playing) return@LaunchedEffect
        val still = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        var last = withFrameNanos { it }
        while (state.playing) {
            if (still) delay(1000)
            val now = withFrameNanos { it }
            state.step((now - last) / 1e9)
            last = now
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(Res.string.outing_replay_title))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalIconButton(onClick = state::toggle, shape = Radius.Control, modifier = Modifier.size(Touch.Min)) {
                Icon(
                    if (state.playing) AppIcons.Pause else AppIcons.Play,
                    contentDescription = stringResource(if (state.playing) Res.string.outing_replay_pause else Res.string.outing_replay_play),
                )
            }
            val speedLabel = stringResource(Res.string.outing_replay_speed)
            ChoiceGrid(
                options = TrackReplay.speeds.map { "$it×" },
                selected = TrackReplay.speeds.indexOf(state.speed),
                columns = TrackReplay.speeds.size,
                modifier = Modifier.weight(1f).semantics { contentDescription = speedLabel },
            ) { state.speed = TrackReplay.speeds[it] }
        }
        Scrubber(state)
        Readout(state)
        Text(
            stringResource(Res.string.outing_replay_resolution),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Its own composable: the slider follows every frame, the rest of the panel does not. */
@Composable
private fun Scrubber(state: ReplayState) {
    val label = stringResource(Res.string.outing_replay_scrubber)
    val elapsed = elapsedText(state.t.toInt())
    Slider(
        value = state.t.toFloat(),
        onValueChange = { state.seek(it.toDouble()) },
        valueRange = state.span.first.toFloat()..state.span.last.toFloat(),
        modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min).semantics {
            contentDescription = label
            stateDescription = elapsed
        },
    )
}

/** The figures at the cursor, rounded: they change, and recompose, a few times a second at most. */
private data class ReadoutValues(val s: Int, val kmh: Int?, val lean: Int?, val gap: Boolean)

@Composable
private fun Readout(state: ReplayState) {
    val values by remember(state) {
        derivedStateOf { state.fix?.let { ReadoutValues(it.t.toInt(), it.kmh?.roundToInt(), it.lean?.roundToInt(), it.gap) } }
    }
    val v = values ?: return
    val units = LocalUnits.current
    val none = stringResource(Res.string.outing_point_none)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Detail(stringResource(Res.string.outing_point_time), elapsedText(v.s))
        Detail(stringResource(Res.string.outing_point_speed), v.kmh?.let { Measures.speedText(it.toDouble(), units) } ?: none)
        Detail(
            stringResource(Res.string.outing_point_lean),
            when {
                v.lean == null -> none
                v.lean == 0 -> "0°"
                v.lean > 0 -> stringResource(Res.string.outing_point_lean_right, v.lean)
                else -> stringResource(Res.string.outing_point_lean_left, -v.lean)
            },
        )
        if (v.gap) {
            Text(stringResource(Res.string.outing_replay_gap), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
