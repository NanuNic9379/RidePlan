package io.github.nanunic9379.rideplan.ride

/** Reasons why a ride cannot be imported. The UI picks the translated text (#33). */
enum class ImportError {
    UNKNOWN_FORMAT, RAW_RECORDING, GPX_EMPTY, KML_EMPTY, NOT_GOOGLE_MAPS, NO_STOPS, SINGLE_PLACE,
    STOP_WITHOUT_COORDS, LINK_NAMES_WITHOUT_COORDS, INVALID_COORDS,
    FILE_TOO_BIG, FILE_UNREADABLE, ZIP_WITHOUT_RIDE, LINK_NO_ROUTE, LINK_TOO_MANY_REDIRECTS, NETWORK,
    LINK_BROKEN,
    /** A place from another app (#699) while its switch is off, or an address with no internet or no search. */
    EXTERNAL_LINKS_OFF, DESTINATION_NEEDS_NETWORK, DESTINATION_NOT_FOUND, DESTINATION_NO_POSITION, DESTINATION_BUSY,
}

/** Import error. [detail]: optional technical detail (e.g. HTTP code), not translated. */
class ImportException(val error: ImportError, val detail: String? = null) : Exception("$error${detail?.let { ": $it" } ?: ""}")

/**
 * [text] held several rides (#850), a `.rideplan` file or a bundle link: not an error, but not one ride either.
 * Thrown by [RideImport.parse] so every way in (file, picker, paste, link) reaches the list of received rides.
 */
class BundleInput(val received: RideBundle.Received) : Exception("several rides")

/**
 * Reading a ride from GPX, KML or a Google Maps link (#27, #5).
 * Everything happens on the phone. The only thing that goes over the network is opening a
 * Google short link (maps.app.goo.gl), and the platform does that.
 */
object RideImport {
    private val urlPattern = Regex("""https?://\S+""")
    private val shortLinkHosts = listOf("maps.app.goo.gl", "goo.gl/maps")

    /** The first link in the shared text (Google Maps sends "place name + link"). */
    fun findUrl(text: String): String? = urlPattern.find(text)?.value?.trimEnd('.', ',', ')')

    /** Short link to open over the network to find the full link. */
    fun isShortLink(url: String): Boolean = shortLinkHosts.any { url.contains("://$it") }

    /** Detects the format by itself. [text] is the content of a file or a full link. */
    fun parse(text: String): Ride = try {
        parseUnchecked(text)
    } catch (e: ImportException) {
        throw e
    } catch (e: BundleInput) {
        throw e
    } catch (e: Exception) {
        // A parser bug on odd input must show the "unreadable" message, not crash the app.
        throw ImportException(ImportError.UNKNOWN_FORMAT, e::class.simpleName)
    }

    private fun parseUnchecked(text: String): Ride {
        val trimmed = text.trim().removePrefix("﻿")
        val url = findUrl(trimmed)
        return when {
            RideBundle.isFile(trimmed) -> throw BundleInput(RideBundle.decodeFile(trimmed))
            trimmed.contains("<gpx", ignoreCase = true) -> Gpx.parse(trimmed)
            trimmed.contains("<kml", ignoreCase = true) -> Kml.parse(trimmed)
            RideBundle.isLink(trimmed) -> throw BundleInput(RideBundle.decodeLink(trimmed) ?: throw ImportException(ImportError.LINK_BROKEN))
            RideLink.isLink(trimmed) -> RideLink.decode(trimmed).ride
            url != null -> GoogleMapsLink.parse(url)
            else -> throw ImportException(ImportError.UNKNOWN_FORMAT)
        }
    }
}

