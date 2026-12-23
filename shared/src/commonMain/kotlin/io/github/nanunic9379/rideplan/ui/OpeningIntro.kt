package io.github.nanunic9379.rideplan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.opening_intro_description
import io.github.nanunic9379.rideplan.resources.opening_intro_skip
import org.jetbrains.compose.resources.stringResource

/** The colours of the icon and of the approved intro video. */
private object IntroColors {
    val Orange = Color(0xFFFF8A1F)
    val Amber = Color(0xFFFFC94A)
    val Cream = Color(0xFFFFF8F5)
    val Ink = Color(0xFF1C1B26)
    val Visor = Color(0xFF7FD3F0)
}

/** The real logo (ic_launcher_foreground), in its 108 icon units. */
private object LogoPaths {
    const val SHELL = "M33.36 75.5 C25.62 63.46 25.62 47.12 36.8 37.66 C47.12 29.06 65.18 29.06 74.64 39.38 C79.8 45.4 81.52 53.14 81.52 59.16 L81.52 69.48 C81.52 74.64 78.08 78.08 72.92 78.08 L38.52 78.08 C35.94 78.08 34.22 77.22 33.36 75.5 Z"
    const val VISOR = "M52.28 49.7 C59.16 44.54 74.64 44.54 81.52 51.42 L81.52 60.88 L57.44 60.88 C52.28 60.88 49.7 54.86 52.28 49.7 Z"
    const val PIN = "M39.3 56.08 C37.22 53.61 34.3 50.37 34.3 46.3 A6.2 6.2 0 1 1 46.7 46.3 C46.7 50.37 43.78 53.61 41.7 56.08 Z"
    const val PIN_DOT = "M40.5 43.7 A2.6 2.6 0 1 0 40.5 48.9 A2.6 2.6 0 1 0 40.5 43.7 Z"
    const val ROAD = "M47.8 79.88 L47.74 79.29 L47.64 78.59 L47.48 77.92 L47.27 77.28 L47.01 76.67 L46.72 76.09 L46.38 75.56 L46.02 75.06 L45.63 74.62 L45.23 74.21 L44.81 73.84 L44.39 73.51 L43.96 73.21 L43.54 72.94 L43.12 72.69 L42.7 72.47 L42.29 72.26 L41.88 72.07 L41.49 71.9 L41.11 71.74 L40.74 71.58 L40.38 71.44 L40.04 71.3 L39.72 71.17 L39.42 71.04 L39.14 70.92 L38.89 70.81 L38.66 70.7 L38.46 70.59 L38.3 70.5 L38.16 70.41 L38.06 70.34 L37.98 70.29 L37.93 70.25 L37.9 70.23 L37.88 70.23 L37.86 70.23 L37.83 70.22 L37.81 70.18 L37.79 70.12 L37.77 70.15 L37.74 70.2 L37.71 70.24 L37.68 70.27 L37.66 70.27 L37.67 70.24 L37.71 70.18 L37.78 70.1 L37.89 70.01 L38.04 69.91 L38.23 69.8 L38.44 69.68 L38.68 69.57 L38.94 69.45 L39.23 69.34 L39.53 69.22 L39.85 69.1 L40.19 68.99 L40.53 68.87 L40.88 68.75 L41.24 68.63 L41.6 68.51 L41.97 68.39 L42.33 68.25 L42.7 68.12 L43.07 67.97 L43.43 67.82 L43.79 67.65 L44.15 67.47 L44.5 67.27 L44.84 67.05 L45.17 66.8 L45.5 66.52 L45.8 66.2 L46.08 65.83 L46.32 65.43 L46.51 64.98 L46.63 64.5 L46.69 64.01 L46.68 63.53 L46.62 63.13 L46.54 62.81 L46.42 62.5 L46.28 62.21 L46.11 61.95 L45.92 61.71 L45.72 61.5 L45.51 61.32 L45.3 61.16 L45.09 61.03 L44.88 60.91 L44.67 60.8 L44.47 60.71 L44.27 60.63 L44.07 60.56 L43.88 60.5 L43.7 60.44 L43.52 60.38 L43.35 60.33 L43.18 60.28 L43.02 60.23 L42.87 60.19 L42.73 60.14 L42.6 60.1 L42.48 60.06 L42.37 60.02 L42.27 59.97 L42.19 59.94 L42.12 59.9 L42.06 59.87 L42.02 59.84 L41.98 59.82 L41.96 59.81 L41.94 59.79 L41.93 59.78 L41.91 59.77 L41.9 59.75 L41.88 59.72 L41.87 59.67 L41.86 59.57 L41.85 59.4 L41.84 59.21 L41.83 59.01 L41.82 58.82 L41.81 58.62 L41.8 58.42 L41.8 58.23 L41.79 58.03 L41.78 57.83 L41.77 57.64 L41.76 57.44 L41.76 57.25 L41.75 57.05 L41.74 56.85 L41.73 56.66 L41.72 56.46 L41.72 56.26 L41.71 56.07 L41.71 55.87 L41.7 55.68 L39.3 55.68 L39.29 55.87 L39.29 56.07 L39.28 56.26 L39.28 56.46 L39.27 56.66 L39.26 56.85 L39.25 57.05 L39.24 57.25 L39.24 57.44 L39.23 57.64 L39.22 57.83 L39.21 58.03 L39.2 58.23 L39.2 58.42 L39.19 58.62 L39.18 58.82 L39.17 59.01 L39.16 59.21 L39.15 59.4 L39.14 59.63 L39.15 59.91 L39.18 60.21 L39.24 60.5 L39.33 60.79 L39.44 61.06 L39.58 61.32 L39.74 61.55 L39.91 61.77 L40.1 61.96 L40.29 62.13 L40.49 62.28 L40.68 62.42 L40.88 62.54 L41.07 62.65 L41.27 62.75 L41.46 62.84 L41.64 62.92 L41.82 63 L42 63.07 L42.17 63.14 L42.33 63.21 L42.49 63.28 L42.64 63.34 L42.78 63.4 L42.9 63.46 L43.02 63.52 L43.12 63.57 L43.21 63.62 L43.28 63.67 L43.34 63.72 L43.38 63.75 L43.4 63.78 L43.41 63.8 L43.4 63.8 L43.39 63.8 L43.37 63.78 L43.36 63.77 L43.34 63.75 L43.33 63.74 L43.32 63.67 L43.3 63.75 L43.29 63.77 L43.27 63.77 L43.25 63.77 L43.23 63.79 L43.19 63.82 L43.12 63.86 L43.02 63.92 L42.89 63.99 L42.73 64.07 L42.54 64.15 L42.31 64.23 L42.07 64.31 L41.8 64.39 L41.5 64.47 L41.2 64.55 L40.87 64.62 L40.53 64.7 L40.18 64.77 L39.82 64.85 L39.45 64.92 L39.08 65.01 L38.7 65.09 L38.31 65.18 L37.93 65.28 L37.54 65.39 L37.15 65.5 L36.76 65.64 L36.37 65.78 L35.98 65.95 L35.59 66.15 L35.21 66.38 L34.83 66.64 L34.45 66.95 L34.1 67.31 L33.77 67.73 L33.48 68.21 L33.25 68.73 L33.09 69.29 L33.01 69.88 L32.99 70.47 L33.04 71.06 L33.16 71.62 L33.34 72.17 L33.57 72.68 L33.84 73.14 L34.15 73.57 L34.48 73.95 L34.82 74.29 L35.18 74.6 L35.53 74.88 L35.89 75.14 L36.25 75.38 L36.61 75.6 L36.96 75.81 L37.31 76.01 L37.66 76.21 L37.99 76.4 L38.32 76.58 L38.64 76.76 L38.95 76.94 L39.24 77.12 L39.52 77.29 L39.78 77.47 L40.02 77.64 L40.24 77.81 L40.43 77.98 L40.6 78.14 L40.75 78.3 L40.87 78.45 L40.97 78.59 L41.05 78.73 L41.11 78.86 L41.15 78.98 L41.19 79.11 L41.21 79.25 L41.22 79.4 L41.23 79.57 L41.22 79.77 L41.2 80.12 Z"
    /** The centre line of [ROAD], from its bottom end up to the pin: it draws the road. */
    const val ROAD_CENTRE = "M44.50 80.00 L44.48 79.36 L44.38 78.73 L44.13 78.15 L43.81 77.62 L43.43 77.13 L43.03 76.67 L42.59 76.23 L42.13 75.82 L41.64 75.42 L41.14 75.03 L40.62 74.66 L40.10 74.29 L39.57 73.93 L39.05 73.56 L38.54 73.19 L38.04 72.81 L37.57 72.42 L37.12 72.01 L36.71 71.60 L36.34 71.17 L36.01 70.72 L35.72 70.26 L35.49 69.77 L35.54 69.39 L35.94 68.93 L36.41 68.52 L36.91 68.17 L37.45 67.85 L38.02 67.56 L38.60 67.30 L39.20 67.08 L39.80 66.86 L40.40 66.65 L41.00 66.43 L41.60 66.21 L42.18 65.97 L42.74 65.71 L43.28 65.41 L43.77 65.08 L44.22 64.71 L44.60 64.30 L44.91 63.83 L44.96 63.43 L44.58 62.97 L44.14 62.57 L43.64 62.20 L43.10 61.86 L42.56 61.52 L42.02 61.20 L41.52 60.84 L41.08 60.47 L40.71 60.05 L40.50 59.51 L40.50 58.87 L40.50 58.23 L40.50 57.60 L40.50 56.96 L40.50 56.32 L40.50 55.68"

