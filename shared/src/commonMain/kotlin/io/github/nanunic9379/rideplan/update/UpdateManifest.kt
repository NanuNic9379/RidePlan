package io.github.nanunic9379.rideplan.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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
)

/** Reads the release manifest (rideplan-update.json), without platform code. */
object UpdateManifest {
    /** The banner shows a short text only: anything longer is cut. */
    const val MAX_NOTES = 200

    /**
     * The release to offer, or null when it is not newer than [installedVersionCode], has no APK for
     * [supportedAbis], or has no usable SHA-256 digest (no install without a checksum). A manifest
     * that is not valid JSON, or lacks a tag, assets, names or URLs, throws.
     */
    fun parse(text: String, installedVersionCode: Int, supportedAbis: List<String>): ManifestRelease? {
        val json = Json.parseToJsonElement(text).jsonObject
        val tag = json.getValue("tag_name").jsonPrimitive.content
        if (!UpdateRules.isNewer(tag, installedVersionCode)) return null
        val byName = json.getValue("assets").jsonArray.map { it.jsonObject }
            .associateBy { it.getValue("name").jsonPrimitive.content }
        val name = UpdateRules.pickApk(byName.keys.toList(), supportedAbis) ?: return null
        val asset = byName.getValue(name)
        val digest = (asset["digest"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.ifEmpty { null }
        val sha = UpdateRules.sha256FromDigest(digest) ?: return null
        // The file name and the address come from the network: only this project's release assets are used.
        val url = asset.getValue("browser_download_url").jsonPrimitive.content
        if (!UpdateRules.isTrustedDownloadUrl(url, name)) return null
        val size = (asset["size"] as? JsonPrimitive)?.longOrNull ?: -1L
        val notes = (json["notes"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
            ?.trim()?.take(MAX_NOTES)?.ifEmpty { null }
        return ManifestRelease(tag, name, url, sha, size, notes)
    }
}
