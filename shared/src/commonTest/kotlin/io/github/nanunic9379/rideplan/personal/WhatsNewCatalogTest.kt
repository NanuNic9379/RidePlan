package io.github.nanunic9379.rideplan.personal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WhatsNewCatalogTest {
    @Test
    fun onlyVersionsWithBundledHighlightsAreShownAutomatically() {
        assertTrue(WhatsNewCatalog.shouldShow(201, isDebugBuild = false, lastSeenVersionCode = null))
        assertTrue(WhatsNewCatalog.shouldShow(202, isDebugBuild = false, lastSeenVersionCode = 201))
        assertFalse(WhatsNewCatalog.shouldShow(202, isDebugBuild = false, lastSeenVersionCode = 202))
        assertFalse(WhatsNewCatalog.shouldShow(203, isDebugBuild = false, lastSeenVersionCode = null))
    }

    @Test
    fun debugBuildNumbersMapToTheirOfficialReleaseNumbers() {
        assertEquals(202, WhatsNewCatalog.officialCode(102, isDebugBuild = true))
        assertTrue(WhatsNewCatalog.shouldShow(102, isDebugBuild = true, lastSeenVersionCode = null))
        assertEquals(202, WhatsNewCatalog.latestFor(102, isDebugBuild = true))
    }

    @Test
    fun olderVersionsDoNotOfferFutureHighlights() {
        assertNull(WhatsNewCatalog.latestFor(200, isDebugBuild = false))
        assertFalse(WhatsNewCatalog.shouldShow(200, isDebugBuild = false, lastSeenVersionCode = null))
    }
}
