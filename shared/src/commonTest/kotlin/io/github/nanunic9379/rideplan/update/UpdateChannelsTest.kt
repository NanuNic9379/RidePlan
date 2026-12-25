package io.github.nanunic9379.rideplan.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #183: Stable and Beta channels, no downgrade, version_code, migration and notification throttling. */
class UpdateChannelsTest {
    private val hash = "b".repeat(64)
    private val abis = listOf("arm64-v8a")

    private fun asset(tag: String, name: String) =
        """{"name":"$name","browser_download_url":"https://github.com/NanuNic9379/RidePlan/releases/download/$tag/$name","size":99,"digest":"sha256:$hash"}"""

    private fun stableManifest(tag: String = "v1.0.0", code: Int? = 340, channel: String? = "stable", apk: String = "RidePlan-0.1.340-arm64-v8a.apk"): String {
        val fields = listOfNotNull(
            "\"tag_name\":\"$tag\"",
            code?.let { "\"version_code\":$it" },
            channel?.let { "\"channel\":\"$it\"" },
            "\"notes\":\"Fixes a crash.\"",
            "\"assets\":[${asset(tag, apk)}]",
        )
        return "{" + fields.joinToString(",") + "}"
    }

    private fun release(tag: String, prerelease: Boolean = true, draft: Boolean = false, body: String? = null, apk: String? = null): String {
        val name = apk ?: "RidePlan-${tag.removePrefix("v")}-arm64-v8a.apk"
        val bodyField = if (body == null) "" else ",\"body\":\"$body\""
        return """{"tag_name":"$tag","prerelease":$prerelease,"draft":$draft$bodyField,"assets":[${asset(tag, name)}]}"""
    }

    // --- Stable, version_code and the tag parser

    @Test
    fun `a stable manifest carries its own version code`() {
        val outcome = UpdateManifest.evaluateStable(stableManifest(code = 345), 340, abis) as UpdateOutcome.Available
        assertEquals(345, outcome.release.versionCode)
        assertEquals("v1.0.0", outcome.release.tag)
        assertEquals(UpdateChannel.STABLE, outcome.release.channel)
        assertEquals("https://github.com/NanuNic9379/RidePlan/releases/download/v1.0.0/RidePlan-0.1.340-arm64-v8a.apk", outcome.release.apkUrl)
    }

    @Test
    fun `the tag text of a stable release is never read as the version number`() {
        // v1.0.0 would have been 0, which is older than anything installed: the code in the manifest decides.
        assertTrue(UpdateManifest.evaluateStable(stableManifest(code = 400), 399, abis) is UpdateOutcome.Available)
        assertFails { UpdateManifest.evaluateStable(stableManifest(code = null), 399, abis) }
    }

    @Test
    fun `the old beta that is still latest is not a stable version`() {
        val old = """{"tag_name":"v0.1.341","assets":[${asset("v0.1.341", "RidePlan-0.1.341-arm64-v8a.apk")}]}"""
        assertEquals(UpdateOutcome.NoStableYet, UpdateManifest.evaluateStable(old, 300, abis, channelsEnabled = true))
        assertEquals(UpdateOutcome.NoStableYet, UpdateManifest.evaluateStable(stableManifest(channel = "beta"), 300, abis, channelsEnabled = true))
    }

    @Test
    fun `with the channels off the latest beta is an update`() {
        val old = """{"tag_name":"v0.1.341","assets":[${asset("v0.1.341", "RidePlan-0.1.341-arm64-v8a.apk")}]}"""
        assertTrue(UpdateManifest.evaluateStable(old, 300, abis, channelsEnabled = false) is UpdateOutcome.Available)
        assertTrue(UpdateManifest.evaluateStable(stableManifest(channel = "beta", code = 345), 340, abis, channelsEnabled = false) is UpdateOutcome.Available)
        assertEquals(UpdateOutcome.UpToDate, UpdateManifest.evaluateStable(old, 341, abis, channelsEnabled = false))
    }

    @Test
    fun `a beta tag is a beta whatever its manifest says`() {
        // The bridge build and the old latest betas say "stable" for old installs (#891).
        val bridge = stableManifest(tag = "v0.2.1310", code = 1310, channel = "stable", apk = "RidePlan-0.2.1310-arm64-v8a.apk")
        assertEquals(UpdateOutcome.NoStableYet, UpdateManifest.evaluateStable(bridge, 1300, abis, channelsEnabled = true))
        assertNull(UpdateManifest.stableVersionCode(bridge))
        assertNull(UpdateManifest.stableTag(bridge))
    }

