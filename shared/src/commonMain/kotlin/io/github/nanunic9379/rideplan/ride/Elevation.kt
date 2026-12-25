package io.github.nanunic9379.rideplan.ride

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Elevation gain and highest point of a ride (#84), from a global DEM kept on the phone in 1 degree
 * tiles (SRTM `.hgt` files). All of it is plain arithmetic on the tiles: nothing here touches the
 * network or the disk, and a position never leaves the phone (only a tile name is ever requested).
 */

/** The result for a whole route: metres climbed and the highest point, both rounded. */
data class ElevationStats(val gainM: Int, val maxM: Int)

/**
 * One 1 degree tile of heights in metres: [side] x [side] samples, the first row at the northern
 * edge, the first column at the western edge, the last row and column on the next tile's edge
 * (so a tile of 1201 samples has 1200 intervals). A void is [Hgt.VOID].
 */
class HgtTile(val south: Int, val west: Int, val side: Int, private val heights: ShortArray) {
    init {
        require(side >= 2 && heights.size == side * side) { "bad tile size" }
    }

    /** The height of one grid sample; null for a void. */
    fun sample(row: Int, col: Int): Int? {
        val h = heights[row * side + col].toInt()
        return if (h == Hgt.VOID) null else h
    }

    /** Whether [lat], [lon] lies inside this tile (the south and west edges belong to it). */
    fun contains(lat: Double, lon: Double): Boolean =
        lat >= south && lat <= south + 1.0 && lon >= west && lon <= west + 1.0

    /**
     * The height at [lat], [lon] in metres, bilinear between the four surrounding samples. A void
     * among them is left out and the others are re-weighted; null when all four are voids or the
     * point is outside the tile.
     */
    fun heightAt(lat: Double, lon: Double): Double? {
        if (!contains(lat, lon)) return null
        val n = side - 1
        val y = ((south + 1.0 - lat) * n).coerceIn(0.0, n.toDouble())
        val x = ((lon - west) * n).coerceIn(0.0, n.toDouble())
        val r0 = minOf(floor(y).toInt(), n - 1)
        val c0 = minOf(floor(x).toInt(), n - 1)
        val fy = y - r0
        val fx = x - c0
        var sum = 0.0
        var weight = 0.0
        for (dr in 0..1) for (dc in 0..1) {
            val h = sample(r0 + dr, c0 + dc) ?: continue
            val w = (if (dr == 0) 1 - fy else fy) * (if (dc == 0) 1 - fx else fx)
            sum += h * w
            weight += w
        }
        return if (weight <= 1e-9) null else sum / weight
    }
}

object Hgt {
    /** The value the format uses for "no data". */
    const val VOID = -32768

    /** 3 arc-second tiles (about 90 m) and 1 arc-second tiles (about 30 m). */
    const val SIDE_3_ARC = 1201
    const val SIDE_1_ARC = 3601

    /** Samples per side for a file of [byteCount] bytes (2 bytes a sample), or null when it is no HGT size. */
    fun sideOf(byteCount: Long): Int? = when (byteCount) {
        2L * SIDE_3_ARC * SIDE_3_ARC -> SIDE_3_ARC
        2L * SIDE_1_ARC * SIDE_1_ARC -> SIDE_1_ARC
        else -> null
    }

    /** The name of the tile holding [lat], [lon]: "N46E010" (south-west corner, N/S two digits, E/W three). */
    fun name(lat: Double, lon: Double): String = name(floor(lat).toInt(), floor(lon).toInt())

    fun name(south: Int, west: Int): String =
        (if (south >= 0) "N" else "S") + abs(south).toString().padStart(2, '0') +
            (if (west >= 0) "E" else "W") + abs(west).toString().padStart(3, '0')

    /** The south-west corner of a tile name; null for a name that is not one. */
    fun corner(name: String): Pair<Int, Int>? {
        if (name.length != 7) return null
        val lat = name.substring(1, 3).toIntOrNull() ?: return null
        val lon = name.substring(4, 7).toIntOrNull() ?: return null
        val south = when (name[0]) { 'N' -> lat; 'S' -> -lat; else -> return null }
        val west = when (name[3]) { 'E' -> lon; 'W' -> -lon; else -> return null }
        if (south < -90 || south > 89 || west < -180 || west > 179) return null
        return south to west
    }

    /** Parses a whole `.hgt` file (big-endian signed 16 bit); null when [bytes] is no HGT size or [name] is no tile. */
    fun parse(name: String, bytes: ByteArray): HgtTile? {
        val (south, west) = corner(name) ?: return null
        val side = sideOf(bytes.size.toLong()) ?: return null
        val heights = ShortArray(side * side)
        var i = 0
        for (k in heights.indices) {
            heights[k] = (((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)).toShort()
            i += 2
        }
        return HgtTile(south, west, side, heights)
    }

    /** Samples per side after keeping every [step]-th sample of a [side] grid (the edges are always kept). */
    fun decimatedSide(side: Int, step: Int): Int = (side - 1) / step + 1

    /** One row of [side] samples (2 bytes each) reduced to every [step]-th sample, for storing a 1 arc-second tile as a 3 arc-second one. */
    fun decimateRow(row: ByteArray, side: Int, step: Int): ShortArray {
        val out = ShortArray(decimatedSide(side, step))
        for (c in out.indices) {
            val i = c * step * 2
            out[c] = (((row[i].toInt() and 0xFF) shl 8) or (row[i + 1].toInt() and 0xFF)).toShort()
        }
        return out
    }

    /** The bytes of a tile as a `.hgt` file (what [parse] reads). */
    fun toBytes(tile: HgtTile): ByteArray {
        val out = ByteArray(tile.side * tile.side * 2)
        var i = 0
        for (r in 0 until tile.side) for (c in 0 until tile.side) {
            val h = tile.sample(r, c) ?: Hgt.VOID
            out[i++] = (h shr 8).toByte()
            out[i++] = h.toByte()
        }
        return out
    }
}

object Elevation {
    /** The shape is read every this many metres. */
    const val SAMPLE_M = 40.0

    /** A climb or a descent smaller than this many metres is noise of the DEM, not a hill. */
    const val HYSTERESIS_M = 3.0

    /** Samples averaged on each side of a point before the gain is added up. */
    private const val SMOOTH_RADIUS = 2

    /** A route with more voids than this share of its samples is not reported. */
    private const val MAX_VOID_SHARE = 0.05

    /** The points of [shape] every [spacingM] metres along it, the first and the last included. */
    fun samples(shape: List<LatLon>, spacingM: Double = SAMPLE_M): List<LatLon> {
        if (shape.isEmpty()) return emptyList()
        val out = ArrayList<LatLon>(shape.size)
        out += shape.first()
        var carried = 0.0
        for (i in 1 until shape.size) {
            val a = shape[i - 1]
            val b = shape[i]
            val len = distanceKm(a, b) * 1000.0
            if (len <= 0.0) continue
            var at = spacingM - carried
            while (at < len) {
                val t = at / len
                out += LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
                at += spacingM
            }
            carried = len - (at - spacingM)
        }
        if (out.last() != shape.last()) out += shape.last()
        return out
    }

    /** The names of the tiles a route needs, in the order the route meets them. Only these names are ever requested. */
    fun tilesAlong(shape: List<LatLon>): List<String> {
        val seen = LinkedHashSet<String>()
        for (p in samples(shape)) seen += Hgt.name(p.lat, p.lon)
        return seen.toList()
    }

    /**
     * Gain and highest point of [shape] from the tiles [tile] gives (null for a tile that is not on the
     * phone). Null when any sample falls on a missing tile or the route is mostly voids: the stats are
     * then not shown at all rather than shown for a part of the route.
     */
    fun stats(shape: List<LatLon>, tile: (String) -> HgtTile?): ElevationStats? {
        val points = samples(shape)
        if (points.size < 2) return null
        // Only the tile in use is held: samples come in route order, and the caller's own cache
        // covers a route that crosses back, so a long ride never keeps every tile in memory at once.
        var lastName: String? = null
        var lastTile: HgtTile? = null
        val heights = ArrayList<Double?>(points.size)
        var voids = 0
        for (p in points) {
            val name = Hgt.name(p.lat, p.lon)
            if (name != lastName) {
                lastTile = tile(name)
                lastName = name
            }
            val t = lastTile ?: return null
            val h = t.heightAt(p.lat, p.lon)
            if (h == null) voids++
            heights += h
        }
        if (voids > points.size * MAX_VOID_SHARE) return null
        val filled = fillVoids(heights) ?: return null
        return stats(filled)
    }

    /** A void takes the nearest height before it (or after it, at the start of the route). */
    internal fun fillVoids(heights: List<Double?>): List<Double>? {
        val first = heights.firstOrNull { it != null } ?: return null
        var last = first
        return heights.map { h -> (h ?: last).also { last = it } }
    }

    /** Gain and highest point of a list of heights taken [SAMPLE_M] apart. */
    fun stats(heights: List<Double>): ElevationStats? {
        if (heights.isEmpty()) return null
        val smooth = smooth(heights)
        return ElevationStats(gainOf(smooth).roundToInt(), smooth.max().roundToInt())
    }

    /** A moving average over 2 * [SMOOTH_RADIUS] + 1 samples (about 200 m): the DEM's own noise goes, the hills stay. */
    internal fun smooth(heights: List<Double>): List<Double> = heights.indices.map { i ->
        val from = maxOf(0, i - SMOOTH_RADIUS)
        val to = minOf(heights.lastIndex, i + SMOOTH_RADIUS)
        var sum = 0.0
        for (k in from..to) sum += heights[k]
        sum / (to - from + 1)
    }

    /**
     * Metres climbed: a rise counts once the road has climbed [hysteresis] metres above the lowest point
     * since the last descent, and ends once it has dropped that far below the highest point since.
     */
    fun gainOf(heights: List<Double>, hysteresis: Double = HYSTERESIS_M): Double {
        if (heights.size < 2) return 0.0
        var gain = 0.0
        var valley = heights[0]
        var peak = heights[0]
        var climbing = false
        for (h in heights) {
            if (climbing) {
                if (h > peak) peak = h
                else if (peak - h >= hysteresis) {
                    gain += peak - valley
                    climbing = false
                    valley = h
                }
            } else {
                if (h < valley) valley = h
                else if (h - valley >= hysteresis) {
                    climbing = true
                    peak = h
                }
            }
        }
        if (climbing) gain += peak - valley
        return gain
    }

    /** "+1,240 m" or "+4,068 ft": [m] metres in the unit the rider chose, with its thousands separator. */
    fun gainText(m: Int, imperial: Boolean, language: String?): String = "+" + lengthText(m, imperial, language)

    /** "2,757 m" or "9,046 ft". */
    fun lengthText(m: Int, imperial: Boolean, language: String?): String {
        val shown = if (imperial) (m / FOOT_M).roundToInt() else m
        return io.github.nanunic9379.rideplan.profile.Measures.grouped(shown.toLong(), language) +
            io.github.nanunic9379.rideplan.profile.NBSP + (if (imperial) "ft" else "m")
    }

    private const val FOOT_M = 0.3048
}
