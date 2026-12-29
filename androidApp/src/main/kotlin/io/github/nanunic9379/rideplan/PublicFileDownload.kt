package io.github.nanunic9379.rideplan

import android.content.Context
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.BikeModelUpdates
import io.github.nanunic9379.rideplan.profile.BikeModelsFile
import io.github.nanunic9379.rideplan.profile.DurableFile
import io.github.nanunic9379.rideplan.ride.BoundedRead
import io.github.nanunic9379.rideplan.route.PriceBooks
import io.github.nanunic9379.rideplan.route.PriceUpdates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * A small public file of this repository kept up to date on the phone: a plain GET when [isDue] and [wanted], never
 * with anything about the rider. The last good copy stays in the app's files; one that does not pass [parse] is never
 * kept. With "road data only on Wi-Fi" it waits for an unmetered network. [name] names the copy and its dates.
 */
class PublicFileDownload<T : Any>(
    context: Context,
    name: String,
    private val url: String,
    private val maxBytes: Int,
    private val settings: () -> AppSettings?,
    private val metered: () -> Boolean,
    private val wanted: (AppSettings) -> Boolean,
    private val isDue: (now: Long, lastSuccess: Long?, lastAttempt: Long?) -> Boolean,
    private val parse: (String) -> T?,
    private val publish: (T?) -> Unit,
) {
    private val file = File(context.filesDir, "$name.json")
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val lock = Mutex()
    private var cacheRead = false

    suspend fun refresh() {
        try {
            lock.withLock { refreshLocked() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline, a bad file or a full disk: the last copy or the built-in values stay.
        }
    }

    private suspend fun refreshLocked() {
        if (!cacheRead) {
            cacheRead = true
            val cached = withContext(Dispatchers.IO) { readCached() }
            if (cached != null) withContext(Dispatchers.Main) { publish(cached) }
        }
        val s = settings() ?: return
        if (!wanted(s)) return
        val now = System.currentTimeMillis()
        val ok = prefs.getLong(KEY_OK, -1L).takeIf { it >= 0 }
        val tried = prefs.getLong(KEY_TRIED, -1L).takeIf { it >= 0 }
        if (!isDue(now, ok, tried)) return
        if (s.wifiOnly && metered()) return
        prefs.edit().putLong(KEY_TRIED, now).apply()
        // The rider may leave the page that asked for it: a file on its way is still kept and used.
        withContext(NonCancellable) {
            val content = withContext(Dispatchers.IO) {
                val text = download()
                val parsed = parse(text) ?: throw IOException("invalid ${file.name}")
                DurableFile(file).write(text)
                parsed
            }
            prefs.edit().putLong(KEY_OK, now).apply()
            withContext(Dispatchers.Main) { publish(content) }
        }
    }

    private fun readCached(): T? = runCatching { if (file.isFile) parse(file.readText()) else null }.getOrNull()

    private fun download(): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            // No cookies, no identifiers: the version is the only thing GitHub learns.
            setRequestProperty("User-Agent", "RidePlan/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            val bytes = conn.inputStream.use { input -> BoundedRead.capped(input, maxBytes, "${file.name} too big") }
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
        publish(null)
    }

    private companion object {
        const val KEY_OK = "ok"
        const val KEY_TRIED = "tried"
    }
}

/** Fuel prices and toll rates (#436), at most once a day. */
class PriceDownloads(context: Context, settings: () -> AppSettings?, metered: () -> Boolean) {
    val updates: PriceUpdates = PriceUpdates { file.refresh() }

    // A branch, not a Release: Releases of this repository are immutable, a daily file cannot replace itself there.
    private val file = PublicFileDownload(
        context, "prices", "https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/prices.json", PriceBooks.MAX_BYTES,
        settings, metered, { it.autoPrices }, PriceBooks::isDue, PriceBooks::parse, { updates.downloaded = it },
    )

    fun wipe() = file.wipe()
}

/** The bike models with the limits of their manuals (#1043), asked for when a bike is added, at most once a week. */
class BikeModelDownloads(context: Context, settings: () -> AppSettings?, metered: () -> Boolean) {
    val updates: BikeModelUpdates = BikeModelUpdates { file.refresh() }

    // The same file that is built into the app, as it is now on the main branch.
    private val file = PublicFileDownload(
        context, "bike-models", "https://raw.githubusercontent.com/NanuNic9379/RidePlan/main/shared/src/commonMain/composeResources/files/bike-models.json",
        BikeModelsFile.MAX_BYTES, settings, metered, { it.autoBikeModels }, BikeModelsFile::isDue, BikeModelsFile::parse, { updates.downloaded = it },
    )

    fun wipe() = file.wipe()
}
