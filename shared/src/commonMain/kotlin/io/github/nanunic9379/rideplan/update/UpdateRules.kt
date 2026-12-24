package io.github.nanunic9379.rideplan.update

/**
 * Rules for updating from the GitHub Releases (#30), without platform code.
 * Beta tags: "v0.M.N" (M = the minor in gradle.properties: 1, 2, ...), with N = versionCode = number of commits on main + 100 (#46). Stable tags
 * "vX.Y.Z" (X at least 1) are promoted betas (#183): their number is not in the tag but in the
 * manifest's "version_code". APK: "RidePlan-0.M.N-<abi>.apk" (a promoted APK keeps its name).
 */
object UpdateRules {
    private val betaTagPattern = Regex("""^v0\.\d+\.(\d+)$""")
    private val stableTagPattern = Regex("""^v[1-9]\d*\.\d+\.\d+$""")
    private val hexPattern = Regex("^[0-9a-fA-F]{64}$")

    /**
     * Version number of a beta tag "v0.M.N", or null for anything else. A stable tag such as
     * "v1.0.0" has no number in its text (it used to read as 0): it comes from the manifest.
     */
    fun versionCodeFromTag(tag: String): Int? =
        betaTagPattern.matchEntire(tag.trim())?.groupValues?.get(1)?.toIntOrNull()

    private val displayVersionPattern = Regex("""^\d{1,4}(\.\d{1,6}){1,3}$""")
    private val apkVersionPattern = Regex("""^RidePlan-([0-9.]+)-[A-Za-z0-9_-]+\.apk$""")

    /**
     * The version people read (#872): the tag of a 0.3 Release keeps the build number ("v0.3.1297") for the apps
     * already installed, while the version is "0.3.0". In order: the manifest's "version_name" ([declared], network
     * input: digits and dots only, short), the number in the APK name "RidePlan-<ver>-<abi>.apk", the tag without "v".
     */
    fun displayVersion(declared: String?, apkName: String?, tag: String): String =
        declared?.trim()?.takeIf { displayVersionPattern.matches(it) }
            ?: apkName?.let { apkVersionPattern.matchEntire(it)?.groupValues?.get(1) }?.takeIf { displayVersionPattern.matches(it) }
            ?: tag.removePrefix("v")

    /** A beta tag, "v0.M.N". */
    fun isBetaTag(tag: String): Boolean = betaTagPattern.matches(tag.trim())

    /** A stored "stable" tag that is really a beta "v0.M.N" (an old app saved the latest beta as Stable, #891). */
    fun isStoredBetaTag(tag: String?): Boolean = tag != null && isBetaTag(tag)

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
