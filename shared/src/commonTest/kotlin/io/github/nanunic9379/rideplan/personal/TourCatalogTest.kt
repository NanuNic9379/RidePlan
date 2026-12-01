package io.github.nanunic9379.rideplan.personal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TourCatalogTest {
    @Test
    fun offerShowsOnlyWhilePending() {
        assertTrue(TourCatalog.shouldOffer(pending = true, whatsNewOpen = false, navigating = false, tourOpen = false))
        // Once answered (started or skipped) it is never offered again.
        assertFalse(TourCatalog.shouldOffer(pending = false, whatsNewOpen = false, navigating = false, tourOpen = false))
    }

    @Test
    fun offerWaitsForWhatsNewNavigationAndTheTourItself() {
        assertFalse(TourCatalog.shouldOffer(pending = true, whatsNewOpen = true, navigating = false, tourOpen = false))
        assertFalse(TourCatalog.shouldOffer(pending = true, whatsNewOpen = false, navigating = true, tourOpen = false))
        assertFalse(TourCatalog.shouldOffer(pending = true, whatsNewOpen = false, navigating = false, tourOpen = true))
    }

    @Test
    fun stepsAreShortAndHaveUniqueKeys() {
        val keys = TourStep.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(keys.size in 6..8)
    }
}
