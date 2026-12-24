package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlin.io.encoding.Base64

/**
 * Several rides in one thing to share (#850).
 *
 * RidePlan picks the way: a link (and QR) holding every ride when it stays scannable, else one
 * `.rideplan` file for the system share sheet. Both carry the rides in the formats that already
 * exist (the single-ride link, GPX), so a ride in a bundle is exactly a ride shared on its own.
 *
 * Link: `…/r/#B.<N + sender name>.<ride payload>.<ride payload>…`. A single-ride link never starts
 * with "B", so older apps (and the single-ride reader here) refuse a bundle link as broken.
 *
 * File: `RIDEPLAN-BUNDLE/1`, the sender on the next line, then each ride as GPX after a
 * record separator. Older apps do not know the format and say it is not a ride.
 */
object RideBundle {
    /** A QR with error correction M stays scannable up to about this many characters. */
    const val MAX_LINK_CHARS = 2000

    /** At most this many rides are read from a bundle: no real selection is that big, a crafted one could be. */
    const val MAX_RIDES = 100

    const val FILE_EXTENSION = "rideplan"
    const val FILE_MIME = "application/octet-stream"
    private const val FILE_HEADER = "RIDEPLAN-BUNDLE/1"
    private const val RECORD = '\u001e'
    private const val MAX_SENDER = 60

    enum class Method { LINK, FILE }

    /** A ride as it may leave the phone, with what its link needs. */
    class Entry(val ride: Ride, val options: RouteOptions? = null, val sender: RideLink.SenderRoute? = null)

    /** The result of [plan]: [method], and the [link] or the [file] text to send. */
    class Plan(val method: Method, val link: String?, val file: String?, val count: Int)

    class Received(val sender: String?, val rides: List<Ride>)

    private val linkPattern = Regex(
        """(?:nanunic9379\.github\.io/RidePlan/r/?(?:#|%23)|rideplan://r/?\?d=)(B(?:\.[A-Za-z0-9_-]*)+)""",
        RegexOption.IGNORE_CASE,
    )

    /** Link when it fits [maxLinkChars], else file. Nothing to send for an empty [entries]. */
    fun plan(entries: List<Entry>, sender: String?, maxLinkChars: Int = MAX_LINK_CHARS): Plan? {
        if (entries.isEmpty()) return null
        // One ride stays a plain ride link, which every version of the app reads.
        val one = entries.singleOrNull()
        val link = if (one != null) RideLink.encode(one.ride, one.options, null, one.sender) else encodeLink(entries, sender)
        if (link != null && link.length <= maxLinkChars) return Plan(Method.LINK, link, null, entries.size)
        return Plan(Method.FILE, null, encodeFile(entries.map { it.ride }, sender), entries.size)
    }

    fun encodeLink(entries: List<Entry>, sender: String?): String {
        val name = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(clean(sender).encodeToByteArray())
        val rides = entries.map { RideLink.encode(it.ride, it.options, null, it.sender).removePrefix(RideLink.PREFIX) }
        return RideLink.PREFIX + (listOf("B", "N$name") + rides).joinToString(".")
    }

    fun isLink(text: String): Boolean = linkPattern.containsMatchIn(text)

    /** Bundle link → rides; null when [text] holds no bundle link. A broken one is [ImportError.LINK_BROKEN]. */
    fun decodeLink(text: String): Received? {
        val data = linkPattern.find(text)?.groupValues?.get(1) ?: return null
        try {
            val parts = data.split('.').let { if (it.size > 2 && it.last().isEmpty()) it.dropLast(1) else it }
            val sender = parts.getOrNull(1)?.takeIf { it.startsWith("N") }?.drop(1)
                ?.let { runCatching { Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(it).decodeToString() }.getOrNull() }
                ?.let(::clean)?.ifBlank { null }
            val rides = parts.drop(2).take(MAX_RIDES).map { RideLink.decode(RideLink.PREFIX + it).ride }
            if (rides.isEmpty()) throw ImportException(ImportError.LINK_BROKEN)
            return Received(sender, rides)
        } catch (e: ImportException) {
            throw e
        } catch (e: Exception) {
            throw ImportException(ImportError.LINK_BROKEN, e::class.simpleName)
        }
    }

    fun encodeFile(rides: List<Ride>, sender: String?): String = buildString {
        append(FILE_HEADER).append('\n').append(clean(sender)).append('\n')
        rides.forEach { append(RECORD).append(GpxExport.write(it, it.name.orEmpty())) }
    }

    fun isFile(text: String): Boolean = text.trimStart('\uFEFF', ' ', '\n', '\r').startsWith(FILE_HEADER)

    /** A `.rideplan` file → rides. Entries that cannot be read are left out; none readable is an error. */
    fun decodeFile(text: String): Received {
        if (!isFile(text)) throw ImportException(ImportError.UNKNOWN_FORMAT)
        val parts = text.split(RECORD)
        val sender = parts[0].lines().getOrNull(1)?.let(::clean)?.ifBlank { null }
        val rides = parts.drop(1).take(MAX_RIDES).mapNotNull { runCatching { Gpx.parse(it) }.getOrNull() }
        if (rides.isEmpty()) throw ImportException(ImportError.NO_STOPS)
        return Received(sender, rides)
    }

    /** The file name offered to the share sheet. */
    fun fileName(count: Int) = "rideplan-$count-rides.$FILE_EXTENSION"

    /**
     * Whether [ride] is already in [saved]: the same ride (same id, any version) or one with the
     * same name and the same stops.
     */
    fun isSaved(ride: Ride, saved: List<SavedRide>): Boolean = saved.any { s ->
        ride.version?.sameRide(s.version) == true || sameContent(ride, s)
    }

    private fun sameContent(ride: Ride, saved: SavedRide): Boolean {
        if (ride.stops.size < 2 || ride.stops.size != saved.stops.size) return false
        if (ride.name.orEmpty().trim() != saved.name.orEmpty().trim()) return false
        return ride.stops.indices.all { i ->
            val a = ride.stops[i].point
            val b = saved.stops[i]
            // About a metre: the link rounds to 5 decimals.
            kotlin.math.abs(a.lat - b.lat) < 0.00002 && kotlin.math.abs(a.lon - b.lon) < 0.00002
        }
    }

    /** Which rides of [received] start ticked: those not saved yet. */
    fun defaultTicks(received: Received, saved: List<SavedRide>): List<Boolean> = received.rides.map { !isSaved(it, saved) }

    private fun clean(s: String?): String = s.orEmpty().filterNot { it.isISOControl() }.trim().take(MAX_SENDER)
}
