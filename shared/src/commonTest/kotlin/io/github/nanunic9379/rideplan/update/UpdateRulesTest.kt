package io.github.nanunic9379.rideplan.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateRulesTest {
    @Test
    fun validTag() {
        assertEquals(42, UpdateRules.versionCodeFromTag("v0.1.42"))
        assertEquals(7, UpdateRules.versionCodeFromTag(" v0.1.7 "))
    }

    @Test
    fun `a stable tag has no number in its text`() {
        // "v1.0.0" used to read as 0 (and "v1.0.7" as 7): the number of a stable version is in the manifest.
        assertNull(UpdateRules.versionCodeFromTag("v1.0.0"))
        assertNull(UpdateRules.versionCodeFromTag("v1.0.7"))
        assertFalse(UpdateRules.isNewer("v1.2.3", 1))
        assertTrue(UpdateRules.isStableTag("v1.0.0"))
        assertTrue(UpdateRules.isStableTag("v12.3.4"))
        assertFalse(UpdateRules.isStableTag("v0.1.340"))
        assertFalse(UpdateRules.isStableTag("v1.0"))
        assertTrue(UpdateRules.isBetaTag("v0.1.340"))
        assertFalse(UpdateRules.isBetaTag("v1.0.0"))
    }

    @Test
    fun `only a higher version code is newer`() {
        assertTrue(UpdateRules.isNewer(341, 340))
        assertFalse(UpdateRules.isNewer(340, 340))
        assertFalse(UpdateRules.isNewer(339, 340))
    }

    @Test
    fun invalidTag() {
        assertNull(UpdateRules.versionCodeFromTag("0.1.42"))
        assertNull(UpdateRules.versionCodeFromTag("v0.1.42-beta"))
        assertNull(UpdateRules.versionCodeFromTag("latest"))
    }

    @Test
    fun onlyNewerVersions() {
        assertTrue(UpdateRules.isNewer("v0.1.11", 10))
        assertFalse(UpdateRules.isNewer("v0.1.10", 10))
        assertFalse(UpdateRules.isNewer("v0.1.9", 10))
        assertFalse(UpdateRules.isNewer("dunno", 10))
    }

    @Test
    fun minorBumpIsStillAnUpdate() {
        // 0.1 -> 0.2: the number that decides is the version code, so the new minor is newer.
        assertEquals(520, UpdateRules.versionCodeFromTag("v0.2.520"))
        assertTrue(UpdateRules.isBetaTag("v0.2.520"))
        assertFalse(UpdateRules.isStableTag("v0.2.520"))
        assertTrue(UpdateRules.isNewer("v0.2.520", 513))
        assertFalse(UpdateRules.isNewer("v0.2.520", 520))
        assertNull(UpdateRules.versionCodeFromTag("v0.2."))
        assertNull(UpdateRules.versionCodeFromTag("v0.x.5"))
    }

    @Test
    fun apkForTheRightProcessor() {
        val assets = listOf("RidePlan-0.1.5-armeabi-v7a.apk", "RidePlan-0.1.5-arm64-v8a.apk", "RidePlan-0.1.5-x86_64.apk")
        assertEquals("RidePlan-0.1.5-arm64-v8a.apk", UpdateRules.pickApk(assets, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("RidePlan-0.1.5-armeabi-v7a.apk", UpdateRules.pickApk(assets, listOf("armeabi-v7a", "armeabi")))
        assertNull(UpdateRules.pickApk(assets, listOf("x86")))
    }

    @Test
    fun safeApkNames() {
        assertTrue(UpdateRules.isSafeApkName("RidePlan-0.1.5-arm64-v8a.apk", "arm64-v8a"))
        assertFalse(UpdateRules.isSafeApkName("RidePlan-0.1.5-arm64-v8a.apk", "x86_64"))
        assertFalse(UpdateRules.isSafeApkName("../RidePlan-0.1.5-arm64-v8a.apk", "arm64-v8a"))
        assertFalse(UpdateRules.isSafeApkName("x/RidePlan-0.1.5-arm64-v8a.apk", "arm64-v8a"))
        assertFalse(UpdateRules.isSafeApkName("RidePlan..5-arm64-v8a.apk", "arm64-v8a"))
        assertFalse(UpdateRules.isSafeApkName("-arm64-v8a.apk", "arm64-v8a"))
        assertFalse(UpdateRules.isSafeApkName("RidePlan-0.1.5-arm64-v8a.apk\n", "arm64-v8a"))
        assertNull(UpdateRules.pickApk(listOf("../x-arm64-v8a.apk"), listOf("arm64-v8a")))
    }

    @Test
    fun trustedDownloadUrls() {
        val ok = "https://github.com/NanuNic9379/RidePlan/releases/download/v0.1.5/RidePlan-0.1.5-arm64-v8a.apk"
        assertTrue(UpdateRules.isTrustedDownloadUrl(ok, "RidePlan-0.1.5-arm64-v8a.apk"))
        assertFalse(UpdateRules.isTrustedDownloadUrl(ok, "Other-arm64-v8a.apk"))
        assertFalse(UpdateRules.isTrustedDownloadUrl(ok + "?x=1", "RidePlan-0.1.5-arm64-v8a.apk"))
        assertFalse(UpdateRules.isTrustedDownloadUrl("https://github.com/NanuNic9379/RidePlan-evil/releases/download/v1/a-x.apk", "a-x.apk"))
    }

    @Test
    fun digest() {
        val hex = "AB".repeat(32)
        assertEquals("ab".repeat(32), UpdateRules.sha256FromDigest("sha256:$hex"))
        assertNull(UpdateRules.sha256FromDigest("sha256:123"))
        assertNull(UpdateRules.sha256FromDigest(null))
    }
}
