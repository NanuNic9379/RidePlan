package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Track mode works only on a circuit (#475, #476): it must never become a stopwatch for public
 * roads. When the rider sets a start/finish line, one plain GET asks the Overpass API whether
 * OpenStreetMap has a race track there (`highway=raceway`, or `leisure=track` for motor sport).
 * The position is rounded to 0.001 degrees (about 100 m) and the search reaches [RADIUS_M] around it;
 * nothing else is sent. Recognising circuits by name with ready lines is a later step (#479).
 */
object CircuitCheck {
    const val BASE_URL = "https://overpass-api.de/api/interpreter"
    /** Covers the rounding and a line set from the pit wall, not the roads outside a circuit. */
    const val RADIUS_M = 250
    private const val SPORTS = "^(motor|motorcycle|karting|motocross|supermoto)$"

    enum class Outcome { CIRCUIT, NOT_A_CIRCUIT, UNAVAILABLE }

    /** The request for [at]: only the rounded position. */
    fun url(at: LatLon): String {
        val p = "${coord(at.lat)},${coord(at.lon)}"
        val query = "[out:json][timeout:20];(" +
            "way(around:$RADIUS_M,$p)[highway=raceway];" +
            "way(around:$RADIUS_M,$p)[leisure=track][sport~\"$SPORTS\"];" +
            "relation(around:$RADIUS_M,$p)[leisure=track][sport~\"$SPORTS\"];" +
            ");out ids 1;"
        return "$BASE_URL?data=${encode(query)}"
    }

    /** Whether the answer lists something; a malformed answer is "could not check". */
    fun parse(body: String): Outcome = runCatching {
        val elements = Json.parseToJsonElement(body).jsonObject["elements"] as? JsonArray
            ?: return Outcome.UNAVAILABLE
        if (elements.isEmpty()) Outcome.NOT_A_CIRCUIT else Outcome.CIRCUIT
    }.getOrDefault(Outcome.UNAVAILABLE)

    /** Asks with [get] (the platform's plain GET); offline or any error is [Outcome.UNAVAILABLE]. */
    suspend fun check(at: LatLon, get: suspend (String) -> String): Outcome =
        try {
            parse(get(url(at)))
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Exception) {
            Outcome.UNAVAILABLE
        }

    /** "45.123": three decimals, without float noise or locale. */
    internal fun coord(x: Double): String {
        val k = (x * 1000).roundToLong()
        val sign = if (k < 0) "-" else ""
        val a = abs(k)
        return sign + (a / 1000) + "." + (a % 1000).toString().padStart(3, '0')
    }

    private fun encode(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xff
            val ch = c.toChar()
            if (ch.isLetterOrDigit() && c < 0x80 || ch in "-._~") append(ch)
            else append('%').append(HEX[c shr 4]).append(HEX[c and 0xf])
        }
    }

    private const val HEX = "0123456789ABCDEF"
}
