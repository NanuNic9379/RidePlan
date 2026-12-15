package io.github.nanunic9379.rideplan.personal

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.log.LeanScale
import io.github.nanunic9379.rideplan.ride.RideModeTile
import io.github.nanunic9379.rideplan.ride.drawModeTileArt
import io.github.nanunic9379.rideplan.ride.look
import io.github.nanunic9379.rideplan.ui.Brand
import io.github.nanunic9379.rideplan.ui.reducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Simplified drawings of screens the tour cannot point at from the start screen (#295): no
 * screenshots and no words, so they work in every language and theme. Each one loops gently; with
 * reduced motion ([reducedMotion]) it stands still on a frame that tells the whole story.
 */
enum class TourMock(internal val loopMs: Int, internal val stillFrame: Float) {
    PLAN(5200, 1f),
    RIDE_SHEET(4200, 0.6f),
    GROUP(6000, 0.62f),
    OUTING(6400, 0.55f),
    CURVE(4800, 0.55f),
    STATS(5600, 1f),
    REPORT(5200, 1f),
    CRASH(6000, 0.12f),
    RELAYS(5400, 0.3f),
}

@Immutable
private class MockPalette(
    val dark: Boolean,
    val background: Color,
    val map: Color,
    val road: Color,
    val surface: Color,
    val raised: Color,
    val line: Color,
    val faint: Color,
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val ring: Color,
    val error: Color,
    val ok: Color,
    val scheme: ColorScheme,
) {
    fun lean(band: Int) = Color(LeanScale.argb(band, dark))
}

@Composable
private fun mockPalette(): MockPalette {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < 0.5f
    return MockPalette(
        dark = dark,
        background = c.surfaceContainer,
        map = if (dark) Color(0xFF26252B) else Color(0xFFEFEAE2),
        road = if (dark) Color(0xFF3A3940) else Color(0xFFFFFFFF),
        surface = c.surface,
        raised = c.surfaceContainerHighest,
        line = c.onSurfaceVariant,
        faint = c.outlineVariant,
        primary = c.primary,
        onPrimary = c.onPrimary,
        accent = Brand.Orange,
        ring = Brand.Orange,
        error = c.error,
        ok = if (dark) Color(0xFF3DAA55) else Color(0xFF1E7A36),
        scheme = c,
    )
}

/** One mock-up, filling [modifier]; [focus] rings one element of [TourMock.RIDE_SHEET]. Hidden from TalkBack: the text next to it says it all. */
@Composable
fun TourMockup(mock: TourMock, modifier: Modifier = Modifier, focus: TourTarget? = null) {
    val palette = mockPalette()
    val still = reducedMotion() || io.github.nanunic9379.rideplan.ui.Motion.reduced
    val progress: State<Float> = if (still) {
        remember(mock) { mutableFloatStateOf(mock.stillFrame) }
    } else {
        rememberInfiniteTransition(label = "tour-mock").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(mock.loopMs, easing = LinearEasing), RepeatMode.Restart),
            label = "tour-mock-t",
        )
    }
    val text = rememberTextMeasurer()
    // The time is read only while drawing: a frame of the loop never recomposes the tour.
    Canvas(modifier.clipToBounds().clearAndSetSemantics {}) {
        drawRect(palette.background)
        val t = progress.value
        when (mock) {
            TourMock.PLAN -> drawPlan(t, palette)
            TourMock.RIDE_SHEET -> drawRideSheet(t, palette, focus)
            TourMock.GROUP -> drawGroup(t, palette)
            TourMock.OUTING -> drawOuting(t, palette)
            TourMock.CURVE -> drawCurve(t, palette)
            TourMock.STATS -> drawStats(t, palette)
            TourMock.REPORT -> drawReport(t, palette)
            TourMock.CRASH -> drawCrash(t, palette, text)
            TourMock.RELAYS -> drawRelays(t, palette)
        }
    }
}

// ---- helpers -------------------------------------------------------------------------------

