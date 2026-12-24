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
    fun showsAfterAnUpdateThatBringsHighlights() {
        assertTrue(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = 239))
        assertTrue(WhatsNewCatalog.shouldShow(500, isDebugBuild = false, lastSeenVersionCode = 499))
        // Updating over a highlighted release also counts.
        assertTrue(WhatsNewCatalog.shouldShow(510, isDebugBuild = false, lastSeenVersionCode = 495))
        // Same build again or an older one put back: nothing new.
        assertFalse(WhatsNewCatalog.shouldShow(240, isDebugBuild = false, lastSeenVersionCode = 240))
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
    fun aJumpOverSeveralBetasShowsEveryEntryUpToTheInstalledOne() {
        // Stable A (1297) to Stable B (1302), a promoted beta: every entry in (A, B] in one sheet, none after B (#891).
        assertEquals(listOf(1302, 1301, 1300, 1299, 1298), codesSince(1302, lastSeen = 1297))
        assertTrue(WhatsNewCatalog.shouldShow(1302, isDebugBuild = false, lastSeenVersionCode = 1297))
        // A beta rider who already saw 1299 only gets what came after it.
        assertEquals(listOf(1302, 1301, 1300), codesSince(1302, lastSeen = 1299))
    }

    @Test
    fun updateWithoutHighlightsDoesNotOpenIt() {
        // Nothing new since 493: fixes only, the dialog stays closed.
        assertFalse(WhatsNewCatalog.shouldShow(495, isDebugBuild = false, lastSeenVersionCode = 494))
        assertFalse(WhatsNewCatalog.shouldShow(246, isDebugBuild = false, lastSeenVersionCode = 245))
        assertFalse(WhatsNewCatalog.shouldShow(499, isDebugBuild = false, lastSeenVersionCode = 497))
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
        assertFalse(WhatsNewCatalog.shouldShow(239, isDebugBuild = false, lastSeenVersionCode = null, freshInstall = false))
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

class WhatsNewHighlightsGuardTest {
    private val codes = WhatsNewHighlights.releases.map { it.code }

    @Test
    fun codesAreUniqueAndSortedOldestFirst() {
        assertEquals(codes.sorted().distinct(), codes)
    }

    @Test
    fun newEntriesAreAboveTheLastPublishedRelease() {
        // An entry between the legacy block and the floor would be below the version that ships it
        // (issue number or PR number used as a code) and no rider would ever see it.
        val dead = codes.filter { it > WhatsNewHighlights.LEGACY_MAX_CODE && it < WhatsNewHighlights.MIN_NEW_CODE }
        assertTrue(dead.isEmpty(), "What's New codes $dead are below ${WhatsNewHighlights.MIN_NEW_CODE}: use commit count + 100")
    }

    @Test
    fun anUpdaterFromTheLastReleaseSeesTheRenumberedEntries() {
        val shown = WhatsNewCatalog.releasesSince(codes.max(), isDebugBuild = false, lastSeenVersionCode = WhatsNewHighlights.MIN_NEW_CODE - 1).map { it.code }
        assertEquals(codes.filter { it >= WhatsNewHighlights.MIN_NEW_CODE }.sortedDescending(), shown)
        assertTrue(shown.isNotEmpty())
    }
}
