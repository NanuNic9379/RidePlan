package io.github.nanunic9379.rideplan.ride

/**
 * A single place another app asks RidePlan to go to (#699): a `geo:` link from Contacts or
 * WhatsApp, a `google.navigation:` link, a Google Maps link to one place, shared text with
 * coordinates. Several stops are a ride, not a destination: they stay with [RideImport].
 */
sealed interface ExternalDestination {
    /** The other app asked for directions (`google.navigation:`), not only for the place to be shown. */
    val navigate: Boolean

    /** A place with known coordinates; works without any network. */
    data class Place(val point: LatLon, val label: String?, override val navigate: Boolean = false) : ExternalDestination

    /** An address or a name: it needs the phone's online place search to get coordinates. */
    data class Address(val query: String, override val navigate: Boolean = false) : ExternalDestination

    /** A Google short link: opened once over the network to find the full link, then parsed again. */
    data class ShortLink(val url: String) : ExternalDestination {
        override val navigate: Boolean get() = false
    }
}

/**
 * Reads the places other apps pass to RidePlan (#699). Pure text work: nothing here touches the
 * network; the caller opens a [ExternalDestination.ShortLink] or searches an
 * [ExternalDestination.Address] when it is online.
 */
object ExternalDestinations {
    private const val MAX_LABEL = 120

