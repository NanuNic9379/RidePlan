package io.github.nanunic9379.rideplan.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * When the opening animation plays: only on a cold start of the app from its launcher icon. Never
 * when the app comes back from the background, when the activity is recreated (rotation, theme,
 * language), when a link, a shared file, a shortcut or a notification opens it on a given screen,
 * and never during navigation. The rider's switch, reduced motion, Battery Saver and a screen
 * reader skip it too: the app opens at once.
 */
object OpeningIntroGate {
    fun shouldPlay(
        coldStart: Boolean,
        fromLauncher: Boolean,
        enabled: Boolean,
        reducedMotion: Boolean,
        powerSaving: Boolean,
        screenReader: Boolean,
        navigating: Boolean,
    ): Boolean = coldStart && fromLauncher && enabled && !reducedMotion && !powerSaving && !screenReader && !navigating
}

/** GSAP-style easing curves, so the app follows the approved intro video frame by frame. */
object IntroEasing {
    fun linear(x: Double) = x
    fun power1Out(x: Double) = 1 - (1 - x).pow(2)
    fun power1InOut(x: Double) = if (x < 0.5) 2 * x * x else 1 - (-2 * x + 2).pow(2) / 2
    fun power2Out(x: Double) = 1 - (1 - x).pow(3)
    fun power2InOut(x: Double) = if (x < 0.5) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
    fun power3In(x: Double) = x.pow(4)
    fun power3Out(x: Double) = 1 - (1 - x).pow(4)
    fun sineIn(x: Double) = 1 - cos(x * PI / 2)
    fun sineOut(x: Double) = sin(x * PI / 2)

    /** Overshoots past the end and settles back: the helmet's nod. */
    fun backOut(x: Double, s: Double = 2.2): Double {
        val y = x - 1
        return 1 + (s + 1) * y * y * y + s * y * y
    }
}

/**
 * One frame of the opening, at [t] seconds: every value the drawing needs, nothing else. The
 * timings are those of the approved video (RidePlan intro v3): the bike is drawn, the road
 * unrolls to the helmet, the bike rides into it, the logo's road and pin land, the helmet nods
 * and closes its visor, the name comes up.
 */
class IntroFrame(val t: Double) {
    private fun progress(start: Double, duration: Double, ease: (Double) -> Double): Double =
        ease(((t - start) / duration).coerceIn(0.0, 1.0))

    /** How much of a stroke drawn with a 1 / 1.2 dash and an offset of 1.1 is visible (as in the video). */
    private fun dashDrawn(e: Double) = (1.1 * e - 0.1).coerceIn(0.0, 1.0)

    /** The two wheels, drawn as circles from the top, clockwise. */
    fun wheel(i: Int): Double = dashDrawn(progress(0.1 + 0.08 * i, 0.5, IntroEasing::power2InOut))
    val hubsAlpha get() = progress(0.45, 0.2, IntroEasing::power1Out)

    /** The frame strokes, one after another. */
    fun stroke(i: Int): Double = dashDrawn(progress(0.35 + 0.07 * i, 0.32, IntroEasing::power2Out))
    private val engine get() = progress(0.6, 0.3, IntroEasing::power2Out)
    val engineAlpha get() = engine
    val engineScale get() = 0.9 + 0.1 * engine
    private val tank get() = progress(0.7, 0.35, IntroEasing::power3Out)
    val tankAlpha get() = tank
    /** Video pixels: the tank drops into place. */
    val tankY get() = -10 * (1 - tank)

    /** Share of the perspective road unrolled from the foreground to the helmet. */
    val roadReveal get() = progress(0.8, 0.7, IntroEasing::power2InOut)
    private val logoIn get() = progress(1.0, 0.55, IntroEasing::power2Out)
    val logoAlpha get() = logoIn
    val logoScale get() = 0.94 + 0.06 * logoIn

