package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.log.CircuitCheck
import io.github.nanunic9379.rideplan.ride.RideWeather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Weather along the ride (#167): one plain GET to Open-Meteo, only for a URL that
 * [RideWeather.url] built (rounded points, no identifiers). No cookies, no key, no version in
 * the User-Agent. Throws when offline or on any error: the ride sheet then says "unavailable".
 */
object WeatherFetch {
    private const val MAX_BYTES = 512 * 1024

    suspend fun get(url: String): String {
        require(url.startsWith(RideWeather.BASE_URL + "?")) { "not a forecast URL" }
        return plainGet(url, MAX_BYTES, readMs = 15_000)
    }

    /**
     * Track mode (#476): whether OpenStreetMap has a race track at the line, only for a URL that
     * [CircuitCheck.url] built (position rounded to about 100 m, nothing else).
     */
    suspend fun circuit(url: String): String {
        require(url.startsWith(CircuitCheck.BASE_URL + "?")) { "not a circuit check URL" }
        // Overpass may take up to its own 20 s timeout.
        return plainGet(url, 64 * 1024, readMs = 25_000)
    }

    /** One GET without cookies, key or version in the User-Agent; throws on any error. */
    private suspend fun plainGet(url: String, maxBytes: Int, readMs: Int): String = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = readMs
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("User-Agent", "RidePlan")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            conn.inputStream.use { input ->
                val buf = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (true) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    buf.write(chunk, 0, n)
                    if (buf.size() > maxBytes) throw IOException("answer too big")
                }
                buf.toByteArray().decodeToString()
            }
        } finally {
            conn.disconnect()
        }
    }
}
