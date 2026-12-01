package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.profile.Sketch.Pt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackDrawingTest {
    /** A straight line from (0, 100) to (1000, 100), one point every 100 px. */
    private val line = (0..10).map { Pt(it * 100f, 100f) }

    @Test
    fun bandsFollowTheLimits() {
        assertEquals(LeanScale.limits.size + 1, LeanScale.bands)
        assertEquals(0, LeanScale.band(0))
        assertEquals(0, LeanScale.band(9.99))
        assertEquals(1, LeanScale.band(10))
        assertEquals(1, LeanScale.band(-15))
        assertEquals(3, LeanScale.band(39))
        assertEquals(4, LeanScale.band(40))
        assertEquals(4, LeanScale.band(-63))
        // Every band has a colour in both themes.
        assertEquals(LeanScale.bands, LeanScale.light.size)
        assertEquals(LeanScale.bands, LeanScale.dark.size)
    }

    @Test
    fun legendLabelsComeFromTheLimits() {
        val labels = (0 until LeanScale.bands).map(LeanScale::label)
        assertEquals(listOf("0–10°", "10–20°", "20–30°", "30–40°", "40°+"), labels)
        // Each limit opens the next band and closes the one before: one scale, no gaps.
        for ((i, limit) in LeanScale.limits.withIndex()) {
            assertEquals(i, LeanScale.band(limit - 1))
            assertEquals(i + 1, LeanScale.band(limit))
            assertEquals(limit, LeanScale.from(i + 1))
        }
    }

    @Test
    fun theLineIsSplitIntoRunsByBand() {
        val pts = line.take(6)
        // Point i colours the stretch from i-1 to i.
        val runs = TrackLayout.runs(pts, listOf(0, 5, 5, 25, 25, null))
        assertEquals(listOf(StrokeKind.LEAN, StrokeKind.LEAN, StrokeKind.NO_LEAN), runs.map { it.kind })
        assertEquals(listOf(0, 2, 0), runs.map { it.band })
        assertEquals(listOf(pts.subList(0, 3), pts.subList(2, 5), pts.subList(4, 6)), runs.map { it.points })
        // No lean on the outing: one plain run.
        assertEquals(listOf(StrokeKind.PLAIN), TrackLayout.runs(pts, null).map { it.kind })
        assertTrue(TrackLayout.runs(pts.take(1), null).isEmpty())
    }

    @Test
    fun aTapNearTheLinePicksThePointATapFarAwayNothing() {
        assertEquals(3, TrackLayout.nearest(line, 310f, 110f, 24f))
        assertEquals(4, TrackLayout.nearest(line, 360f, 90f, 24f))
        assertEquals(0, TrackLayout.nearest(line, -10f, 100f, 24f))
        assertNull(TrackLayout.nearest(line, 300f, 130f, 24f))
        assertNull(TrackLayout.nearest(emptyList(), 0f, 0f, 24f))
        assertEquals(0, TrackLayout.nearest(listOf(Pt(5f, 5f)), 10f, 10f, 24f))
    }

    @Test
    fun aTapFollowsTheZoomedView() {
        val view = TrackView(scale = 4f, dx = -800f, dy = -200f)
        val shown = line.map(view::apply)
        // Point 3 (300, 100) is shown at (400, 200).
        assertEquals(3, TrackLayout.nearest(shown, 400f, 205f, 24f))
    }

    @Test
    fun arrowsEveryTenthOfTheLengthPointingTheWayRidden() {
        val arrows = TrackLayout.arrows(line, TrackView(), 1000f, 200f)
        assertEquals(TrackLayout.ARROWS - 1, arrows.size)
        arrows.forEachIndexed { i, a -> assertEquals((i + 1) * 100f, a.at.x, 0.01f) }
        assertTrue(arrows.all { abs(it.angle) < 1e-4f })
        // Ridden the other way, the arrows turn round.
        val back = TrackLayout.arrows(line.reversed(), TrackView(), 1000f, 200f)
        assertTrue(back.all { abs(abs(it.angle) - PI.toFloat()) < 1e-4f })
    }

    @Test
    fun zoomingAddsArrowsInBetweenAndKeepsTheOthers() {
        val view = TrackView(scale = 4f, dx = 0f, dy = -300f).panned(0f, 0f, 1000f, 200f)
        val zoomed = TrackLayout.arrows(line, view, 1000f, 200f, minGap = 60f)
        // 4× on screen, 1/10 of the length is 400 px: halved twice still leaves 100 px gaps.
        val xs = zoomed.map { it.at.x }
        assertTrue(zoomed.size >= 9, "$xs")
        assertTrue(xs.zipWithNext { a, b -> b - a }.all { it >= 60f - 0.01f }, "$xs")
        // The arrow at 10% of the length (base x 100) is still there, now at 400.
        assertTrue(xs.any { abs(it - 400f) < 0.01f })
        // Only arrows inside the view.
        assertTrue(xs.all { it in 0f..1000f })
    }

    @Test
    fun noArrowsOnATooShortLine() {
        assertTrue(TrackLayout.arrows(listOf(Pt(1f, 1f)), TrackView(), 100f, 100f).isEmpty())
        assertTrue(TrackLayout.arrows(listOf(Pt(1f, 1f), Pt(1f, 1f)), TrackView(), 100f, 100f).isEmpty())
    }

    @Test
    fun theViewNeverLeavesTheDrawing() {
        val w = 400f
        val h = 300f
        val v = TrackView().zoomed(2f, 0f, 0f, w, h)
        assertEquals(2f, v.scale)
        assertEquals(0f, v.dx)
        // Dragging further right than the left edge is stopped.
        assertEquals(0f, v.panned(500f, 0f, w, h).dx)
        assertEquals(-w, v.panned(-5000f, 0f, w, h).dx)
        // Zooming out past the whole track stops at it.
        assertEquals(TrackView(), v.zoomed(0.1f, 100f, 100f, w, h))
        assertEquals(TrackView.MAX_SCALE, TrackView().zoomed(1000f, 0f, 0f, w, h).scale)
    }

    @Test
    fun framingACurveShowsItWithAMargin() {
        val curve = listOf(Pt(200f, 100f), Pt(220f, 110f), Pt(240f, 100f))
        val v = TrackView.framing(curve, 400f, 300f, 48f)
        assertTrue(v.scale > 1f)
        val shown = curve.map(v::apply)
        assertTrue(shown.all { it.x in 48f - 0.5f..352f + 0.5f && it.y in 0f..300f }, "$shown")
        assertEquals(TrackView(), TrackView.framing(emptyList(), 400f, 300f, 48f))
    }

    private fun curve(t: Int, dur: Double) = CurveStat(
        t = t, durS = dur, lat = 0.0, lon = 0.0, right = true, maxLean = 20, meanLean = 12, physicsLean = 18,
        entryKmh = 60, apexKmh = 45, exitKmh = 60, brake = 0.0, brakeAt = null, trailBraking = false,
        reopenS = null, corrections = 0, leanSeries = "", kmhSeries = "",
    )

    @Test
    fun aCurveCoversItsPointsAndTheOnesAround() {
        val points = (0..10).map { TrackPoint(45.0, 9.0 + it * 0.001, it * 5) }
        assertEquals(2..4, TrackLayout.curveRange(points, curve(12, 6.0)))
        // A curve between two recorded points still gets the two around it.
        assertEquals(2..3, TrackLayout.curveRange(points, curve(11, 2.0)))
        assertNull(TrackLayout.curveRange(points, curve(80, 2.0)))
        assertNull(TrackLayout.curveRange(emptyList(), curve(0, 2.0)))
    }

    @Test
    fun curvesAreNumberedInTheOrderRiddenAndFoundByTime() {
        val a = curve(100, 4.0)
        val b = curve(20, 3.0)
        val numbered = TrackLayout.numbered(listOf(a, b))
        assertEquals(listOf(b, a), numbered)
        assertEquals(1, TrackLayout.curveAt(102, numbered))
        assertEquals(0, TrackLayout.curveAt(20, numbered))
        assertNull(TrackLayout.curveAt(50, numbered))
    }

    @Test
    fun theDrawingHoldsEverythingForAnyCanvas() {
        val d = TrackLayout.draw(
            planned = line, real = line, lean = List(line.size) { 15 }, view = TrackView(), width = 1000f, height = 200f,
            showPlanned = false, highlight = 2..4, markers = listOf(7 to Pt(300f, 100f)),
        )
        assertTrue(d.planned.isEmpty())
        assertEquals(1, d.runs.size)
        assertEquals(1, d.runs.single().band)
        assertEquals(3, d.highlight.size)
        assertEquals(TrackMarker(7, Pt(300f, 100f)), d.markers.single())
        assertNotNull(d.start)
        assertEquals(Pt(1000f, 100f), d.end)
        assertEquals(TrackLayout.ARROWS - 1, d.arrows.size)
    }
}
