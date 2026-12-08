package io.github.nanunic9379.rideplan.personal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WhatsNewCatalogTest {
    private fun codesSince(version: Int, lastSeen: Int?, debug: Boolean = false) =
        WhatsNewCatalog.releasesSince(version, debug, lastSeen).map { it.code }

    @Test
    fun showsOnceAtEveryUpdate() {
        assertTrue(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = 239))
        assertFalse(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = 240))
        // Also an update that brings no highlights of its own.
        assertTrue(WhatsNewCatalog.shouldShow(246, isDebugBuild = false, lastSeenVersionCode = 245))
        assertTrue(WhatsNewCatalog.shouldShow(500, isDebugBuild = false, lastSeenVersionCode = 499))
        // Same build again or an older one put back: nothing new.
        assertFalse(WhatsNewCatalog.shouldShow(500, isDebugBuild = false, lastSeenVersionCode = 500))
        assertFalse(WhatsNewCatalog.shouldShow(499, isDebugBuild = false, lastSeenVersionCode = 500))
    }

    @Test
    fun listsEveryReleaseSinceTheLastSeenNewestFirst() {
        // Skipped versions: updating from 239 straight to 500 shows every release in between, once.
        assertEquals(listOf(500, 496, 493, 418, 240), codesSince(500, lastSeen = 239))
        assertEquals(listOf(493, 418), codesSince(493, lastSeen = 300))
        // Releases newer than the installed build are not shown yet.
        assertEquals(listOf(418), codesSince(450, lastSeen = 300))
        // The last seen release itself is not repeated.
        assertEquals(listOf(493), codesSince(493, lastSeen = 418))
    }

    @Test
    fun updateWithoutHighlightsFallsBackToTheGenericLine() {
        // Nothing new since 493: the dialog still opens, with "Fixes and improvements" only.
        assertTrue(WhatsNewCatalog.shouldShow(495, isDebugBuild = false, lastSeenVersionCode = 494))
        assertTrue(codesSince(495, lastSeen = 494).isEmpty())
        assertTrue(codesSince(495, lastSeen = 493).isEmpty())
    }

    @Test
    fun debugBuildNumbersMapToTheirOfficialReleaseNumbers() {
        assertEquals(240, WhatsNewCatalog.officialCode(140, isDebugBuild = true))
        assertTrue(WhatsNewCatalog.shouldShow(141, isDebugBuild = true, lastSeenVersionCode = 139))
        assertFalse(WhatsNewCatalog.shouldShow(141, isDebugBuild = true, lastSeenVersionCode = 141))
        assertEquals(240, WhatsNewCatalog.latestFor(141, isDebugBuild = true))
        assertEquals(listOf(240), codesSince(141, lastSeen = 139, debug = true))
    }

    @Test
    fun freshInstallsGetTheTourInsteadOfWhatsNew() {
        assertFalse(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = null, freshInstall = true))
        assertFalse(WhatsNewCatalog.shouldShow(500, isDebugBuild = false, lastSeenVersionCode = null, freshInstall = true))
        // An update from a version that never stored what it showed still gets the newest highlights only.
        assertTrue(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = null, freshInstall = false))
        assertEquals(listOf(500), codesSince(500, lastSeen = null))
        assertEquals(listOf(496), codesSince(499, lastSeen = null))
        // The first update after a fresh install (which stored its own code) shows as usual.
        assertTrue(WhatsNewCatalog.shouldShow(245, isDebugBuild = false, lastSeenVersionCode = 238, freshInstall = false))
    }

    @Test
    fun tableKeysTheCatalog() {
        val codes = WhatsNewHighlights.releases.map { it.code }
        assertEquals(codes.sorted(), codes, "Keep the table oldest first")
        assertEquals(codes.size, codes.toSet().size)
        for (release in WhatsNewHighlights.releases) {
            assertTrue(release.items.isNotEmpty(), "Release ${release.code} has no highlights")
            assertTrue(release.items.size <= 7, "Release ${release.code}: keep it to a few lines, merge the small ones")
            assertEquals(release.code, WhatsNewCatalog.latestFor(release.code, isDebugBuild = false))
        }
        assertEquals(418, WhatsNewCatalog.latestFor(430, isDebugBuild = false))
        assertTrue(WhatsNewHighlights.release(418)!!.offersTour)
        // The tour gained a group ride step: offered again to riders updating.
        assertTrue(WhatsNewHighlights.release(493)!!.offersTour)
    }

    @Test
    fun olderVersionsDoNotOfferFutureHighlights() {
        assertNull(WhatsNewCatalog.latestFor(239, isDebugBuild = false))
        assertTrue(codesSince(239, lastSeen = 200).isEmpty())
        assertTrue(codesSince(239, lastSeen = null).isEmpty())
    }
}
