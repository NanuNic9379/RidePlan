package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.nav.NavigationPlatform
import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The phone keeps one location listener: a wait that ends during navigation must leave it alone. */
class CurrentPositionTest {
    private class Phone : NavigationPlatform {
        var stops = 0
        override suspend fun requestLocation() = true
        override fun startLocation(onFix: (Fix) -> Unit) = Unit
        override fun stopLocation() { stops++ }
        override fun speak(text: String) = Unit
        override fun stopSpeaking() = Unit
        override fun keepScreenOn(on: Boolean) = Unit
        override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? = null
    }

    private val phone = Phone()

    @Test
    fun aWaitCancelledByNavigationLeavesItsListener() = runTest {
        var navigating = false
        val wait = launch { phone.currentPosition(keepRunning = { navigating }) }
        runCurrent()
        navigating = true
        wait.cancelAndJoin()
        assertEquals(0, phone.stops)
    }

    @Test
    fun aWaitCancelledOtherwiseStopsItsRequest() = runTest {
        val wait = launch { phone.currentPosition(keepRunning = { false }) }
        runCurrent()
        wait.cancelAndJoin()
        assertEquals(1, phone.stops)
    }
}
