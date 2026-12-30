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
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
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

    // Rows, the map block and failures. The geocoder answers when the test says so.

    private val answer = CompletableDeferred<List<PlaceResult>>()
    private var blocked = false
    private var offlineCalls = 0
    private val towns = List(8) { PlaceResult("Town $it", LatLon(44.0 + it, 9.0), PlaceKind.TOWN) }

    private fun showWith(
        offline: suspend (String) -> OfflinePlaces = { OfflinePlaces(towns, indexed = true) },
        online: suspend (String) -> List<PlaceResult> = { answer.await() },
    ) {
        composeRule.setContent {
            RidePlanTheme(dark = false) {
                PlanTopBar(
                    PlanDraft(),
                    onBack = {},
                    onUndo = {},
                    searchPlaces = { sent += it; online(it) },
                    searchOffline = { offlineCalls++; offline(it) },
                    onSearching = { blocked = it },
                )
            }
        }
    }

    private fun tapSearch() = composeRule.onNodeWithContentDescription("Search").performClick()
    private fun top(text: String) = composeRule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
    private fun absent(text: String) = composeRule.onNodeWithText(text).assertDoesNotExist()
    private val failure = "No connection: only towns, passes and peaks can be found offline."

    @Test
    fun anExplicitSearchReadsAnIndexThatWasNotReadyAgain() {
        var indexed = false
        showWith(offline = { OfflinePlaces(if (indexed) towns else emptyList(), indexed) }, online = { emptyList() })
        type("Town")
        pause()
        indexed = true
        tapSearch()
        pause()
        assertEquals(2, offlineCalls)
        composeRule.onNodeWithText("Town 0").assertExists()
    }

    @Test
    fun anAddressDoesNotWaitForASlowOfflineSearch() {
        showWith(offline = { awaitCancellation() }, online = { listOf(address) })
        type("Via Roma 10")
        pause()
        composeRule.onNodeWithText(address.name).assertExists()
        assertEquals(false, blocked)
    }

    @Test
    fun onlineRowsAreAddedBelowTheOnesOnScreen() {
        showWith()
        type("Town")
        pause()
        tapSearch()
        pause()
        val second = top("Town 1")
        absent("Town 3")
        assertEquals(false, blocked)
        answer.complete(listOf(address))
        pause()
        assertEquals(second, top("Town 1"))
        assert(top("Town 2") < top(address.name))
        assert(top(address.name) < top("Town 3"))
        absent("Town 5")
    }

    @Test
    fun anAddressHoldsOfflineRowsForAShortTime() {
        showWith()
        type("Town 10")
        pause()
        absent("Town 0")
        assertEquals(true, blocked)
        pause(3_000)
        assertEquals(false, blocked)
        val first = top("Town 0")
        answer.complete(listOf(address))
        pause()
        assertEquals(first, top("Town 0"))
        assert(top("Town 2") < top(address.name))
    }

    @Test
    fun aSearchTapDuringTheHoldStillShowsTheOfflineRows() {
        showWith()
        type("Town 10")
        pause()
        composeRule.onNode(hasSetTextAction()).performImeAction()
        pause(4_000)
        composeRule.onNodeWithText("Town 0").assertExists()
        assertEquals(false, blocked)
    }

    @Test
    fun theOnlineSearchAloneDoesNotBlockTheMap() {
        showWith(offline = { OfflinePlaces(emptyList(), indexed = true) })
        type("Bar Sport")
        pause()
        assertEquals(listOf("Bar Sport"), sent)
        assertEquals(false, blocked)
    }

    @Test
    fun aFailureIsSaidUnderTheOfflineRows() {
        showWith(online = { throw java.io.IOException("no network") })
        type("Town")
        pause()
        composeRule.onNode(hasSetTextAction()).performImeAction()
        pause()
        assert(top("Town 5") < top(failure))
    }

    @Test
    fun aFailedRepeatKeepsTheOnlineResults() {
        var fails = false
        showWith(online = { if (fails) throw java.io.IOException("no network") else listOf(address) })
        type("Via Roma 10")
        pause()
        fails = true
        tapSearch()
        pause()
        composeRule.onNodeWithText(address.name).assertExists()
        composeRule.onNodeWithText(failure).assertExists()
    }

    @Test
    fun hungLookupsDoNotBlockTheNextForGood() = runBlocking {
        val release = CountDownLatch(1)
        try {
            val hung = List(2) { async { runCatching { PlaceLookup.run(200) { release.await() } } } }
            hung.forEach { assert(it.await().exceptionOrNull() is java.io.IOException) }
            val third = runCatching { PlaceLookup.run(200) { 1 } }
            assert(third.exceptionOrNull() is java.io.IOException)
        } finally {
            release.countDown()
        }
        assertEquals(2, PlaceLookup.run { 2 })
    }
}
