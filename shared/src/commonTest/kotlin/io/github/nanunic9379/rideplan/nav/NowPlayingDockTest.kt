package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NowPlayingDockTest {
    private fun r(x: Float, y: Float, w: Float, h: Float) = DockRect(x, y, x + w, y + h)

    private val portrait = DockRect(0f, 0f, 390f, 844f)
    private val landscape = DockRect(0f, 0f, 844f, 390f)
    private val banner = r(8f, 8f, 374f, 136f)
    private val arrow = r(145f, 590f, 100f, 105f)

    /** The Touring layout of the canvas, 390 x 844. */
    private val touring = listOf(
        banner, arrow,
        r(8f, 291f, 138f, 68f), r(241f, 399f, 142f, 78f), r(8f, 565f, 76f, 76f), r(8f, 648f, 140f, 108f),
        r(222f, 678f, 161f, 78f), r(8f, 775f, 223f, 61f), r(243f, 775f, 60f, 61f), r(315f, 771f, 68f, 68f),
    )

    /** Essential: only the speed and the arrival. */
    private val essential = listOf(banner, arrow, r(8f, 648f, 140f, 108f), r(222f, 678f, 161f, 78f), r(8f, 775f, 223f, 61f), r(243f, 775f, 60f, 61f), r(315f, 771f, 68f, 68f))

    /** Sport: an extended speed chip across the bottom, the range and the limit on top. */
    private val sport = listOf(
        banner, arrow,
        r(241f, 291f, 142f, 78f), r(8f, 291f, 76f, 76f), r(8f, 620f, 374f, 128f), r(8f, 775f, 223f, 61f), r(243f, 775f, 60f, 61f), r(315f, 771f, 68f, 68f),
    )

    /** The Touring layout of the canvas, 844 x 390. */
    private val touringLandscape = listOf(
        r(8f, 8f, 828f, 121f), r(375f, 250f, 100f, 100f),
        r(15f, 137f, 139f, 68f), r(689f, 137f, 141f, 74f), r(669f, 219f, 161f, 78f), r(15f, 272f, 140f, 102f),
        r(163f, 308f, 66f, 66f), r(479f, 312f, 199f, 58f), r(690f, 312f, 60f, 58f), r(762f, 307f, 68f, 68f),
    )

    private fun check(zones: List<DockRect>, screen: DockRect, barWidth: Float): List<Dock> {
        val docks = NowPlayingDock.docks(zones, screen, barWidth, edge = 8f)
        assertTrue(docks.size >= 2, "a layout keeps a few docks: $docks")
        val clear = NowPlayingDock.keepClear(zones)
        for (d in docks) {
            val bubble = r(d.x, d.y, 64f, 64f)
            assertTrue(clear.none { it.intersects(bubble) }, "bubble at $d covers an element")
            val bar = NowPlayingDock.barRect(d.x, d.bar.y, barWidth, d.bar.end)
            assertTrue(clear.none { it.intersects(bar) }, "bar of $d covers an element")
            assertTrue(DockRect(8f, 8f, screen.right - 8f, screen.bottom - 8f).contains(bar), "bar of $d leaves the screen")
            assertTrue(kotlin.math.abs(d.bar.y - d.y) <= NowPlayingDock.MAX_SLIDE, "bar of $d slides too far")
        }
        return docks
    }

    @Test
    fun portraitTouringHasTheCanvasDocksAndTheDefaultIsUnderTheBanner() {
        val docks = check(touring, portrait, 374f)
        for (p in listOf(8f to 152f, 8f to 219f, 8f to 367f, 8f to 493f, 318f to 152f, 318f to 327f, 318f to 485f, 318f to 606f)) {
            assertTrue(docks.any { it.x == p.first && it.y == p.second }, "missing dock $p in $docks")
        }
        // A long free run along the right edge gets a dock in the middle too.
        assertTrue(docks.any { it.x == 318f && it.y in 235f..245f }, "no middle dock on the right edge: $docks")
        assertEquals(8f to 152f, NowPlayingDock.default(docks, portrait)!!.let { it.x to it.y })
    }

    @Test
    fun portraitDocksStayClearForEveryPreset() {
        check(touring, portrait, 374f)
        check(essential, portrait, 374f)
        check(sport, portrait, 374f)
    }

    @Test
    fun landscapeDocksAreInTheFreeMiddleAndTheBarIsNarrower() {
        val docks = check(touringLandscape, landscape, 340f)
        assertTrue(docks.any { it.x == 162f && it.y == 137f }, "no dock after the Next stop chip: $docks")
        assertTrue(docks.any { it.x == 617f && it.y == 137f }, "no dock before the Range chip: $docks")
        assertEquals(162f to 137f, NowPlayingDock.default(docks, landscape)!!.let { it.x to it.y })
    }

    @Test
    fun aDockThatCannotOpenItsBarIsDropped() {
        // Two walls leave only a 100 dp wide column: the bubble fits, the 374 dp bar never does.
        val zones = listOf(r(0f, 0f, 150f, 844f), r(250f, 0f, 140f, 844f))
        assertTrue(NowPlayingDock.docks(zones, portrait, 374f, edge = 8f).isEmpty())
        // Without the bar the same column has docks.
        assertTrue(NowPlayingDock.docks(zones, portrait, 60f, edge = 8f).isNotEmpty())
    }

    @Test
    fun theBarSlidesToTheNearestClearRowAndKeepsItsSide() {
        // A chip across the middle of the right edge blocks the bar in place; the row above is clear.
        val zones = listOf(r(100f, 300f, 290f, 100f))
        val clear = NowPlayingDock.keepClear(zones)
        val area = DockRect(8f, 8f, 382f, 836f)
        val spot = assertNotNull(NowPlayingDock.barRow(clear, area, 318f, 330f, 340f))
        assertTrue(spot.end, "the bubble is on the right: the bar grows left")
        assertTrue(spot.y + 64f <= 300f - 8f || spot.y >= 400f + 8f, "the row must be clear: $spot")
        assertTrue(kotlin.math.abs(spot.y - 330f) <= NowPlayingDock.MAX_SLIDE)
        // Nothing clear within 160 dp: no row.
        assertNull(NowPlayingDock.barRow(NowPlayingDock.keepClear(listOf(r(0f, 100f, 390f, 600f))), area, 318f, 330f, 340f))
    }

    @Test
    fun aFlingProjectsAheadAndChoosesThatDock() {
        val docks = check(touring, portrait, 374f)
        // Released at the top left, slowly: the nearest is the default.
        assertEquals(8f to 152f, NowPlayingDock.nearest(docks, 20f, 160f)!!.let { it.x to it.y })
        // The same point thrown to the right at 1500 dp/s lands 180 dp further: the top right dock.
        assertEquals(318f to 152f, NowPlayingDock.nearest(docks, 20f, 160f, vx = 1500f)!!.let { it.x to it.y })
        assertNull(NowPlayingDock.nearest(emptyList(), 0f, 0f))
    }

    @Test
    fun theNextDockCyclesAndWrapsAround() {
        val docks = check(touring, portrait, 374f)
        assertEquals(docks[1], NowPlayingDock.next(docks, docks[0]))
        assertEquals(docks[0], NowPlayingDock.next(docks, docks.last()))
        assertEquals(docks[0], NowPlayingDock.next(docks, null))
        assertNull(NowPlayingDock.next(emptyList(), null))
    }

    @Test
    fun aSavedPositionGoesToTheNearestValidDockOfThisLayout() {
        val docks = check(touring, portrait, 374f)
        val right = docks.first { it.x == 318f && it.y == 485f }
        val saved = NowPlayingDock.encode(right, 390f, 844f)
        assertEquals(right, NowPlayingDock.restore(docks, portrait, saved))
        // A position that is a zone in this layout (the middle of the banner) goes to a free dock.
        val onBanner = NowPlayingDock.restore(docks, portrait, "0.500:0.080")!!
        assertTrue(docks.contains(onBanner))
        // No or broken text: the default.
        val default = NowPlayingDock.default(docks, portrait)
        assertEquals(default, NowPlayingDock.restore(docks, portrait, ""))
        assertEquals(default, NowPlayingDock.restore(docks, portrait, "abc"))
        assertEquals(default, NowPlayingDock.restore(docks, portrait, "2:3"))
    }

    @Test
    fun theSavedTextIsTheCentreInScreenFractions() {
        val dock = Dock(8f, 152f, BarSpot(152f, end = false))
        assertEquals("0.103:0.218", NowPlayingDock.encode(dock, 390f, 844f))
        val (cx, cy) = NowPlayingDock.decode("0.103:0.218", 390f, 844f)!!
        assertTrue(kotlin.math.abs(cx - 40f) < 0.5f && kotlin.math.abs(cy - 184f) < 0.5f)
    }
}
