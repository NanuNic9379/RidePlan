package io.github.nanunic9379.rideplan

import android.content.Context
import android.net.Uri
import android.os.Build
import io.github.nanunic9379.rideplan.ride.BoundedRead
import io.github.nanunic9379.rideplan.ride.ImportError
import io.github.nanunic9379.rideplan.ride.ImportException
import io.github.nanunic9379.rideplan.ride.RideBundle
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideArchive
import io.github.nanunic9379.rideplan.ride.RideImport
import io.github.nanunic9379.rideplan.ride.ShortLink
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reading files and links on Android (#27, #5). Call off the main thread.
 * The content never leaves the phone. The only network request is opening Google's short link
 * (maps.app.goo.gl → full link): only the redirects are read, not the page.
 */
object RideIntake {
    private const val MAX_BYTES = RideArchive.MAX_BYTES

    /**
     * Whether a file link from another app may be read: never `file:` (local files of this app or the
     * phone), and never a `content:` address of this app's own providers (an explicit intent could
     * otherwise point it at its own shared files). [ownPackage] is the application id.
     */
    fun mayRead(uri: Uri, ownPackage: String): Boolean = mayRead(uri.scheme, uri.authority, ownPackage)

    internal fun mayRead(scheme: String?, authority: String?, ownPackage: String): Boolean {
        if (!scheme.equals("content", ignoreCase = true)) return false
        val host = authority?.substringAfterLast('@')?.substringBefore(':')?.lowercase() ?: return false
        val own = ownPackage.lowercase()
        return host != own && !host.startsWith("$own.")
    }

    fun fromUri(context: Context, uri: Uri): Ride {
        if (!mayRead(uri, context.packageName)) throw ImportException(ImportError.FILE_UNREADABLE)
        val bytes = try {
            read(context, uri)
        } catch (e: java.io.IOException) {
            throw ImportException(ImportError.FILE_UNREADABLE, e.javaClass.simpleName)
        } catch (e: SecurityException) {
            throw ImportException(ImportError.FILE_UNREADABLE, e.javaClass.simpleName)
        }
        return RideImport.parse(RideArchive.text(bytes))
    }

    /** The rides of a `.rideplan` file (#850); null when the file is anything else. A broken bundle throws. */
    fun bundleOrNull(context: Context, uri: Uri): RideBundle.Received? {
        if (!mayRead(uri, context.packageName)) throw ImportException(ImportError.FILE_UNREADABLE)
        val bytes = try {
            read(context, uri)
        } catch (e: java.io.IOException) {
            return null
        } catch (e: SecurityException) {
            return null
        }
        val text = RideArchive.text(bytes)
        return if (RideBundle.isFile(text)) RideBundle.decodeFile(text) else null
    }

    private fun read(context: Context, uri: Uri): ByteArray =
        context.contentResolver.openInputStream(uri)?.use { input ->
            BoundedRead.importFile(input, MAX_BYTES)
        } ?: throw ImportException(ImportError.FILE_UNREADABLE)

    fun fromText(shared: String): Ride {
        val url = RideImport.findUrl(shared) ?: return RideImport.parse(shared)
        val full = if (RideImport.isShortLink(url)) {
            try { resolve(url) } catch (e: java.io.IOException) { throw ImportException(ImportError.NETWORK, e.javaClass.simpleName) }
        } else url
        return RideImport.parse(full)
    }

    /** The full link behind a Google short link (#699); the only network request of a shared place. */
    fun expand(shortUrl: String): String =
        try { resolve(shortUrl) } catch (e: java.io.IOException) { throw ImportException(ImportError.NETWORK, e.javaClass.simpleName) }

    /** Follows the short link's redirects, on Google hosts only (#113). */
    private fun resolve(shortUrl: String): String = ShortLink.resolve(shortUrl) { url ->
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            useCaches = false
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; ${Build.MODEL}) RidePlan/${BuildConfig.VERSION_NAME}",
            )
            setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            setRequestProperty("Accept-Language", appLocaleHeader())
        }
        try {
            conn.responseCode to conn.getHeaderField("Location")
        } finally {
            conn.disconnect()
        }
    }

    private fun appLocaleHeader(): String {
        val language = java.util.Locale.getDefault().toLanguageTag().takeIf { it.isNotBlank() } ?: "en-US"
        return "$language,$language;q=0.9,en;q=0.8"
    }
}