    /** The stylised café racer, side view facing right; origin where the wheels touch the road (video pixels). */
    const val ENGINE = "M-40 -112 L30 -112 L36 -66 L-30 -60 Z"
    const val TANK = "M-40 -132 C-32 -168 28 -174 62 -150 L54 -122 C24 -116 0 -118 -40 -132 Z"
}

private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

/** The frame strokes of the bike, drawn one after another: points and stroke width. */
private class BikeStroke(val points: List<Offset>, val width: Float = 12f) {
    private val lengths = points.zipWithNext { a, b -> (b - a).getDistance() }
    private val total = lengths.sum()

    /** The stroke drawn up to share [drawn] of its length. */
    fun partial(drawn: Float): List<Offset> {
        var left = total * drawn
        val out = mutableListOf(points[0])
        for (i in lengths.indices) {
            if (left >= lengths[i]) {
                out += points[i + 1]
                left -= lengths[i]
            } else {
                out += points[i] + (points[i + 1] - points[i]) * (left / lengths[i])
                break
            }
        }
        return out
    }
}

private val bikeStrokes = listOf(
    BikeStroke(listOf(Offset(-92f, -52f), Offset(-28f, -70f))),
    BikeStroke(listOf(Offset(92f, -52f), Offset(56f, -152f))),
    BikeStroke(listOf(Offset(60f, -140f), Offset(-40f, -126f), Offset(-86f, -134f))),
    BikeStroke(listOf(Offset(-30f, -72f), Offset(-74f, -132f))),
    BikeStroke(listOf(Offset(56f, -152f), Offset(36f, -160f))),
    BikeStroke(listOf(Offset(-120f, -140f), Offset(-44f, -134f)), width = 18f),
)

