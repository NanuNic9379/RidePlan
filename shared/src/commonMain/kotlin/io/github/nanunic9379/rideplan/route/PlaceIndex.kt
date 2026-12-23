package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PlaceResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

/** What a place of the offline index is (#90). */
enum class PlaceKind(val code: String, internal val bonus: Int) {
    // A country or a region (the world file, #90) ranks above a town of the same name: "Toscana" is the region.
    COUNTRY("country", 70),
    REGION("region", 55),
    CITY("city", 60),
    TOWN("town", 50),
    PASS("pass", 45),
    PEAK("peak", 30),
    VILLAGE("village", 30),
    LAKE("lake", 25),
    CASTLE("castle", 20),
    VIEWPOINT("viewpoint", 20),
    HAMLET("hamlet", 10),
    ;

    companion object {
        fun of(code: String): PlaceKind? = entries.firstOrNull { it.code == code }
    }
}

/**
 * Offline place search while planning (#90). Each area's road data comes with `places.tsv.gz`
 * (data/places.py): one line per town, pass, peak or named place, read line by line on the phone
 * so nothing large stays in memory.
 *
 * ```
 * #rideplan-places 1<TAB>osm date
 * lat  lon  kind  ele  name|other name|...
 * ```
 */
object PlaceIndex {
    /** Fixed name in the Release, replaced in place by every build. */
    const val FILE = "places.tsv.gz"

    /** Same cap as data/places.py. */
    const val MAX_BYTES = 32_000_000

    /**
     * Every populated place of the world with 500 inhabitants or more (GeoNames, data/places_geonames.py),
     * in the same format: found whether or not the area has road data, so the search never has to
     * send the rider elsewhere. Published with [WORLD_MANIFEST] on the places-data branch.
     */
    const val WORLD_FILE = "places-world.tsv.gz"
    const val WORLD_MANIFEST = "world.json"
    const val WORLD_URL = "https://raw.githubusercontent.com/NanuNic9379/RidePlan/places-data/"

    /** Same cap as data/places_geonames.py. */
    const val WORLD_MAX_BYTES = 20_000_000

    const val HEADER = "#rideplan-places 1"

    /** Results shown at most. */
    const val LIMIT = 8

    /** True when [firstLine] starts a file this app can read. */
    fun readable(firstLine: String?): Boolean = firstLine != null && (firstLine == HEADER || firstLine.startsWith("$HEADER\t"))

    /**
     * The best places for [query] among [lines] (the whole file, header first), nearest to [near]
     * first among equally good matches. Fails on an unknown format; a broken line is skipped.
     */
    fun search(lines: Sequence<String>, query: String, near: LatLon? = null, limit: Int = LIMIT): List<Hit> {
        val q = fold(query)
        if (q.isEmpty()) return emptyList()
        val words = q.split(' ')
        // "Stelvio Pass" finds "Passo dello Stelvio": a generic word ending the query is dropped when nothing matches as typed.
        val loose = if (words.size > 1 && words.last() in GENERIC) words.dropLast(1) else null
        val hits = ArrayList<Hit>()
        var first = true
        for (line in lines) {
            if (first) {
                require(readable(line)) { "Unknown place index format" }
                first = false
                continue
            }
            hits += hit(line, q, words, near, loose) ?: continue
            // Keep memory small on a very common word: the best ones survive the trimming.
            if (hits.size > limit * 50) best(hits, limit * 10).let { hits.clear(); hits += it }
        }
        require(!first) { "Empty place index" }
        return best(hits, limit)
    }

    /** How far from a point a settlement of each kind still names it (#612), in km. */
    private fun reach(kind: PlaceKind): Double? = when (kind) {
        PlaceKind.CITY, PlaceKind.TOWN -> 12.0
        PlaceKind.VILLAGE -> 5.0
        PlaceKind.HAMLET -> 2.0
        else -> null
    }

