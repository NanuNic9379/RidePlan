package io.github.nanunic9379.rideplan.place

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.roundToLong

/** What OpenStreetMap says about a place, from its tags (#589). Every field may be missing. */
data class PlaceInfo(
    val name: String? = null,
    /** The OSM `tourism` value: viewpoint, attraction, picnic_site... */
    val kind: String? = null,
    val description: String? = null,
    /** Elevation in metres, as tagged (`ele`). */
    val elevationM: Double? = null,
    /** Direction of view: degrees (`direction`, `camera:direction`) or a compass word, as tagged. */
    val direction: String? = null,
    val openingHours: String? = null,
    /** An http(s) link only. */
    val website: String? = null,
    /** `wikipedia=lang:Title` as a link. */
    val wikipediaUrl: String? = null,
    /** The Wikimedia Commons file (without "File:") a photo can be shown from; null when none. */
    val commonsFile: String? = null,
    val wikidata: String? = null,
) {
    /** True when OpenStreetMap had nothing worth a line besides the pin itself. */
    val isEmpty: Boolean
        get() = description == null && elevationM == null && direction == null && openingHours == null &&
            website == null && wikipediaUrl == null && commonsFile == null && wikidata == null
}

/** A photo from Wikimedia Commons with what its licence requires to be shown (#589). */
data class PlacePhoto(
    val thumbUrl: String,
    /** The file's page on Commons: the full image, its author and licence. */
    val pageUrl: String,
    val author: String?,
    val license: String?,
)

/**
 * Details of a tapped viewpoint (#589): one Overpass request around the pin when the sheet opens,
 * then, only if the element names a Commons file or a Wikidata item, the Commons and Wikidata APIs
 * for the preview. Only the rounded pin position is sent. Parsing is kept apart from the network,
 * which the platform provides as plain GETs.
 */
object PlaceLookup {
    const val OVERPASS = "https://overpass-api.de/api/interpreter"

    /**
     * The main public Overpass server often answers "at capacity" in seconds; the VK Maps mirror
     * (same software, full planet) is slower but answers. Tried in this order.
     */
    val OVERPASS_SERVERS = listOf(OVERPASS, "https://maps.mail.ru/osm/tools/overpass/api/interpreter")
    const val OSM_MAP = "https://api.openstreetmap.org/api/0.6/map.json"
    const val COMMONS = "https://commons.wikimedia.org/w/api.php"
    const val WIKIDATA = "https://www.wikidata.org/w/api.php"
    const val THUMB_WIDTH = 640

    /** A saved spot is placed by hand, so a few tens of metres around it are searched; the nearest element wins. */
    const val RADIUS_M = 80

    /** The request for the tags of the viewpoint (or attraction) at [at], position rounded to about a metre. */
    fun url(at: LatLon, server: String = OVERPASS): String {
        val p = "${coord(at.lat)},${coord(at.lon)}"
        val query = "[out:json][timeout:10];" +
            "nwr(around:$RADIUS_M,$p)[tourism~\"^(viewpoint|attraction|picnic_site)\$\"];out tags center 12;"
        return "$server?data=${encode(query)}"
    }

    /**
     * Last resort when every Overpass server is busy: the main OSM API's map call for a small box
     * of about [RADIUS_M] around [at]. Its answer is read by [parseMap]; an error or a box that is
     * too big or heavy is a failure like any other.
     */
    fun mapUrl(at: LatLon): String {
        val dLat = RADIUS_M / METRES_PER_DEGREE
        val dLon = dLat / cos(at.lat * PI / 180.0).coerceAtLeast(0.01)
        return "$OSM_MAP?bbox=${coord(at.lon - dLon)},${coord(at.lat - dLat)},${coord(at.lon + dLon)},${coord(at.lat + dLat)}"
    }

