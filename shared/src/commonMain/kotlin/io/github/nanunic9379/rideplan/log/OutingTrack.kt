package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The road you really rode on one outing (#299), recorded by navigation. It stays on the phone
 * (and in your own backup): it is never part of a share, a ride link or Nostr.
 *
 * [points] is compact text (see [TrackCodec]) so that the profile file stays small.
 */
@Serializable
data class OutingTrack(
    val rideId: String,
    /** The outing it belongs to: the same value as in [io.github.nanunic9379.rideplan.profile.SavedRide.ridden]. */
    val day: Long,
    /** Wall clock of the first point. */
    val startedAt: Long,
    val points: String,
    val summary: TrackSummary,
    /** Curves and lean (#296), when the rider turned the sensors on, as stored; read [lean]. */
    @SerialName("lean") val storedLean: LeanSummary? = null,
    /** How good the GPS and sensor recording was (#296 A4); null on outings saved before it existed. */
    val quality: RecordingQuality? = null,
    /** The laps, when the outing was a track session on a circuit (#476); null for every other outing. */
    val circuit: CircuitSession? = null,
) {
    /**
     * Curves and lean (#296), when the rider turned the sensors on: what speed and turn rate allow
     * in each curve is taken from the GPS course of [points] (#455).
     */
    val lean: LeanSummary? by lazy { storedLean?.onTrack(decoded()) }

    fun decoded(): List<TrackPoint> = TrackCodec.decodePoints(points)
}

/** One recorded point: [t] seconds from the start, speed in km/h, altitude in metres. */
data class TrackPoint(
    val lat: Double,
    val lon: Double,
    val t: Int,
    val kmh: Int? = null,
    val altM: Int? = null,
) {
    val point: LatLon get() = LatLon(lat, lon)
}

/** Figures of the outing, computed from every GPS fix before the track is simplified. */
@Serializable
data class TrackSummary(
    val km: Double,
    /** Seconds with the bike moving. */
    val movingS: Int,
    /** Seconds from the first to the last point. */
    val totalS: Int,
    val maxKmh: Double,
    /** Metres climbed; null when the phone gave no altitude. GPS altitude is approximate. */
    val climbM: Int? = null,
    /** Stops of two minutes or more. */
    val stops: Int = 0,
) {
    val averageKmh: Double get() = if (movingS > 0) km / (movingS / 3600.0) else 0.0
}

/**
 * Compact text for numbers (the "encoded polyline" scheme): each value is the difference from
 * the previous one, as a signed varint in printable characters. A point is 5 values: lat and lon
 * (1e-5 degrees, about a metre), seconds, km/h + 1 and altitude + 1 (0 = unknown).
 */
object TrackCodec {
    fun encodePoints(points: List<TrackPoint>): String {
        val sb = StringBuilder()
        var last = IntArray(FIELDS)
        for (p in points) {
            val now = intArrayOf(
                (p.lat * 1e5).roundInt(),
                (p.lon * 1e5).roundInt(),
                p.t,
                p.kmh?.let { it + 1 } ?: 0,
                p.altM?.let { it + ALT_OFFSET } ?: 0,
            )
            for (i in 0 until FIELDS) put(sb, now[i] - last[i])
            last = now
        }
        return sb.toString()
    }

    fun decodePoints(text: String): List<TrackPoint> {
        val values = decodeInts(text)
        val out = ArrayList<TrackPoint>(values.size / FIELDS)
        val acc = IntArray(FIELDS)
        var i = 0
        while (i + FIELDS <= values.size) {
            for (f in 0 until FIELDS) acc[f] += values[i + f]
            out += TrackPoint(
                lat = acc[0] / 1e5,
                lon = acc[1] / 1e5,
                t = acc[2],
                kmh = acc[3].takeIf { it > 0 }?.minus(1),
                altM = acc[4].takeIf { it > 0 }?.minus(ALT_OFFSET),
            )
            i += FIELDS
        }
        return out
    }

    /** Just the positions, 1e-5 degrees each: the shape of a calculated road. */
    fun encodeLatLon(points: List<LatLon>): String {
        val sb = StringBuilder()
        var lat = 0
        var lon = 0
        for (p in points) {
            val la = (p.lat * 1e5).roundInt()
            val lo = (p.lon * 1e5).roundInt()
            put(sb, la - lat)
            put(sb, lo - lon)
            lat = la
            lon = lo
        }
        return sb.toString()
    }

    fun decodeLatLon(text: String): List<LatLon> {
        val values = decodeInts(text)
        var lat = 0
        var lon = 0
        return (0 until values.size / 2).map { i ->
            lat += values[2 * i]
            lon += values[2 * i + 1]
            LatLon(lat / 1e5, lon / 1e5)
        }
    }

    /** A series of whole numbers (lean degrees, km/h) as differences. */
    fun encodeInts(values: List<Int>): String {
        val sb = StringBuilder()
        var last = 0
        for (v in values) {
            put(sb, v - last)
            last = v
        }
        return sb.toString()
    }

    fun decodeSeries(text: String): List<Int> {
        var acc = 0
        return decodeInts(text).map { acc += it; acc }
    }

    private fun decodeInts(text: String): List<Int> {
        val out = ArrayList<Int>()
        var shift = 0
        var result = 0
        for (c in text) {
            val b = c.code - 63
            if (b < 0) return out
            result = result or ((b and 0x1f) shl shift)
            shift += 5
            if (b < 0x20) {
                out += if (result and 1 != 0) (result ushr 1).inv() else result ushr 1
                shift = 0
                result = 0
            }
        }
        return out
    }

    private fun put(sb: StringBuilder, value: Int) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            sb.append(((0x20 or (v and 0x1f)) + 63).toChar())
            v = v ushr 5
        }
        sb.append((v + 63).toChar())
    }

    private fun Double.roundInt(): Int = kotlin.math.round(this).toInt()

    private const val FIELDS = 5
    /** Altitudes below sea level (down to -1000 m) stay positive. */
    private const val ALT_OFFSET = 1001
}

/** Total length of a recorded line, in km. */
internal fun List<TrackPoint>.lengthKm(): Double = zipWithNext { a, b -> distanceKm(a.point, b.point) }.sum()
