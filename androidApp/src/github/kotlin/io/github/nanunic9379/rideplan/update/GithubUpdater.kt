package io.github.nanunic9379.rideplan.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PackageInstaller
import android.os.Build
import io.github.nanunic9379.rideplan.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A Release newer than the installed one, with the right APK for this phone. */
data class ReleaseInfo(
    val tag: String,
    val apkName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long,
) {
    val versionName: String get() = tag.removePrefix("v")
}

/**
 * Update from the GitHub Releases (#30).
 * Only network request: the repo's latest public Release. No data sent beyond
 * what every web request carries (IP address, "RidePlan-Android" as the client).
 */
object GithubUpdater {
    // Static release asset avoids the anonymous REST API's shared 60-request/hour IP limit.
    private const val LATEST = "https://github.com/${BuildConfig.UPDATE_REPO}/releases/latest/download/rideplan-update.json"
    private const val TIMEOUT_MS = 15_000

    /** Latest Release if it is newer, otherwise null. Call off the main thread. */
    fun latestNewer(): ReleaseInfo? {
        val conn = open(LATEST).apply {
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Pragma", "no-cache")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("GitHub update manifest HTTP ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            if (!UpdateRules.isNewer(tag, BuildConfig.VERSION_CODE)) return null
            val assets = json.getJSONArray("assets")
            val byName = (0 until assets.length()).map { assets.getJSONObject(it) }.associateBy { it.getString("name") }
            val name = UpdateRules.pickApk(byName.keys.toList(), Build.SUPPORTED_ABIS.toList()) ?: return null
            val asset = byName.getValue(name)
            // No install without a checksum: it is the only guarantee that the file is the published one.
            val sha = UpdateRules.sha256FromDigest(asset.optString("digest").ifEmpty { null }) ?: return null
            return ReleaseInfo(tag, name, asset.getString("browser_download_url"), sha, asset.optLong("size", -1))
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
        val partial = File(dir, "${release.apkName}.part")
        // One update at a time: older APKs and interrupted downloads are dropped.
        dir.listFiles()?.forEach { if (it != file) it.delete() }
        val digest = MessageDigest.getInstance("SHA-256")
        val conn = open(release.apkUrl)
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw UpdateException(UpdateError.DOWNLOAD_HTTP, "HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.size
            var done = 0L
            conn.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        onProgress(if (total > 0) (done * 100 / total).toInt() else null)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (actual != release.sha256) {
            partial.delete()
            throw UpdateException(UpdateError.CHECKSUM)
        }
        if (file.exists() && !file.delete()) {
            partial.delete()
            throw IOException("Could not replace downloaded APK")
        }
        if (!partial.renameTo(file)) {
            partial.delete()
            throw IOException("Could not finalize downloaded APK")
        }
        return file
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