    @Test
    fun `a beta tag saved as stable by an old app is recognised`() {
        assertTrue(UpdateRules.isStoredBetaTag("v0.2.1310"))
        assertFalse(UpdateRules.isStoredBetaTag("v1.0.0"))
        assertFalse(UpdateRules.isStoredBetaTag(null))
    }

    @Test
    fun `the beta is found past a page full of routing pre-releases`() {
        val routing = (1..30).joinToString(",") { """{"tag_name":"routing-it-$it","prerelease":true,"draft":false,"assets":[]}""" }
        val page1 = "[$routing]"
        val page2 = "[${release("v0.2.1310")}]"
        assertFalse(UpdateManifest.hasBetaCandidate(page1))
        assertTrue(UpdateManifest.hasBetaCandidate(page2))
        val merged = UpdateManifest.mergeReleasePages(listOf(page1, page2))
        val outcome = UpdateManifest.evaluateBeta(merged, 1300, abis) as UpdateOutcome.Available
        assertEquals(1310, outcome.release.versionCode)
        assertEquals(UpdateOutcome.UpToDate, UpdateManifest.evaluateBeta(page1, 1300, abis))
    }

    private val noCandidatePage = "[" + (1..30).joinToString(",") { """{"tag_name":"routing-it-$it","prerelease":true,"draft":false,"assets":[]}""" } + "]"

    @Test
    fun `an oversized page 2 ends the search and the pages already read are used`() {
        val asked = mutableListOf<Int>()
        val pages = UpdateManifest.readReleasePages { page ->
            asked += page
            if (page == 1) noCandidatePage else throw RuntimeException("file too big")
        }
        assertEquals(listOf(1, 2), asked)
        assertEquals(listOf(noCandidatePage), pages)
        val stable = UpdateManifest.evaluateStable(stableManifest(), 300, abis)
        val outcome = UpdateManifest.evaluateBeta(UpdateManifest.mergeReleasePages(pages), 300, abis, stable) as UpdateOutcome.Available
        assertEquals(340, outcome.release.versionCode)
    }

    @Test
    fun `page 1 failing or missing is still an error`() {
        assertFails { UpdateManifest.readReleasePages { throw RuntimeException("file too big") } }
        assertFails { UpdateManifest.readReleasePages { null } }
    }

    @Test
    fun `a missing later page ends the search and a found beta stops it`() {
        assertEquals(listOf(noCandidatePage), UpdateManifest.readReleasePages { if (it == 1) noCandidatePage else null })
        val asked = mutableListOf<Int>()
        val pages = UpdateManifest.readReleasePages { asked += it; if (it == 1) noCandidatePage else "[${release("v0.2.1310")}]" }
        assertEquals(listOf(1, 2), asked)
        assertEquals(2, pages.size)
    }

    @Test
    fun `stable code is read only from a stable manifest`() {
        assertEquals(340, UpdateManifest.stableVersionCode(stableManifest()))
        assertNull(UpdateManifest.stableVersionCode(stableManifest(channel = "beta", tag = "v0.1.340")))
    }

    // --- No downgrade

    @Test
    fun `a newer beta than the latest stable installs nothing and waits`() {
        assertEquals(UpdateOutcome.WaitingForStable, UpdateManifest.evaluateStable(stableManifest(code = 340), 343, abis))
    }

    @Test
    fun `the same build as the stable one is up to date`() {
        assertEquals(UpdateOutcome.UpToDate, UpdateManifest.evaluateStable(stableManifest(code = 340), 340, abis))
    }

    @Test
    fun `an older build than the stable one is offered it`() {
        assertTrue(UpdateManifest.evaluateStable(stableManifest(code = 340), 330, abis) is UpdateOutcome.Available)
    }

    @Test
    fun `beta never offers an older or equal build`() {
        val list = "[" + release("v0.1.340") + "," + release("v0.1.339") + "]"
        assertEquals(UpdateOutcome.UpToDate, UpdateManifest.evaluateBeta(list, 340, abis))
        assertEquals(UpdateOutcome.UpToDate, UpdateManifest.evaluateBeta(list, 350, abis))
    }

