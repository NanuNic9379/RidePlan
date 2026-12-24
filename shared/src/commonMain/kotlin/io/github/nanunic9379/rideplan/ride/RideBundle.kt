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
 * No name of the sender is carried: like a single link, a bundle says nothing about who sent it.
 *
 * Link: `…/r/#B.<ride payload>.<ride payload>…`. A single-ride link never starts with "B", so
 * older apps (and the single-ride reader here) refuse a bundle link as broken.
 *
 * File: the line `RIDEPLAN-BUNDLE/1`, then each ride as base64 of its GPX after a record
 * separator. The GPX text is not readable in the file on purpose: an older app that does not know
 * the format finds no `<gpx` in it and says it is not a ride, instead of merging the rides into one.
 *
 * Everything read here is untrusted: the number of rides, the size of each and the characters are
 * bounded, and what cannot be read is left out and counted in [Received.leftOut].
 */
object RideBundle {
    /** A QR with error correction M stays scannable up to about this many characters. */
    const val MAX_LINK_CHARS = 2000

    /** At most this many rides go in or come out of a bundle: no real selection is that big, a crafted one could. */
    const val MAX_RIDES = 100

    /** Longest bundle link read (characters); a link that fits a QR is far below this. */
    internal const val MAX_LINK_INPUT = 4_000_000

    /** Biggest GPX of one ride inside a file, in bytes. */
    internal const val MAX_RIDE_BYTES = 8 * 1024 * 1024

    const val FILE_EXTENSION = "rideplan"
    const val FILE_MIME = "application/octet-stream"
    private const val FILE_HEADER = "RIDEPLAN-BUNDLE/1"
    private const val RECORD = '\u001e'

    enum class Method { LINK, FILE }

    /** A ride as it may leave the phone, with what its link needs. */
    class Entry(val ride: Ride, val options: RouteOptions? = null, val sender: RideLink.SenderRoute? = null)

    /** The result of [plan]: [method], and the [link] or the [file] text to send. */
    class Plan(val method: Method, val link: String?, val file: String?, val count: Int)

    /** [leftOut]: rides of the bundle that were too many or could not be read. */
    class Received(val rides: List<Ride>, val leftOut: Int = 0)

    /** What a received ride is next to the saved ones. */
    enum class Status { NEW, UPDATE, SAVED }

    private val linkPattern = Regex(
        """(?:nanunic9379\.github\.io/RidePlan/r/?(?:#|%23)|rideplan://r/?\?d=)(B(?:\.[A-Za-z0-9_-]*)+)""",
        RegexOption.IGNORE_CASE,
    )

    /** The first [MAX_RIDES] of [rides]: a bigger selection is cut, never sent whole. */
    fun <T> capped(rides: List<T>): List<T> = rides.take(MAX_RIDES)

    /** Link when it fits [maxLinkChars], else file. Nothing to send for an empty [entries]. */
    fun plan(entries: List<Entry>, maxLinkChars: Int = MAX_LINK_CHARS): Plan? {
        val all = capped(entries)
        if (all.isEmpty()) return null
        // One ride stays a plain ride link, which every version of the app reads.
        val one = all.singleOrNull()
        val link = if (one != null) RideLink.encode(one.ride, one.options, null, one.sender) else encodeLink(all)
        if (link.length <= maxLinkChars) return Plan(Method.LINK, link, null, all.size)
        return Plan(Method.FILE, null, encodeFile(all.map { it.ride }), all.size)
    }

    fun encodeLink(entries: List<Entry>): String {
        val rides = capped(entries).map { RideLink.encode(it.ride, it.options, null, it.sender).removePrefix(RideLink.PREFIX) }
        return RideLink.PREFIX + (listOf("B") + rides).joinToString(".")
    }

    fun isLink(text: String): Boolean = linkPattern.containsMatchIn(text)

    /** Bundle link → rides; null when [text] holds no bundle link. A broken one is [ImportError.LINK_BROKEN]. */
    fun decodeLink(text: String): Received? {
        val data = linkPattern.find(text)?.groupValues?.get(1) ?: return null
        if (data.length > MAX_LINK_INPUT) throw ImportException(ImportError.LINK_BROKEN)
        try {
            val parts = data.split('.').drop(1).filter { it.isNotEmpty() }
            val rides = parts.take(MAX_RIDES).map { RideLink.decode(RideLink.PREFIX + it).ride }
            if (rides.isEmpty()) throw ImportException(ImportError.LINK_BROKEN)
            return Received(rides, leftOut = (parts.size - MAX_RIDES).coerceAtLeast(0))
        } catch (e: ImportException) {
            throw e
        } catch (e: Exception) {
            throw ImportException(ImportError.LINK_BROKEN, e::class.simpleName)
        }
    }

    fun encodeFile(rides: List<Ride>): String = buildString {
        append(FILE_HEADER).append('\n')
        capped(rides).forEach { append(RECORD).append(Base64.encode(GpxExport.write(it, it.name.orEmpty()).encodeToByteArray())) }
    }

    fun isFile(text: String): Boolean = text.trimStart('\uFEFF', ' ', '\n', '\r').startsWith(FILE_HEADER)

    /** A `.rideplan` file → rides. Entries that cannot be read are left out; none readable is an error. */
    fun decodeFile(text: String): Received {
        if (!isFile(text)) throw ImportException(ImportError.UNKNOWN_FORMAT)
        val records = text.split(RECORD).drop(1).filter { it.isNotBlank() }
        val rides = records.take(MAX_RIDES).mapNotNull { record ->
            runCatching {
                val clean = record.trim()
                // base64 is 4 characters for 3 bytes: refuse the oversized before decoding it.
                if (clean.length > MAX_RIDE_BYTES / 3 * 4 + 4) return@runCatching null
                Gpx.parse(Base64.decode(clean).decodeToString())
            }.getOrNull()
        }
        if (rides.isEmpty()) throw ImportException(ImportError.NO_STOPS)
        return Received(rides, leftOut = records.size - rides.size)
    }

    /** The file name offered to the share sheet. */
    fun fileName(count: Int) = "rideplan-$count-rides.$FILE_EXTENSION"

    /**
     * What [ride] is next to [saved]: [Status.UPDATE] when it is a newer version of a ride you
     * have (#11), [Status.SAVED] for the same ride (same id, same or older version) or one with the
     * same name and the same stops, else [Status.NEW].
     */
    fun status(ride: Ride, saved: List<SavedRide>): Status {
        val incoming = ride.version
        val same = incoming?.let { v -> saved.filter { v.sameRide(it.version) } }.orEmpty()
        return when {
            same.any { incoming!!.isNewerThan(it.version) } -> Status.UPDATE
            same.isNotEmpty() -> Status.SAVED
            saved.any { sameContent(ride, it) } -> Status.SAVED
            else -> Status.NEW
        }
    }

    fun isSaved(ride: Ride, saved: List<SavedRide>): Boolean = status(ride, saved) == Status.SAVED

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

    /** Which rides of [received] start ticked: the new ones and the updates, not those already saved. */
    fun defaultTicks(received: Received, saved: List<SavedRide>): List<Boolean> =
        received.rides.map { status(it, saved) != Status.SAVED }
}
