package io.github.nanunic9379.rideplan.update

/**
 * Rules for updating from the GitHub Releases (#30), without platform code.
 * Beta tags: "v0.M.P" (M = the minor in gradle.properties). Up to minor 2, P = versionCode = number of
 * commits on main + 100 (#46). From minor 3 (#872) P is a patch number that restarts at 0 with every minor, so
 * the tag does not hold the version code: it comes from the manifest's "version_code" or the "Build N" line of
 * the Release notes ([versionCodeFromBody]). Stable tags
 * "vX.Y.Z" (X at least 1) are promoted betas (#183): their number is not in the tag but in the
 * manifest's "version_code". APK: "RidePlan-0.M.N-<abi>.apk" (a promoted APK keeps its name).
 */
object UpdateRules {
    private val betaTagPattern = Regex("""^v0\.(\d+)\.(\d+)$""")
    private val stableTagPattern = Regex("""^v[1-9]\d*\.\d+\.\d+$""")
    private val buildLinePattern = Regex("""(?m)^Build (\d+)\s*$""")
    private val hexPattern = Regex("^[0-9a-fA-F]{64}$")

    /** Last minor whose tag still ends in the version code ("v0.2.1234"); later tags end in a patch number (#872). */
    const val LEGACY_TAG_MAX_MINOR = 2

    /**
     * Version code of a legacy beta tag "v0.M.N" (M up to [LEGACY_TAG_MAX_MINOR]), or null for anything
     * else. A stable tag such as "v1.0.0" and a tag from minor 3 on have no version code in their text:
     * it comes from the manifest or the Release notes.
     */
    fun versionCodeFromTag(tag: String): Int? {
        val m = betaTagPattern.matchEntire(tag.trim()) ?: return null
        if ((m.groupValues[1].toIntOrNull() ?: return null) > LEGACY_TAG_MAX_MINOR) return null
        return m.groupValues[2].toIntOrNull()
    }

    /** The "Build N" line a Release's notes end with (#872), or null. */
    fun versionCodeFromBody(body: String?): Int? =
        body?.let { buildLinePattern.find(it.replace("\r\n", "\n")) }?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }

    /** A beta tag, "v0.M.N". */
    fun isBetaTag(tag: String): Boolean = betaTagPattern.matches(tag.trim())

    /** A stable tag, "vX.Y.Z" with X at least 1. */
    fun isStableTag(tag: String): Boolean = stableTagPattern.matches(tag.trim())

    /** There is an update only if the Release has a higher number than the installed one. */
    fun isNewer(tag: String, installedVersionCode: Int): Boolean =
        (versionCodeFromTag(tag) ?: return false) > installedVersionCode

    /** The one comparison that decides everything: only a higher version code is ever installed, so there is no downgrade. */
    fun isNewer(versionCode: Int, installedVersionCode: Int): Boolean = versionCode > installedVersionCode

    /**
     * APK suited to the phone: the first supported processor (in order of preference)
     * for which the Release has an APK.
     */
    fun pickApk(assetNames: List<String>, supportedAbis: List<String>): String? =
        supportedAbis.firstNotNullOfOrNull { abi ->
            assetNames.firstOrNull { isSafeApkName(it, abi) }
        }

    /**
     * Whether a manifest's file name is a plain "<name>-<abi>.apk": letters, digits, dot, underscore
     * and hyphen only, no path separator and no "..". The name becomes a file name on the phone.
     */
    fun isSafeApkName(name: String, abi: String): Boolean =
        abi.isNotEmpty() && abi.all { it.isLetterOrDigit() || it == '_' || it == '-' } &&
            !name.contains("..") && Regex("^[A-Za-z0-9._-]+-" + Regex.escape(abi) + "\\.apk$").matches(name)

    /** The only place an update may be downloaded from: this project's GitHub release assets. */
    const val DOWNLOAD_URL_PREFIX = "https://github.com/NanuNic9379/RidePlan/releases/download/"

    /** Whether [url] is a release asset of this repository's GitHub releases, ending in [apkName]. */
    fun isTrustedDownloadUrl(url: String, apkName: String): Boolean =
        url.startsWith(DOWNLOAD_URL_PREFIX) && !url.contains("..") && !url.contains('?') && !url.contains('#') &&
            !url.contains('\\') && url.endsWith("/$apkName")

    /** SHA-256 from GitHub's "digest" field ("sha256:<64 hex digits>"), lowercase. */
    fun sha256FromDigest(digest: String?): String? =
        digest?.removePrefix("sha256:")?.takeIf { hexPattern.matches(it) }?.lowercase()

    /** Minimum time between two automatic checks (#34): well under GitHub's anonymous rate limit. */
    const val AUTO_CHECK_INTERVAL_MS: Long = 15 * 60 * 1000L

    /**
     * Whether coming back to the foreground should ask GitHub again (#34): never checked yet,
     * or the last automatic check is at least [AUTO_CHECK_INTERVAL_MS] old. A clock that went
     * backwards counts as "time to check".
     */
    fun shouldAutoCheck(nowMs: Long, lastCheckMs: Long?): Boolean =
        lastCheckMs == null || nowMs < lastCheckMs || nowMs - lastCheckMs >= AUTO_CHECK_INTERVAL_MS

    /**
     * Whether an automatic check that found [found] may show the banner (#34): not over a
     * download, install or error in progress, and not for the version the rider dismissed.
     */
    /**
     * Automatic checks stop while any update banner is on screen (#34): an offer, a download,
     * an install or an error. Tapping "Update" asks GitHub again and installs the newest Release.
     */
    fun pollingPaused(current: UpdateUi?): Boolean = current != null

    fun mayOfferAutomatically(found: String, current: UpdateUi?, dismissed: String?): Boolean =
        (current == null || current is UpdateUi.Available) && found != dismissed
}

/** What the update banner shows. */
sealed interface UpdateUi {
    data class Available(
        val versionName: String,
        val notes: String? = null,
        val channel: UpdateChannel = UpdateChannel.STABLE,
        /** Release tag, for "See changes". */
        val tag: String? = null,
    ) : UpdateUi
    data class Downloading(val percent: Int?) : UpdateUi
    /** Android asks for the "install unknown apps" permission for RidePlan. */
    data object NeedsPermission : UpdateUi
    data object Installing : UpdateUi
    /** [detail]: untranslated technical detail (HTTP code, system message). */
    data class Failed(val reason: UpdateError, val detail: String? = null) : UpdateUi
}

/** Why the update failed. [UpdateBanner] picks the translated text (#33). */
enum class UpdateError { NETWORK, DOWNLOAD_HTTP, CHECKSUM, ABORTED, SIGNATURE_CONFLICT, OTHER }

/** Update error with its reason. */
class UpdateException(val reason: UpdateError, val detail: String? = null) : Exception("$reason${detail?.let { ": $it" } ?: ""}")