    /**
     * The tourism element of an OSM API map answer nearest to [at] within [RADIUS_M], as [parse]
     * would give it; a way sits at the centre of its nodes present in the answer. Null when there
     * is none or the answer is malformed.
     */
    fun parseMap(body: String, at: LatLon): PlaceInfo? = runCatching {
        val elements = (Json.parseToJsonElement(body).jsonObject["elements"] as? JsonArray ?: return null)
            .mapNotNull { it as? JsonObject }
        fun num(e: JsonObject, k: String) = e[k]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        val nodes = HashMap<String, LatLon>()
        for (e in elements) {
            if (e["type"]?.jsonPrimitive?.contentOrNull != "node") continue
            val id = e["id"]?.jsonPrimitive?.contentOrNull ?: continue
            val lat = num(e, "lat") ?: continue
            val lon = num(e, "lon") ?: continue
            nodes[id] = LatLon(lat, lon)
        }
        val found = elements.mapNotNull { e ->
            val tags = (e["tags"] as? JsonObject)?.mapValues { it.value.jsonPrimitive.contentOrNull.orEmpty() } ?: return@mapNotNull null
            if (tags["tourism"] !in TOURISM) return@mapNotNull null
            val pos = when (e["type"]?.jsonPrimitive?.contentOrNull) {
                "node" -> num(e, "lat")?.let { la -> num(e, "lon")?.let { lo -> LatLon(la, lo) } }
                "way" -> {
                    val pts = (e["nodes"] as? JsonArray)?.mapNotNull { nodes[it.jsonPrimitive.contentOrNull] }.orEmpty()
                    if (pts.isEmpty()) null else LatLon(pts.map { it.lat }.average(), pts.map { it.lon }.average())
                }
                else -> null
            } ?: return@mapNotNull null
            val d = distanceKm(at, pos) * 1000.0
            if (d > RADIUS_M) null else Triple(tags, d, tags.size)
        }
        val best = found.minWithOrNull(compareBy<Triple<Map<String, String>, Double, Int>>({ it.second }, { -it.third })) ?: return null
        fromTags(best.first)
    }.getOrNull()

    /** True when [body] is an Overpass JSON answer (even with no element), false for an error page. */
    fun isAnswer(body: String): Boolean = runCatching {
        Json.parseToJsonElement(body).jsonObject["elements"] is JsonArray
    }.getOrDefault(false)

    private val TOURISM = setOf("viewpoint", "attraction", "picnic_site")
    private const val METRES_PER_DEGREE = 111_320.0

    /**
     * The element of the answer nearest to [at] (the richest when no position is given or known),
     * or null when there is none or the answer is malformed.
     */
    fun parse(body: String, at: LatLon? = null): PlaceInfo? = runCatching {
        val elements = Json.parseToJsonElement(body).jsonObject["elements"] as? JsonArray ?: return null
        val found = elements.mapNotNull { it as? JsonObject }.mapNotNull { e ->
            val tags = (e["tags"] as? JsonObject)?.mapValues { it.value.jsonPrimitive.contentOrNull.orEmpty() } ?: return@mapNotNull null
            tags to distanceM(at, e)
        }
        val best = found.minWithOrNull(compareBy<Pair<Map<String, String>, Double>>({ it.second }, { -it.first.size })) ?: return null
        fromTags(best.first)
    }.getOrNull()