private const val WORDMARK = "RidePlan"

/**
 * The opening animation (RidePlan intro v3, drawn live, no video file): a café racer is drawn
 * stroke by stroke, the road unrolls in perspective towards the helmet, the bike rides into it,
 * the logo's road and pin land, the helmet nods and closes its visor, the name comes up. About
 * five seconds on the icon's orange, from the same spot where the system splash left the icon.
 * A tap anywhere skips to the closing fade; TalkBack reads it as one element whose action skips.
 */
@Composable
fun OpeningIntro(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    var t by remember { mutableDoubleStateOf(0.0) }
    var skipFrom by remember { mutableDoubleStateOf(Double.NaN) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            val now = withFrameNanos { it }
            if (start < 0) start = now
            val elapsed = (now - start) / 1e9
            // A tap jumps to the closing fade, which then takes its usual time.
            t = if (skipFrom.isNaN()) elapsed else IntroFrame.FADE_START + (elapsed - skipFrom)
            if (t >= IntroFrame.TOTAL) break
        }
        finish()
    }
    val description = stringResource(Res.string.opening_intro_description)
    val skipLabel = stringResource(Res.string.opening_intro_skip)
    val skip = {
        if (skipFrom.isNaN() && t < IntroFrame.FADE_START) skipFrom = t
    }
    OpeningIntroScene(
        t,
        modifier
            .semantics {
                contentDescription = description
                // A screen reader user is never kept here: the action ends it at once.
                onClick(skipLabel) { finish(); true }
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = skip),
    )
}

