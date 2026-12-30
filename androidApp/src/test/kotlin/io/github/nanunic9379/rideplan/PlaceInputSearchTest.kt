package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onFirst
import io.github.nanunic9379.rideplan.profile.AddZoneBody
import io.github.nanunic9379.rideplan.profile.PlaceInput
import io.github.nanunic9379.rideplan.profile.PlaceInputState
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PlaceResult
import io.github.nanunic9379.rideplan.route.OfflinePlaces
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

/** The search of the saved place and private zone dialogs: what is sent online, and when. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaceInputSearchTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val sent = mutableListOf<String>()
    private val address = PlaceResult("Via Roma, 10, Lecco", LatLon(45.85, 9.39))
    private val offline: suspend (String) -> OfflinePlaces = { OfflinePlaces(emptyList(), indexed = true) }
    private val online: suspend (String) -> List<PlaceResult> = { sent += it; listOf(address) }
    private val input = PlaceInputState()

    private fun zone() = composeRule.setContent {
        RidePlanTheme(dark = false) {
            AddZoneBody(input, emptyList(), locate = null, searchPlaces = online, name = "", onName = {}, radius = 500, onRadius = {}, searchOffline = offline)
        }
    }

    private fun field() = composeRule.onAllNodes(hasSetTextAction()).onFirst()
    private fun type(text: String) = field().performTextReplacement(text)

    private fun pause(ms: Long = 5_000) {
        composeRule.mainClock.advanceTimeBy(ms)
        composeRule.waitForIdle()
    }

    @Test
    fun aPrivateZoneSendsNothingUntilTheSearchButton() {
        zone()
        type("Via Roma 10")
        pause()
        composeRule.onNodeWithText("No places found").assertExists()
        assertEquals(emptyList<String>(), sent)
        composeRule.onNodeWithContentDescription("Search").performClick()
        pause()
        assertEquals(listOf("Via Roma 10"), sent)
        composeRule.onNodeWithText(address.name).performClick()
        assertEquals(address.point, input.point)
    }

    @Test
    fun aPrivateZoneSendsOnTheKeyboardSearchKey() {
        zone()
        type("Via Roma 10")
        field().performImeAction()
        pause()
        assertEquals(listOf("Via Roma 10"), sent)
    }

    @Test
    fun aSavedPlaceSearchesLikePlanning() {
        composeRule.setContent {
            RidePlanTheme(dark = false) {
                PlaceInput(input, locate = null, searchPlaces = online, savedPlaces = emptyList(), searchOffline = offline) {}
            }
        }
        type("Via Roma 10")
        pause()
        assertEquals(listOf("Via Roma 10"), sent)
        composeRule.onNodeWithText(address.name).assertExists()
    }

    @Test
    fun withTheOnlineSearchOffThePhoneIsStillSearched() {
        composeRule.setContent {
            RidePlanTheme(dark = false) {
                PlaceInput(input, locate = null, searchPlaces = null, savedPlaces = emptyList(), searchOffline = { OfflinePlaces(listOf(address), indexed = true) }) {}
            }
        }
        type("Via Roma 10")
        pause()
        composeRule.onNodeWithText(address.name).assertExists()
        assertEquals(emptyList<String>(), sent)
    }
}
