package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.github.nanunic9379.rideplan.personal.TourChapter
import io.github.nanunic9379.rideplan.personal.TourOverlay
import io.github.nanunic9379.rideplan.personal.TourTargets
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The guided tour answers real fingers (#989): they always move a little, and a long step scrolls. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h700dp-xxhdpi")
class TourTouchTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private fun open() {
        val rides = RideScreenState().apply { openTour(TourChapter.MORE) }
        composeRule.setContent { RidePlanTheme(dark = true) { TourOverlay(rides, TourTargets(), onClose = {}) } }
        // The first step points at a map button that is not here: the card replaces it after a moment.
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Step 1\u00A0of", substring = true).assertIsDisplayed()
    }

    private fun tapWithASmallMove(text: String) {
        composeRule.onNodeWithText(text).performTouchInput {
            down(center)
            moveBy(Offset(2f, 3f))
            up()
        }
        composeRule.waitForIdle()
    }

    @Test fun nextAnswersAFingerThatMovesALittle() {
        open()
        tapWithASmallMove("Next")
        composeRule.onNodeWithText("Step 2\u00A0of", substring = true).assertIsDisplayed()
    }

    @Test fun aLongStepScrollsAndKeepsNextInView() {
        open()
        tapWithASmallMove("Next")
        tapWithASmallMove("Next")
        val fold = composeRule.onNodeWithText("Included functions", substring = true)
        fold.performTouchInput { down(center); moveBy(Offset(1f, 2f)); up() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Next").assertIsDisplayed()
        val before = fold.fetchSemanticsNode().boundsInRoot.top
        fold.performTouchInput { swipeUp(startY = centerY, endY = centerY - 600f) }
        composeRule.waitForIdle()
        assertTrue("the card did not scroll", fold.fetchSemanticsNode().positionInRoot.y < before)
        composeRule.onNodeWithText("Next").assertIsDisplayed()
    }
}