/** Minimal XML reader for GPX and KML: no libraries, only the parts needed. */
internal object Xml {
    private val cdata = Regex("""<!\[CDATA\[(.*?)]]>""", RegexOption.DOT_MATCHES_ALL)
    private val comment = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)

    fun stripComments(xml: String) = comment.replace(xml, "")

    /** `<tag ...>...</tag>` or `<tag .../>` blocks, with an optional namespace prefix. */
    fun elements(xml: String, tag: String): List<Element> =
        Regex("""<(?:\w+:)?$tag\b([^>]*?)(?:/>|>(.*?)</(?:\w+:)?$tag\s*>)""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(xml).map { Element(it.groupValues[1], it.groupValues[2]) }.toList()

    fun text(xml: String, tag: String): String? =
        elements(xml, tag).firstOrNull()?.body?.let(::decode)?.trim()?.ifEmpty { null }

    private val entity = Regex("""&(?:(lt|gt|quot|apos|amp)|#(\d{1,7})|#[xX]([0-9a-fA-F]{1,6}));""")

    fun decode(s: String): String =
        entity.replace(cdata.replace(s) { it.groupValues[1] }) { m ->
            val (named, decimal, hex) = m.destructured
            when (named) {
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                "amp" -> "&"
                // Many programs write accented letters as numbers: "Caff&#232;".
                else -> character(if (decimal.isNotEmpty()) decimal.toInt() else hex.toInt(16)) ?: m.value
            }
        }

    /** The character of a Unicode [code]; a line break or another control is a space, null when there is no such character. */
    private fun character(code: Int): String? = when (code) {
        in 1..0x1F -> " "
        in 0x20..0xD7FF, in 0xE000..0xFFFF -> code.toChar().toString()
        in 0x10000..0x10FFFF -> (code - 0x10000).let { charArrayOf((0xD800 + (it shr 10)).toChar(), (0xDC00 + (it and 0x3FF)).toChar()).concatToString() }
        else -> null
    }

    data class Element(val attributes: String, val body: String) {
        fun attr(name: String): String? =
            Regex("""\b$name\s*=\s*["']([^"']*)["']""").find(attributes)?.groupValues?.get(1)
    }
}

internal object Gpx {
    const val MAX_STORED_TRACK_POINTS = 20_000
    private const val IMPORT_SIMPLIFY_METRES = 5.0

    fun parse(raw: String): Ride {
        val parsed = GpxScanner(raw).read()
        val trackPoints = parsed.track
        val routePoints = parsed.routePoints
        val waypoints = parsed.waypoints

        // The road a Garmin route carries between its points (gpxx:rpt, #93).
        val routeRoad = routePoints.flatMap { it.road }.takeIf { it.size >= 2 }
        // A route (rte) without a track: its points are the stops. Shaping points only shape the
        // road: with the road in the file they are dropped, unless RidePlan marked them as stops.
        val sourceStops = waypoints.filter { it.point != null }.ifEmpty {
            if (trackPoints.isEmpty()) routePoints.filter { it.point != null && (!it.shaping || it.kind != null || routeRoad == null) }
            else emptyList()
        }
        val stops = sourceStops.mapNotNull { it.stop() }
        val track = trackPoints.ifEmpty {
            routeRoad ?: if (waypoints.isNotEmpty()) routePoints.mapNotNull { it.point } else emptyList()
        }
        if (track.size < 2 && stops.size < 2) throw ImportException(ImportError.GPX_EMPTY)

        val name = parsed.metadataName ?: parsed.trackName ?: parsed.routeName
        // A planned stop (#10) or a night's stay (#12) is a real stop, even without a name.
        val guessed = Stop.guessKinds(stops, towns = false).mapIndexed { i, s ->
            val overnight = s.overnight && i != 0 && i != stops.lastIndex
            if (s.plan != null || overnight) s.copy(kind = Stop.Kind.STOP, overnight = overnight)
            else s.copy(overnight = false, kind = sourceStops[i].kind(i == 0 || i == stops.lastIndex) ?: s.kind)
        }
        val storedTrack = if (track.size > MAX_STORED_TRACK_POINTS) {
            RideLink.simplify(track, MAX_STORED_TRACK_POINTS, IMPORT_SIMPLIFY_METRES, balancedSplits = true)
        } else track
        return Ride(
            name, storedTrack, guessed, Ride.Source.GPX, dayCap = parsed.dayCap, version = parsed.version(),
            date = parsed.date, avoid = parsed.avoid, creator = parsed.creator, receivedFrom = parsed.sender,
            variants = Variant.sanitize(parsed.variants.mapNotNull { it.variant() }, guessed.size),
        )
    }
}

private data class GpxPoint(
    val tag: String,
    val point: LatLon?,
    var name: String? = null,
    var purpose: String? = null,
    var time: String? = null,
    var pause: String? = null,
    var overnight: Boolean = false,
    var note: String = "",
    /** A Garmin shaping point (`trp:ShapingPoint`, #93). */
    var shaping: Boolean = false,
    /** The pass-by kind RidePlan wrote ("via" or "pass", #93). */
    var kind: String? = null,
    /** The road to the next route point (`gpxx:rpt`, #93). */
    val road: MutableList<LatLon> = mutableListOf(),
) {
    /** The kind written in the file; a foreign shaping point passes exactly there. Never at the ends. */
    fun kind(ends: Boolean): Stop.Kind? = when {
        ends -> null
        kind == "via" -> Stop.Kind.VIA
        kind == "pass" -> Stop.Kind.PASS
        shaping -> Stop.Kind.VIA
        else -> null
    }

    fun stop(): Stop? = point?.let {
        Stop(
            name,
            it,
            overnight = overnight,
            plan = StopPlan(
                purpose = StopPlan.Purpose.of(purpose),
                time = time?.let(StopPlan::parseTime),
                pauseMinutes = pause?.toIntOrNull() ?: 0,
                note = note,
            ).normalized(),
        )
    }
}

private data class GpxVersionData(val attributes: String, val description: String) {
    fun version(): RideVersion? {
        val id = xmlAttribute(attributes, "id")?.takeIf { it.isNotBlank() && it.length <= 64 } ?: return null
        val number = xmlAttribute(attributes, "number")?.toIntOrNull()?.takeIf { it >= 1 } ?: return null
        val note = description.removePrefix("v$number:").trim()
        return RideVersion(id, number, note.take(RideVersion.MAX_NOTE), xmlAttribute(attributes, "updated")?.toLongOrNull() ?: 0)
    }
}

/** A route marked `rideplan:variant` (#88): its attributes and points, until it becomes a [Variant]. */
private class GpxVariantData(val attributes: String, val points: MutableList<GpxPoint> = mutableListOf()) {
    fun variant(): Variant? {
        val from = xmlAttribute(attributes, "from")?.toIntOrNull() ?: return null
        val to = xmlAttribute(attributes, "to")?.toIntOrNull() ?: return null
        return Variant(
            id = xmlAttribute(attributes, "id").orEmpty(),
            label = xmlAttribute(attributes, "label").orEmpty(),
            fromStop = from,
            toStop = to,
            stops = points.mapNotNull { p -> p.point?.let { Stop(p.name, it) } },
        )
    }
}

private data class GpxScanResult(
    val track: List<LatLon>,
    val routePoints: List<GpxPoint>,
    val waypoints: List<GpxPoint>,
    val metadataName: String?,
    val trackName: String?,
    val routeName: String?,
    val dayCap: DayCap?,
    val versionData: GpxVersionData?,
    val date: Int? = null,
    val avoid: List<io.github.nanunic9379.rideplan.route.AvoidedRoad> = emptyList(),
    val variants: List<GpxVariantData> = emptyList(),
    val creator: RiderRef? = null,
    val sender: RiderRef? = null,
) {
    fun version(): RideVersion? = versionData?.version()
}

/** Single-pass GPX scanner. It materializes only a small active XML value and parsed coordinates. */
private class GpxScanner(private val xml: String) {
    private val stack = mutableListOf<String>()
    private val track = mutableListOf<LatLon>()
    private val routePoints = mutableListOf<GpxPoint>()
    private val waypoints = mutableListOf<GpxPoint>()
    private var activePoint: GpxPoint? = null
    private var pointDepth = -1
    private var leafTag: String? = null
    private var leafDepth = -1
    private var leafValue = StringBuilder()
    private var metadataName: String? = null
    private var trackName: String? = null
    private var routeName: String? = null
    private var metadataDescription = ""
    private var versionAttributes: String? = null
    private var dayCap: DayCap? = null
    private var date: Int? = null
    private var creator: RiderRef? = null
    private var sender: RiderRef? = null
    /** The roads to avoid (#79), each already in the link form of [RideLink.avoidCode]. */
    private val avoid = mutableListOf<String>()
    /** The `rte` being read when it is a variant (#88); its points are not stops of the ride. */
    private var variant: GpxVariantData? = null
    private val variants = mutableListOf<GpxVariantData>()
    private var index = 0

    fun read(): GpxScanResult {
        while (index < xml.length) {
            val open = xml.indexOf('<', index)
            if (open < 0) break
            appendLeafText(index, open)
            index = open
            when {
                xml.startsWith("<!--", index) -> skipThrough("-->")
                xml.startsWith("<![CDATA[", index) -> readCdata()
                xml.startsWith("<?", index) -> skipThrough("?>")
                xml.startsWith("<!", index) -> skipTagDeclaration()
                else -> readTag()
            }
        }
        return GpxScanResult(track, routePoints, waypoints, metadataName, trackName, routeName, dayCap,
            versionAttributes?.let { GpxVersionData(it, metadataDescription) }, date,
            RideLink.parseAvoid(avoid.joinToString("\u001f")), variants, creator, sender)
    }

    private fun appendLeafText(from: Int, to: Int) {
        if (leafTag == null || to <= from) return
        appendBounded(leafValue, Xml.decode(xml.substring(from, to)), leafLimit(leafTag!!))
    }

    private fun readCdata() {
        val contentStart = index + 9
        val close = xml.indexOf("]]>", contentStart)
        val end = if (close < 0) xml.length else close
        if (leafTag != null) appendBounded(leafValue, xml.substring(contentStart, end), leafLimit(leafTag!!))
        index = if (close < 0) end else close + 3
    }

    private fun skipThrough(ending: String) {
        val end = xml.indexOf(ending, index + 2)
        index = if (end < 0) xml.length else end + ending.length
    }

    private fun skipTagDeclaration() {
        var cursor = index + 2
        var quote: Char? = null
        while (cursor < xml.length) {
            val char = xml[cursor++]
            if (quote != null) { if (char == quote) quote = null }
            else when (char) {
                '\'', '"' -> quote = char
                '>' -> break
            }
        }
        index = cursor
    }

    private fun readTag() {
        val end = tagEnd(index + 1)
        if (end < 0) { index = xml.length; return }
        val raw = xml.substring(index + 1, end)
        index = end + 1
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.startsWith('/')) {
            closeTag(localName(trimmed.drop(1).takeWhile { !it.isWhitespace() && it != '>' }))
            return
        }
        val selfClosing = trimmed.endsWith('/')
        val content = if (selfClosing) trimmed.dropLast(1).trimEnd() else trimmed
        val nameEnd = content.indexOfFirst { it.isWhitespace() }.let { if (it < 0) content.length else it }
        val name = localName(content.substring(0, nameEnd))
        if (name.isEmpty()) return
        val attrs = if (nameEnd < content.length) content.substring(nameEnd) else ""
        openTag(name, attrs, selfClosing)
    }

    private fun tagEnd(from: Int): Int {
        var quote: Char? = null
        var cursor = from
        while (cursor < xml.length) {
            val char = xml[cursor]
            if (quote != null) { if (char == quote) quote = null }
            else when (char) {
                '\'', '"' -> quote = char
                '>' -> return cursor
            }
            cursor++
        }
        return -1
    }

    private fun openTag(name: String, attrs: String, selfClosing: Boolean) {
        val pointTag = name in POINT_TAGS && activePoint == null
        if (pointTag) {
            activePoint = GpxPoint(name, coordinate(attrs))
            pointDepth = stack.size + 1
        }
        if (activePoint != null && name == "stop") {
            activePoint?.let {
                it.overnight = xmlAttribute(attrs, "overnight") == "1"
                it.time = xmlAttribute(attrs, "time")
                it.pause = xmlAttribute(attrs, "pause")
                it.kind = xmlAttribute(attrs, "kind")
            }
        }
        // Garmin route extensions (#93): shaping points and the road between route points.
        activePoint?.takeIf { it.tag == "rtept" }?.let { p ->
            if (name == "shapingpoint") p.shaping = true
            if (name == "rpt") coordinate(attrs)?.let(p.road::add)
        }
        if (name == "variant" && activePoint == null && stack.lastOrNull() == "extensions" && stack.contains("rte") &&
            variant == null && variants.size < Variant.MAX
        ) {
            variant = GpxVariantData(attrs)
        }
        if (name == "days" && activePoint == null && stack.contains("metadata")) {
            if (dayCap == null) dayCap = xmlAttribute(attrs, "cap")?.let(RideLink::parseDayCap)
        }
        if (name == "version" && activePoint == null && stack.contains("metadata")) versionAttributes = attrs
        // The ride day and the roads to avoid (#79).
        if (name == "ride" && activePoint == null && stack.contains("metadata")) {
            if (date == null) date = xmlAttribute(attrs, "date")?.let(RideDate::parse)
        }
        // Who made the ride and who sent it (#847): a nickname and a key at most.
        if (name == "origin" && activePoint == null && stack.contains("metadata")) {
            creator = RiderRef.of(xmlAttribute(attrs, "creator"), xmlAttribute(attrs, "creatorKey"))
            sender = RiderRef.of(xmlAttribute(attrs, "sender"), xmlAttribute(attrs, "senderKey"))
        }
        if (name == "avoid" && activePoint == null && stack.contains("metadata") && avoid.size < RideLink.MAX_AVOID) {
            val clean = { s: String? -> s.orEmpty().replace('\u001f', ' ').replace('\u001e', ' ') }
            avoid += listOf(clean(xmlAttribute(attrs, "id")), clean(xmlAttribute(attrs, "name")), clean(xmlAttribute(attrs, "area")))
                .joinToString("\u001e")
        }
        if (name in LEAF_TAGS && leafTag == null && !selfClosing) {
            leafTag = name
            leafDepth = stack.size + 1
            leafValue = StringBuilder()
        } else if (name in LEAF_TAGS && leafTag == null && selfClosing) {
            finishLeaf(name, "")
        }
        if (!selfClosing) stack += name
        else if (pointTag) finishPoint()
    }

    private fun closeTag(name: String) {
        if (stack.isEmpty()) return
        val found = stack.indexOfLast { it == name }
        if (found < 0) return
        if (leafTag == name && leafDepth == found + 1) {
            finishLeaf(name, leafValue.toString())
            leafTag = null
            leafDepth = -1
            leafValue = StringBuilder()
        }
        if (activePoint != null && name == activePoint?.tag && pointDepth == found + 1) finishPoint()
        if (name == "rte") variant?.let { variants += it; variant = null }
        while (stack.size > found) stack.removeAt(stack.lastIndex)
    }

    private fun finishLeaf(tag: String, value: String) {
        val text = value.trim()
        val point = activePoint
        if (point != null) {
            when (tag) {
                "name" -> point.name = text.take(256).ifEmpty { null }
                "type" -> point.purpose = text.take(64)
                "cmt" -> point.note = text.take(StopPlan.MAX_NOTE)
            }
        } else {
            when (tag) {
                "name" -> when {
                    stack.contains("metadata") && metadataName == null -> metadataName = text.take(256).ifEmpty { null }
                    stack.contains("trk") && trackName == null -> trackName = text.take(256).ifEmpty { null }
                    stack.contains("rte") && variant == null && routeName == null -> routeName = text.take(256).ifEmpty { null }
                }
                "desc" -> if (stack.contains("metadata")) metadataDescription = text.take(512)
            }
        }
    }

    private fun finishPoint() {
        val point = activePoint ?: return
        when (point.tag) {
            "trkpt" -> point.point?.let(track::add)
            "rtept" -> variant?.points?.add(point) ?: routePoints.add(point)
            "wpt" -> if (point.point != null) waypoints += point
        }
        activePoint = null
        pointDepth = -1
    }

    private fun coordinate(attrs: String): LatLon? {
        val lat = xmlAttribute(attrs, "lat")?.toDoubleOrNull() ?: return null
        val lon = xmlAttribute(attrs, "lon")?.toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return LatLon(lat, lon)
    }

    private fun localName(name: String): String = name.substringAfterLast(':').lowercase()

    private fun leafLimit(tag: String): Int = when (tag) {
        "name" -> 256
        "type" -> 64
        "desc" -> 512
        else -> StopPlan.MAX_NOTE
    }

    private fun appendBounded(target: StringBuilder, value: String, max: Int) {
        if (target.length < max) target.append(value, 0, minOf(value.length, max - target.length))
    }

    private companion object {
        val POINT_TAGS = setOf("trkpt", "rtept", "wpt")
        val LEAF_TAGS = setOf("name", "type", "cmt", "desc")
    }
}

