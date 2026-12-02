package io.github.nanunic9379.rideplan.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextScaleTest {
    @Test
    fun theNavigationOverlayStopsGrowingAtItsCap() {
        assertEquals(1.5f, TextScale.capped(2f, TextScale.NAVIGATION_MAX))
        assertEquals(1.3f, TextScale.capped(1.3f, TextScale.NAVIGATION_MAX))
        assertEquals(0.85f, TextScale.capped(0.85f, TextScale.NAVIGATION_MAX))
    }

    @Test
    fun largeTextStartsAtOneAndAHalf() {
        assertFalse(TextScale.isLarge(1f))
        assertFalse(TextScale.isLarge(1.3f))
        assertTrue(TextScale.isLarge(1.5f))
        assertTrue(TextScale.isLarge(2f))
    }
}
