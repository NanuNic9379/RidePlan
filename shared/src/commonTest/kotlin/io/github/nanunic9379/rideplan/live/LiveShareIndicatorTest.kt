package io.github.nanunic9379.rideplan.live

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class LiveShareIndicatorTest {
    @Test
    fun sendingWhenConnectedOutsideAZone() {
        assertEquals(ShareLiveState.SENDING, LiveShareIndicator.state(inPrivateZone = false, offline = false))
    }

    @Test
    fun aPrivateZoneBeatsAMissingConnection() {
        assertEquals(ShareLiveState.HELD_BACK, LiveShareIndicator.state(inPrivateZone = true, offline = true))
        assertEquals(ShareLiveState.HELD_BACK, LiveShareIndicator.state(inPrivateZone = true, offline = false))
    }

    @Test
    fun waitingWhenNoRelayIsConnected() {
        assertEquals(ShareLiveState.WAITING, LiveShareIndicator.state(inPrivateZone = false, offline = true))
    }

    @Test
    fun everyStateHasItsOwnDotShape() {
        // The area-only state is a partial hold back: it shares the ring and is told apart by its words (#866).
        val shapes = (ShareLiveState.entries - ShareLiveState.AREA_ONLY).map { LiveShareIndicator.dot(it) }
        assertEquals(shapes.size, shapes.toSet().size)
        assertEquals(ShareDotShape.SOLID, LiveShareIndicator.dot(ShareLiveState.SENDING))
        assertNotEquals(ShareDotShape.SOLID, LiveShareIndicator.dot(ShareLiveState.HELD_BACK))
        assertEquals(ShareLiveState.AREA_ONLY, LiveShareIndicator.state(inPrivateZone = true, offline = false, areaOnly = true))
    }

    @Test
    fun minutesRoundUpAndNeverShowZeroWhileRunning() {
        assertEquals(0, LiveShareIndicator.minutesLeft(0))
        assertEquals(0, LiveShareIndicator.minutesLeft(-5))
        assertEquals(1, LiveShareIndicator.minutesLeft(1))
        assertEquals(1, LiveShareIndicator.minutesLeft(60_000))
        assertEquals(2, LiveShareIndicator.minutesLeft(60_001))
        assertEquals(58, LiveShareIndicator.minutesLeft(57 * 60_000L + 10_000))
    }
}