    // --- Beta reads the pre-release flag

    @Test
    fun `beta takes the highest version code among pre-releases`() {
        val list = "[" + release("v0.1.341") + "," + release("v0.1.343") + "," + release("v0.1.342") + "]"
        val outcome = UpdateManifest.evaluateBeta(list, 340, abis) as UpdateOutcome.Available
        assertEquals("v0.1.343", outcome.release.tag)
        assertEquals(343, outcome.release.versionCode)
        assertEquals(UpdateChannel.BETA, outcome.release.channel)
    }

    @Test
    fun `beta ignores drafts and releases that are not pre-releases`() {
        val list = "[" + release("v0.1.350", draft = true) + "," + release("v0.1.349", prerelease = false) + "," + release("v0.1.342") + "]"
        val outcome = UpdateManifest.evaluateBeta(list, 340, abis) as UpdateOutcome.Available
        assertEquals("v0.1.342", outcome.release.tag)
    }

    @Test
    fun `beta reads only the newest ten releases`() {
        val list = "[" + (1..12).joinToString(",") { release("v0.1.${300 + it}") } + "]"
        // The list is already ordered by GitHub: the code that wins is the highest of the first ten read.
        val outcome = UpdateManifest.evaluateBeta(list, 100, abis) as UpdateOutcome.Available
        assertTrue(outcome.release.versionCode in 301..312)
    }

    @Test
    fun `beta takes a promoted stable version when it is higher than every pre-release`() {
        val stable = UpdateManifest.evaluateStable(stableManifest(code = 345), 340, abis)
        val list = "[" + release("v0.1.342") + "]"
        val outcome = UpdateManifest.evaluateBeta(list, 340, abis, stable) as UpdateOutcome.Available
        assertEquals("v1.0.0", outcome.release.tag)
    }

    @Test
    fun `a daily beta list of notes reads as sentences without dashes`() {
        val body = "2 changes since the last beta\\n\\n- Faster routing.\\n- New tour step\\n\\n**Which APK to download**\\n- arm64"
        val list = "[" + release("v0.1.343", body = body) + "]"
        val notes = (UpdateManifest.evaluateBeta(list, 340, abis) as UpdateOutcome.Available).release.notes
        assertEquals("Faster routing. New tour step.", notes)
    }

    @Test
    fun `beta notes are the title and the rider line and never the download help`() {
        val body = "Fuel stops show price age\\n\\nYou now see how old each price is.\\n\\n**Which APK to download**\\n- arm64"
        val list = "[" + release("v0.1.343", body = body) + "]"
        val outcome = UpdateManifest.evaluateBeta(list, 340, abis) as UpdateOutcome.Available
        assertEquals("You now see how old each price is.", outcome.release.notes)
        val onlyHelp = "[" + release("v0.1.343", body = "Title only\\n\\n**Which APK to download**\\n- x") + "]"
        assertEquals("Title only", (UpdateManifest.evaluateBeta(onlyHelp, 340, abis) as UpdateOutcome.Available).release.notes)
    }

    // --- Version reset (#872): the update parser is unchanged, so installed apps (0.2.x) read the 0.3 shape too

    @Test
    fun `a release with the reset patch in its name and the build in its tag is offered to every older app`() {
        // v0.3.1297 is "RidePlan 0.3.0": the tag and version_code keep the build, the APK name carries the patch.
        val tag = "v0.3.1297"
        val apk = "RidePlan-0.3.0-arm64-v8a.apk"
        val manifest = stableManifest(tag = tag, code = 1297, channel = "stable", apk = apk)
        assertEquals(tag, (UpdateManifest.parse(manifest, 1296, abis))?.tag)
        assertEquals(1297, (UpdateManifest.evaluateStable(manifest, 1296, abis, channelsEnabled = false) as UpdateOutcome.Available).release.versionCode)
        // The old manifest without version_code still works: the tag ends in the build.
        val noCode = stableManifest(tag = tag, code = null, channel = null, apk = apk)
        assertEquals(1297, (UpdateManifest.evaluateStable(noCode, 1296, abis, channelsEnabled = false) as UpdateOutcome.Available).release.versionCode)
        val list = "[" + release(tag, apk = apk) + "," + release("v0.2.1296") + "]"
        val beta = UpdateManifest.evaluateBeta(list, 1296, abis) as UpdateOutcome.Available
        assertEquals(1297, beta.release.versionCode)
        assertEquals(apk, beta.release.apkName)
        assertEquals(UpdateOutcome.UpToDate, UpdateManifest.evaluateBeta(list, 1297, abis))
        assertTrue(UpdateRules.isBetaTag(tag) && UpdateRules.isNewer(tag, 1296))
    }

