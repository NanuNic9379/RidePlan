package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import io.github.nanunic9379.rideplan.widget.PresetStep
import io.github.nanunic9379.rideplan.widget.SetupSurface
import io.github.nanunic9379.rideplan.widget.WidgetConfig
import io.github.nanunic9379.rideplan.widget.WidgetModels
import io.github.nanunic9379.rideplan.widget.WidgetPreset
import io.github.nanunic9379.rideplan.widget.WidgetPreview
import io.github.nanunic9379.rideplan.widget.WidgetPreviewData
import io.github.nanunic9379.rideplan.widget.WidgetSize
import io.github.nanunic9379.rideplan.widget.WidgetText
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
 * The launcher widget preview (#643) as the set-up screen draws it, every preset at 4x2 and 2x2.
 * The real widget is drawn by Glance from the same layout tree, so this is also its design check.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h2700dp-xxhdpi")
class WidgetScreenshotTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    @Test
    fun presets() {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val summary = WidgetPreviewData.sample(today, miles = false)
        composeRule.setContent {
            RidePlanTheme(dark = false) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (size in listOf(WidgetSize.S4X2, WidgetSize.S2X2, WidgetSize.S4X1, WidgetSize.S2X1)) {
                        for (preset in WidgetPreset.entries) {
                            val config = if (preset == WidgetPreset.CUSTOM) {
                                WidgetConfig.of(preset).copy(slots = listOf("km_week", "km_month", "total_rides", "bike_odometer"))
                            } else WidgetConfig.of(preset)
                            val model = WidgetModels.build(WidgetText(context, false), context, config, summary, true, size, today)
                            WidgetPreview(model, size)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/widget-presets-en.png", TOLERANCE)
    }

    /** The set-up screen in dark mode (#695 feedback): the title and the intro must be light on the dark background. */
    @Test
    fun setupDark() {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val summary = WidgetPreviewData.sample(today, miles = false)
        val config = WidgetConfig.of(WidgetPreset.BIKE)
        composeRule.setContent {
            RidePlanTheme(dark = true) {
                androidx.compose.foundation.layout.Box(Modifier.height(780.dp)) { SetupSurface {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(stringResource(R.string.widget_setup_title), style = MaterialTheme.typography.headlineSmall)
                        WidgetPreview(WidgetModels.build(WidgetText(context, false), context, config, summary, true, WidgetSize.S4X2, today), WidgetSize.S4X2)
                        PresetStep(WidgetText(context, false), config) {}
                    }
                } }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/widget-setup-dark-en.png", TOLERANCE)
    }

    private companion object {
        val TOLERANCE = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
    }
}
