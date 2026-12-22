package io.github.nanunic9379.rideplan

import android.content.Context
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.ride.BoundedRead
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.PriceBooks
import io.github.nanunic9379.rideplan.route.StationPrice
import io.github.nanunic9379.rideplan.route.StationPriceIndex
import io.github.nanunic9379.rideplan.route.StationPriceResult
import io.github.nanunic9379.rideplan.route.StationPrices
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
 * Per-station fuel prices for Italy (#743): plain GETs of the public tiles of the "prices-data"
 * branch (data/PRICES.md), under the rules of the average prices (#436): at most once a day,
 * only on Wi-Fi when "road data only on Wi-Fi" is on, a retry after an hour at the earliest, the
 * last good copy kept, a file that fails the checks never kept. Which tiles a ride needs is worked
 * out here, on the phone from the ride's line: the server never sees a position or a route, only
 * the name of a tile. Off with "Update prices" or "Cheapest fuel stops".
 */
class StationPriceDownloads(
    context: Context,
    private val settings: () -> AppSettings?,
    private val metered: () -> Boolean,
) {
    private val dir = File(context.filesDir, DIR)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Mutex()

    /** The tiles already read, newest used last: reading a tile again costs a JSON parse. */
    private val parsed = object : LinkedHashMap<String, Pair<String, List<StationPrice>>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, List<StationPrice>>>?) = size > MAX_PARSED
    }

    /** The prices of the stations along [line]; null when the rider turned the feature off. Never throws. */
    suspend fun along(line: List<LatLon>): StationPriceResult? {
        val s = settings() ?: return null
        if (!s.autoPrices || !s.cheapFuel) return null
        return try {
            lock.withLock { withContext(Dispatchers.IO) { alongLocked(s, line) } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            StationPriceResult.NotDownloaded
        }
    }

    private fun alongLocked(s: AppSettings, line: List<LatLon>): StationPriceResult {
        val now = System.currentTimeMillis()
        val mayDownload = !(s.wifiOnly && metered())
        val stations = ArrayList<StationPrice>()
        var oldest: String? = null
        var anyIndex = false
        var wanted = 0
        // Each country has its own folder and index (data/PRICES.md); the tiles of the countries a ride crosses are read.
        for (folder in StationPrices.COUNTRIES) {
            val country = folder.uppercase()
            var index = readIndex(folder, country)
            val ok = prefs.getLong("$folder:$KEY_INDEX_OK", -1L).takeIf { it >= 0 }
            val tried = prefs.getLong("$folder:$KEY_INDEX_TRIED", -1L).takeIf { it >= 0 }
            if (mayDownload && PriceBooks.isDue(now, ok, tried)) {
                prefs.edit().putLong("$folder:$KEY_INDEX_TRIED", now).apply()
                runCatching {
                    val text = get("$folder/index.json", StationPrices.INDEX_MAX_BYTES)
                    val fresh = StationPrices.parseIndex(text, country) ?: throw IOException("invalid station index")
                    keep("$folder/index.json", text)
                    prefs.edit().putLong("$folder:$KEY_INDEX_OK", now).apply()
                    index = fresh
                }
            }
            val known = index ?: continue
            anyIndex = true
            for (key in StationPrices.tilesAlong(known, line)) {
                wanted++
                val have = readTile(folder, country, key)
                var tile = have
                if (have == null || have.first != known.extracted) {
                    val retryAt = prefs.getLong("$KEY_TILE_TRIED$folder:$key", -1L)
                    if (mayDownload && (retryAt < 0 || now - retryAt >= PriceBooks.RETRY_MS || now < retryAt)) {
                        prefs.edit().putLong("$KEY_TILE_TRIED$folder:$key", now).apply()
                        runCatching {
                            val text = get("$folder/$key.json", StationPrices.TILE_MAX_BYTES)
                            val list = StationPrices.parseTile(text, key, country = country) ?: throw IOException("invalid station tile")
                            val extracted = tileExtracted(text) ?: throw IOException("no extraction day")
                            keep("$folder/$key.json", text)
                            synchronized(parsed) { parsed["$folder/$key"] = extracted to list }
                            tile = extracted to list
                        }
                    }
                }
                tile?.let { (extracted, list) ->
                    stations += list
                    if (oldest == null || extracted < oldest!!) oldest = extracted
                }
            }
        }
        if (!anyIndex) return StationPriceResult.NotDownloaded
        val day = oldest ?: return if (wanted == 0) StationPriceResult.NoCoverage else StationPriceResult.NotDownloaded
        return StationPriceResult.Ready(stations, day)
    }

    private fun readIndex(folder: String, country: String): StationPriceIndex? =
        runCatching { File(dir, "$folder/index.json").takeIf { it.isFile }?.readText()?.let { StationPrices.parseIndex(it, country) } }.getOrNull()

    /** The cached tile of [key]: its extraction day and stations; null when absent or damaged. */
    private fun readTile(folder: String, country: String, key: String): Pair<String, List<StationPrice>>? {
        synchronized(parsed) { parsed["$folder/$key"] }?.let { return it }
        val text = runCatching { File(dir, "$folder/$key.json").takeIf { it.isFile }?.readText() }.getOrNull() ?: return null
        val extracted = tileExtracted(text) ?: return null
        val list = StationPrices.parseTile(text, key, country = country) ?: return null
        return (extracted to list).also { synchronized(parsed) { parsed["$folder/$key"] = it } }
    }

    private fun tileExtracted(text: String): String? =
        Regex(""""extracted"\s*:\s*"(\d{4}-\d{2}-\d{2})"""").find(text)?.groupValues?.get(1)

    /** Writes through a temporary file: a half-written tile never replaces a good one. */
    private fun keep(name: String, text: String) {
        val file = File(dir, name)
        file.parentFile?.mkdirs()
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.delete()
            if (!tmp.renameTo(file)) throw IOException("cannot keep $name")
        }
    }

    private fun get(name: String, maxBytes: Int): String {
        val conn = (URL(URL_BASE + name).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            // No cookies, no identifiers: the version is the only thing GitHub learns.
            setRequestProperty("User-Agent", "RidePlan/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.use { BoundedRead.capped(it, maxBytes, "station prices file too big") }.decodeToString()
        } finally {
            conn.disconnect()
        }
    }

    /** "Delete all data": the downloaded tiles and their dates. */
    fun wipe() {
        dir.deleteRecursively()
        prefs.edit().clear().apply()
        synchronized(parsed) { parsed.clear() }
    }

    private companion object {
        const val DIR = "station-prices"
        const val PREFS = "station_prices"
        const val KEY_INDEX_OK = "index_ok"
        const val KEY_INDEX_TRIED = "index_tried"
        const val KEY_TILE_TRIED = "tile_tried_"
        const val MAX_PARSED = 12
        // A branch, not a Release: the files are replaced every day (data/PRICES.md).
        const val URL_BASE = "https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/stations/"
    }
}
