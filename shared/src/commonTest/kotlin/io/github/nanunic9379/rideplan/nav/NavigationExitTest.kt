package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigationExitTest {
    @Test
    fun asksOnlyForAnUnfinishedSavedRide() {
        assertTrue(shouldAskCompletionAfterEarlyExit(arrived = false, canMarkDone = true))
        assertFalse(shouldAskCompletionAfterEarlyExit(arrived = true, canMarkDone = true))
        assertFalse(shouldAskCompletionAfterEarlyExit(arrived = false, canMarkDone = false))
    }
}
