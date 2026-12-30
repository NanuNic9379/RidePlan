package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.nanunic9379.rideplan.ride.ExternalDestination
import io.github.nanunic9379.rideplan.ride.ImportError
import io.github.nanunic9379.rideplan.ride.ImportException
import io.github.nanunic9379.rideplan.ride.OpenedPlaceEffect
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.PlaceResult
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.positionWithMap
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A place another app opened (#699): planned after the search, unless the rider did something else meanwhile. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class OpenedPlaceEffectTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val here = LatLon(45.0, 9.0)
    private val rides = RideScreenState().apply { page = Page.MAP }
    private val searches = mutableMapOf<String, CompletableDeferred<List<PlaceResult>>>()
    private var position: LatLon? = here
    private var busy = 0
    private var lastKnown: LatLon? = null
    /** What the phone answers to the app's own request; not completed = the map took its listener. */
    private var request: CompletableDeferred<LatLon?>? = null
    private var requests = 0

    private fun show() = composeRule.setContent {
        // As in the app: the handler above the screens, which come and go below it.
        OpenedPlaceEffect(
            rides,
            ready = true,
            search = { query -> searches.getOrPut(query) { CompletableDeferred() }.await() },
            offline = { false },
            position = { rides.positionWithMap({ lastKnown }, { requests++; request?.await() ?: position }) },
            onPlanned = {},
            onBusy = { busy++ },
        )
        when (rides.page) {
            Page.MAP -> Box {}
            else -> Column {}
        }
    }

    private fun act(change: () -> Unit) {
        composeRule.runOnIdle(change)
        composeRule.waitForIdle()
    }

    private fun opens(query: String) = act { rides.incoming = ExternalDestination.Address(query) }

    private fun found(query: String, lat: Double) = act { searches.getValue(query).complete(listOf(PlaceResult(query, LatLon(lat, 9.0)))) }

    private fun destination() = rides.plan?.points?.lastOrNull()?.lat

    @Test
    fun aRideBeingCalculatedDoesNotCountAsTheRider() {
        val ride = Ride("Sunday", emptyList(), emptyList(), Ride.Source.RIDEPLAN_LINK)
        rides.show(Result.success(ride))
        rides.route = RouteState.Computing
        show()
        opens("bar")
        act { rides.ride = ride.copy(name = "Sunday road"); rides.route = RouteState.Idle }
        found("bar", 46.0)
        assertEquals(46.0, destination()!!, 0.0)
        assertEquals(0, busy)
    }

    @Test
    fun theAutomaticSaveDoesNotCountAsTheRider() {
        rides.show(Result.success(Ride("Sunday", emptyList(), emptyList(), Ride.Source.RIDEPLAN_LINK)))
        show()
        opens("bar")
        act { rides.savedId = "saved" }
        found("bar", 46.0)
        assertEquals(46.0, destination()!!, 0.0)
    }

    @Test
    fun aPhotoSpotBeingAddedIsKept() {
        show()
        opens("bar")
        act { rides.choosingPhotoSpot = true }
        act { rides.photoSpotCoordinate = here; rides.choosingPhotoSpot = false }
        found("bar", 46.0)
        assertEquals(here, rides.photoSpotCoordinate)
        assertNull(rides.plan)
        assertEquals(1, busy)
    }

    @Test
    fun aPlaceIsPlannedOnAColdStart() {
        rides.page = Page.HOME
        lastKnown = here
        show()
        act { rides.incoming = ExternalDestination.Place(LatLon(46.0, 9.0), "bar") }
        assertEquals(listOf(here, LatLon(46.0, 9.0)), rides.plan?.points)
        assertEquals(0, busy)
    }

    @Test
    fun theMapsPositionIsUsedWhenItTookTheOnlyListener() {
        request = CompletableDeferred()
        show()
        opens("bar")
        found("bar", 46.0)
        act { rides.mapPosition = here }
        assertEquals(listOf(here, LatLon(46.0, 9.0)), rides.plan?.points)
    }

    @Test
    fun noSecondRequestWhileTheMapIsAsking() {
        rides.mapLocating = true
        show()
        opens("bar")
        found("bar", 46.0)
        assertEquals(0, requests)
        act { rides.mapPosition = here; rides.mapLocating = false }
        assertEquals(46.0, destination()!!, 0.0)
        assertEquals(0, requests)
    }

    @Test
    fun theAddressIsPlannedFromHere() {
        show()
        opens("bar")
        found("bar", 46.0)
        assertEquals(listOf(here, LatLon(46.0, 9.0)), rides.plan?.points)
        assertEquals(0, busy)
    }

    @Test
    fun theSearchSurvivesAChangeOfScreen() {
        show()
        opens("bar")
        // The app's own writes change the screen below the handler; the rider did nothing.
        act { rides.page = Page.HOME }
        act { rides.page = Page.MAP }
        found("bar", 46.0)
        assertEquals(46.0, destination()!!, 0.0)
    }

    @Test
    fun goingToAnotherTabAndBackCountsAsTheRider() {
        show()
        opens("bar")
        act { rides.tab(Page.HOME) }
        act { rides.tab(Page.MAP) }
        found("bar", 46.0)
        assertNull(rides.plan)
        assertEquals(1, busy)
    }

    @Test
    fun aRideOpenedMeanwhileStaysOnScreen() {
        show()
        opens("bar")
        val ride = Ride("Sunday", emptyList(), emptyList(), Ride.Source.RIDEPLAN_LINK)
        act { rides.show(Result.success(ride)) }
        found("bar", 46.0)
        assertEquals("Sunday", rides.ride?.name)
        assertNull(rides.plan)
        assertEquals(1, busy)
    }

    @Test
    fun afterAnotherTabTheRiderStaysThereAndIsTold() {
        show()
        opens("bar")
        act { rides.tab(Page.HOME) }
        found("bar", 46.0)
        assertEquals(Page.HOME, rides.page)
        assertNull(rides.ride)
        assertEquals(1, busy)
    }

    @Test
    fun aLinkDuringNavigationWaits() {
        rides.navigating = true
        show()
        opens("bar")
        assertEquals(emptySet<String>(), searches.keys)
    }

    @Test
    fun aSecondLinkReplacesTheOneStillSearching() {
        show()
        opens("bar")
        opens("lake")
        found("lake", 47.0)
        found("bar", 46.0)
        assertEquals(47.0, destination()!!, 0.0)
        assertEquals(0, busy)
    }

    @Test
    fun withNoPositionTheRiderIsTold() {
        position = null
        show()
        opens("bar")
        found("bar", 46.0)
        assertNull(rides.plan)
        assertEquals(ImportError.DESTINATION_NO_POSITION, (rides.error as? ImportException)?.error)
    }
}
