package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nanunic9379.rideplan.nav.NearStopCardPreview
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.StopToolbar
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
import org.robolectric.annotation.GraphicsMode

/** The countdown by a stop (#1001) and "Stop here" / "Ride through" on a tapped stop (#1002). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "it-w411dp-h891dp-xxhdpi")
class NearStopScreenshotTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val tolerance = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
    private val ride = Ride(
        null, emptyList(),
        listOf(
            Stop("Barletta", LatLon(41.32, 16.28)), Stop("Vieste", LatLon(41.88, 16.17)),
            Stop("Peschici", LatLon(41.94, 16.01), Stop.Kind.PASS), Stop("Foggia", LatLon(41.46, 15.54)),
        ),
        Ride.Source.PLANNED,
    )
    private val chosen = mutableListOf<Pair<Int, Boolean>>()

    private fun show(dark: Boolean) = composeRule.setContent {
        RidePlanTheme(dark = dark) {
            Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                NearStopCardPreview()
                StopToolbar(ride, 1, { _, _ -> }, {}, {}, onStopHere = { i, stop -> chosen += i to stop })
                StopToolbar(ride, 2, { _, _ -> }, {}, {}, onStopHere = { _, _ -> })
            }
        }
    }

    @Test fun light() { show(dark = false); composeRule.onRoot().captureRoboImage("src/test/screenshots/near-stop-light-it.png", tolerance) }

    @Test fun dark() { show(dark = true); composeRule.onRoot().captureRoboImage("src/test/screenshots/near-stop-dark-it.png", tolerance) }

    @Test
    fun theChoiceIsReported() {
        composeRule.setContent {
            RidePlanTheme {
                Column {
                    StopToolbar(ride, 1, { _, _ -> }, {}, {}, onStopHere = { i, stop -> chosen += i to stop })
                }
            }
        }
        composeRule.onNodeWithText("Ci passo").assertIsDisplayed().performClick()
        assertEquals(listOf(1 to false), chosen)
    }

    @Test
    fun theStartOffersNoChoice() {
        composeRule.setContent { RidePlanTheme { StopToolbar(ride, 0, { _, _ -> }, {}, {}, onStopHere = { _, _ -> }) } }
        composeRule.onNodeWithText("Ci passo").assertDoesNotExist()
    }
}