/** One frame of the opening animation, [t] seconds in: the whole scene, with no clock and no input. */
@Composable
fun OpeningIntroScene(t: Double, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val wordStyle = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold, color = IntroColors.Ink)
    val paths = remember {
        object {
            val shell = parse(LogoPaths.SHELL)
            val visor = parse(LogoPaths.VISOR)
            val road = parse(LogoPaths.ROAD)
            val roadCentre = parse(LogoPaths.ROAD_CENTRE)
            val pin = parse(LogoPaths.PIN)
            val pinDot = parse(LogoPaths.PIN_DOT)
            val engine = parse(LogoPaths.ENGINE)
            val tank = parse(LogoPaths.TANK)
            val roadCentreLength = PathMeasure().apply { setPath(roadCentre, false) }.length
        }
    }
    Canvas(modifier.fillMaxSize()) {
        val f = IntroFrame(t)
        val s = IntroLogo.fit(size.width.toDouble(), size.height.toDouble()).toFloat()
        val anchor = IntroLogo.anchor
        layer(f.sceneAlpha.toFloat()) {
            drawRect(IntroColors.Orange)
            withTransform({
                translate(size.width / 2 - anchor.x.toFloat() * s, size.height / 2 - anchor.y.toFloat() * s)
                scale(s, s, Offset.Zero)
            }) {
                if (f.roadReveal > 0 && f.perspectiveAlpha > 0) layer(f.perspectiveAlpha.toFloat()) { drawPerspectiveRoad(f.roadReveal) }
                if (f.logoAlpha > 0) layer(f.logoAlpha.toFloat()) { drawLogo(f, paths.shell, paths.visor, paths.road, paths.roadCentre, paths.roadCentreLength, paths.pin, paths.pinDot) }
                if (f.bikeAlpha > 0) layer(f.bikeAlpha.toFloat()) { drawBike(f, paths.engine, paths.tank) }
            }
            if (f.wordAlpha > 0) {
                val style = wordStyle.copy(fontSize = (IntroLogo.WORD_SIZE.toFloat() * s).toSp(), letterSpacing = (IntroLogo.WORD_SIZE.toFloat() * s * -0.01f).toSp())
                val letters = WORDMARK.map { measurer.measure(it.toString(), style) }
                val total = letters.sumOf { it.size.width }
                var x = size.width / 2 - total / 2f
                val top = size.height / 2 + (IntroLogo.WORD_TOP + f.wordY - anchor.y).toFloat() * s
                letters.forEachIndexed { i, layout ->
                    drawText(layout, topLeft = Offset(x + f.letterX(i, WORDMARK.length).toFloat() * s, top), alpha = f.wordAlpha.toFloat())
                    x += layout.size.width
                }
            }
        }
    }
}

/** Draws [block] in a layer of opacity [alpha], so overlapping parts fade as one. */
private inline fun DrawScope.layer(alpha: Float, block: DrawScope.() -> Unit) {
    if (alpha >= 1f) return block()
    if (alpha <= 0f) return
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(-1e5f, -1e5f, 1e5f, 1e5f), Paint().apply { this.alpha = alpha })
    block()
    canvas.restore()
}

private fun pathOf(points: List<io.github.nanunic9379.rideplan.ui.IntroPoint>): Path = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x.toFloat(), p.y.toFloat()) else lineTo(p.x.toFloat(), p.y.toFloat()) }
    close()
}

private fun DrawScope.drawPerspectiveRoad(reveal: Double) {
    drawPath(pathOf(IntroRoad.outline(reveal)), IntroColors.Cream)
    val y = IntroRoad.centre[0].y.toFloat()
    val half = IntroRoad.dashHalfWidth(IntroRoad.W0).toFloat()
    IntroRoad.extensionDashes.forEach { (from, to) ->
        drawRect(IntroColors.Orange, Offset(from.toFloat(), y - half), Size((to - from).toFloat(), half * 2))
    }
    IntroRoad.dashes.forEach { dash ->
        val band = IntroRoad.dashOutline(dash, reveal)
        if (band.isNotEmpty()) drawPath(pathOf(band), IntroColors.Orange)
    }
}