    /** Metres from [at] to a node or to the centre of a way or relation; huge when either is unknown. */
    private fun distanceM(at: LatLon?, e: JsonObject): Double {
        if (at == null) return 0.0
        val pos = (e["center"] as? JsonObject) ?: e
        val lat = pos["lat"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        val lon = pos["lon"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        return if (lat == null || lon == null) Double.MAX_VALUE else distanceKm(at, LatLon(lat, lon)) * 1000.0
    }

    fun fromTags(tags: Map<String, String>): PlaceInfo {
        fun tag(vararg keys: String) = keys.firstNotNullOfOrNull { k -> tags[k]?.trim()?.takeIf { it.isNotEmpty() } }
        val commons = commonsFileOf(tag("wikimedia_commons"), tag("image"))
        return PlaceInfo(
            name = tag("name"),
            kind = tag("tourism"),
            description = tag("description"),
            elevationM = tag("ele")?.let(::leadingNumber),
            direction = tag("direction", "camera:direction"),
            openingHours = tag("opening_hours"),
            website = tag("website", "contact:website")?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            wikipediaUrl = tag("wikipedia")?.let(::wikipediaUrl),
            commonsFile = commons,
            wikidata = tag("wikidata")?.takeIf { WIKIDATA_ID.matches(it) },
        )
    }

    /**
     * The Commons file a photo comes from: `wikimedia_commons=File:X.jpg`, or an `image` that is a
     * Commons link (a file page or Special:FilePath). A category or any other site gives none: the
     * author and licence cannot be known there.
     */
    fun commonsFileOf(commonsTag: String?, imageTag: String?): String? {
        commonsTag?.trim()?.let { t ->
            if (t.startsWith("File:", ignoreCase = true)) return t.substring(5).trim().takeIf { it.isNotEmpty() }
        }
        val img = imageTag?.trim() ?: return null
        val marker = listOf("commons.wikimedia.org/wiki/File:", "commons.wikimedia.org/wiki/Special:FilePath/")
            .firstOrNull { img.contains(it, ignoreCase = true) } ?: return null
        val at = img.indexOf(marker, ignoreCase = true) + marker.length
        return decode(img.substring(at).substringBefore('?').substringBefore('#')).replace('_', ' ').takeIf { it.isNotBlank() }
    }

    /** `it:Passo dello Stelvio` as https://it.wikipedia.org/wiki/Passo_dello_Stelvio; null without a language. */
    fun wikipediaUrl(tag: String): String? {
        val lang = tag.substringBefore(':', "")
        val title = tag.substringAfter(':', "").trim()
        if (title.isEmpty() || !LANG.matches(lang)) return null
        return "https://$lang.wikipedia.org/wiki/" + encode(title.replace(' ', '_'))
    }

    /** The Wikidata image property (P18) of [id], to look the file up. */
    fun wikidataUrl(id: String): String =
        "$WIKIDATA?action=wbgetclaims&format=json&entity=${encode(id)}&property=P18"

    /** The file name of the first P18 claim, without "File:". */
    fun parseWikidata(body: String): String? = runCatching {
        val claims = Json.parseToJsonElement(body).jsonObject["claims"]?.jsonObject?.get("P18")?.jsonArray ?: return null
        claims.firstNotNullOfOrNull { c ->
            c.jsonObject["mainsnak"]?.jsonObject?.get("datavalue")?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull
        }?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** Asks Commons for the thumbnail, the file page, the author and the licence of [file]. */
    fun commonsUrl(file: String): String =
        "$COMMONS?action=query&format=json&prop=imageinfo&iiprop=${encode("url|extmetadata")}" +
            "&iiurlwidth=$THUMB_WIDTH&titles=${encode("File:$file")}"

    fun parseCommons(body: String): PlacePhoto? = runCatching {
        val pages = Json.parseToJsonElement(body).jsonObject["query"]?.jsonObject?.get("pages")?.jsonObject ?: return null
        val info = pages.values.firstNotNullOfOrNull { (it as? JsonObject)?.get("imageinfo")?.jsonArray?.firstOrNull() as? JsonObject }
            ?: return null
        fun meta(key: String): String? =
            info["extmetadata"]?.jsonObject?.get(key)?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull
        val thumb = (info["thumburl"] ?: info["url"])?.jsonPrimitive?.contentOrNull ?: return null
        val page = info["descriptionurl"]?.jsonPrimitive?.contentOrNull ?: return null
        PlacePhoto(
            thumbUrl = thumb,
            pageUrl = page,
            author = meta("Artist")?.let(::plainText)?.takeIf { it.isNotEmpty() },
            license = meta("LicenseShortName")?.let(::plainText)?.takeIf { it.isNotEmpty() },
        )
    }.getOrNull()

    /** The author field of Commons is HTML: tags removed, the usual entities decoded, spaces folded. */
    fun plainText(html: String): String {
        val sb = StringBuilder()
        var inTag = false
        for (ch in html) {
            when {
                ch == '<' -> inTag = true
                ch == '>' && inTag -> { inTag = false; sb.append(' ') }
                !inTag -> sb.append(ch)
            }
        }
        return sb.toString()
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#039;", "'").replace("&nbsp;", " ")
            .split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** "1234", "1234 m", "1,234.5 m" -> the number; null when the tag does not start with one. */
    internal fun leadingNumber(s: String): Double? {
        val m = NUMBER.find(s.trim()) ?: return null
        return m.value.replace(",", "").toDoubleOrNull()
    }

    private val NUMBER = Regex("^-?[0-9][0-9,]*(\\.[0-9]+)?")
    private val WIKIDATA_ID = Regex("^Q[0-9]+$")
    private val LANG = Regex("^[a-z]{2,3}(-[a-z]+)?$")

    /** "45.12345": five decimals, without float noise or locale. */
    internal fun coord(x: Double): String {
        val k = (x * 100_000).roundToLong()
        val sign = if (k < 0) "-" else ""
        val a = abs(k)
        return sign + (a / 100_000) + "." + (a % 100_000).toString().padStart(5, '0')
    }

    internal fun encode(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xff
            val ch = c.toChar()
            if (c < 0x80 && ch.isLetterOrDigit() || ch in "-._~") append(ch)
            else append('%').append(HEX[c shr 4]).append(HEX[c and 0xf])
        }
    }

    internal fun decode(s: String): String {
        val out = ArrayList<Byte>()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '%' && i + 2 < s.length && s.substring(i + 1, i + 3).all { it in HEX_DIGITS }) {
                out.add(s.substring(i + 1, i + 3).toInt(16).toByte())
                i += 3
            } else {
                out.addAll(ch.toString().encodeToByteArray().toList())
                i++
            }
        }
        return out.toByteArray().decodeToString()
    }

    private const val HEX = "0123456789ABCDEF"
    private const val HEX_DIGITS = "0123456789abcdefABCDEF"
}

/** The platform's network for [PlaceLookup]: plain GETs to the few hosts it builds URLs for. */
class PlaceFetch(
    val text: suspend (String) -> String,
    val bytes: suspend (String) -> ByteArray,
)

/** What the sheet shows, step by step as the answers come in. */
class PlaceDetails(val info: PlaceInfo?, val photo: PlacePhoto?, val image: ByteArray?)

/** Kept for the session: a pin opened twice does not ask again, and works offline the second time. */
object PlaceCache {
    private const val MAX = 24
    private val infos = LinkedHashMap<String, PlaceInfo?>()
    private val photos = LinkedHashMap<String, PlacePhoto?>()
    private val images = LinkedHashMap<String, ByteArray>()