    /** The bike's journey along the road, 0 at the start, 1 inside the helmet. */
    val bikeTravel get() = progress(1.45, 1.3, IntroEasing::sineIn)
    val bikeAlpha get() = 1 - progress(2.57, 0.18, IntroEasing::linear)

    /** Share of the logo's own road drawn. */
    val logoRoad get() = dashDrawn(progress(2.68, 0.5, IntroEasing::sineOut))
    val perspectiveAlpha get() = 1 - progress(2.5, 0.3, IntroEasing::power1InOut)
    private val pin get() = progress(3.0, 0.4, IntroEasing::power3Out)
    val pinAlpha get() = pin
    /** Icon units: the pin lands from above. */
    val pinY get() = -5 * (1 - pin)

    /** Degrees, clockwise: a small nod with a soft overshoot. */
    val nod: Double
        get() = if (t < 3.48) 9 * progress(3.2, 0.28, IntroEasing::power2Out)
        else 9 * (1 - progress(3.48, 0.5, IntroEasing::backOut))

    /** Degrees: the visor is raised (-26) until it closes. */
    val visor get() = -26 * (1 - progress(3.62, 0.32, IntroEasing::power3In))

    private val word get() = progress(3.85, 0.55, IntroEasing::power3Out)
    val wordAlpha get() = word
    /** Video pixels: the name rises into place. */
    val wordY get() = 14 * (1 - word)
    /** Video pixels: letter [i] of [count] closes in towards its place. */
    fun letterX(i: Int, count: Int, spread: Double = 14.0) =
        (i - (count - 1) / 2.0) * spread * (1 - progress(3.85, 0.7, IntroEasing::power3Out))

    /** The whole opening fades into the first screen at the end. */
    val sceneAlpha get() = 1 - progress(FADE_START, FADE, IntroEasing::linear)

    val finished get() = t >= TOTAL

    companion object {
        const val FADE_START = 4.6
        const val FADE = 0.3
        /** Seconds, fade included. */
        const val TOTAL = FADE_START + FADE
        const val FRAME_STROKES = 6
    }
}

/** A point in the video's frame (1080 x 1920 pixels). */
data class IntroPoint(val x: Double, val y: Double)

/**
 * The cream road in perspective, in the video's pixels. It narrows linearly along its centre line
 * from [W0] in the foreground to the width of the logo's own road where the two meet; the dashes
 * shrink with it. A straight run of constant width before the video's start keeps the road
 * coming from beyond the edge on screens wider than the video.
 */
object IntroRoad {
    const val W0 = 240.0
    /** The logo road's width at its bottom end, in video pixels (6.6 icon units). */
    const val W1 = 6.6 * IntroLogo.SCALE
    /** Where the bike stands while it is drawn. */
    const val BIKE_X = 250.0
    private const val EXTENSION_START = -1400.0

    /** The centre line of the video, densely resampled every ~2 px: x, y. */
    val centre: List<IntroPoint> by lazy { resample(sampleCurve()) }
    /** Its length in video pixels. */
    val length: Double by lazy { centre.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.sum() }

    fun width(p: Double) = W0 + (W1 - W0) * p

    private fun sampleCurve(): List<IntroPoint> {
        val segments: List<(Double) -> IntroPoint> = listOf(
            { t -> IntroPoint(-60 + 660 * t, 1600.0) },
            { t -> bezier(IntroPoint(600.0, 1600.0), IntroPoint(900.0, 1600.0), IntroPoint(900.0, 1330.0), IntroPoint(700.0, 1278.0), t) },
            { t -> bezier(IntroPoint(700.0, 1278.0), IntroPoint(560.0, 1240.0), IntroPoint(466.0, 1175.0), IntroPoint(466.0, 1050.0), t) },
        )
        val perSegment = 300
        return segments.flatMap { seg -> (0 until perSegment).map { seg(it / perSegment.toDouble()) } } + IntroPoint(466.0, 1050.0)
    }

