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
    fun chaptersAreShortAndStepsHaveUniqueKeys() {
        val keys = TourStep.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        // The basics stay short; "More features" is a second, optional chapter.
        val basics = TourCatalog.steps(TourChapter.BASICS).size
        val more = TourCatalog.steps(TourChapter.MORE).size
        assertTrue(basics in 10..13, "The basics have $basics steps: keep them between 10 and 13")
        assertTrue(more in 8..24, "More features has $more steps: keep it between 8 and 24")
        assertEquals(TourStep.entries.size, basics + more)
    }

    @Test
    fun chaptersAreInOrderAndEachStartsWhereItsStepsDo() {
        // Basics first, then the second chapter, with no step of one inside the other.
        val chapters = TourStep.entries.map { it.chapter }
        assertEquals(chapters.sortedBy { it.ordinal }, chapters)
        for (chapter in TourChapter.entries) {
            assertEquals(chapter, TourStep.entries[TourCatalog.firstIndex(chapter)].chapter)
            assertTrue(TourCatalog.steps(chapter).isNotEmpty(), "$chapter has no steps")
        }
        assertEquals(0, TourCatalog.firstIndex(TourChapter.BASICS))
    }

    @Test
    fun onlyTheEndOfTheBasicsOffersMoreFeatures() {
        val offering = TourStep.entries.filter { TourCatalog.offersMore(it) }
        assertEquals(listOf(TourCatalog.steps(TourChapter.BASICS).last()), offering)
        // Each chapter ends on its last step, and only there.
        for (chapter in TourChapter.entries) {
            val ends = TourStep.entries.filter { it.chapter == chapter && TourCatalog.endsChapter(it) }
            assertEquals(listOf(TourCatalog.steps(chapter).last()), ends)
        }
        // The second chapter never offers a third one.
        assertFalse(TourCatalog.steps(TourChapter.MORE).any { TourCatalog.offersMore(it) })
    }

    @Test
    fun everyStepHasSomethingToShowWithoutItsTarget() {
        for (step in TourStep.entries) {
            // A basics step with no target and no drawing would be a bare card: only "More features"
            // steps, whose subjects are settings and sheets, may rely on their icon.
            if (step.chapter == TourChapter.BASICS && step.target == null) assertTrue(step.mock != null, "${step.key} needs a mock-up")
        }
        // The tour opens on the home screen and goes deeper: it starts on the real UI.
        assertTrue(TourStep.entries.first().target != null)
        assertTrue(TourStep.entries.count { it.target != null } >= 5)
        // "More features" starts on a real element too.
        assertTrue(TourCatalog.steps(TourChapter.MORE).first().target != null)
    }

    @Test
    fun stepsOfMissingFeaturesAreSkipped() {
        val none = TourFeatures(widgets = false, groups = false)
        for (chapter in TourChapter.entries) {
            val steps = TourCatalog.steps(chapter, none)
            assertFalse(TourStep.WIDGETS in steps)
            assertFalse(TourStep.GROUPS in steps)
            assertTrue(steps.isNotEmpty())
            assertEquals(TourCatalog.steps(chapter).size - TourCatalog.steps(chapter).count { !TourCatalog.available(it, none) }, steps.size)
        }
        assertTrue(TourStep.WIDGETS in TourCatalog.steps(TourChapter.MORE))
        assertTrue(TourStep.GROUPS in TourCatalog.steps(TourChapter.BASICS))
        assertTrue(TourStep.WIDGETS in TourCatalog.steps(TourChapter.MORE, TourFeatures(widgets = true, groups = false)))
    }

    @Test
    fun navigationJumpsOverSkippedStepsAndChapterEndsFollowTheOfferedSteps() {
        val none = TourFeatures(widgets = false, groups = false)
        assertEquals(TourStep.GROUPS, TourCatalog.after(TourStep.GROUP))
        assertEquals(TourStep.GARAGE, TourCatalog.after(TourStep.GROUP, none))
        assertEquals(TourStep.GROUP, TourCatalog.before(TourStep.GARAGE, 0, none))
        assertEquals(TourStep.NOSTR_WHAT, TourCatalog.after(TourStep.RIDE_DISPLAY, none))
        assertEquals(null, TourCatalog.before(TourStep.NEW_RIDE, 0, none))
        assertEquals(null, TourCatalog.before(TourStep.LAYERS, TourCatalog.firstIndex(TourChapter.MORE, none), none))
        // The last step of each chapter is still the one that ends it, whichever steps are skipped.
        for (features in listOf(TourFeatures.All, none)) {
            for (chapter in TourChapter.entries) {
                val steps = TourCatalog.steps(chapter, features)
                assertEquals(listOf(steps.last()), steps.filter { TourCatalog.endsChapter(it, features) })
            }
            assertEquals(listOf(TourCatalog.steps(TourChapter.BASICS, features).last()), TourStep.entries.filter { TourCatalog.offersMore(it, features) })
        }
    }

    @Test
    fun everyMoreFeaturesStepListsItsFunctionsAndTheBasicsDoNot() {
        for (step in TourStep.entries) {
            val functions = TourFunctions.of(step)
            if (step.chapter == TourChapter.MORE) {
                assertTrue(functions.isNotEmpty(), "${step.key} lists no functions")
                assertEquals(functions.size, functions.toSet().size, "${step.key} repeats a function string")
            } else {
                assertTrue(functions.isEmpty(), "${step.key} is in the basics: no function list")
            }
        }
    }

    @Test
    fun aFunctionEntrySplitsIntoNameAndPlace() {
        assertEquals("Weather" to "Settings, Planning", TourFunctions.split("Weather|Settings, Planning"))
        assertEquals("Only a name" to null, TourFunctions.split("Only a name"))
        assertEquals("Name" to null, TourFunctions.split(" Name | "))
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

    @Test
    fun cardsNeverWaitAndTargetsWaitOnlyWhenNeeded() {
        val screen = IntSize(1080, 2400)
        val inside = Rect(100f, 100f, 300f, 200f)
        // A card shows at once, whatever the target registry says.
        for (step in TourStep.entries.filter { it.target == null }) {
            assertFalse(TourCatalog.needsSettling(step, pageSwitch = true, bounds = null, screen = screen), step.key)
        }
        // A target on the page the tour just switched to has to be waited for.
        assertTrue(TourCatalog.needsSettling(TourStep.PLAN, pageSwitch = true, bounds = null, screen = screen))
        // Already in place and fully on screen: nothing to wait for.
        assertFalse(TourCatalog.needsSettling(TourStep.PLAN, pageSwitch = false, bounds = inside, screen = screen))
        // Cut by the screen edge: it scrolls into view first.
        assertTrue(TourCatalog.needsSettling(TourStep.PLAN, pageSwitch = false, bounds = Rect(100f, 2300f, 300f, 2500f), screen = screen))
        // The ride sheet buttons have no page of their own: no wait, a card if they are not there.
        assertFalse(TourCatalog.needsSettling(TourStep.NAVIGATE, pageSwitch = false, bounds = null, screen = screen))
    }

    @Test
    fun fullyOnScreenNeedsSizeAndNoCut() {
        val screen = IntSize(1080, 2400)
        assertTrue(TourCatalog.fullyOnScreen(Rect(0f, 0f, 1080f, 2400f), screen))
        assertFalse(TourCatalog.fullyOnScreen(null, screen))
        assertFalse(TourCatalog.fullyOnScreen(Rect(100f, 100f, 100f, 200f), screen))
        assertFalse(TourCatalog.fullyOnScreen(Rect(-5f, 100f, 300f, 200f), screen))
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
