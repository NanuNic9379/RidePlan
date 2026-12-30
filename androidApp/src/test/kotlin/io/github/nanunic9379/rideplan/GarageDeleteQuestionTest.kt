package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nanunic9379.rideplan.personal.GaragePage
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RideSelection
import io.github.nanunic9379.rideplan.ride.RideScreenState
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

/** The question before deleting bikes ends with the picking, however the picking ends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class GarageDeleteQuestionTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    @Test
    fun theQuestionDoesNotComeBackWithTheNextSelection() {
        val store = ProfileStore(read = { null }, write = {}, now = { 1L })
        store.update { it.copy(bikes = listOf(Bike("a", "Tracer"), Bike("b", "V7")), defaultBikeId = "a") }
        val rides = RideScreenState()
        composeRule.setContent { RidePlanTheme(dark = false) { GaragePage(store, rides) } }

        composeRule.runOnIdle { rides.bikeSelection = RideSelection(setOf("a")) }
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.onNodeWithText("Delete Tracer?").assertExists()

        // What a widget tap does: the selection is cleared without the dialog being asked.
        composeRule.runOnIdle { rides.bikeSelection = RideSelection() }
        composeRule.onNodeWithText("Delete Tracer?").assertDoesNotExist()
        composeRule.runOnIdle { rides.bikeSelection = RideSelection(setOf("b")) }
        composeRule.onNodeWithText("Delete V7?").assertDoesNotExist()
    }
}