    private const val NUMBER = """-?\d+(?:\.\d+)?"""
    private val coordsWithLabel = Regex("""^\s*($NUMBER)\s*,\s*($NUMBER)\s*(?:\((.*)\))?\s*$""", RegexOption.DOT_MATCHES_ALL)
    private val plainCoords = Regex("""^\s*(-?\d{1,2}\.\d+)\s*[,;]?\s+(-?\d{1,3}\.\d+)\s*$|^\s*(-?\d{1,2}\.\d+)\s*[,;]\s*(-?\d{1,3}\.\d+)\s*$""")
    private val dataCoords = Regex("""!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)""")
    private val atCoords = Regex("""/@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")
    private val geoInText = Regex("""\bgeo:\S+""", RegexOption.IGNORE_CASE)
    private val osmFragment = Regex("""map=\d+/(-?\d+(?:\.\d+)?)/(-?\d+(?:\.\d+)?)""")

    /** The destination in [text] (a link or shared text), or null when it holds none or holds a whole ride. */
    fun parse(text: String): ExternalDestination? {
        val trimmed = text.trim().removePrefix("﻿").trim()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("geo:", ignoreCase = true) -> geo(trimmed.substring(4).lineSequence().first())
            trimmed.startsWith("google.navigation:", ignoreCase = true) ->
                navigation(trimmed.substring("google.navigation:".length).lineSequence().first())
            else -> {
                val url = RideImport.findUrl(trimmed)
                when {
                    url != null && RideImport.isShortLink(url) -> ExternalDestination.ShortLink(url)
                    url != null -> web(url)
                    else -> geoInText.find(trimmed)?.let { geo(it.value.substring(4)) }
                        ?: plainCoordinates(trimmed)
                        ?: OpenLocationCode.decode(trimmed)?.let { ExternalDestination.Place(it, null) }
                }
            }
        }
    }

    // geo:lat,lng  geo:lat,lng?q=...  geo:0,0?q=lat,lng(label)  geo:0,0?q=address
    private fun geo(rest: String): ExternalDestination? {
        val path = rest.substringBefore('?').substringBefore(';')
        val params = queryParams(rest.substringAfter('?', ""))
        val parts = path.split(',')
        val center = coordinate(parts.getOrNull(0), parts.getOrNull(1))?.takeUnless { it.lat == 0.0 && it.lon == 0.0 }
        val q = params["q"]?.trim()?.takeIf { it.isNotEmpty() }
        if (q == null) return center?.let { ExternalDestination.Place(it, null) }
        return fromQuery(q, navigate = false, center = center)
    }

    // google.navigation:q=lat,lng&mode=d  google.navigation:q=Via+Roma+1,+Milano&mode=l
    private fun navigation(rest: String): ExternalDestination? {
        val params = queryParams(rest.trimStart('/').removePrefix("?"))
        val q = params["q"]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val center = params["ll"]?.let { ll -> coordinate(ll.substringBefore(','), ll.substringAfter(',', "")) }
        return fromQuery(q, navigate = true, center = center)
    }

    /** `lat,lng`, `lat,lng(label)`, a plus code or free text, with an optional [center] given next to the query. */
    private fun fromQuery(query: String, navigate: Boolean, center: LatLon? = null): ExternalDestination? {
        val withoutPrefix = query.removePrefix("loc:").trim()
        coordsWithLabel.matchEntire(withoutPrefix)?.let { m ->
            val point = coordinate(m.groupValues[1], m.groupValues[2]) ?: return null
            return ExternalDestination.Place(point, label(m.groupValues[3]), navigate)
        }
        OpenLocationCode.decode(withoutPrefix)?.let { return ExternalDestination.Place(it, null, navigate) }
        // An app that gives both a position and a name (geo:45.1,9.2?q=Rifugio) means that place.
        if (center != null) return ExternalDestination.Place(center, label(withoutPrefix), navigate)
        return ExternalDestination.Address(withoutPrefix.take(MAX_LABEL * 2), navigate)
    }

    private fun web(url: String): ExternalDestination? {
        val withoutScheme = url.substringAfter("://")
        val host = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#').lowercase().removePrefix("www.")
        val rest = withoutScheme.substringAfter('/', "")
        val path = "/" + rest.substringBefore('?').substringBefore('#')
        val query = rest.substringAfter('?', "").substringBefore('#')
        return when {
            isGoogleMapsHost(host, path) -> google(path, query)
            host == "openstreetmap.org" || host.endsWith(".openstreetmap.org") -> openStreetMap(query, rest.substringAfter('#', ""))
            host == "maps.apple.com" -> apple(queryParams(query))
            else -> null
        }
    }

    private fun isGoogleMapsHost(host: String, path: String): Boolean {
        val google = host == "google.com" || host.startsWith("google.") || host.startsWith("maps.google.")
        return google && (host.startsWith("maps.google.") || path == "/maps" || path.startsWith("/maps/"))
    }

    private fun google(path: String, query: String): ExternalDestination? {
        val params = queryParams(query)
        val navigate = params["dir_action"] == "navigate"
        fun fromParam(value: String?): ExternalDestination? =
            value?.trim()?.takeIf { it.isNotEmpty() }?.let { fromQuery(it, navigate) }

        if (params["api"] == "1") {
            if (path.startsWith("/maps/dir")) {
                // With an origin the link is a whole ride: the ride import reads it.
                if (!params["origin"].isNullOrBlank() || !params["waypoints"].isNullOrBlank()) return null
                return fromParam(params["destination"])
            }
            return fromParam(params["query"] ?: params["q"])
        }
        return when {
            path.startsWith("/maps/dir") -> {
                val afterDir = path.substringAfter("/maps/dir").trimStart('/')
                val segments = afterDir.split('/')
                    .takeWhile { !it.startsWith("data=") && !it.startsWith("@") && !it.startsWith("am=") }
                    .map(GoogleMapsLink::urlDecode).filter { it.isNotBlank() }
                when {
                    segments.size >= 2 -> null
                    segments.size == 1 -> placeSegment(segments[0], path, navigate)
                    // Old links: /maps?saddr=&daddr=...
                    else -> fromParam(params["destination"] ?: params["daddr"])
                }
            }
            path.startsWith("/maps/place/") -> placeSegment(GoogleMapsLink.urlDecode(path.substringAfter("/maps/place/").substringBefore('/')), path, navigate)
            path.startsWith("/maps/search/") -> {
                val text = GoogleMapsLink.urlDecode(path.substringAfter("/maps/search/").substringBefore('/'))
                if (text.isBlank() || text.startsWith("@")) viewport(path) else fromQuery(text, navigate)
            }
            path.startsWith("/maps/@") -> viewport(path)
            else -> {
                // maps.google.com/?q=...  /maps?q=...&ll=...  /maps?daddr=...
                if (!params["saddr"].isNullOrBlank() && !params["daddr"].isNullOrBlank()) return null
                val ll = params["ll"]?.let { coordinate(it.substringBefore(','), it.substringAfter(',', "")) }
                val q = (params["q"] ?: params["daddr"] ?: params["destination"])?.trim()?.takeIf { it.isNotEmpty() }
                when {
                    q != null -> fromQuery(q, navigate, ll)
                    ll != null -> ExternalDestination.Place(ll, null, navigate)
                    else -> null
                }
            }
        }
    }

    /** A segment of a Google place or directions path: coordinates it carries, else a name and the coordinates after it. */
    private fun placeSegment(name: String, path: String, navigate: Boolean): ExternalDestination? {
        if (name.isBlank()) return viewport(path)
        coordsWithLabel.matchEntire(name)?.let { m ->
            coordinate(m.groupValues[1], m.groupValues[2])?.let { return ExternalDestination.Place(it, null, navigate) }
        }
        val exact = dataCoords.findAll(path).lastOrNull()?.let { coordinate(it.groupValues[1], it.groupValues[2]) }
        val point = exact ?: atCoords.find(path)?.let { coordinate(it.groupValues[1], it.groupValues[2]) }
        return if (point != null) ExternalDestination.Place(point, label(name), navigate)
        else ExternalDestination.Address(name.take(MAX_LABEL * 2), navigate)
    }

    /** The map position of a link that names no place (`/maps/@lat,lng,15z`). */
    private fun viewport(path: String): ExternalDestination? =
        atCoords.find(path)?.let { m -> coordinate(m.groupValues[1], m.groupValues[2]) }?.let { ExternalDestination.Place(it, null) }

    private fun openStreetMap(query: String, fragment: String): ExternalDestination? {
        val params = queryParams(query)
        coordinate(params["mlat"], params["mlon"])?.let { return ExternalDestination.Place(it, null) }
        return osmFragment.find(fragment)?.let { coordinate(it.groupValues[1], it.groupValues[2]) }
            ?.let { ExternalDestination.Place(it, null) }
    }

    private fun apple(params: Map<String, String>): ExternalDestination? {
        if (!params["saddr"].isNullOrBlank()) return null
        val ll = params["ll"]?.let { coordinate(it.substringBefore(','), it.substringAfter(',', "")) }
        val destination = params["daddr"]?.trim()?.takeIf { it.isNotEmpty() }
        val name = (params["q"] ?: params["address"])?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            destination != null -> fromQuery(destination, navigate = params["dirflg"] != null)
            ll != null -> ExternalDestination.Place(ll, name?.let(::label), false)
            name != null -> fromQuery(name, false)
            else -> null
        }
    }

    /** Text that is only a pair of decimal coordinates ("45.4642, 9.1900"), as many apps share a position. */
    private fun plainCoordinates(text: String): ExternalDestination? {
        val m = plainCoords.matchEntire(text) ?: return null
        val values = m.groupValues
        val lat = values[1].ifEmpty { values[3] }
        val lon = values[2].ifEmpty { values[4] }
        return coordinate(lat, lon)?.let { ExternalDestination.Place(it, null) }
    }

    private fun queryParams(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val key = GoogleMapsLink.urlDecode(pair.substringBefore('=')).lowercase()
            if (key !in result) result[key] = GoogleMapsLink.urlDecode(pair.substringAfter('=', ""))
        }
        return result
    }

    private fun coordinate(lat: String?, lon: String?): LatLon? {
        val la = lat?.trim()?.toDoubleOrNull() ?: return null
        val lo = lon?.trim()?.toDoubleOrNull() ?: return null
        return runCatching { LatLon(la, lo) }.getOrNull()
    }

    private fun label(text: String?): String? = text?.trim()?.take(MAX_LABEL)?.ifBlank { null }
}

/**
 * Full Open Location Codes ("plus codes", like 8FVC9G8F+6W), the ones that carry the whole place.
 * A short code ("9G8F+6W Zurich") needs a town to be placed: it goes to the place search as an address.
 */
internal object OpenLocationCode {
    private const val ALPHABET = "23456789CFGHJMPQRVWX"
    private const val SEPARATOR_AT = 8
    private val full = Regex("""^[2-9CFGHJMPQRVWX]{8}\+[2-9CFGHJMPQRVWX]{2,}$""")

    fun decode(text: String): LatLon? {
        val code = text.trim().uppercase()
        if (!full.matches(code)) return null
        val digits = code.removeRange(SEPARATOR_AT, SEPARATOR_AT + 1)
        var lat = -90.0
        var lon = -180.0
        var latStep = 20.0
        var lonStep = 20.0
        // Ten digits are five pairs: each pair refines the cell by 20.
        for (pair in 0 until 5) {
            lat += ALPHABET.indexOf(digits[pair * 2]) * latStep
            lon += ALPHABET.indexOf(digits[pair * 2 + 1]) * lonStep
            if (pair < 4) { latStep /= 20; lonStep /= 20 }
        }
        // The cell after the pairs is latStep tall; its centre is the place.
        var height = latStep
        var width = lonStep
        for (index in 10 until digits.length) {
            val value = ALPHABET.indexOf(digits[index])
            height /= 5
            width /= 4
            lat += (value / 4) * height
            lon += (value % 4) * width
        }
        return runCatching { LatLon(lat + height / 2, lon + width / 2) }.getOrNull()
    }
}