    @Test
    fun `the shown version is the declared one, else the APK name, else the tag`() {
        val tag = "v0.3.1297"
        assertEquals("0.3.0", UpdateRules.displayVersion("0.3.0", "RidePlan-9.9.9-arm64-v8a.apk", tag))
        assertEquals("0.3.0", UpdateRules.displayVersion(null, "RidePlan-0.3.0-arm64-v8a.apk", tag))
        assertEquals("0.3.0", UpdateRules.displayVersion(null, "RidePlan-0.3.0-x86_64.apk", tag))
        assertEquals("0.3.1297", UpdateRules.displayVersion(null, "app.apk", tag))
        assertEquals("1.0.0", UpdateRules.displayVersion(null, null, "v1.0.0"))
        // Network input: anything but digits and dots, or too long, is ignored.
        assertEquals("0.3.0", UpdateRules.displayVersion("<b>hi</b>", "RidePlan-0.3.0-arm64-v8a.apk", tag))
        assertEquals("0.3.0", UpdateRules.displayVersion("1.2.3.4.5", "RidePlan-0.3.0-arm64-v8a.apk", tag))
        assertEquals("0.3.0", UpdateRules.displayVersion("0.".repeat(30) + "1", "RidePlan-0.3.0-arm64-v8a.apk", tag))
        assertEquals("0.3.1297", UpdateRules.displayVersion("", "RidePlan-x-arm64-v8a.apk", tag))
    }

    @Test
    fun `the manifest version_name is carried to the release`() {
        val manifest = stableManifest(tag = "v0.3.1297", code = 1297, channel = "beta", apk = "RidePlan-0.3.0-arm64-v8a.apk")
            .replaceFirst("{", "{\"version_name\":\"0.3.0\",")
        val r = UpdateManifest.evaluateStable(manifest, 1290, abis, channelsEnabled = false) as UpdateOutcome.Available
        assertEquals("0.3.0", UpdateRules.displayVersion(r.release.declaredVersion, r.release.apkName, r.release.tag))
    }

    // --- Edge cases

    @Test
    fun `no apk for this phone is reported quietly`() {
        assertEquals(UpdateOutcome.NoApkForThisPhone, UpdateManifest.evaluateStable(stableManifest(), 330, listOf("x86")))
        val list = "[" + release("v0.1.343") + "]"
        assertEquals(UpdateOutcome.NoApkForThisPhone, UpdateManifest.evaluateBeta(list, 340, listOf("x86")))
    }

    @Test
    fun `a broken answer is a failed check`() {
        assertFails { UpdateManifest.evaluateStable("<html>", 340, abis) }
        assertFails { UpdateManifest.evaluateBeta("{\"message\":\"rate limit\"}", 340, abis) }
    }

    // --- Channel choice and migration

    @Test
    fun `a stored choice always wins`() {
        for (origin in InstallOrigin.entries) for (stable in listOf(false, true)) {
            val r = UpdateChannels.resolve(UpdateChannel.STABLE, origin, stable)
            assertEquals(UpdateChannel.STABLE, r.channel)
            assertFalse(r.persist)
            assertFalse(r.showMigrationNotice)
        }
    }

    @Test
    fun `an existing install stays on beta with a one time notice`() {
        val r = UpdateChannels.resolve(null, InstallOrigin.EXISTING, stableExists = true)
        assertEquals(UpdateChannel.BETA, r.channel)
        assertTrue(r.persist)
        assertTrue(r.showMigrationNotice)
        // Once stored, the notice is not asked for again.
        assertFalse(UpdateChannels.resolve(UpdateChannel.BETA, InstallOrigin.EXISTING, true).showMigrationNotice)
    }

