package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.nanunic9379.rideplan.ride.ExternalDestination
import io.github.nanunic9379.rideplan.ride.ImportError
import io.github.nanunic9379.rideplan.ride.ImportException
import io.github.nanunic9379.rideplan.ride.OpenedPlaceEffect
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.PlaceResult
import io.github.nanunic9379.rideplan.ride.PlanDraft
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    @Composable
    private fun MapScreen() = OpenedPlaceEffect(
        rides,
        enabled = true,
        search = { query -> searches.getOrPut(query) { CompletableDeferred() }.await() },
        offline = { false },
        position = { position },
        onPlanned = {},
        onShown = { _, _ -> },
    )

    private fun show() = composeRule.setContent {
        // As in the app: the link brings the map up, and each screen has its own map.
        LaunchedEffect(rides.incoming) {
            if (rides.incoming != null && !rides.navigating && rides.ride == null) rides.page = Page.MAP
        }
        when {
            rides.navigating -> Box {}
            rides.ride != null -> key("ride") { MapScreen() }
            rides.page == Page.MAP -> key("explore") { MapScreen() }
            else -> Box {}
        }
    }

    private val error get() = (rides.error as? ImportException)?.error

    private fun act(change: () -> Unit) {
        composeRule.runOnIdle(change)
        composeRule.waitForIdle()
    }

    private fun opens(query: String) = act { rides.incoming = ExternalDestination.Address(query) }

    private fun found(query: String, lat: Double) = act { searches.getValue(query).complete(listOf(PlaceResult(query, LatLon(lat, 9.0)))) }

    private fun destination() = rides.plan?.points?.lastOrNull()?.lat

    private val sunday = Ride("Sunday", emptyList(), emptyList(), Ride.Source.RIDEPLAN_LINK)

    @Test
    fun theAddressIsPlannedFromHere() {
        show()
        opens("bar")
        found("bar", 46.0)
        assertEquals(listOf(here, LatLon(46.0, 9.0)), rides.plan?.points)
        assertNull(error)
    }

    @Test
    fun aRideBeingCalculatedDoesNotCountAsTheRider() {
        rides.show(Result.success(sunday))
        rides.route = RouteState.Computing
        show()
        opens("bar")
        act { rides.ride = sunday.copy(name = "Sunday road"); rides.route = RouteState.Idle; rides.savedId = "saved" }
        found("bar", 46.0)
        assertEquals(46.0, destination()!!, 0.0)
        assertNull(error)
    }

    @Test
    fun aPlaceIsPlannedOnAColdStart() {
        rides.page = Page.HOME
        show()
        act { rides.incoming = ExternalDestination.Place(LatLon(46.0, 9.0), "bar") }
        assertEquals(listOf(here, LatLon(46.0, 9.0)), rides.plan?.points)
        assertNull(error)
    }

    @Test
    fun aScreenChangeTheRiderDidNotCauseLooksItUpAgain() {
        show()
        opens("bar")
        act { rides.ride = sunday }
        assertNull(error)
        found("bar", 46.0)
        assertEquals(46.0, destination()!!, 0.0)
        assertNull(error)
    }

    @Test
    fun aRideOpenedMeanwhileStaysOnScreen() {
        show()
        opens("bar")
        act { rides.show(Result.success(sunday)) }
        assertEquals(ImportError.DESTINATION_BUSY, error)
        found("bar", 46.0)
        assertEquals("Sunday", rides.ride?.name)
        assertNull(rides.plan)
    }

    @Test
    fun afterAnotherTabTheRiderStaysThereAndIsTold() {
        show()
        opens("bar")
        act { rides.tab(Page.HOME) }
        assertEquals(ImportError.DESTINATION_BUSY, error)
        found("bar", 46.0)
        assertEquals(Page.HOME, rides.page)
        assertNull(rides.ride)
        assertNull(rides.incoming)
    }

    @Test
    fun navigationEndsTheLookUpWithoutAMessage() {
        rides.show(Result.success(sunday))
        show()
        opens("bar")
        act { rides.navigating = true }
        found("bar", 46.0)
        assertNull(error)
        assertNull(rides.plan)
        assertNull(rides.incoming)
    }

    @Test
    fun aSecondLinkReplacesTheOneStillSearching() {
        show()
        opens("bar")
        opens("lake")
        assertNull(error)
        found("lake", 47.0)
        found("bar", 46.0)
        assertEquals(47.0, destination()!!, 0.0)
        assertNull(error)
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
        assertEquals(ImportError.DESTINATION_BUSY, error)
    }

    @Test
    fun aPlaceAlreadyDealtWithIsNotReportedAgain() {
        rides.show(Result.success(sunday))
        show()
        opens("bar")
        act { rides.plan = PlanDraft().withStartHere(here).withPlace("Lake", LatLon(47.0, 9.0)) }
        opens("shop")
        assertEquals(ImportError.DESTINATION_BUSY, error)
        act { rides.error = null }
        act { rides.goHome() }
        assertNull(rides.error)
        assertNull(rides.incoming)
    }

    @Test
    fun aBrokenLinkMeanwhileKeepsTheAddressAndItsError() {
        show()
        opens("bar")
        val broken = IllegalStateException("broken link")
        act { rides.show(Result.failure(broken)) }
        found("bar", 46.0)
        assertEquals(46.0, destination()!!, 0.0)
        assertSame(broken, rides.error)
    }

    @Test
    fun aSearchThatFailsAsksForTheNetwork() {
        show()
        opens("bar")
        act { searches.getValue("bar").completeExceptionally(java.io.IOException("Place search timed out")) }
        assertNull(rides.plan)
        assertEquals(ImportError.DESTINATION_NEEDS_NETWORK, error)
    }

    @Test
    fun aCancelledSearchIsNotTakenForAFailure() {
        show()
        opens("bar")
        act { searches.getValue("bar").completeExceptionally(CancellationException("gone")) }
        assertNull(rides.plan)
        assertNull(rides.error)
    }

    @Test
    fun withNoPositionTheRiderIsTold() {
        position = null
        show()
        opens("bar")
        found("bar", 46.0)
        assertNull(rides.plan)
        assertEquals(ImportError.DESTINATION_NO_POSITION, error)
    }
}
