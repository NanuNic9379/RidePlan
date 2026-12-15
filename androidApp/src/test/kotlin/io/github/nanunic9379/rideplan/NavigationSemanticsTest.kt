package io.github.nanunic9379.rideplan

import android.content.ComponentName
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
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** TalkBack reads the next maneuver when the banner changes it (#117). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class NavigationSemanticsTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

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