private fun phase(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun ease(x: Float): Float = 1f - (1f - x) * (1f - x) * (1f - x)

private fun trimmed(path: Path, fraction: Float): Path {
    val measure = PathMeasure()
    measure.setPath(path, false)
    val out = Path()
    if (fraction > 0f) measure.getSegment(0f, measure.length * fraction.coerceIn(0f, 1f), out, true)
    return out
}

private fun DrawScope.pill(rect: Rect, color: Color) =
    drawRoundRect(color, rect.topLeft, rect.size, CornerRadius(rect.height / 2, rect.height / 2))

private fun DrawScope.textLine(x: Float, y: Float, width: Float, color: Color, thick: Float = px(2.4f)) =
    drawRoundRect(color, Offset(x, y - thick / 2), Size(width, thick), CornerRadius(thick / 2, thick / 2))

private fun DrawScope.mapBackground(p: MockPalette, area: Rect) {
    drawRect(p.map, area.topLeft, area.size)
    val roads = listOf(
        listOf(0f to 0.30f, 0.35f to 0.20f, 0.65f to 0.42f, 1f to 0.35f),
        listOf(0.20f to 0f, 0.28f to 0.45f, 0.18f to 0.80f, 0.30f to 1f),
        listOf(0f to 0.85f, 0.45f to 0.70f, 0.70f to 0.95f, 1f to 0.80f),
        listOf(0.75f to 0f, 0.70f to 0.35f, 0.88f to 0.70f, 0.82f to 1f),
    )
    for (r in roads) {
        val path = Path()
        val pts = r.map { (x, y) -> Offset(area.left + x * area.width, area.top + y * area.height) }
        path.moveTo(pts[0].x, pts[0].y)
        path.cubicTo(pts[1].x, pts[1].y, pts[2].x, pts[2].y, pts[3].x, pts[3].y)
        drawPath(path, p.road, style = Stroke(width = px(5), cap = StrokeCap.Round))
    }
}

/** [v] dp in pixels. */
private fun DrawScope.px(v: Number): Float = v.toFloat() * density

/** Pin standing on [at]: a round head over a point, as on the map. */
private fun DrawScope.pin(at: Offset, color: Color, scale: Float, p: MockPalette) {
    if (scale <= 0f) return
    val r = px(9) * scale
    val head = Offset(at.x, at.y - r * 1.9f)
    val tail = Path().apply {
        moveTo(at.x, at.y)
        lineTo(head.x - r * 0.75f, head.y + r * 0.55f)
        lineTo(head.x + r * 0.75f, head.y + r * 0.55f)
        close()
    }
    drawPath(tail, color)
    drawCircle(color, r, head)
    drawCircle(p.onPrimary, r * 0.4f, head)
}

private fun DrawScope.ringAround(rect: Rect, p: MockPalette) {
    val pad = px(4)
    drawRoundRect(
        p.ring,
        Offset(rect.left - pad, rect.top - pad),
        Size(rect.width + 2 * pad, rect.height + 2 * pad),
        CornerRadius(px(10), px(10)),
        style = Stroke(px(3)),
    )
}

// ---- plan ----------------------------------------------------------------------------------

private fun DrawScope.drawPlan(t: Float, p: MockPalette) {
    val area = Rect(Offset.Zero, size)
    mapBackground(p, area)
    val stops = listOf(Offset(0.16f, 0.80f), Offset(0.48f, 0.42f), Offset(0.84f, 0.66f))
        .map { Offset(it.x * size.width, it.y * size.height) }
    // Stops drop in one after the other, the road follows each new one.
    for (i in 0 until stops.size - 1) {
        val a = stops[i]
        val b = stops[i + 1]
        val path = Path().apply {
            moveTo(a.x, a.y)
            cubicTo(a.x + (b.x - a.x) * 0.2f, a.y - size.height * 0.35f, b.x - (b.x - a.x) * 0.3f, b.y + size.height * 0.30f, b.x, b.y)
        }
        val shown = ease(phase(t, 0.18f + i * 0.24f, 0.36f + i * 0.24f))
        drawPath(trimmed(path, shown), p.accent, style = Stroke(px(5), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    stops.forEachIndexed { i, s -> pin(s, p.primary, ease(phase(t, i * 0.24f, i * 0.24f + 0.08f)), p) }
    // The riding mode tiles over the map (Fast, Balanced, Curvy, More), Curvy chosen: the real tile drawing.
    val gap = px(6)
    val tileW = (size.width - 2 * px(10) - 3 * gap) / 4
    val tiles = listOf(RideModeTile.FAST, RideModeTile.BALANCED, RideModeTile.CURVES, RideModeTile.CUSTOM)
    tiles.forEachIndexed { i, tile ->
        val r = Rect(Offset(px(10) + i * (tileW + gap), px(10)), Size(tileW, px(56)))
        val corner = CornerRadius(px(12), px(12))
        val look = tile.look(p.scheme, p.dark)
        val shape = Path().apply { addRoundRect(RoundRect(r, corner)) }
        clipPath(shape) {
            inset(r.left, r.top, size.width - r.right, size.height - r.bottom) { drawModeTileArt(tile, look, compact = true) }
        }
        val selected = i == 2
        drawRoundRect(
            if (selected) p.scheme.primary else p.scheme.outlineVariant,
            r.topLeft, r.size, corner, style = Stroke(if (selected) px(3) else px(1)),
        )
        val y = if (tile == RideModeTile.BALANCED) r.top + px(12) else r.bottom - px(12)
        textLine(r.left + px(8), y, tileW * 0.5f, look.label.copy(alpha = 0.85f), px(3))
    }
}

// ---- ride sheet ----------------------------------------------------------------------------

private fun DrawScope.drawRideSheet(t: Float, p: MockPalette, focus: TourTarget?) {
    val mapH = size.height * 0.24f
    mapBackground(p, Rect(0f, 0f, size.width, mapH))
    val route = Path().apply {
        moveTo(size.width * 0.1f, mapH * 0.75f)
        cubicTo(size.width * 0.35f, mapH * 0.05f, size.width * 0.6f, mapH * 1.1f, size.width * 0.9f, mapH * 0.3f)
    }
    drawPath(route, p.accent, style = Stroke(px(4), cap = StrokeCap.Round))
    // The sheet.
    val top = mapH - px(8)
    // The sheet content is 186 dp tall (focus ring included); squeeze its vertical gaps if the
    // illustration is shorter, so the button row is never cut off.
    val fit = ((size.height - top - px(10)) / px(186)).coerceIn(0.5f, 1f)
    fun dy(v: Number) = px(v) * fit
    drawRoundRect(p.surface, Offset(0f, top), Size(size.width, size.height - top + dy(16)), CornerRadius(px(16), px(16)))
    val left = px(16)
    val right = size.width - px(16)
    fun alpha(target: TourTarget) = if (focus == null || focus == target) 1f else 0.45f
    // Header: where, the time big, the distance, the share button.
    textLine(left, top + dy(16), size.width * 0.4f, p.line.copy(alpha = 0.6f), px(4))
    textLine(left, top + dy(32), size.width * 0.26f, p.line.copy(alpha = 0.95f), px(9))
    textLine(left + size.width * 0.3f, top + dy(34), size.width * 0.12f, p.line.copy(alpha = 0.6f), px(4))
    val share = Offset(right - px(18), top + dy(26))
    drawCircle(p.raised.copy(alpha = alpha(TourTarget.SHARE)), px(17), share)
    // Share glyph: three dots joined.
    val g = px(6)
    val dots = listOf(Offset(share.x + g, share.y - g), Offset(share.x - g, share.y), Offset(share.x + g, share.y + g))
    drawLine(p.line.copy(alpha = alpha(TourTarget.SHARE)), dots[0], dots[1], px(1.5f))
    drawLine(p.line.copy(alpha = alpha(TourTarget.SHARE)), dots[1], dots[2], px(1.5f))
    dots.forEach { drawCircle(p.line.copy(alpha = alpha(TourTarget.SHARE)), px(2.5f), it) }
    // The riding mode chips.
    val chipsY = top + dy(52)
    for (i in 0 until 3) {
        val w = size.width * 0.22f
        val r = Rect(Offset(left + i * (w + px(8)), chipsY), Size(w, px(18)))
        pill(r, if (i == 0) p.primary.copy(alpha = 0.55f) else p.raised.copy(alpha = 0.6f))
    }
    // The card with two rows: Options (what the road avoids) and Things to know (a count).
    val card = Rect(Offset(left, chipsY + dy(28)), Size(right - left, dy(58)))
    // The card with the rows stays dim while a button is lit up.
    val dim = if (focus == null) 1f else 0.45f
    drawRoundRect(p.raised.copy(alpha = 0.6f * dim), card.topLeft, card.size, CornerRadius(px(10), px(10)))
    val rowH = card.height / 2
    textLine(card.left + px(14), card.top + rowH * 0.38f, size.width * 0.22f, p.line.copy(alpha = 0.9f * dim), px(5))
    textLine(card.left + px(14), card.top + rowH * 0.72f, size.width * 0.4f, p.line.copy(alpha = 0.5f * dim), px(3.5f))
    textLine(card.left + px(14), card.top + rowH * 1.5f, size.width * 0.28f, p.line.copy(alpha = 0.9f * dim), px(5))
    drawCircle(p.primary.copy(alpha = 0.5f * dim), px(7), Offset(card.right - px(34), card.top + rowH * 1.5f))
    // Save and Go: Go is the main action.
    val buttonsY = card.bottom + dy(14)
    val half = (card.width - px(10)) / 2
    val saveRect = Rect(Offset(left, buttonsY), Size(half, dy(30)))
    drawRoundRect(p.line.copy(alpha = 0.6f), saveRect.topLeft, saveRect.size, CornerRadius(dy(15), dy(15)), style = Stroke(px(1.2f)))
    textLine(saveRect.center.x - px(14), saveRect.center.y, px(28), p.line.copy(alpha = 0.8f), px(5))
    val nav = Rect(Offset(left + half + px(10), buttonsY), Size(half, dy(30)))
    pill(nav, p.primary.copy(alpha = alpha(TourTarget.NAVIGATE)))
    textLine(nav.center.x - px(10), nav.center.y, px(20), p.onPrimary.copy(alpha = 0.9f * alpha(TourTarget.NAVIGATE)), px(5))
    when (focus) {
        TourTarget.NAVIGATE -> ringAround(nav, p)
        TourTarget.SHARE -> ringAround(Rect(share, px(17)), p)
        else -> Unit
    }
}

// ---- group ride ----------------------------------------------------------------------------

/**
 * A group ride: two riders move along the group route, a third one has stopped off it. The group
 * menu below lists them with a speed pill each; "ride there" lights up on the stopped rider and a
 * dashed road leads to them, then back onto the group route.
 */
private fun DrawScope.drawGroup(t: Float, p: MockPalette) {
    val mapH = size.height * 0.52f
    mapBackground(p, Rect(0f, 0f, size.width, mapH))
    val route = Path().apply {
        moveTo(size.width * 0.06f, mapH * 0.78f)
        cubicTo(size.width * 0.32f, mapH * 0.05f, size.width * 0.62f, mapH * 1.05f, size.width * 0.94f, mapH * 0.22f)
    }
    drawPath(route, p.accent, style = Stroke(px(5), cap = StrokeCap.Round))
    val measure = PathMeasure().apply { setPath(route, false) }
    val riders = listOf(p.primary, p.ok, p.error)
    // The two moving riders: you (primary) and a friend ahead.
    val me = measure.getPosition(measure.length * (0.22f + 0.08f * ease(phase(t, 0f, 0.3f))))
    val friend = measure.getPosition(measure.length * (0.55f + 0.25f * t))
    // The stopped rider, off the route, with a soft pulse.
    val stopped = Offset(size.width * 0.50f, mapH * 0.18f)
    drawCircle(riders[2].copy(alpha = 0.18f + 0.12f * sin(t * 4f * PI.toFloat())), px(14), stopped)
    // The detour: a dashed road from you to the stopped rider, drawn once "ride there" is tapped.
    val detour = Path().apply {
        moveTo(me.x, me.y)
        quadraticTo((me.x + stopped.x) / 2f, stopped.y + mapH * 0.05f, stopped.x, stopped.y)
    }
    drawPath(
        trimmed(detour, ease(phase(t, 0.35f, 0.65f))),
        p.primary,
        style = Stroke(px(3), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(px(6), px(5)))),
    )
    listOf(me, friend, stopped).forEachIndexed { i, at ->
        drawCircle(p.surface, px(8), at)
        drawCircle(riders[i], px(6), at)
    }
    // The group menu: one row per rider, the speed on the right.
    val top = mapH - px(8)
    drawRoundRect(p.surface, Offset(0f, top), Size(size.width, size.height - top + px(16)), CornerRadius(px(16), px(16)))
    val left = px(16)
    val right = size.width - px(16)
    val rowH = (size.height - top - px(16)) / 3f
    for (i in 0 until 3) {
        val cy = top + px(12) + rowH * (i + 0.5f)
        drawCircle(riders[i], px(7), Offset(left + px(7), cy))
        textLine(left + px(22), cy, size.width * 0.32f, p.line.copy(alpha = 0.8f), px(5))
        val speed = Rect(Offset(right - px(92), cy - px(8)), Size(px(40), px(16)))
        pill(speed, p.raised)
        textLine(speed.left + px(8), speed.center.y, speed.width - px(16), p.line.copy(alpha = 0.7f), px(3))
        if (i == 2) {
            // "Ride there", pressed in the middle of the loop.
            val go = Rect(Offset(right - px(44), cy - px(9)), Size(px(44), px(18)))
            pill(go, p.primary)
            textLine(go.left + px(10), go.center.y, go.width - px(20), p.onPrimary.copy(alpha = 0.9f), px(3))
            if (t in 0.22f..0.42f) ringAround(go, p)
        }
    }
}

// ---- outing --------------------------------------------------------------------------------

/** The ridden road: an S-shaped run of curves, sampled so each piece can take its lean colour. */
private fun outingPoints(size: Size, n: Int): List<Offset> = List(n) { i ->
    val s = i / (n - 1f)
    val x = 0.08f + 0.84f * s
    val y = 0.46f + 0.26f * sin(s * 2.6f * PI.toFloat()) * (0.6f + 0.4f * cos(s * 1.3f * PI.toFloat()))
    Offset(x * size.width, y * size.height)
}

private fun DrawScope.drawOuting(t: Float, p: MockPalette) {
    val area = Rect(Offset.Zero, Size(size.width, size.height * 0.82f))
    mapBackground(p, area)
    val n = 90
    val pts = outingPoints(area.size, n)
    // Lean from how sharply the road turns: tight bends take the warmer bands.
    val bands = IntArray(n) { i ->
        if (i == 0 || i == n - 1) 0 else {
            val a = pts[i - 1]
            val b = pts[i]
            val c = pts[i + 1]
            val turn = abs((b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)) / (size.width * size.width) * 9000f
            turn.toInt().coerceIn(0, LeanScale.bands - 1)
        }
    }
    val base = px(4)
    for (i in 0 until n - 1) {
        drawLine(p.lean(bands[i]), pts[i], pts[i + 1], base * LeanScale.widthFactor(bands[i]), StrokeCap.Round)
    }
    // Numbered curves: a dot on the tightest point of each bend.
    listOf(n / 5, n / 2, 4 * n / 5).forEach { i ->
        val band = (bands.slice((i - 4).coerceAtLeast(0)..(i + 4).coerceAtMost(n - 1)).maxOrNull() ?: 0)
        drawCircle(p.surface, px(7), pts[i])
        drawCircle(p.lean(band), px(5), pts[i])
    }
    // The replay marker rides the line, a scrubber follows below.
    val at = (t * (n - 1)).toInt().coerceIn(0, n - 2)
    val frac = t * (n - 1) - at
    val pos = pts[at] + (pts[at + 1] - pts[at]) * frac
    drawCircle(Color.White, px(9), pos)
    drawCircle(p.primary, px(6.5f), pos)
    val barY = size.height * 0.91f
    val left = px(16)
    val right = size.width - px(16)
    drawRoundRect(p.faint, Offset(left, barY - px(2)), Size(right - left, px(4)), CornerRadius(px(2), px(2)))
    drawRoundRect(p.primary, Offset(left, barY - px(2)), Size((right - left) * t, px(4)), CornerRadius(px(2), px(2)))
    drawCircle(p.primary, px(7), Offset(left + (right - left) * t, barY))
}

// ---- curve sheet ---------------------------------------------------------------------------

private fun DrawScope.drawCurve(t: Float, p: MockPalette) {
    val left = px(14)
    val right = size.width - px(14)
    val gap = px(8)
    val panelH = (size.height - px(16) - 2 * gap) / 3f
    val entry = 0.22f
    val apex = 0.52f
    val exit = 0.80f
    fun lean(x: Float) = if (x < entry - 0.08f || x > exit + 0.08f) 0.03f else {
        val u = ((x - (entry - 0.08f)) / (exit - entry + 0.16f)).coerceIn(0f, 1f)
        sin(u * PI.toFloat()).let { it * it } * 0.92f + 0.03f
    }
    fun speed(x: Float) = 0.85f - 0.5f * kotlin.math.exp(-((x - apex) * (x - apex)) / 0.02f)
    fun decel(x: Float) = 0.08f + 0.8f * kotlin.math.exp(-((x - (apex - 0.14f)) * (x - (apex - 0.14f))) / 0.006f)
    val series = listOf(
        Triple(::lean, p.lean(3), 0),
        Triple(::speed, p.lean(0), 1),
        Triple(::decel, p.line, 2),
    )
    for ((f, color, row) in series) {
        val top = px(8) + row * (panelH + gap)
        drawRoundRect(p.surface, Offset(left - px(6), top), Size(right - left + px(12), panelH), CornerRadius(px(8), px(8)))
        val path = Path()
        val steps = 60
        for (i in 0..steps) {
            val x = i / steps.toFloat()
            val y = top + panelH * (0.88f - 0.76f * f(x))
            val px0 = left + (right - left) * x
            if (i == 0) path.moveTo(px0, y) else path.lineTo(px0, y)
        }
        drawPath(path, color, style = Stroke(px(2.5f), cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Entry, slowest point and exit share one time axis.
        for (m in listOf(entry, apex, exit)) {
            val mx = left + (right - left) * m
            drawLine(p.faint, Offset(mx, top + px(4)), Offset(mx, top + panelH - px(4)), px(1), pathEffect = PathEffect.dashPathEffect(floatArrayOf(px(3), px(3))))
        }
        val cx = left + (right - left) * t
        drawCircle(color, px(4.5f), Offset(cx, top + panelH * (0.88f - 0.76f * f(t))))
    }
    val cx = left + (right - left) * t
    drawLine(p.ring.copy(alpha = 0.7f), Offset(cx, px(6)), Offset(cx, size.height - px(6)), px(1.5f))
}

// ---- statistics ----------------------------------------------------------------------------

private val months = floatArrayOf(0.15f, 0.2f, 0.42f, 0.55f, 0.7f, 0.95f, 0.85f, 0.78f, 0.6f, 0.4f, 0.22f, 0.12f)
private val trend = floatArrayOf(0.78f, 0.7f, 0.74f, 0.58f, 0.62f, 0.5f, 0.46f, 0.38f, 0.42f, 0.3f)

private fun DrawScope.drawStats(t: Float, p: MockPalette) {
    val pad = px(12)
    val split = size.width * 0.56f
    // Month by month: the bars rise once per loop, the busiest month in the brand colour.
    val grow = ease(phase(t, 0f, 0.3f))
    val barArea = Rect(pad, pad, split - pad, size.height - pad)
    drawRoundRect(p.surface, barArea.topLeft - Offset(px(4), px(4)), Size(barArea.width + px(8), barArea.height + px(8)), CornerRadius(px(10), px(10)))
    val slot = barArea.width / months.size
    val busiest = months.indices.maxBy { months[it] }
    months.forEachIndexed { i, v ->
        val h = (barArea.height - px(8)) * v * grow
        val x = barArea.left + i * slot + slot * 0.18f
        drawRoundRect(
            if (i == busiest) p.accent else p.primary.copy(alpha = 0.45f),
            Offset(x, barArea.bottom - px(4) - h),
            Size(slot * 0.64f, h),
            CornerRadius(px(3), px(3)),
        )
    }
    // Technique trend: one dot per outing and the dashed line that sums them up.
    val dotArea = Rect(split + pad, pad, size.width - pad, size.height - pad)
    drawRoundRect(p.surface, dotArea.topLeft - Offset(px(4), px(4)), Size(dotArea.width + px(8), dotArea.height + px(8)), CornerRadius(px(10), px(10)))
    val inner = Rect(dotArea.left + px(8), dotArea.top + px(10), dotArea.right - px(8), dotArea.bottom - px(10))
    trend.forEachIndexed { i, v ->
        val x = inner.left + inner.width * i / (trend.size - 1)
        val y = inner.top + inner.height * (1f - v)
        drawCircle(p.accent.copy(alpha = if (phase(t, 0.25f + i * 0.03f, 0.3f + i * 0.03f) > 0f) 1f else 0.25f), px(4), Offset(x, y))
    }
    val line = Path().apply {
        moveTo(inner.left, inner.top + inner.height * (1f - 0.78f))
        lineTo(inner.right, inner.top + inner.height * (1f - 0.30f))
    }
    drawPath(
        trimmed(line, ease(phase(t, 0.55f, 0.85f))),
        p.line,
        style = Stroke(px(2), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(px(6), px(5)))),
    )
}

// ---- PDF report ----------------------------------------------------------------------------

private fun DrawScope.drawReport(t: Float, p: MockPalette) {
    val paper = Color(0xFFFFFFFF)
    val ink = Color(0xFF5A5660)
    val sheetH = size.height - px(20)
    val sheetW = min(sheetH / 1.414f, size.width * 0.5f)
    val x0 = (size.width - sheetW) / 2f
    val y0 = px(10)
    // The second page waits behind, slightly turned.
    rotate(6f, Offset(x0 + sheetW * 0.8f, y0 + sheetH * 0.6f)) {
        drawRoundRect(Color.Black.copy(alpha = 0.12f), Offset(x0 + px(10), y0 + px(4)), Size(sheetW, sheetH), CornerRadius(px(4), px(4)))
        drawRoundRect(paper.copy(alpha = 0.92f), Offset(x0 + px(8), y0), Size(sheetW, sheetH), CornerRadius(px(4), px(4)))
    }
    val rise = (1f - ease(phase(t, 0f, 0.2f))) * px(8)
    translate(0f, rise) {
        drawRoundRect(Color.Black.copy(alpha = 0.18f), Offset(x0 + px(2), y0 + px(3)), Size(sheetW, sheetH), CornerRadius(px(4), px(4)))
        drawRoundRect(paper, Offset(x0, y0), Size(sheetW, sheetH), CornerRadius(px(4), px(4)))
        val m = sheetW * 0.09f
        drawRect(p.accent, Offset(x0, y0), Size(sheetW, px(5)))
        textLine(x0 + m, y0 + px(16), sheetW * 0.55f, ink, px(5))
        textLine(x0 + m, y0 + px(26), sheetW * 0.35f, ink.copy(alpha = 0.5f), px(3))
        // The road ridden, drawing itself in its lean colours.
        val box = Rect(x0 + m, y0 + px(34), x0 + sheetW - m, y0 + sheetH * 0.55f)
        drawRect(Color(0xFFF3EFE8), box.topLeft, box.size)
        val n = 40
        val pts = List(n) { i ->
            val s = i / (n - 1f)
            Offset(box.left + box.width * (0.08f + 0.84f * s), box.top + box.height * (0.5f + 0.3f * sin(s * 2.2f * PI.toFloat())))
        }
        val drawn = (ease(phase(t, 0.15f, 0.7f)) * (n - 1)).toInt()
        for (i in 0 until drawn) {
            val band = (abs(sin(i / (n - 1f) * 2.2f * PI.toFloat())) * 4.2f).toInt().coerceIn(0, LeanScale.bands - 1)
            drawLine(Color(LeanScale.argb(band, false)), pts[i], pts[i + 1], px(2.2f) * LeanScale.widthFactor(band), StrokeCap.Round)
        }
        // How long at each lean: one short bar per band.
        val barsTop = box.bottom + px(8)
        val shares = floatArrayOf(0.9f, 0.7f, 0.45f, 0.25f, 0.08f)
        val barW = (sheetW - 2 * m)
        shares.forEachIndexed { i, s ->
            val y = barsTop + i * px(6)
            drawRect(Color(LeanScale.argb(i, false)), Offset(x0 + m, y), Size(barW * s * ease(phase(t, 0.5f + i * 0.05f, 0.75f + i * 0.05f)), px(3.5f)))
        }
        // The curves table.
        val rowsTop = barsTop + px(36)
        var y = rowsTop
        while (y < y0 + sheetH - px(8)) {
            textLine(x0 + m, y, sheetW - 2 * m, ink.copy(alpha = 0.25f), px(2.5f))
            y += px(7)
        }
    }
}

// ---- crash alert ---------------------------------------------------------------------------

private fun DrawScope.drawCrash(t: Float, p: MockPalette, text: TextMeasurer) {
    val cx = size.width / 2f
    val ringR = min(size.width, size.height) * 0.24f
    val centre = Offset(cx, size.height * 0.40f)
    // The countdown: a ring that empties and the seconds left.
    val total = 30
    val left = 1f - t
    drawCircle(p.error.copy(alpha = 0.15f), ringR + px(10), centre)
    drawCircle(p.faint, ringR, centre, style = Stroke(px(6)))
    drawArc(
        p.error,
        startAngle = -90f,
        sweepAngle = 360f * left,
        useCenter = false,
        topLeft = Offset(centre.x - ringR, centre.y - ringR),
        size = Size(ringR * 2, ringR * 2),
        style = Stroke(px(6), cap = StrokeCap.Round),
    )
    val seconds = ceil(total * left).toInt().coerceAtLeast(0).toString()
    val laid = text.measure(seconds, TextStyle(fontSize = (ringR / density * 0.8f).sp, fontWeight = FontWeight.SemiBold, color = p.error))
    drawText(laid, topLeft = centre - Offset(laid.size.width / 2f, laid.size.height / 2f))
    // The contacts it will warn: two heads beside a phone.
    val y = centre.y + ringR + px(22)
    for (i in 0 until 2) {
        val c = Offset(cx - px(36) + i * px(26), y)
        drawCircle(p.raised, px(10), c)
        drawCircle(p.line.copy(alpha = 0.8f), px(3.5f), c - Offset(0f, px(2.5f)))
        drawArc(p.line.copy(alpha = 0.8f), 200f, 140f, false, c - Offset(px(6), px(-1)), Size(px(12), px(10)), style = Stroke(px(2)))
    }
    val phone = Rect(Offset(cx + px(22), y - px(10)), Size(px(12), px(20)))
    drawRoundRect(p.line.copy(alpha = 0.8f), phone.topLeft, phone.size, CornerRadius(px(3), px(3)), style = Stroke(px(2)))
    // "I'm OK": the big button, a check mark instead of words.
    val button = Rect(Offset(px(28), size.height - px(44)), Size(size.width - px(56), px(32)))
    pill(button, p.ok)
    val check = Path().apply {
        moveTo(button.center.x - px(8), button.center.y)
        lineTo(button.center.x - px(2), button.center.y + px(6))
        lineTo(button.center.x + px(9), button.center.y - px(6))
    }
    drawPath(check, Color.White, style = Stroke(px(3), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ---- relays --------------------------------------------------------------------------------

/**
 * Two phones with three independent relays between them: sealed messages (a padlock) go from one
 * phone through the relays to the other. No server of ours in the picture, and no words.
 */
private fun DrawScope.drawRelays(t: Float, p: MockPalette) {
    val w = size.width
    val h = size.height
    val ink = p.line.copy(alpha = 0.8f)
    fun phone(cx: Float): Rect {
        val r = Rect(Offset(cx - px(18), h / 2f - px(30)), Size(px(36), px(60)))
        drawRoundRect(p.surface, r.topLeft, r.size, CornerRadius(px(6), px(6)))
        drawRoundRect(ink, r.topLeft, r.size, CornerRadius(px(6), px(6)), style = Stroke(px(2)))
        drawCircle(p.faint, px(2.5f), Offset(r.center.x, r.bottom - px(6)))
        return r
    }
    val from = phone(w * 0.13f)
    val to = phone(w * 0.87f)
    val relayX = w * 0.5f
    val relayHalf = Offset(px(22), px(12))
    val ys = listOf(0.2f, 0.5f, 0.8f).map { h * it }
    val start = Offset(from.right, from.center.y)
    val end = Offset(to.left, to.center.y)
    for (y in ys) {
        drawLine(p.faint, start, Offset(relayX - relayHalf.x, y), px(2))
        drawLine(p.faint, Offset(relayX + relayHalf.x, y), end, px(2))
    }
    for (y in ys) {
        val box = Rect(Offset(relayX - relayHalf.x, y - relayHalf.y), Size(relayHalf.x * 2, relayHalf.y * 2))
        drawRoundRect(p.raised, box.topLeft, box.size, CornerRadius(px(5), px(5)))
        drawRoundRect(p.faint, box.topLeft, box.size, CornerRadius(px(5), px(5)), style = Stroke(px(1.5f)))
        textLine(box.left + px(8), y - px(3), box.width - px(22), p.line.copy(alpha = 0.6f), px(2.4f))
        textLine(box.left + px(8), y + px(4), box.width - px(22), p.line.copy(alpha = 0.35f), px(2.4f))
        drawCircle(p.ok, px(2.5f), Offset(box.right - px(6), y - px(3)))
    }
    // Sealed messages, one per relay, each leaving a moment after the one before.
    ys.forEachIndexed { i, y ->
        val s = (t + i / 3f) % 1f
        val at = if (s < 0.5f) lerpOffset(start, Offset(relayX - relayHalf.x, y), s * 2f)
        else lerpOffset(Offset(relayX + relayHalf.x, y), end, (s - 0.5f) * 2f)
        val pack = Rect(at - Offset(px(9), px(7)), Size(px(18), px(14)))
        drawRoundRect(p.surface, pack.topLeft, pack.size, CornerRadius(px(4), px(4)))
        drawRoundRect(p.accent, pack.topLeft, pack.size, CornerRadius(px(4), px(4)), style = Stroke(px(1.5f)))
        padlock(pack.center, p.accent)
    }
}

private fun lerpOffset(a: Offset, b: Offset, f: Float): Offset = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)

private fun DrawScope.padlock(c: Offset, color: Color) {
    val bodyW = px(8)
    val bodyH = px(5.5f)
    drawArc(color, 180f, 180f, false, Offset(c.x - px(2.5f), c.y - bodyH / 2f - px(3.5f)), Size(px(5), px(6)), style = Stroke(px(1.4f)))
    drawRoundRect(color, Offset(c.x - bodyW / 2f, c.y - bodyH / 2f + px(1)), Size(bodyW, bodyH), CornerRadius(px(1.5f), px(1.5f)))
}
