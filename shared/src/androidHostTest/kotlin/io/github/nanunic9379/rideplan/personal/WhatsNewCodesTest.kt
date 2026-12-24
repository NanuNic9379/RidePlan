package io.github.nanunic9379.rideplan.personal

import kotlin.test.Test
import kotlin.test.assertTrue

/** Guards the What's New codes against the build's own version code (#874). */
class WhatsNewCodesTest {
    // The version code of this build: commit count + 100, passed by shared/build.gradle.kts.
    private val buildCode: Int? = System.getProperty("rideplan.officialVersionCode")?.toIntOrNull()

    @Test
    fun noEntryIsAboveTheBuildThatShipsIt() {
        val code = buildCode ?: return // no git history: nothing to compare with
        // A few codes of margin: the PR's own merge adds commits after the entry was written.
        val tooHigh = WhatsNewHighlights.releases.map { it.code }.filter { it > code + 10 }
        assertTrue(tooHigh.isEmpty(), "What's New codes $tooHigh are above this build's version code $code: use commit count + 100")
    }

    @Test
    fun floorIsNotAboveTheBuild() {
        val code = buildCode ?: return
        assertTrue(WhatsNewHighlights.MIN_NEW_CODE <= code + 10, "MIN_NEW_CODE is above this build's version code $code")
    }
}
