package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.personal.WhatsNewCatalog
import io.github.nanunic9379.rideplan.personal.WhatsNewHighlights
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * What's New must not fall behind (#295). Version codes are not written anywhere: every merge to
 * main publishes v0.1.<commits on main + 100>. So the test works out the code being built the same
 * way as the build does and fails when the newest highlights are more than [MAX_BEHIND] releases
 * older, which is the reminder to write the highlights of the coming release.
 *
 * It needs the full history: on a shallow clone (or without git) it skips, the way the build falls
 * back to version code 1 there. CI checks out the whole history for the Android job.
 */
class WhatsNewCoverageTest {
    private fun commitsOnHead(): Int? = runCatching {
        val root = File("..").canonicalFile
        if (File(root, ".git").let { !it.exists() }) return null
        val shallow = run("git", "rev-parse", "--is-shallow-repository", dir = root)
        if (shallow != "false") return null
        run("git", "rev-list", "--count", "HEAD", dir = root)?.toIntOrNull()
    }.getOrNull()

    private fun run(vararg command: String, dir: File): String? {
        val process = ProcessBuilder(*command).directory(dir).redirectErrorStream(true).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroy()
            return null
        }
        return process.inputStream.bufferedReader().readText().trim().takeIf { process.exitValue() == 0 }
    }

    @Test
    fun currentReleaseHasRecentHighlights() {
        val commits = commitsOnHead() ?: return
        val current = commits + 100
        val newest = WhatsNewHighlights.releases.maxOf { it.code }
        val shown = WhatsNewCatalog.latestFor(current, isDebugBuild = false)
        val howTo = "Add the highlights of the coming release to WhatsNewHighlights (code ${current + 1} or the release " +
            "the change ships in) with its strings in all five languages: see docs/handbook/maintainers.md, Releases."
        assertNotNull(shown, "Version $current has no What's New highlights. $howTo")
        assertTrue(
            current - newest <= MAX_BEHIND,
            "The newest What's New highlights are for v0.1.$newest, ${current - newest} releases before v0.1.$current. $howTo",
        )
        // A key far ahead of the code being built is a typo: it would never show on this build.
        assertTrue(newest - current <= MAX_AHEAD, "What's New highlights for v0.1.$newest are far ahead of v0.1.$current: check the code.")
    }

    private companion object {
        /** About a month of merges: then the highlights are stale and need a new entry. */
        const val MAX_BEHIND = 120

        /** A branch can lag main by a few commits when its highlights are keyed for the next release. */
        const val MAX_AHEAD = 30
    }
}