private fun xmlAttribute(attributes: String, wanted: String): String? {
    var index = 0
    while (index < attributes.length) {
        while (index < attributes.length && attributes[index].isWhitespace()) index++
        val nameStart = index
        while (index < attributes.length && !attributes[index].isWhitespace() && attributes[index] != '=' && attributes[index] != '/') index++
        if (nameStart == index) { index++; continue }
        val name = attributes.substring(nameStart, index)
        while (index < attributes.length && attributes[index].isWhitespace()) index++
        if (index >= attributes.length || attributes[index] != '=') continue
        index++
        while (index < attributes.length && attributes[index].isWhitespace()) index++
        if (index >= attributes.length) return null
        val quote = attributes[index]
        if (quote == '\'' || quote == '"') {
            val valueStart = ++index
            while (index < attributes.length && attributes[index] != quote) index++
            val value = attributes.substring(valueStart, index)
            if (index < attributes.length) index++
            if (name.equals(wanted, ignoreCase = true)) return if (wanted == "lat" || wanted == "lon") value else Xml.decode(value)
        } else {
            val valueStart = index
            while (index < attributes.length && !attributes[index].isWhitespace() && attributes[index] != '/') index++
            val value = attributes.substring(valueStart, index)
            if (name.equals(wanted, ignoreCase = true)) return if (wanted == "lat" || wanted == "lon") value else Xml.decode(value)
        }
    }
    return null
}

