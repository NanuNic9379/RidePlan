package io.github.nanunic9379.rideplan.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PackageInstaller
import android.os.Build
import io.github.nanunic9379.rideplan.BuildConfig
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URL
import java.security.MessageDigest

/** A Release newer than the installed one, with the right APK for this phone. */
data class ReleaseInfo(
    val tag: String,
    val apkName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long,
    val notes: String? = null,
    /** The number that is compared with the installed one (#183): not the text of the tag. */
    val versionCode: Int,
    val channel: UpdateChannel = UpdateChannel.BETA,
    /** The manifest's "version_name", when it has one (#872). */
    val declaredVersion: String? = null,
) {
    /** What people read: not the tag, which keeps the build number (#872). */
    val versionName: String get() = UpdateRules.displayVersion(declaredVersion, apkName, tag)

    fun toAvailable() = UpdateUi.Available(versionName, notes, channel, tag)
}

/**
 * Update from the GitHub Releases (#30, #183).
 * Stable: one static file, the manifest of the latest Release that is not a pre-release.
 * Beta: the tags of the app from the GitHub API, then the Release of the newest one that is a published pre-release. No data sent
 * beyond what every web request carries (IP address, "RidePlan-Android" as the client).
 */
object GithubUpdater {
    // Static release asset avoids the anonymous REST API's shared 60-request/hour IP limit.
    private const val LATEST = "https://github.com/${BuildConfig.UPDATE_REPO}/releases/latest/download/rideplan-update.json"
    private const val API = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}"
    /** Only the app's tags ("v..."), a few hundred bytes each: the routing-* data stays out. */
    private const val APP_TAGS = "$API/git/matching-refs/tags/v"
    private const val TIMEOUT_MS = 15_000

    /** The outcome of a check on [channel]. Call off the main thread. Throws IOException when GitHub cannot be reached or answers badly. */
    fun check(context: Context, channel: UpdateChannel): UpdateOutcome {
        val installed = BuildConfig.VERSION_CODE
        val abis = Build.SUPPORTED_ABIS.toList()
        val prefs = context.applicationContext
        if (channel == UpdateChannel.STABLE) {
            val text = fetchStable() ?: return UpdateOutcome.NoStableYet
            return UpdateManifest.evaluateStable(text, installed, abis).also { rememberStable(prefs, text) }
        }
        // Beta also looks at Stable when it can: a promoted version whose beta was pruned is still an update.
        val stableText = runCatching { fetchStable() }.getOrNull()
        val stable = stableText?.let { runCatching { UpdateManifest.evaluateStable(it, installed, abis) }.getOrNull() }
        stableText?.let { rememberStable(prefs, it) }
        val api = "application/vnd.github+json"
        val list = try {
            // Missing stays an IOException, so the background check retries later.
            val tags = UpdateManifest.betaTags(fetch(APP_TAGS, accept = api) ?: throw IOException("GitHub tags not found"))
            UpdateManifest.newestBeta(tags) { tag -> fetch("$API/releases/tags/$tag", accept = api) }
        } catch (e: Exception) {
            // The API has a limit for each address, shared on mobile networks: a newer Stable already found is still offered.
            if (stable is UpdateOutcome.Available) return stable
            throw e
        }
        return UpdateManifest.evaluateBeta(list, installed, abis, stable)
    }

    /** The release to offer on [channel], or null when there is none. */
    fun latestNewer(context: Context, channel: UpdateChannel): ReleaseInfo? =
        (check(context, channel) as? UpdateOutcome.Available)?.release?.let {
            ReleaseInfo(it.tag, it.apkName, it.apkUrl, it.sha256, it.size, it.notes, it.versionCode, it.channel, it.declaredVersion)
        }

    /** True when the failure means there is no connection, rather than GitHub answering badly. */
    fun isOffline(error: Throwable): Boolean =
        error is UnknownHostException || error is ConnectException || error is SocketTimeoutException || error is NoRouteToHostException

    private fun rememberStable(context: Context, manifestText: String) {
        val code = runCatching { UpdateManifest.stableVersionCode(manifestText) }.getOrNull() ?: return
        UpdateStore.recordStable(context, code, runCatching { UpdateManifest.stableTag(manifestText) }.getOrNull())
    }

    /** The Stable manifest, or null when there is no Stable Release yet (GitHub answers 404 for "latest"). */
    private fun fetchStable(): String? = fetch(LATEST, accept = "application/json")

    private fun fetch(url: String, accept: String, cap: Int = 524_288): String? {
        val conn = open(url).apply {
            setRequestProperty("Accept", accept)
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Pragma", "no-cache")
        }
        try {
            if (conn.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("GitHub update manifest HTTP ${conn.responseCode}")
            return conn.inputStream.use { io.github.nanunic9379.rideplan.route.RouteStream.readCapped(it, cap) }.decodeToString()
        } finally {
            conn.disconnect()
        }
    }

    /** Downloads the APK into durable app-private storage and checks its SHA-256. */
    fun download(context: Context, release: ReleaseInfo, onProgress: (Int?) -> Unit): File {
        // Keep the verified APK in durable app-private storage. Cache files may be removed while
        // the app is closed, which would discard a completed background download.
        val dir = File(context.filesDir, "updates").apply { mkdirs() }
        val file = File(dir, release.apkName)
        // One update at a time: older APKs and interrupted downloads are dropped.
        ApkStream.clearOthers(dir, file)
        val conn = open(release.apkUrl)
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw UpdateException(UpdateError.DOWNLOAD_HTTP, "HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.size
            return conn.inputStream.use { input -> ApkStream.store(input, file, release.sha256, total, onProgress) }
        } finally {
            conn.disconnect()
        }
    }

    /** Hands the APK to Android. The system asks for confirmation (see [InstallResultReceiver]). */
    fun install(context: Context, apk: File) {
        verifyInstalledSigner(context, apk)
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("rideplan.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val callback = PendingIntent.getBroadcast(
                context, sessionId, Intent(context, InstallResultReceiver::class.java), flags,
            )
            session.commit(callback.intentSender)
        }
    }

    /** Refuse an update unless it is signed by a certificate in the installed app's lineage. */
    @Suppress("DEPRECATION")
    private fun verifyInstalledSigner(context: Context, apk: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        fun certificates(info: PackageInfo): Set<String> {
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.signingCertificateHistory.orEmpty()
            } else {
                info.signatures.orEmpty()
            }
            return signatures.map { signature ->
                MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                    .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
            }.toSet()
        }
        val trusted = runCatching { certificates(pm.getPackageInfo(context.packageName, flags)) }.getOrDefault(emptySet())
        // getPackageArchiveInfo may come back without signing info on some Android 9+ builds; the
        // legacy signatures still hold the signer for a single-signed APK, so try them too.
        fun candidate(withFlags: Int): Set<String> =
            runCatching { pm.getPackageArchiveInfo(apk.absolutePath, withFlags)?.let(::certificates) }.getOrNull().orEmpty()
        var offered = candidate(flags)
        if (offered.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            offered = candidate(PackageManager.GET_SIGNATURES)
        }
        if (offered.isEmpty()) {
            throw UpdateException(UpdateError.SIGNATURE_CONFLICT, "APK signature could not be read")
        }
        if (trusted.isEmpty() || trusted.intersect(offered).isEmpty()) {
            throw UpdateException(UpdateError.SIGNATURE_CONFLICT, "APK is not signed by this RidePlan installation")
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "RidePlan-Android")
        }
}
