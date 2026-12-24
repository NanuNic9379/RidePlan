package io.github.nanunic9379.rideplan.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** The APK the update manifest offers for this phone: what the downloader needs, nothing more. */
data class ManifestRelease(
    val tag: String,
    val apkName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long,
    /** Short "what's new" text from the manifest (#182), or null. */
    val notes: String? = null,
    /** The number compared with the installed one; never read from the tag text of a stable release (#183). */
    val versionCode: Int = 0,
    val channel: UpdateChannel = UpdateChannel.BETA,
    /** The manifest's "version_name" as sent (untrusted: [UpdateRules.displayVersion] checks it), or null (#872). */
    val declaredVersion: String? = null,
)

/** Reads the release manifest (rideplan-update.json) and the list of Releases, without platform code. */
object UpdateManifest {
    /** The banner shows a short text only: anything longer is cut. */
    const val MAX_NOTES = 200

    /** How many of the newest Releases the Beta check reads: one API call, far below the anonymous limit. */
    const val BETA_RELEASES_READ = 10

    /**
     * The Releases list also holds the routing-* data pre-releases, published in batches, which can
     * push the newest app beta far down (#891): the list is read in pages of this size, newest first,
     * until a page has an app pre-release, at most [RELEASE_PAGES_MAX] pages.
     */
    const val RELEASE_PAGE_SIZE = 30
    const val RELEASE_PAGES_MAX = 5

    /**
     * The release to offer, or null when it is not newer than [installedVersionCode], has no APK for
     * [supportedAbis], or has no usable SHA-256 digest (no install without a checksum). A manifest
     * that is not valid JSON, or lacks a tag, assets, names or URLs, throws. A tag with no number
     * and no "version_code" offers nothing.
     */
    fun parse(text: String, installedVersionCode: Int, supportedAbis: List<String>): ManifestRelease? {
        val json = Json.parseToJsonElement(text).jsonObject
        val tag = json.getValue("tag_name").jsonPrimitive.content
        val code = versionCodeOf(json, tag) ?: return null
        if (!UpdateRules.isNewer(code, installedVersionCode)) return null
        return when (val pick = pick(json, tag, code, channelOf(json, tag) ?: UpdateChannel.BETA, json.notes(), supportedAbis)) {
            is Pick.Found -> pick.release
            else -> null
        }
    }

    /**
     * The Stable check: the manifest of the latest non-pre-release. A manifest that says "beta", or
     * has a beta tag and no channel (the old betas were "latest" before the first promotion), is
     * not a Stable version. A manifest without any version number throws: the check failed.
     * While the channels are off ([channelsEnabled] false) every build is the Release marked
     * "latest" and everyone follows it, so its channel is not looked at.
     */
    fun evaluateStable(
        text: String,
        installedVersionCode: Int,
        supportedAbis: List<String>,
        channelsEnabled: Boolean = UpdateChannels.ENABLED,
    ): UpdateOutcome {
        val json = Json.parseToJsonElement(text).jsonObject
        val tag = json.getValue("tag_name").jsonPrimitive.content
        if (channelsEnabled && channelOf(json, tag) != UpdateChannel.STABLE) return UpdateOutcome.NoStableYet
        val code = versionCodeOf(json, tag) ?: throw IllegalArgumentException("Update manifest has no version_code")
        if (code < installedVersionCode) return UpdateOutcome.WaitingForStable
        if (code == installedVersionCode) return UpdateOutcome.UpToDate
        return when (val pick = pick(json, tag, code, UpdateChannel.STABLE, json.notes(), supportedAbis)) {
            is Pick.Found -> UpdateOutcome.Available(pick.release)
            Pick.NoApk -> UpdateOutcome.NoApkForThisPhone
            Pick.Unusable -> UpdateOutcome.UpToDate
        }
    }

