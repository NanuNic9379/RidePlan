package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nanunic9379.rideplan.profile.AddZoneBody
import io.github.nanunic9379.rideplan.profile.PlaceInputState
import io.github.nanunic9379.rideplan.profile.SavedPlace
import io.github.nanunic9379.rideplan.ride.LatLon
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

/** The place input of the private zone dialog (#897): a saved place picked, and coordinates open. Generic places only. */
abstract class PlaceInputCases {
    abstract val lang: String
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val tolerance = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
    private val places = listOf(SavedPlace("a", "Home", 45.4642, 9.1900), SavedPlace("b", "Work", 45.47, 9.2))

    private fun shot(name: String, dark: Boolean, input: PlaceInputState) {
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                androidx.compose.foundation.layout.Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp)) {
                    AddZoneBody(input, places, locate = { LatLon(45.4642, 9.19) }, searchPlaces = { emptyList() }, name = "Home", onName = {}, radius = 500, onRadius = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", tolerance)
    }

    @Test fun zoneSavedPlaceLight() = shot("place-input-saved-light-$lang.png", false, PlaceInputState().also { it.pickSaved(places[0]) })

    @Test fun zoneSavedPlaceDark() = shot("place-input-saved-dark-$lang.png", true, PlaceInputState().also { it.pickSaved(places[0]) })

    @Test fun zoneCoordsLight() = shot("place-input-coords-light-$lang.png", false, PlaceInputState().also { it.typeCoords("45.4642, 9.1900") })
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h900dp-xxhdpi")
class EnglishPlaceInputScreenshotTest : PlaceInputCases() {
    override val lang = "en"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "it-w411dp-h900dp-xxhdpi")
class ItalianPlaceInputScreenshotTest : PlaceInputCases() {
    override val lang = "it"
}