private fun DrawScope.drawLogo(f: IntroFrame, shell: Path, visor: Path, road: Path, roadCentre: Path, roadCentreLength: Float, pin: Path, pinDot: Path) {
    withTransform({
        translate(IntroLogo.CX.toFloat(), IntroLogo.CY.toFloat())
        scale(IntroLogo.SCALE.toFloat(), IntroLogo.SCALE.toFloat(), Offset.Zero)
        translate(-54f, -55.5f)
        scale(f.logoScale.toFloat(), f.logoScale.toFloat(), Offset(IntroLogo.ZOOM_X.toFloat(), IntroLogo.ZOOM_Y.toFloat()))
        rotate(f.nod.toFloat(), Offset(IntroLogo.NOD_X.toFloat(), IntroLogo.NOD_Y.toFloat()))
    }) {
        drawPath(shell, IntroColors.Ink)
        // The visor and the road are cut out of the shell: while the helmet nods and the visor swings
        // nothing of them may stick out of its outline.
        clipPath(shell) {
            rotate(f.visor.toFloat(), Offset(IntroLogo.VISOR_X.toFloat(), IntroLogo.VISOR_Y.toFloat())) { drawPath(visor, IntroColors.Visor) }
            // The road is the background showing through the helmet, so it takes the background's own flat
            // orange: a gradient would not follow the nod and would show a seam against the screen.
            when {
                f.logoRoad >= 1 -> drawPath(road, IntroColors.Orange)
                f.logoRoad > 0 -> {
                    // The road appears along its centre line, from the bottom up to the pin.
                    val drawn = Path()
                    PathMeasure().apply { setPath(roadCentre, false) }.getSegment(0f, roadCentreLength * f.logoRoad.toFloat(), drawn, true)
                    val canvas = drawContext.canvas
                    canvas.saveLayer(Rect(0f, 0f, 108f, 108f), Paint())
                    drawPath(road, IntroColors.Orange)
                    drawPath(drawn, Color.White, style = Stroke(9f, cap = StrokeCap.Butt, join = StrokeJoin.Round), blendMode = BlendMode.DstIn)
                    canvas.restore()
                }
            }
        }
        if (f.pinAlpha > 0) layer(f.pinAlpha.toFloat()) {
            translate(0f, f.pinY.toFloat()) {
                drawPath(pin, IntroColors.Visor)
                drawPath(pinDot, IntroColors.Ink)
            }
        }
    }
}

private fun DrawScope.drawBike(f: IntroFrame, engine: Path, tank: Path) {
    val pose = IntroRoad.bikePose(f.bikeTravel)
    withTransform({
        translate(pose.at.x.toFloat(), pose.at.y.toFloat())
        rotate(pose.angle.toFloat(), Offset.Zero)
        scale((pose.scale * pose.facing).toFloat(), pose.scale.toFloat(), Offset.Zero)
    }) {
        val ink = IntroColors.Ink
        if (f.engineAlpha > 0) layer(f.engineAlpha.toFloat()) {
            scale(f.engineScale.toFloat(), f.engineScale.toFloat(), Offset(-2f, -86f)) {
                drawPath(engine, ink, style = Fill)
                drawPath(engine, ink, style = Stroke(10f, join = StrokeJoin.Round))
            }
        }
        for (i in 0..1) {
            val drawn = f.wheel(i).toFloat()
            if (drawn > 0) {
                val cx = if (i == 0) -92f else 92f
                drawArc(ink, -90f, 360f * drawn, false, Offset(cx - 46f, -98f), Size(92f, 92f), style = Stroke(14f, cap = StrokeCap.Round))
            }
        }
        bikeStrokes.forEachIndexed { i, stroke ->
            val drawn = f.stroke(i).toFloat()
            if (drawn > 0) {
                val line = Path().apply {
                    stroke.partial(drawn).forEachIndexed { k, p -> if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
                }
                drawPath(line, ink, style = Stroke(stroke.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        val hubs = f.hubsAlpha.toFloat()
        if (hubs > 0) {
            drawCircle(ink, 9f, Offset(-92f, -52f), alpha = hubs)
            drawCircle(ink, 9f, Offset(92f, -52f), alpha = hubs)
            drawCircle(ink, 11f, Offset(76f, -128f), alpha = hubs)
        }
        if (f.tankAlpha > 0) translate(0f, f.tankY.toFloat()) { drawPath(tank, IntroColors.Cream, alpha = f.tankAlpha.toFloat()) }
    }
}