    /** The version code of a Stable manifest, or null when the manifest is a beta or has none. */
    fun stableVersionCode(text: String): Int? {
        val json = Json.parseToJsonElement(text).jsonObject
        val tag = json.getValue("tag_name").jsonPrimitive.content
        return versionCodeOf(json, tag)?.takeIf { channelOf(json, tag) == UpdateChannel.STABLE }
    }

    /** The tag of a Stable manifest ("v1.0.0"), or null when it is a beta. */
    fun stableTag(text: String): String? {
        val json = Json.parseToJsonElement(text).jsonObject
        val tag = json.getValue("tag_name").jsonPrimitive.content
        return tag.takeIf { channelOf(json, tag) == UpdateChannel.STABLE }
    }

    /** True when [releasesText] (one page of the Releases API) holds a published app pre-release "v0.M.N". */
    fun hasBetaCandidate(releasesText: String): Boolean =
        Json.parseToJsonElement(releasesText).jsonArray.map { it.jsonObject }.any { r ->
            r["draft"].bool() != true && r["prerelease"].bool() == true &&
                ((r["tag_name"] as? JsonPrimitive)?.contentOrNull?.let { UpdateRules.versionCodeFromTag(it) } != null)
        }

    /**
     * Reads the Releases pages with [fetchPage] (1-based; null = no such page) until one holds an app
     * pre-release, is empty, or [RELEASE_PAGES_MAX] is reached. Page 1 failing (throwing, or null) is
     * an error. A later page that fails or is too big (routing-* pages can be 14 MB, #926) just ends
     * the search: the pages already read are used.
     */
    fun readReleasePages(fetchPage: (Int) -> String?): List<String> {
        val pages = mutableListOf<String>()
        for (page in 1..RELEASE_PAGES_MAX) {
            val text = if (page == 1) {
                fetchPage(1) ?: throw IllegalStateException("GitHub releases list not found")
            } else {
                try { fetchPage(page) } catch (e: Exception) { null } ?: break
            }
            pages += text
            if (text.trim() == "[]" || hasBetaCandidate(text)) break
        }
        return pages
    }

    /** The pages of the Releases API as one list. */
    fun mergeReleasePages(pages: List<String>): String =
        kotlinx.serialization.json.JsonArray(pages.flatMap { Json.parseToJsonElement(it).jsonArray }).toString()

