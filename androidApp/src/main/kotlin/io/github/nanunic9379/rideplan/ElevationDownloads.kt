package io.github.nanunic9379.rideplan

import android.content.Context
import io.github.nanunic9379.rideplan.personal.ElevationActions
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.ride.Elevation
import io.github.nanunic9379.rideplan.ride.ElevationStats
import io.github.nanunic9379.rideplan.ride.Hgt
import io.github.nanunic9379.rideplan.ride.HgtTile
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Elevation data (#84): global 1 degree DEM tiles (SRTM `.hgt`, see docs/DATA-SOURCES.md), kept in the
 * app's files. A tile is downloaded only by [prefetch], which navigation calls in the background:
 * a plain GET of the tile's name, nothing about the rider or the route, no prompt, no progress. A
 * failed download is tried again later (an hour at the earliest) and never blocks the ride. The
 * 1 arc-second tile (25 MB) is stored as a 3 arc-second one (about 3 MB, 90 m): enough for a gain
 * that is read every 40 m, and a ride crossing a few tiles stays small. The folder is capped like the
 * other cached packs, the oldest tiles used going first. [stats] reads what is on the phone and
 * answers only when every tile of the route is there.
 */
class ElevationDownloads(
    context: Context,
    private val settings: () -> AppSettings?,
    private val metered: () -> Boolean,
) {
    private val dir = File(context.filesDir, DIR)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val running = Mutex()

    /** The tiles already read, newest used last: reading one again costs 3 MB of disk. */
    private val parsed = object : LinkedHashMap<String, HgtTile>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HgtTile>?) = size > MAX_PARSED
    }

    val actions = ElevationActions(stats = ::stats, prefetch = ::prefetch)

    /** Gain and highest point of [shape] when every tile of it is on the phone; null otherwise. Never throws. */
    suspend fun stats(shape: List<LatLon>): ElevationStats? = try {
        withContext(Dispatchers.IO) { Elevation.stats(shape, ::readTile) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Fetches the tiles [shape] needs that are not on the phone yet. Silent; one run at a time; never throws. */
    suspend fun prefetch(shape: List<LatLon>) {
        val s = settings() ?: return
        if (!s.elevationDownload) return
        if (!running.tryLock()) return
        try {
            withContext(Dispatchers.IO) {
                val names = Elevation.tilesAlong(shape)
                for (name in names) {
                    if (File(dir, "$name.hgt").isFile) continue
                    // The rider may have turned it off, or moved to mobile data, while an earlier tile came down.
                    val now = settings() ?: return@withContext
                    if (!now.elevationDownload || (now.wifiOnly && metered())) return@withContext
                    val last = prefs.getLong(KEY_TRIED + name, -1L)
                    val at = System.currentTimeMillis()
                    val wait = if (prefs.getBoolean(KEY_MISSING + name, false)) MISSING_RETRY_MS else RETRY_MS
                    if (last >= 0 && at >= last && at - last < wait) continue
                    prefs.edit().putLong(KEY_TRIED + name, at).apply()
                    try {
                        download(name)
                        prefs.edit().remove(KEY_MISSING + name).apply()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: MissingTile) {
                        prefs.edit().putBoolean(KEY_MISSING + name, true).apply()
                    } catch (_: Exception) {
                        // Offline, a dropped connection or a full disk: tried again later, the ride goes on.
                    }
                }
                evict(keep = names.toSet())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Never an error on screen.
        } finally {
            running.unlock()
        }
    }

    private fun readTile(name: String): HgtTile? {
        synchronized(parsed) { parsed[name] }?.let { return it }
        val file = File(dir, "$name.hgt")
        val bytes = runCatching { if (file.isFile) file.readBytes() else null }.getOrNull() ?: return null
        val tile = Hgt.parse(name, bytes)
        if (tile == null) {
            // Damaged: removed, so the next ride fetches it again.
            file.delete()
            return null
        }
        file.setLastModified(System.currentTimeMillis())
        synchronized(parsed) { parsed[name] = tile }
        return tile
    }

    /** One tile: GET, gunzip row by row, keep every third sample, write through a temporary file. */
    private fun download(name: String) {
        val south = name.substring(0, 3)
        val conn = (URL("$URL_BASE$south/$name.hgt.gz").openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            // No cookies, no identifiers: the version is the only thing the host learns.
            setRequestProperty("User-Agent", "RidePlan/${BuildConfig.VERSION_NAME}")
        }
        dir.mkdirs()
        val tmp = File(dir, "$name.hgt.part")
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_FORBIDDEN) throw MissingTile()
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            val side = Hgt.SIDE_1_ARC
            val step = 3
            val outSide = Hgt.decimatedSide(side, step)
            val rowBytes = ByteArray(side * 2)
            tmp.outputStream().buffered().use { out ->
                DataInputStream(GZIPInputStream(Capped(conn.inputStream, MAX_DOWNLOAD_BYTES), 64 * 1024).buffered(64 * 1024)).use { input ->
                    for (r in 0 until side) {
                        input.readFully(rowBytes)
                        if (r % step != 0) continue
                        val row = Hgt.decimateRow(rowBytes, side, step)
                        val bytes = ByteArray(outSide * 2)
                        for (c in 0 until outSide) {
                            bytes[c * 2] = (row[c].toInt() shr 8).toByte()
                            bytes[c * 2 + 1] = row[c].toByte()
                        }
                        out.write(bytes)
                    }
                }
            }
            if (tmp.length() != 2L * outSide * outSide) throw IOException("wrong tile size")
            val target = File(dir, "$name.hgt")
            if (!tmp.renameTo(target)) throw IOException("could not keep the tile")
        } finally {
            tmp.delete()
            conn.disconnect()
        }
    }

    /** Keeps the folder under [MAX_BYTES]: the tiles used longest ago go first, never one of [keep]. */
    private fun evict(keep: Set<String>) {
        val files = dir.listFiles { f -> f.name.endsWith(".hgt") }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= MAX_BYTES) break
            if (f.name.removeSuffix(".hgt") in keep) continue
            total -= f.length()
            if (f.delete()) synchronized(parsed) { parsed.remove(f.name.removeSuffix(".hgt")) }
        }
    }

    /** "Delete all data": the tiles and their dates. */
    fun wipe() {
        dir.deleteRecursively()
        prefs.edit().clear().apply()
        synchronized(parsed) { parsed.clear() }
    }

    private class MissingTile : IOException("no such tile")

    /** A download bigger than any real tile is dropped. */
    private class Capped(input: InputStream, private val max: Long) : FilterInputStream(input) {
        private var count = 0L
        override fun read(): Int = super.read().also { if (it >= 0) add(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) add(it.toLong()) }
        private fun add(n: Long) {
            count += n
            if (count > max) throw IOException("tile too big")
        }
    }

    private companion object {
        const val DIR = "elevation"
        const val PREFS = "elevation"
        const val KEY_TRIED = "tried_"
        const val KEY_MISSING = "missing_"
        const val MAX_PARSED = 6
        const val MAX_BYTES = 150L * 1024 * 1024
        const val MAX_DOWNLOAD_BYTES = 60L * 1024 * 1024
        const val RETRY_MS = 60L * 60 * 1000
        const val MISSING_RETRY_MS = 30L * 24 * 60 * 60 * 1000

        // The public "Terrain Tiles" dataset on AWS (Skadi, SRTM-based, one gzipped file per 1 degree tile), no key.
        // One constant: the day the tiles live on our own host, only this changes.
        const val URL_BASE = "https://s3.amazonaws.com/elevation-tiles-prod/skadi/"
    }
}
