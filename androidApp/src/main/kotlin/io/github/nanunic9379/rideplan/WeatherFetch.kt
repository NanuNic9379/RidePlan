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
    private const val MAX_BYTES = 2 * 1024 * 1024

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

    /**
     * Place sheet (#589): details of a tapped viewpoint. Only https URLs on the hosts
     * [io.github.nanunic9379.rideplan.place.PlaceLookup] builds for: Overpass, Wikidata and
     * Wikimedia Commons (API and thumbnails).
     */
    val place = io.github.nanunic9379.rideplan.place.PlaceFetch(
        text = { url -> requirePlaceUrl(url); plainGet(url, PLACE_TEXT_MAX_BYTES, readMs = 14_000, connectMs = 6_000) },
        bytes = { url -> requirePlaceUrl(url); getBytes(url, 4 * 1024 * 1024, readMs = 20_000) },
    )

    /**
     * The OSM API map fallback of a dense city block (Bari: 300 to 830 KB) is bigger than the old
     * 256 KB cap, which made every source fail and the sheet say it was offline.
     */
    private const val PLACE_TEXT_MAX_BYTES = 3 * 1024 * 1024

    private val PLACE_HOSTS = setOf("overpass-api.de", "maps.mail.ru", "api.openstreetmap.org", "commons.wikimedia.org", "www.wikidata.org", "upload.wikimedia.org", "thumb.wikimedia.org")

    private fun requirePlaceUrl(url: String) {
        val uri = java.net.URI(url)
        require(uri.scheme == "https" && uri.host in PLACE_HOSTS) { "not a place URL" }
    }

    private suspend fun plainGet(url: String, maxBytes: Int, readMs: Int, connectMs: Int = 10_000): String =
        getBytes(url, maxBytes, readMs, connectMs).decodeToString()

    /** One GET without cookies, key or version in the User-Agent; throws on any error. */
    private suspend fun getBytes(url: String, maxBytes: Int, readMs: Int, connectMs: Int = 10_000): ByteArray = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectMs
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
                buf.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }
}