    /**
     * The Beta check: [releasesText] is the answer of the GitHub API for the newest Releases. The
     * pre-release flag is the source of truth: only pre-releases that are not drafts, with a beta tag,
     * count. The highest version code wins. [stable] (the Stable check made at the same time, or
     * null) can win when it is higher, for example when the beta it was promoted from was pruned.
     */
    fun evaluateBeta(
        releasesText: String,
        installedVersionCode: Int,
        supportedAbis: List<String>,
        stable: UpdateOutcome? = null,
    ): UpdateOutcome {
        val candidates = Json.parseToJsonElement(releasesText).jsonArray.map { it.jsonObject }
            .filter { it["draft"].bool() != true && it["prerelease"].bool() == true }
            .mapNotNull { r ->
                val tag = (r["tag_name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                UpdateRules.versionCodeFromTag(tag)?.let { Triple(r, tag, it) }
            }
            .sortedByDescending { it.third }
            .take(BETA_RELEASES_READ)
        val best = candidates.firstOrNull()
        val fromStable = (stable as? UpdateOutcome.Available)?.release
        if (fromStable != null && (best == null || fromStable.versionCode > best.third) &&
            UpdateRules.isNewer(fromStable.versionCode, installedVersionCode)
        ) {
            return stable
        }
        if (best == null || !UpdateRules.isNewer(best.third, installedVersionCode)) return UpdateOutcome.UpToDate
        val (release, tag, code) = best
        return when (val pick = pick(release, tag, code, UpdateChannel.BETA, notesFromBody(release), supportedAbis)) {
            is Pick.Found -> UpdateOutcome.Available(pick.release)
            Pick.NoApk -> UpdateOutcome.NoApkForThisPhone
            Pick.Unusable -> UpdateOutcome.UpToDate
        }
    }

    /**
     * Short text for the banner from a Release body written by release.yml: the title, then the
     * "for the rider" line when there is one; the how-to-download part is never used.
     */
    fun notesFromBody(release: JsonObject): String? {
        val body = (release["body"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull ?: return null
        val paragraphs = body.replace("\r\n", "\n").split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
        val text = paragraphs.getOrNull(1)?.takeUnless { it.startsWith("**") } ?: paragraphs.firstOrNull() ?: return null
        // A daily beta lists one "- note" per PR: shown as sentences, not as raw dashes.
        val lines = text.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val joined = if (lines.size > 0 && lines.all { it.startsWith("- ") }) {
            lines.map { it.removePrefix("- ").trim().trimEnd('.', '!', '?') }.filter { it.isNotEmpty() }
                .joinToString(". ").let { if (it.isEmpty()) it else "$it." }
        } else {
            text
        }
        return joined.replace(Regex("\\s+"), " ").take(MAX_NOTES).ifEmpty { null }
    }

    private sealed interface Pick {
        data class Found(val release: ManifestRelease) : Pick
        data object NoApk : Pick
        data object Unusable : Pick
    }

    private fun pick(
        json: JsonObject,
        tag: String,
        code: Int,
        channel: UpdateChannel,
        notes: String?,
        supportedAbis: List<String>,
    ): Pick {
        val byName = json.getValue("assets").jsonArray.map { it.jsonObject }
            .associateBy { it.getValue("name").jsonPrimitive.content }
        val name = UpdateRules.pickApk(byName.keys.toList(), supportedAbis) ?: return Pick.NoApk
        val asset = byName.getValue(name)
        val digest = (asset["digest"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.ifEmpty { null }
        val sha = UpdateRules.sha256FromDigest(digest) ?: return Pick.Unusable
        // The file name and the address come from the network: only this project's release assets are used.
        val url = asset.getValue("browser_download_url").jsonPrimitive.content
        if (!UpdateRules.isTrustedDownloadUrl(url, name)) return Pick.Unusable
        val size = (asset["size"] as? JsonPrimitive)?.longOrNull ?: -1L
        return Pick.Found(ManifestRelease(tag, name, url, sha, size, notes, code, channel, (json["version_name"] as? JsonPrimitive)?.contentOrNull?.take(40)))
    }

    /** "version_code" of the manifest, else the number of a beta tag; null when neither exists. */
    private fun versionCodeOf(json: JsonObject, tag: String): Int? =
        ((json["version_code"] as? JsonPrimitive)?.intOrNull)?.takeIf { it > 0 } ?: UpdateRules.versionCodeFromTag(tag)

    /**
     * What the tag says for a beta tag "v0.M.N", whatever the manifest's "channel" claims: the bridge
     * build (#891) and the older builds that were "latest" carry "stable" so old installs accept
     * them, but they are betas and must not pin a new install to Stable. Otherwise the manifest's
     * "channel", else what the tag says; null for a tag that is neither.
     */
    private fun channelOf(json: JsonObject, tag: String): UpdateChannel? {
        if (UpdateRules.isBetaTag(tag)) return UpdateChannel.BETA
        when ((json["channel"] as? JsonPrimitive)?.contentOrNull) {
            "stable" -> return UpdateChannel.STABLE
            "beta" -> return UpdateChannel.BETA
        }
        return when {
            UpdateRules.isBetaTag(tag) -> UpdateChannel.BETA
            UpdateRules.isStableTag(tag) -> UpdateChannel.STABLE
            else -> null
        }
    }

    private fun JsonObject.notes(): String? =
        (this["notes"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
            ?.trim()?.take(MAX_NOTES)?.ifEmpty { null }

    private fun kotlinx.serialization.json.JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
}