    @Test
    fun `a dismissed notice is not queued again when the channel is resolved again`() {
        val r = UpdateChannels.resolve(null, InstallOrigin.EXISTING, stableExists = true, noticeSeen = true)
        assertEquals(UpdateChannel.BETA, r.channel)
        assertFalse(r.showMigrationNotice)
    }

    @Test
    fun `a new install is on beta until a stable version exists`() {
        val before = UpdateChannels.resolve(null, InstallOrigin.NEW, stableExists = false)
        assertEquals(UpdateChannel.BETA, before.channel)
        assertFalse(before.persist)
        assertFalse(before.showMigrationNotice)
        val after = UpdateChannels.resolve(null, InstallOrigin.NEW, stableExists = true)
        assertEquals(UpdateChannel.STABLE, after.channel)
        assertTrue(after.persist)
        assertFalse(after.showMigrationNotice)
    }

    @Test
    fun `switching to beta always asks and switching to stable only when the build is newer`() {
        assertTrue(UpdateChannels.needsConfirmation(UpdateChannel.STABLE, UpdateChannel.BETA, 340, 340))
        assertTrue(UpdateChannels.needsConfirmation(UpdateChannel.BETA, UpdateChannel.STABLE, 343, 340))
        assertFalse(UpdateChannels.needsConfirmation(UpdateChannel.BETA, UpdateChannel.STABLE, 340, 340))
        assertFalse(UpdateChannels.needsConfirmation(UpdateChannel.BETA, UpdateChannel.STABLE, 330, 340))
        assertFalse(UpdateChannels.needsConfirmation(UpdateChannel.BETA, UpdateChannel.STABLE, 343, null))
        assertFalse(UpdateChannels.needsConfirmation(UpdateChannel.BETA, UpdateChannel.BETA, 343, 340))
    }

    @Test
    fun `the full whats new sheet shows on both channels`() {
        assertTrue(UpdateChannels.showsFullWhatsNew(UpdateChannel.STABLE))
        assertTrue(UpdateChannels.showsFullWhatsNew(UpdateChannel.BETA))
    }

    @Test
    fun `an old stored channel is dropped once so an existing install follows beta`() {
        assertNull(UpdateChannels.storedChannelAfterMigration(UpdateChannel.STABLE, alreadyMigrated = false))
        val stored = UpdateChannels.storedChannelAfterMigration(UpdateChannel.STABLE, alreadyMigrated = false)
        assertEquals(UpdateChannel.BETA, UpdateChannels.resolve(stored, InstallOrigin.EXISTING, stableExists = false).channel)
        // After the migration a choice made with the channels on is kept.
        assertEquals(UpdateChannel.STABLE, UpdateChannels.storedChannelAfterMigration(UpdateChannel.STABLE, alreadyMigrated = true))
    }

    // --- Notification throttling

    private val day = UpdateChannels.BETA_NOTIFICATION_INTERVAL_MS

    @Test
    fun `stable notifies once per version`() {
        assertTrue(UpdateChannels.mayNotify(UpdateChannel.STABLE, 345, null, null, 1_000))
        assertFalse(UpdateChannels.mayNotify(UpdateChannel.STABLE, 345, 345, 0, 10 * day))
        assertTrue(UpdateChannels.mayNotify(UpdateChannel.STABLE, 346, 345, 1_000, 1_001))
    }

    @Test
    fun `beta notifies at most once a day`() {
        assertTrue(UpdateChannels.mayNotify(UpdateChannel.BETA, 343, null, null, 5 * day))
        assertFalse(UpdateChannels.mayNotify(UpdateChannel.BETA, 344, 343, 5 * day, 5 * day + day - 1))
        assertTrue(UpdateChannels.mayNotify(UpdateChannel.BETA, 344, 343, 5 * day, 6 * day))
        assertFalse(UpdateChannels.mayNotify(UpdateChannel.BETA, 343, 343, 0, 9 * day))
    }

    @Test
    fun `a clock that went backwards does not silence beta for ever`() {
        assertTrue(UpdateChannels.mayNotify(UpdateChannel.BETA, 344, 343, 10 * day, 2 * day))
    }

    @Test
    fun `see changes opens the release of that tag`() {
        assertEquals("https://github.com/NanuNic9379/RidePlan/releases/tag/v0.1.343", UpdateChannels.changesUrl("v0.1.343"))
    }
}