    private fun <V> LinkedHashMap<String, V>.keep(key: String, value: V) {
        remove(key)
        put(key, value)
        while (size > MAX) remove(keys.first())
    }

    /** What one lookup ended with: tags found, nothing mapped there, or no source answered. */
    sealed interface Outcome {
        data class Found(val info: PlaceInfo) : Outcome
        /** A source answered and there is no viewpoint element around the pin. */
        data object NothingThere : Outcome
        /** Every source failed or timed out: offline or busy. Not remembered. */
        data object Unreachable : Outcome
    }

    suspend fun info(at: LatLon, fetch: PlaceFetch): PlaceInfo? = (load(at, fetch) as? Outcome.Found)?.info

    /**
     * Asks every Overpass server and the OSM API at the same time (the first answer wins), each
     * with its own short [attemptMs] limit, and tries again once after [pauseMs] when all failed.
     * The worst case is about 2 x [attemptMs] + [pauseMs], not minutes as with one server after another.
     */
    suspend fun load(at: LatLon, fetch: PlaceFetch, attemptMs: Long = 7_000L, rounds: Int = 2, pauseMs: Long = 1_000L): Outcome {
        val key = PlaceLookup.coord(at.lat) + "," + PlaceLookup.coord(at.lon)
        if (infos.containsKey(key)) return infos[key]?.let { Outcome.Found(it) } ?: Outcome.NothingThere
        val sources: List<suspend () -> PlaceInfo?> =
            PlaceLookup.OVERPASS_SERVERS.map { server -> { PlaceLookup.parse(fetch.text(PlaceLookup.url(at, server)), at)!!.takeIf { true } } } +
                listOf<suspend () -> PlaceInfo?> { PlaceLookup.parseMap(fetch.text(PlaceLookup.mapUrl(at)), at) }
        for (round in 0 until rounds) {
            val got = race(at, fetch, attemptMs)
            if (got != null) {
                infos.keep(key, got.value)
                return got.value?.let { Outcome.Found(it) } ?: Outcome.NothingThere
            }
            if (round < rounds - 1) kotlinx.coroutines.delay(pauseMs)
        }
        return Outcome.Unreachable
    }

    private class Answer(val value: PlaceInfo?)

    private suspend fun race(at: LatLon, fetch: PlaceFetch, attemptMs: Long): Answer? = kotlinx.coroutines.coroutineScope {
        val results = kotlinx.coroutines.channels.Channel<Answer?>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val urls = PlaceLookup.OVERPASS_SERVERS.map { it to false } + (PlaceLookup.OSM_MAP to true)
        for ((server, isMap) in urls) {
            launch {
                val r: Answer? = try {
                    kotlinx.coroutines.withTimeoutOrNull(attemptMs) {
                        if (isMap) {
                            val body = fetch.text(PlaceLookup.mapUrl(at))
                            Answer(PlaceLookup.parseMap(body, at))
                        } else {
                            val body = fetch.text(PlaceLookup.url(at, server))
                            // A body that is not an Overpass answer (an "at capacity" page) is a failure, not "nothing here".
                            if (PlaceLookup.isAnswer(body)) Answer(PlaceLookup.parse(body, at)) else null
                        }
                    }
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    println("PlaceLookup: ${server.substringAfter("//").substringBefore('/')} failed: $e")
                    null
                }
                results.send(r)
            }
        }
        var winner: Answer? = null
        for (i in urls.indices) {
            val r = results.receive()
            if (r != null) { winner = r; break }
        }
        this.coroutineContext.cancelChildren()
        winner
    }

    /** The Commons file of the place: the tagged one, or the Wikidata image. Null when there is none or offline. */
    suspend fun photo(info: PlaceInfo, fetch: PlaceFetch): PlacePhoto? {
        val key = info.commonsFile ?: info.wikidata ?: return null
        if (photos.containsKey(key)) return photos[key]
        val got = try {
            val file = info.commonsFile
                ?: info.wikidata?.let { PlaceLookup.parseWikidata(fetch.text(PlaceLookup.wikidataUrl(it))) }
            file?.let { PlaceLookup.parseCommons(fetch.text(PlaceLookup.commonsUrl(it))) }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        photos.keep(key, got)
        return got
    }

    suspend fun image(photo: PlacePhoto, fetch: PlaceFetch): ByteArray? {
        images[photo.thumbUrl]?.let { return it }
        return try {
            fetch.bytes(photo.thumbUrl).also { images.keep(photo.thumbUrl, it) }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
