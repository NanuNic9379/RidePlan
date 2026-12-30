package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PlaceResult
import io.github.nanunic9379.rideplan.ride.PlanDraft
import io.github.nanunic9379.rideplan.ride.PlanTopBar
import io.github.nanunic9379.rideplan.route.OfflinePlaces
import io.github.nanunic9379.rideplan.route.PlaceKind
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

/** Place search while planning: the phone first, the online search only when needed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlanTopBarSearchTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val sent = mutableListOf<String>()
    private val address = PlaceResult("Via Roma, 10, Lecco", LatLon(45.85, 9.39))
    private val town = PlaceResult("Lecco", LatLon(45.8566, 9.3977), PlaceKind.CITY)

    private fun show(online: Boolean = true, fails: Boolean = false) {
        composeRule.setContent {
            RidePlanTheme(dark = false) {
                PlanTopBar(
                    PlanDraft(),
                    onBack = {},
                    onUndo = {},
                    searchPlaces = if (!online) null else ({ query ->
                        sent += query
                        if (fails) throw java.io.IOException("no network")
                        listOf(address)
                    }),
                    searchOffline = { query -> OfflinePlaces(if (query == "Lecco") listOf(town) else emptyList(), indexed = true) },
                )
            }
        }
    }

    private fun type(text: String) = composeRule.onNode(hasSetTextAction()).performTextReplacement(text)

    private fun pause(ms: Long = 2_000) {
        composeRule.mainClock.advanceTimeBy(ms)
        composeRule.waitForIdle()
    }

    @Test
    fun anAddressIsFoundOnline() {
        show()
        type("Via Roma 10 Lecco")
        pause()
        composeRule.onNodeWithText(address.name).assertExists()
        assertEquals(listOf("Via Roma 10 Lecco"), sent)
    }

    @Test
    fun aTownFoundOfflineIsNotSentUntilTheRiderAsks() {
        show()
        type("Lecco")
        pause()
        assertEquals(emptyList<String>(), sent)
        composeRule.onNodeWithContentDescription("Search").performClick()
        pause()
        assertEquals(listOf("Lecco"), sent)
        composeRule.onNodeWithText(address.name).assertExists()
    }

    @Test
    fun theKeyboardSearchGoesAtOnce() {
        show()
        type("Bar Sport")
        composeRule.onNode(hasSetTextAction()).performImeAction()
        pause(50)
        assertEquals(listOf("Bar Sport"), sent)
    }

    @Test
    fun typingOnSendsOnlyTheLastText() {
        show()
        composeRule.mainClock.autoAdvance = false
        type("Via Rom")
        pause(700)
        type("Via Roma 10")
        pause(700)
        assertEquals(emptyList<String>(), sent)
        pause(700)
        assertEquals(listOf("Via Roma 10"), sent)
    }

    @Test
    fun withTheOnlineSearchOffNothingIsSent() {
        show(online = false)
        type("Via Roma 10 Lecco")
        pause()
        composeRule.onNodeWithText("No places found").assertExists()
        assertEquals(emptyList<String>(), sent)
    }

    @Test
    fun aFailedOnlineSearchSaysThereIsNoConnection() {
        show(fails = true)
        type("Via Roma 10 Lecco")
        pause()
        composeRule.onNodeWithText("No connection: only towns, passes and peaks can be found offline.").assertExists()
    }
}