    /**
     * The settlement each of [points] is in or next to (#612), offline: the nearest city, town,
     * village or hamlet within its reach, by its local name; null where there is none. One pass
     * over [lines] (the whole file, header first) for all the points. [best] carries the
     * candidates of earlier areas so several indexes can be read one after the other.
     */
    fun nearest(lines: Sequence<String>, points: List<LatLon>, best: MutableList<Pair<Double, String>?> = MutableList(points.size) { null }): List<String?> {
        var first = true
        for (line in lines) {
            if (first) {
                require(readable(line)) { "Unknown place index format" }
                first = false
                continue
            }
            val cols = line.split('\t')
            if (cols.size < 5) continue
            val kind = PlaceKind.of(cols[2]) ?: continue
            val max = reach(kind) ?: continue
            val lat = cols[0].toDoubleOrNull() ?: continue
            val lon = cols[1].toDoubleOrNull() ?: continue
            val name = cols[4].split('|').firstOrNull { it.isNotBlank() }?.trim() ?: continue
            val at = LatLon(lat, lon)
            points.forEachIndexed { i, p ->
                val d = km(p, at)
                if (d > max) return@forEachIndexed
                // Nearer in proportion to what the kind reaches: a town 6 km away beats a hamlet 1.9 km away.
                val rank = d / max
                if (best[i]?.let { rank < it.first } != false) best[i] = rank to name
            }
        }
        require(!first) { "Empty place index" }
        return best.map { it?.second }
    }

    /** Several areas' results together: each place once, best first. */
    fun merge(lists: List<List<Hit>>, limit: Int = LIMIT): List<Hit> =
        best(lists.flatten().distinctBy { "${it.kind}|${fold(it.name)}|${(it.point.lat * 100).toInt()}|${(it.point.lon * 100).toInt()}" }, limit)

    private fun best(hits: List<Hit>, limit: Int) = hits.sortedByDescending { it.score }.take(limit)

    private fun hit(line: String, q: String, words: List<String>, near: LatLon?, loose: List<String>?): Hit? {
        val cols = line.split('\t')
        if (cols.size < 5) return null
        val names = cols[4].split('|').filter { it.isNotBlank() }
        if (names.isEmpty()) return null
        // Cheap test first: most lines do not contain the first word at all.
        val folded = names.map(::fold)
        if (folded.none { it.contains(words[0]) }) return null
        var match = 0
        var shown = names[0]
        folded.forEachIndexed { i, name ->
            val m = match(name, q, words)
            if (m > match) {
                match = m
                // The name the rider typed, when it is not the local one ("Stilfser Joch").
                shown = if (i == 0) names[0] else "${names[i]} (${names[0]})"
            }
        }
        if (match == 0 && loose != null) {
            val lq = loose.joinToString(" ")
            folded.forEachIndexed { i, name ->
                // A quarter of the score: a place that matches the query as typed still wins.
                val m = match(name, lq, loose) / 4
                if (m > match) {
                    match = m
                    shown = if (i == 0) names[0] else "${names[i]} (${names[0]})"
                }
            }
        }
        if (match == 0) return null
        val kind = PlaceKind.of(cols[2]) ?: return null
        val lat = cols[0].toDoubleOrNull() ?: return null
        val lon = cols[1].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        val point = LatLon(lat, lon)
        // Farther places drop a little: 1 point every 5 km, at most 150.
        val penalty = near?.let { (km(it, point) / 5).toInt().coerceAtMost(150) } ?: 0
        return Hit(shown, kind, point, cols[3].toIntOrNull(), match + kind.bonus - penalty)
    }

    /** How well a folded name matches the folded query: 0 = not at all. */
    internal fun match(name: String, q: String, words: List<String>): Int {
        if (name == q || core(name) == q) return 1000
        if (name.startsWith(q)) return 800
        if (" $name".contains(" $q")) return 600
        val nameWords = name.split(' ')
        if (words.all { w -> nameWords.any { it.startsWith(w) } }) return 400
        if (name.contains(q)) return 200
        return 0
    }

    /**
     * A folded name without its leading generic words: "passo di gavia" → "gavia", so typing
     * "Gavia" finds the pass as an exact match. Names that do not start with one stay as they are.
     */
    internal fun core(name: String): String {
        val words = name.split(' ')
        if (words.size < 2 || words[0] !in GENERIC) return name
        var i = 0
        while (i < words.lastIndex && (words[i] in GENERIC || words[i] in PARTICLES)) i++
        return words.subList(i, words.size).joinToString(" ")
    }