    private fun bezier(p0: IntroPoint, p1: IntroPoint, p2: IntroPoint, p3: IntroPoint, t: Double): IntroPoint {
        val u = 1 - t
        return IntroPoint(
            u * u * u * p0.x + 3 * u * u * t * p1.x + 3 * u * t * t * p2.x + t * t * t * p3.x,
            u * u * u * p0.y + 3 * u * u * t * p1.y + 3 * u * t * t * p2.y + t * t * t * p3.y,
        )
    }

    private fun resample(points: List<IntroPoint>, step: Double = 2.0): List<IntroPoint> {
        val lengths = DoubleArray(points.size)
        for (i in 1 until points.size) lengths[i] = lengths[i - 1] + hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        val total = lengths.last()
        val n = (total / step).toInt()
        var j = 0
        return (0..n).map { i ->
            val s = total * i / n
            while (j < points.size - 2 && lengths[j + 1] < s) j++
            val f = (s - lengths[j]) / (lengths[j + 1] - lengths[j]).takeIf { it > 0 }.let { it ?: 1.0 }
            IntroPoint(points[j].x + f * (points[j + 1].x - points[j].x), points[j].y + f * (points[j + 1].y - points[j].y))
        }
    }

    /** Index on [centre] at share [p] of the length. */
    private fun index(p: Double) = (p.coerceIn(0.0, 1.0) * (centre.size - 1)).roundToInt()

    /** The unit normal of the centre line at index [i]. */
    private fun normal(i: Int): IntroPoint {
        val a = centre[max(0, i - 1)]
        val b = centre[min(centre.size - 1, i + 1)]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val d = hypot(dx, dy).takeIf { it > 0 } ?: 1.0
        return IntroPoint(-dy / d, dx / d)
    }

    /**
     * The outline of the road unrolled up to share [reveal] of the video's road (the straight run
     * before it appears at once): left edge forward, right edge back.
     */
    fun outline(reveal: Double): List<IntroPoint> {
        if (reveal <= 0) return emptyList()
        val last = index(reveal)
        val h0 = W0 / 2
        val left = mutableListOf(IntroPoint(EXTENSION_START, centre[0].y - h0))
        val right = mutableListOf(IntroPoint(EXTENSION_START, centre[0].y + h0))
        for (i in 0..last) {
            val c = centre[i]
            val n = normal(i)
            val h = width(i / (centre.size - 1).toDouble()) / 2
            left += IntroPoint(c.x + n.x * h, c.y + n.y * h)
            right += IntroPoint(c.x - n.x * h, c.y - n.y * h)
        }
        return left + right.asReversed()
    }

    /** One dash of the centre line: a thin band from [start] to [end] (shares of the length). */
    class Dash(val start: Double, val end: Double)

    /**
     * The centre dashes of the video's road: length, gap and thickness scale with the local road
     * width; none in the last 7 %, where the road is the logo's own.
     */
    val dashes: List<Dash> by lazy {
        val out = mutableListOf<Dash>()
        var s = 0.0
        while (true) {
            val w = width(s / length)
            val ln = 0.34 * w
            val gap = 0.30 * w
            if (s + ln > length * 0.93) break
            out += Dash(s / length, (s + ln) / length)
            s += ln + gap
        }
        out
    }

    /** Dashes of the straight run before the video's road, in video x: from, to. */
    val extensionDashes: List<Pair<Double, Double>> by lazy {
        val out = mutableListOf<Pair<Double, Double>>()
        var end = centre[0].x - 0.30 * W0
        while (end > EXTENSION_START) {
            out += (end - 0.34 * W0) to end
            end -= 0.64 * W0
        }
        out
    }

    /** Half thickness of a dash where the road is [w] wide. */
    fun dashHalfWidth(w: Double) = max(1.2, 0.05 * w) / 2

