package io.github.nanunic9379.rideplan

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.nanunic9379.rideplan.nav.TurnBanner
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** TalkBack reads the next maneuver when the banner changes it (#117). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class NavigationSemanticsTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun theNextManeuverIsALiveRegion() {
        composeRule.setContent {
            RidePlanTheme(dark = false) {
                TurnBanner(TurnSign.RIGHT, "350 m", "Turn right onto Via Roma", then = null, expanded = true, onToggle = {})
            }
        }
        val node = composeRule.onNode(hasText("Turn right onto Via Roma")).fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, node.config[SemanticsProperties.LiveRegion])
    }
}
