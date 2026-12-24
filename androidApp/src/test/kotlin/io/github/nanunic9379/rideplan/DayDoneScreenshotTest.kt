package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nanunic9379.rideplan.nav.DayDone
import io.github.nanunic9379.rideplan.nav.DayDoneCard
import io.github.nanunic9379.rideplan.nav.DayDoneDialogPreview
import io.github.nanunic9379.rideplan.nav.DayDoneLine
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

/** The Ride Display line at the end of a day of a multi-day ride (#821), light and dark, English and Italian. */
abstract class DayDoneCases {
    abstract val lang: String
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val tolerance = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))

    private fun line(name: String, dark: Boolean) {
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Pescara", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                    DayDoneLine(DayDone(day = 1, days = 3, nextSeconds = 5 * 3600.0 + 19 * 60))
                    DayDoneLine(DayDone(day = 2, days = 3, nextSeconds = 45 * 60.0))
                    DayDoneLine(DayDone(day = 1, days = 2, nextSeconds = null))
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", tolerance)
    }

    private fun card(name: String, dark: Boolean) {
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DayDoneCard(DayDone(day = 1, days = 3, nextSeconds = 5 * 3600.0 + 19 * 60, nextFrom = "Pescara", nextTo = "Vasto"))
                    DayDoneCard(DayDone(day = 2, days = 3, nextSeconds = 45 * 60.0))
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", tolerance)
    }

    @Test fun dayDoneCardLight() = card("day-done-card-light-$lang.png", dark = false)

    @Test fun dayDoneCardDark() = card("day-done-card-dark-$lang.png", dark = true)

    private fun dialog(name: String, dark: Boolean) {
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    DayDoneDialogPreview(DayDone(day = 1, days = 3, nextSeconds = 5 * 3600.0 + 19 * 60), marked = false)
                    DayDoneDialogPreview(DayDone(day = 1, days = 3, nextSeconds = 5 * 3600.0 + 19 * 60), marked = true)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", tolerance)
    }

    @Test fun dayDoneDialogLight() = dialog("day-done-dialog-light-$lang.png", dark = false)

    @Test fun dayDoneDialogDark() = dialog("day-done-dialog-dark-$lang.png", dark = true)

    @Test fun dayDoneLight() = line("day-done-light-$lang.png", dark = false)

    @Test fun dayDoneDark() = line("day-done-dark-$lang.png", dark = true)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h600dp-xxhdpi")
class EnglishDayDoneScreenshotTest : DayDoneCases() {
    override val lang = "en"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "it-w411dp-h600dp-xxhdpi")
class ItalianDayDoneScreenshotTest : DayDoneCases() {
    override val lang = "it"
}
