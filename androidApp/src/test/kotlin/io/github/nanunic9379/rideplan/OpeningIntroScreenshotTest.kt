package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nanunic9379.rideplan.ui.OpeningIntroScene
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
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

/**
 * Frames of the opening animation at fixed times. The helmet must look like the launcher icon at every
 * one of them: the road and the visor never stick out of the shell while it nods.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w360dp-h640dp-xhdpi")
class OpeningIntroScreenshotTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val tolerance = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))

    private fun frame(t: Double) {
        val time = mutableDoubleStateOf(t)
        composeRule.setContent { RidePlanTheme(dark = false) { OpeningIntroScene(time.doubleValue) } }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/opening-intro-${(t * 100).toInt()}.png", tolerance)
    }

    @Test fun roadLanding() = frame(2.9)
    @Test fun roadFading() = frame(2.65)
    @Test fun nodDown() = frame(3.4)
    @Test fun nodOvershoot() = frame(3.55)
    @Test fun visorClosing() = frame(3.75)
    @Test fun visorClosed() = frame(4.0)
    @Test fun settled() = frame(4.5)
}
