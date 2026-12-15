package io.github.nanunic9379.rideplan

import android.content.Context
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.route.PriceBook
import io.github.nanunic9379.rideplan.route.PriceBooks
import io.github.nanunic9379.rideplan.route.PriceUpdates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fuel prices and toll rates (#436): a plain GET of the public prices.json of the "prices-data"
 * branch, at most once a day, never with anything about the rider. The last good copy stays in
 * the app's files; a file that does not pass [PriceBooks.parse] is never kept. With "road data only
 * on Wi-Fi" it waits for an unmetered network.
 */
class PriceDownloads(
    context: Context,
    private val settings: () -> AppSettings?,
    private val metered: () -> Boolean,
) {
    private val file = File(context.filesDir, FILE)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Mutex()
    private var cacheRead = false

    val updates = PriceUpdates { refresh() }

    private suspend fun refresh() {
        try {
            lock.withLock { refreshLocked() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline, a bad file or a full disk: the estimates keep the last copy or the built-in values.
        }
    }

    private suspend fun refreshLocked() {
        if (!cacheRead) {
            cacheRead = true
            val cached = withContext(Dispatchers.IO) { readCached() }
            if (cached != null) publish(cached)
        }
        val s = settings() ?: return
        if (!s.autoPrices) return
        val now = System.currentTimeMillis()
        val ok = prefs.getLong(KEY_OK, -1L).takeIf { it >= 0 }
        val tried = prefs.getLong(KEY_TRIED, -1L).takeIf { it >= 0 }
        if (!PriceBooks.isDue(now, ok, tried)) return
        if (s.wifiOnly && metered()) return
        prefs.edit().putLong(KEY_TRIED, now).apply()
        val book = withContext(Dispatchers.IO) {
            val text = download()
            val parsed = PriceBooks.parse(text) ?: throw IOException("invalid prices file")
            val tmp = File(file.parentFile, "$FILE.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) throw IOException("cannot keep the prices file")
            }
            parsed
        }
        prefs.edit().putLong(KEY_OK, now).apply()
        publish(book)
    }

    private suspend fun publish(book: PriceBook) = withContext(Dispatchers.Main) { updates.downloaded = book }

    private fun readCached(): PriceBook? =
        runCatching { if (file.isFile) PriceBooks.parse(file.readText()) else null }.getOrNull()

    private fun download(): String {
        val conn = (URL(URL_PRICES).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            // No cookies, no identifiers: the version is the only thing GitHub learns.
            setRequestProperty("User-Agent", "RidePlan/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            val bytes = conn.inputStream.use { input ->
                val buf = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (true) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    buf.write(chunk, 0, n)
                    if (buf.size() > PriceBooks.MAX_BYTES) throw IOException("prices file too big")
                }
                buf.toByteArray()
            }
            return bytes.decodeToString()
        } finally {
            conn.disconnect()
        }
    }

    /** "Delete all data": the downloaded copy and its dates. */
    fun wipe() {
        file.delete()
        prefs.edit().clear().apply()
        cacheRead = true
        updates.downloaded = null
    }

    private companion object {
        const val FILE = "prices.json"
        const val PREFS = "prices"
        const val KEY_OK = "ok"
        const val KEY_TRIED = "tried"
        // A branch, not a Release: Releases of this repository are immutable, a daily file cannot replace itself there.
        const val URL_PRICES = "https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/prices.json"
    }
}
