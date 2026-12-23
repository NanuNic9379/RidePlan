package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nanunic9379.rideplan.cockpit.CockpitInput
import io.github.nanunic9379.rideplan.cockpit.CockpitSnapshotProvider
import io.github.nanunic9379.rideplan.cockpit.NavInput
import io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile
import io.github.nanunic9379.rideplan.nav.NavUpdate
import io.github.nanunic9379.rideplan.nav.NowPlayingInfo
import io.github.nanunic9379.rideplan.nav.PlacedManeuver
import io.github.nanunic9379.rideplan.nav.RideDisplayLayer
import io.github.nanunic9379.rideplan.nav.RideMusicBubble
import io.github.nanunic9379.rideplan.nav.StopMark
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The Ride Display layer (#638, #639): the chips of each profile, their words, the two controls. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class RideDisplayTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val turn = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.")
    private val update = NavUpdate(
        position = LatLon(45.0, 9.0), onRoute = true, offRoute = false, offsetM = 0.0, alongM = 1000.0, remainingM = 18_000.0,
        remainingSeconds = 1800.0, next = PlacedManeuver(1, turn, 1300.0), distanceToNextM = 300.0, then = null,
        speedMps = 17.0, speedLimitKmh = 50, bearing = 0.0, announcements = emptyList(), reroute = false, finished = false, lastArrival = null,
    )
    private val stop = StopMark(1, Stop("Bar Alpina", LatLon(45.1, 9.0)), 8000.0, arrival = true, finish = false)

    private fun snapshot(fixAgeMs: Long = 0L, withStop: Boolean = true) = CockpitSnapshotProvider.build(
        CockpitInput(
            nowMs = 1_000_000L,
            nav = NavInput(update, fixAgeMs, if (withStop) stop else null, 420.0, 0, rangeLeftKm = 140.0, paused = false),
        ),
    )

    private var changes = 0
    private var menus = 0

    private fun show(profile: RideDisplayProfile, fixAgeMs: Long = 0L) {
        composeRule.setContent {
            RidePlanTheme(dark = false) {
                Box(Modifier.fillMaxSize()) {
                    RideDisplayLayer(
                        snapshot = snapshot(fixAgeMs), profile = profile, landscape = false, gpsLost = false, height = 800.dp,
                        onChange = { changes++ }, onMenu = { menus++ }, onGroup = {}, onRecenter = null,
                    )
                }
            }
        }
    }

    @Test
    fun touringShowsSpeedArrivalStopAndRangeWithTheirWords() {
        show(RideDisplayProfile.TOURING)
        composeRule.onNodeWithText("Arrival").assertIsDisplayed()
        composeRule.onNodeWithText("Next stop").assertIsDisplayed()
        composeRule.onNodeWithText("Range").assertIsDisplayed()
        // The range is always an estimate: the figure carries the "~" and the words say so.
        composeRule.onNodeWithText("estimate").assertIsDisplayed()
        // The speed in km/h, from 17 m/s.
        composeRule.onNode(hasContentDescription("Speed 61 km/h")).assertExists()
    }

    @Test
    fun essentialHasNoStopAndNoRange() {
        show(RideDisplayProfile.ESSENTIAL)
        composeRule.onNodeWithText("Arrival").assertIsDisplayed()
        composeRule.onNodeWithText("Next stop").assertDoesNotExist()
        composeRule.onNodeWithText("Range").assertDoesNotExist()
    }

    @Test
    fun withoutFixesTheSpeedIsAWordNotTheLastNumber() {
        show(RideDisplayProfile.TOURING, fixAgeMs = 60_000L)
        composeRule.onNode(hasContentDescription("Speed 61 km/h")).assertDoesNotExist()
        composeRule.onNodeWithText("No GPS").assertExists()
        // The stop and the arrival are old: they say so, in words.
        assertTrue(composeRule.onAllNodes(hasText("seen 1\u00A0min ago")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun changeAndMenuAreTheOnlyControlsAndWork() {
        show(RideDisplayProfile.SPORT)
        composeRule.onNodeWithContentDescription("Change profile. Now: Sport").performClick()
        composeRule.onNodeWithContentDescription("Menu").performClick()
        assertEquals(1, changes)
        assertEquals(1, menus)
    }

    @Test
    fun theMusicBubbleOpensFromTheCoverAndFoldsBackByItself() {
        var info = NowPlayingInfo("Song", "Artist", isPlaying = true)
        composeRule.setContent {
            RidePlanTheme(dark = false) { RideMusicBubble(info, spin = false, onToggle = {}, onNext = {}, onHide = {}) }
        }
        composeRule.onNodeWithContentDescription("Song · Artist").performClick()
        composeRule.onNodeWithContentDescription("Next track").assertExists()
        composeRule.mainClock.advanceTimeBy(9_000)
        composeRule.onNodeWithContentDescription("Next track").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Song · Artist").assertExists()
    }
}
