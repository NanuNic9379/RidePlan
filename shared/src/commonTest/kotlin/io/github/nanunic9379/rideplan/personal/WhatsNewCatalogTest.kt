package io.github.nanunic9379.rideplan.personal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WhatsNewCatalogTest {
    @Test
    fun highlightsShowOnceFromTheirReleaseOnwards() {
        assertTrue(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = null))
        assertTrue(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = 239))
        assertFalse(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = 240))
        // Skipped versions: updating from 239 straight to 245 still shows them, once.
        assertTrue(WhatsNewCatalog.shouldShow(245, isDebugBuild = false, lastSeenVersionCode = 239))
        assertFalse(WhatsNewCatalog.shouldShow(246, isDebugBuild = false, lastSeenVersionCode = 245))
    }

    @Test
    fun debugBuildNumbersMapToTheirOfficialReleaseNumbers() {
        assertEquals(240, WhatsNewCatalog.officialCode(140, isDebugBuild = true))
        assertTrue(WhatsNewCatalog.shouldShow(141, isDebugBuild = true, lastSeenVersionCode = 139))
        assertFalse(WhatsNewCatalog.shouldShow(141, isDebugBuild = true, lastSeenVersionCode = 141))
        assertEquals(240, WhatsNewCatalog.latestFor(141, isDebugBuild = true))
    }

    @Test
    fun freshInstallsGoToWelcomeInsteadOfHighlights() {
        assertFalse(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = null, freshInstall = true))
        // An update from a version that never stored what it showed still gets them.
        assertTrue(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = null, freshInstall = false))
        // A later update after a fresh install shows the new highlights as usual.
        assertTrue(WhatsNewCatalog.shouldShow(245, isDebugBuild = false, lastSeenVersionCode = 238, freshInstall = false))
    }

    @Test
    fun tableKeysTheCatalog() {
        val codes = WhatsNewHighlights.releases.map { it.code }
        assertEquals(codes.sorted(), codes, "Keep the table oldest first")
        assertEquals(codes.size, codes.toSet().size)
        for (release in WhatsNewHighlights.releases) {
            assertTrue(release.items.isNotEmpty(), "Release ${release.code} has no highlights")
            assertEquals(release.code, WhatsNewCatalog.latestFor(release.code, isDebugBuild = false))
        }
        // Riding telemetry (#296) and the new tour (#295): shown once to riders coming from older versions.
        assertTrue(WhatsNewCatalog.shouldShow(418, isDebugBuild = false, lastSeenVersionCode = 409))
        assertEquals(418, WhatsNewCatalog.latestFor(430, isDebugBuild = false))
        assertTrue(WhatsNewHighlights.release(418)!!.offersTour)
    }

    @Test
    fun olderVersionsDoNotOfferFutureHighlights() {
        assertNull(WhatsNewCatalog.latestFor(239, isDebugBuild = false))
        assertFalse(WhatsNewCatalog.shouldShow(239, isDebugBuild = false, lastSeenVersionCode = null))
    }
}