internal object Kml {
    fun parse(raw: String): Ride {
        val xml = Xml.stripComments(raw)
        val track = mutableListOf<LatLon>()
        val stops = mutableListOf<Stop>()
        for (placemark in Xml.elements(xml, "Placemark")) {
            val name = Xml.text(placemark.body, "name")
            for (line in Xml.elements(placemark.body, "LineString")) {
                Xml.elements(line.body, "coordinates").forEach { track += coordinates(it.body) }
            }
            // Recorded track (gx:Track): "lon lat alt" per line.
            Xml.elements(placemark.body, "coord").forEach { c ->
                val parts = c.body.trim().split(Regex("\\s+"))
                coord(parts.getOrNull(0), parts.getOrNull(1))?.let { track += it }
            }
            for (pt in Xml.elements(placemark.body, "Point")) {
                Xml.elements(pt.body, "coordinates").firstOrNull()?.let { coordinates(it.body).firstOrNull() }
                    ?.let { stops += Stop(name, it) }
            }
        }
        if (track.size < 2 && stops.size < 2) throw ImportException(ImportError.KML_EMPTY)
        val name = Xml.elements(xml, "Document").firstOrNull()?.body?.let { body ->
            Regex("""^\s*<name>(.*?)</name>""", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1)?.let(Xml::decode)?.trim()
        }
        return Ride(name?.ifEmpty { null }, track, Stop.guessKinds(stops, towns = false), Ride.Source.KML)
    }