    /**
     * The band of a dash cut at share [reveal]: left side forward, right side back; empty when
     * nothing of it is unrolled yet.
     */
    fun dashOutline(dash: Dash, reveal: Double): List<IntroPoint> {
        val endShare = min(dash.end, reveal)
        if (endShare <= dash.start) return emptyList()
        val i0 = index(dash.start)
        val i1 = index(endShare)
        val th = dashHalfWidth(width(dash.start))
        val a = (i0..i1).map { i -> val c = centre[i]; val n = normal(i); IntroPoint(c.x + n.x * th, c.y + n.y * th) }
        val b = (i0..i1).map { i -> val c = centre[i]; val n = normal(i); IntroPoint(c.x - n.x * th, c.y - n.y * th) }
        return a + b.asReversed()
    }

    /** Where the bike starts: the first share of the road at or past [BIKE_X]. */
    val bikeStart: Double by lazy {
        val i = (0..400).firstOrNull { k -> centre[index(k / 400.0)].x >= BIKE_X } ?: 0
        i / 400.0
    }

    /**
     * The share of the road reached at [travel] (0..1). The bike moves at a constant real speed,
     * so on screen its speed follows the road width: it slows down as it recedes.
     */
    fun bikeShare(travel: Double): Double {
        val r = W1 / width(bikeStart)
        return (width(bikeStart) * r.pow(travel) - W0) / (W1 - W0)
    }

    /** Where the bike is drawn and how: position, tilt (degrees), facing scale and size. */
    class BikePose(val at: IntroPoint, val angle: Double, val facing: Double, val scale: Double)

    fun bikePose(travel: Double): BikePose {
        val p = bikeShare(travel)
        val at = centre[index(p)]
        val step = 2.0 / length
        val b = centre[index(p + step)]
        val c = centre[index(p - step)]
        val dx = b.x - c.x
        val dy = b.y - c.y
        val d = hypot(dx, dy).takeIf { it > 0 } ?: 1.0
        var angle = atan2(dy, dx) * 180 / PI
        angle = when {
            angle > 90 -> angle - 180
            angle < -90 -> angle + 180
            else -> angle
        }.coerceIn(-28.0, 28.0)
        // Facing follows the direction of travel; the bike narrows as it turns away (seen from behind).
        val cx = dx / d
        val facing = (if (cx < 0) -1.0 else 1.0) * (abs(cx) * 2.5).coerceIn(0.35, 1.0)
        return BikePose(at, angle, facing, width(p) / W0)
    }
}

/** Where the real logo (ic_launcher_foreground, 108 icon units) sits in the video's frame. */
object IntroLogo {
    /** Video pixels per icon unit. */
    const val SCALE = 7.76
    /** The icon point (54, 55.5) lands here. */
    const val CX = 540.0
    const val CY = 860.0

    /** The video frame's point of icon point ([u], [v]). */
    fun toVideo(u: Double, v: Double) = IntroPoint(CX + (u - 54) * SCALE, CY + (v - 55.5) * SCALE)

    /** The icon's centre (54, 54): it sits where the system splash draws the icon, the middle of the screen. */
    val anchor get() = toVideo(54.0, 54.0)

    /** Pivot of the nod: the bottom centre of the helmet with its road. */
    const val NOD_X = 54.72
    const val NOD_Y = 80.12
    /** Hinge of the visor. */
    const val VISOR_X = 52.48
    const val VISOR_Y = 57.91
    /** Centre of the logo's entrance zoom. */
    const val ZOOM_X = 54.72
    const val ZOOM_Y = 60.64

    /** Video pixels: the top of the wordmark and its size. */
    const val WORD_TOP = 1160.0
    const val WORD_SIZE = 104.0

    /**
     * Screen pixels per video pixel: the whole scene as in the video on a 1080-pixel-wide screen,
     * smaller when the screen is too short for it (landscape): the bike, 750 video pixels below
     * the icon's centre, must stay on screen.
     */
    fun fit(width: Double, height: Double) = min(width / 1080.0, height / 1600.0)
}
