package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.nanunic9379.rideplan.nav.NowPlayingBubble
import io.github.nanunic9379.rideplan.nav.NowPlayingInfo
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The now playing bubble during navigation (#431): it folds back on its own and with its button. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class NowPlayingBubbleTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val show = hasContentDescription("Show media controls")
    private val next = hasContentDescription("Next track")
    private val pause = hasContentDescription("Pause")
    private val fold = hasContentDescription("Fold media controls")

    private var info by mutableStateOf(NowPlayingInfo("Song", "Artist", isPlaying = true))
    private var hides = 0

    private fun open() {
        composeRule.setContent {
            RidePlanTheme(dark = false) { NowPlayingBubble(info, onToggle = {}, onNext = {}, onHide = { hides++ }) }
        }
        composeRule.onNode(show).performClick()
        composeRule.onNode(next).assertExists()
    }

    /** Advances [ms] in one-second steps, the way a media session can publish while riding. */
    private fun ride(ms: Long, update: Boolean = true) {
        repeat((ms / 1_000).toInt()) {
            if (update) info = info.copy(isPlaying = !info.isPlaying)
            composeRule.mainClock.advanceTimeBy(1_000)
        }
    }

    @Test
    fun foldsBackThirtySecondsAfterTheLastTouch() {
        open()
        ride(29_000, update = false)
        composeRule.onNode(next).assertExists()
        ride(2_000, update = false)
        composeRule.onNode(show).assertExists()
        composeRule.onNode(next).assertDoesNotExist()
    }

    @Test
    fun foldsBackWhileTheTrackKeepsChanging() {
        // #431 on a real phone: the controls stayed open. Updates every second must not keep them open.
        open()
        ride(35_000)
        composeRule.onNode(show).assertExists()
        composeRule.onNode(next).assertDoesNotExist()
    }

    @Test
    fun aTouchOnTheControlsStartsTheWaitAgain() {
        open()
        ride(20_000)
        composeRule.onNode(hasContentDescription("Play").or(pause)).performClick()
        ride(20_000)
        composeRule.onNode(next).assertExists()
        ride(11_000)
        composeRule.onNode(show).assertExists()
    }

    @Test
    fun theFoldButtonFoldsAtOnceAndTheIconOpensAgain() {
        open()
        composeRule.onNode(fold).performClick()
        composeRule.onNode(show).assertExists()
        composeRule.onNode(next).assertDoesNotExist()
        assertEquals(0, hides)
        composeRule.onNode(show).performClick()
        composeRule.onNode(next).assertExists()
        ride(31_000)
        composeRule.onNode(show).assertExists()
    }

    @Test
    fun aLongPressOnTheIconHidesIt() {
        composeRule.setContent {
            RidePlanTheme(dark = false) { NowPlayingBubble(info, onToggle = {}, onNext = {}, onHide = { hides++ }) }
        }
        composeRule.onNode(show).performTouchInput { longClick() }
        assertEquals(1, hides)
        composeRule.onNode(next).assertDoesNotExist()
    }
}