    private val GENERIC = setOf(
        "passo", "pass", "col", "colle", "forcella", "sella", "giogo", "puerto", "port", "collado",
        "monte", "mont", "mount", "pizzo", "piz", "punta", "cima", "pic", "pico",
        "lago", "lac", "lake", "castello", "castle", "chateau", "castillo", "schloss", "burg",
        "belvedere", "mirador",
    )

    private val PARTICLES = setOf("di", "del", "della", "dello", "dei", "degli", "de", "des", "du", "d", "la", "le", "il", "lo", "l", "of", "the")

    /** Lower case, no accents, letters and digits only, single spaces: "Passo dello Stélvio" → "passo dello stelvio". */
    fun fold(text: String): String {
        val out = StringBuilder(text.length)
        var space = true
        for (c in text.lowercase()) {
            val plain = FOLD[c] ?: c.toString()
            for (p in plain) {
                if (p.isLetterOrDigit()) {
                    out.append(p)
                    space = false
                } else if (!space) {
                    out.append(' ')
                    space = true
                }
            }
        }
        return out.toString().trimEnd()
    }

    private val FOLD: Map<Char, String> = buildMap {
        fun all(chars: String, plain: String) = chars.forEach { put(it, plain) }
        all("àáâãäåāăą", "a")
        all("çćĉċč", "c")
        all("ďđ", "d")
        all("èéêëēĕėęě", "e")
        all("ĝğġģ", "g")
        all("ĥħ", "h")
        all("ìíîïĩīĭįı", "i")
        all("ĵ", "j")
        all("ķ", "k")
        all("ĺļľŀł", "l")
        all("ñńņňŉ", "n")
        all("òóôõöøōŏő", "o")
        all("ŕŗř", "r")
        all("śŝşšș", "s")
        all("ţťŧț", "t")
        all("ùúûüũūŭůűų", "u")
        all("ŵ", "w")
        all("ýÿŷ", "y")
        all("źżž", "z")
        all("ß", "ss")
        all("æ", "ae")
        all("œ", "oe")
        all("'’`", "")
    }

    private fun km(a: LatLon, b: LatLon): Double {
        val x = (b.lon - a.lon) * cos((a.lat + b.lat) / 2 * PI / 180)
        return hypot(x, b.lat - a.lat) * 111.2
    }

    /** One place found. [score]: higher is better. */
    data class Hit(val name: String, val kind: PlaceKind, val point: LatLon, val ele: Int?, val score: Int) {
        fun toResult() = PlaceResult(name, point, kind, ele)
    }
}

/**
 * What the offline search found (#90). [indexed]: at least one area on the phone has a place
 * index; false means the search could not look at all (no road data on the phone, or data built
 * before #90), so the screen says so instead of "nothing found".
 */
data class OfflinePlaces(val places: List<PlaceResult>, val indexed: Boolean)

/** Where to find places.tsv.gz (cells.json) or places-world.tsv.gz (world.json) and how to check it (#90). */
data class PlaceIndexFile(val file: String, val bytes: Long, val sha256: String) {
    fun accepts(size: Long, sha256: String): Boolean = size == bytes && sha256.lowercase() == this.sha256

    companion object {
        val NAME = Regex("""places[\w.-]*\.tsv\.gz""")

        internal fun of(o: JsonObject, max: Int = PlaceIndex.MAX_BYTES): PlaceIndexFile? = PlaceIndexFile(
            file = o.getValue("file").jsonPrimitive.content,
            bytes = o.getValue("bytes").jsonPrimitive.long,
            sha256 = o.getValue("sha256").jsonPrimitive.content.lowercase(),
        ).takeIf { NAME.matches(it.file) && Regex("[0-9a-f]{64}").matches(it.sha256) && it.bytes in 1..max }

        /** The world file named by world.json (#90), or null when it is not readable or lists a file that cannot be accepted. */
        fun world(manifest: String): PlaceIndexFile? = runCatching {
            of(Json.parseToJsonElement(manifest).jsonObject, PlaceIndex.WORLD_MAX_BYTES)
        }.getOrNull()
    }
}