    /** "lon,lat[,alt] lon,lat[,alt] ..." */
    private fun coordinates(s: String): List<LatLon> =
        s.trim().split(Regex("\\s+")).mapNotNull { tuple ->
            val p = tuple.split(',')
            coord(p.getOrNull(0), p.getOrNull(1))
        }

    private fun coord(lon: String?, lat: String?): LatLon? {
        val la = lat?.toDoubleOrNull() ?: return null
        val lo = lon?.toDoubleOrNull() ?: return null
        return runCatching { LatLon(la, lo) }.getOrNull()
    }
}

/**
 * Google Maps links that are already full (after opening the short one).
 * Formats: /maps/dir/A/B/C/data=...!3d<lat>!4d<lon>..., /maps/place/Name/@lat,lon,
 * ?api=1&origin=..&destination=..&waypoints=a|b.
 * Google gives only the stops, not the road: the road is recalculated (#3).
 */
internal object GoogleMapsLink {
    private val coordPair = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*$""")
    private val dataCoords = Regex("""!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)""")
    private val atCoords = Regex("""/@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")

    fun parse(url: String): Ride {
        if (!url.contains("google.") || !url.contains("/maps")) {
            throw ImportException(ImportError.NOT_GOOGLE_MAPS)
        }
        val path = url.substringBefore('?')
        val query = url.substringAfter('?', "")
        val stops = when {
            query.contains("api=1") -> apiLink(query)
            "/maps/dir/" in path -> directions(path)
            "/maps/place/" in path -> listOfNotNull(place(path))
            else -> emptyList()
        }
        if (stops.isEmpty()) throw ImportException(ImportError.NO_STOPS)
        if (stops.size == 1) throw ImportException(ImportError.SINGLE_PLACE)
        return Ride(null, emptyList(), Stop.guessKinds(stops, towns = true), Ride.Source.GOOGLE_LINK)
    }

    private fun directions(path: String): List<Stop> {
        val afterDir = path.substringAfter("/maps/dir/")
        val segments = afterDir.split('/')
            .takeWhile { !it.startsWith("data=") && !it.startsWith("@") && !it.startsWith("am=") }
            .map(::urlDecode).filter { it.isNotBlank() }
        val coords = ArrayDeque(dataCoords.findAll(path).map { latLon(it.groupValues[1], it.groupValues[2]) }.toList())
        return segments.mapNotNull { seg ->
            val literal = coordPair.matchEntire(seg)
            when {
                literal != null -> latLon(literal.groupValues[1], literal.groupValues[2])?.let { Stop(null, it) }
                else -> coords.removeFirstOrNull()?.let { Stop(seg, it) }
            }
        }.takeIf { it.size == segments.size } ?: throw ImportException(ImportError.STOP_WITHOUT_COORDS)
    }

    private fun apiLink(query: String): List<Stop> {
        val params = query.split('&').associate { it.substringBefore('=') to urlDecode(it.substringAfter('=', "")) }
        val names = listOfNotNull(params["origin"]) + (params["waypoints"]?.split('|') ?: emptyList()) + listOfNotNull(params["destination"])
        return names.map { n ->
            val m = coordPair.matchEntire(n) ?: throw ImportException(ImportError.LINK_NAMES_WITHOUT_COORDS)
            Stop(null, latLon(m.groupValues[1], m.groupValues[2]) ?: throw ImportException(ImportError.INVALID_COORDS))
        }
    }

    private fun place(path: String): Stop? {
        val name = urlDecode(path.substringAfter("/maps/place/").substringBefore('/'))
        val p = dataCoords.find(path)?.let { latLon(it.groupValues[1], it.groupValues[2]) }
            ?: atCoords.find(path)?.let { latLon(it.groupValues[1], it.groupValues[2]) }
        return p?.let { Stop(name.ifBlank { null }, it) }
    }

    private fun latLon(lat: String, lon: String): LatLon? =
        runCatching { LatLon(lat.toDouble(), lon.toDouble()) }.getOrNull()

    /** Decodes %XX (UTF-8) and '+'. */
    fun urlDecode(s: String): String {
        val bytes = ArrayList<Byte>(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '+' -> { bytes += ' '.code.toByte(); i++ }
                c == '%' && i + 2 < s.length -> {
                    val b = s.substring(i + 1, i + 3).toIntOrNull(16)
                    if (b != null) { bytes += b.toByte(); i += 3 } else { bytes += c.code.toByte(); i++ }
                }
                else -> { c.toString().encodeToByteArray().forEach { bytes += it }; i++ }
            }
        }
        return bytes.toByteArray().decodeToString()
    }
}
