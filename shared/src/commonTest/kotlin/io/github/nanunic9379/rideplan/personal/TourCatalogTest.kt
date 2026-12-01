package io.github.nanunic9379.rideplan.personal

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TourCatalogTest {
    @Test
    fun offerShowsOnlyWhilePending() {
        assertTrue(TourCatalog.shouldOffer(pending = true, whatsNewOpen = false, navigating = false, tourOpen = false))
        // Once answered (started or skipped) it is never offered again.
        assertFalse(TourCatalog.shouldOffer(pending = false, whatsNewOpen = false, navigating = false, tourOpen = false))
    }

    @Test
    fun offerWaitsForWhatsNewNavigationAndTheTourItself() {
        assertFalse(TourCatalog.shouldOffer(pending = true, whatsNewOpen = true, navigating = false, tourOpen = false))
        assertFalse(TourCatalog.shouldOffer(pending = true, whatsNewOpen = false, navigating = true, tourOpen = false))
        assertFalse(TourCatalog.shouldOffer(pending = true, whatsNewOpen = false, navigating = false, tourOpen = true))
    }

    @Test
    fun stepsAreShortAndHaveUniqueKeys() {
        val keys = TourStep.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(keys.size in 10..12, "A tour of ${keys.size} steps: keep it between 10 and 12")
    }

    @Test
    fun everyStepHasSomethingToShowWithoutItsTarget() {
        for (step in TourStep.entries) {
            // A step with no target and no drawing would be a bare card: only the first screens,
            // always reachable from the start, may rely on their icon.
            if (step.target == null) assertTrue(step.mock != null, "${step.key} needs a mock-up")
        }
        // The tour opens on the home screen and goes deeper: it starts on the real UI.
        assertTrue(TourStep.entries.first().target != null)
        assertTrue(TourStep.entries.count { it.target != null } >= 5)
    }

    @Test
    fun targetsAreUsedOnce() {
        val targets = TourStep.entries.mapNotNull { it.target }
        assertEquals(targets.size, targets.toSet().size)
    }

    @Test
    fun missingTargetFallsBackToACard() {
        for (step in TourStep.entries) {
            val view = TourCatalog.view(step, targetVisible = false)
            assertEquals(TourCatalog.View.Card(step.mock), view, step.key)
        }
    }

    @Test
    fun visibleTargetIsLitUp() {
        assertEquals(TourCatalog.View.Spotlight(TourTarget.NEW_RIDE), TourCatalog.view(TourStep.NEW_RIDE, targetVisible = true))
        // A step without a target stays a card even if something is "visible".
        assertEquals(TourCatalog.View.Card(TourMock.CRASH), TourCatalog.view(TourStep.CRASH, targetVisible = true))
    }

    @Test
    fun visibilityNeedsSizeAndAPlaceOnScreen() {
        val screen = IntSize(1080, 2400)
        assertFalse(TourCatalog.visible(null, screen, 8f))
        assertTrue(TourCatalog.visible(Rect(100f, 100f, 300f, 200f), screen, 8f))
        // Scrolled away or squashed to nothing: a hole there would light up nothing.
        assertFalse(TourCatalog.visible(Rect(100f, 100f, 100f, 200f), screen, 8f))
        assertFalse(TourCatalog.visible(Rect(100f, 2500f, 300f, 2600f), screen, 8f))
        assertFalse(TourCatalog.visible(Rect(-300f, 100f, -10f, 200f), screen, 8f))
    }

    private fun overlaps(a: IntRect, b: IntRect) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    private fun calloutRect(p: TourPlacement.Placement, height: Int) = IntRect(p.x, p.y, p.x + p.width, p.y + height)

    @Test
    fun calloutNeverCoversTheTarget() {
        val screen = IntSize(1080, 2200)
        val holes = listOf(
            IntRect(700, 1980, 1060, 2160), // a FAB bottom right
            IntRect(40, 300, 1040, 440), // the search field near the top
            IntRect(40, 1000, 1040, 1150), // a row in the middle
            IntRect(900, 40, 1060, 200), // a button top right
        )
        for (hole in holes) {
            val p = TourPlacement.place(hole, screen, margin = 40, gap = 20, minWidth = 500, maxWidth = 1000) { 600 }
            val height = minOf(600, p.maxHeight)
            val callout = calloutRect(p, height)
            assertFalse(overlaps(callout, hole), "Callout $callout covers $hole")
            assertTrue(callout.left >= 0 && callout.right <= screen.width && callout.top >= 0 && callout.bottom <= screen.height, "$callout leaves the screen")
        }
    }

    @Test
    fun belowFirstThenAbove() {
        val screen = IntSize(1080, 2200)
        val top = TourPlacement.place(IntRect(40, 300, 1040, 440), screen, 40, 20, 500, 1000) { 600 }
        assertEquals(TourPlacement.Side.BELOW, top.side)
        val bottom = TourPlacement.place(IntRect(700, 1980, 1060, 2160), screen, 40, 20, 500, 1000) { 600 }
        assertEquals(TourPlacement.Side.ABOVE, bottom.side)
    }

    @Test
    fun landscapeWithLargeFontScrollsBesideTheTarget() {
        // Wide and short: the callout does not fit above or below, it goes beside and scrolls.
        val screen = IntSize(2200, 1000)
        val hole = IntRect(100, 100, 900, 900)
        val p = TourPlacement.place(hole, screen, margin = 40, gap = 20, minWidth = 500, maxWidth = 1000) { 2000 }
        assertEquals(TourPlacement.Side.RIGHT, p.side)
        val callout = calloutRect(p, minOf(2000, p.maxHeight))
        assertFalse(overlaps(callout, hole))
        assertTrue(p.maxHeight < 2000)
    }
}
