package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nanunic9379.rideplan.personal.TourStep
import io.github.nanunic9379.rideplan.personal.TourStepCardPreview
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
 * Screenshots of a "More features" tour card (#885) with its "Included functions" row collapsed and
 * expanded: light and dark at font scale 1 (the card at scale 2 is taller than the screen). A layout change fails `verifyRoborazziGithubDebug`
 * until the new PNGs are recorded.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TourStepScreenshotTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    @Test fun collapsed() = variants("tour-step-collapsed") { TourStepCardPreview(TourStep.WEATHER, expanded = false) }
    @Test fun expanded() = variants("tour-step-expanded") { TourStepCardPreview(TourStep.WEATHER, expanded = true) }

    private fun variants(name: String, content: @Composable () -> Unit) {
        var dark by mutableStateOf(false)
        var fontScale by mutableFloatStateOf(1f)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                RidePlanTheme(dark = dark) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
            }
        }
        for (d in listOf(false, true)) for (f in listOf(1f)) {
            dark = d
            fontScale = f
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage("src/test/screenshots/$name-${if (d) "dark" else "light"}-font${f.toInt()}.png", TOLERANCE)
        }
    }

    private companion object {
        val TOLERANCE = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
    }
}
