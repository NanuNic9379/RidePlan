package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.ride.RideLink
import io.github.nanunic9379.rideplan.route.Polyline
import io.github.nanunic9379.rideplan.social.Relays
import kotlin.io.encoding.Base64

/**
 * The read key of a follow link (#453): the conversation key and the topic key of a ride group
 * ([LiveGroupKeys]), 32 bytes each, never the group secret they come from.
 */
class FollowKey private constructor(private val raw: ByteArray) {
    /** A copy of the 64 bytes: conversation key, then topic key. */
    val bytes: ByteArray get() = raw.copyOf()

    /** The form carried in the link: base64url without padding (86 characters). */
    val code: String get() = b64.encode(raw)

    override fun equals(other: Any?): Boolean = other is FollowKey && other.raw.contentEquals(raw)
    override fun hashCode(): Int = raw.contentHashCode()

    /** Never the key: it would end up in logs. */
    override fun toString(): String = "FollowKey"

    companion object {
        const val SIZE = 64
        private val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

        fun of(bytes: ByteArray): FollowKey {
            require(bytes.size == SIZE) { "A follow key is $SIZE bytes" }
            return FollowKey(bytes.copyOf())
        }

        /** The key in a link ([code]); null for anything that is not exactly 64 bytes. */
        fun parse(code: String): FollowKey? {
            if (code.isEmpty() || code.length > 100) return null
            val bytes = runCatching { b64.decode(code) }.getOrNull() ?: return null
            return if (bytes.size == SIZE) FollowKey(bytes) else null
        }
    }
}

/**
 * "Follow the ride from home" (#453): a link to a static web page where people without the app
 * see the group's live positions, decrypted in their browser.
 *
 * ```
 * https://nanunic9379.github.io/RidePlan/follow/#<base64url of these lines>
 *   f1                      version
 *   <FollowKey.code>        read key, never the group secret
 *   <relay>,<relay>         the sharer's relays, wss:// left out
 *   <ride name>             may be empty
 *   <polyline>,<polyline>   the route outside private zones, one polyline per piece; may be empty
 * ```
 * Everything is after the "#": the browser does not send it to the page's server. The page
 * (docs/follow/) only subscribes and decrypts; it never publishes.
 */
object FollowLink {
    const val PREFIX = "https://nanunic9379.github.io/RidePlan/follow/#"
    private const val VERSION = "f1"

    /** Points of the whole route at most: the link stays short enough for any messaging app. */
    const val MAX_ROUTE_POINTS = 200

    private const val MAX_NAME = 80
    private const val MAX_PAYLOAD = 20_000

    private val pattern = Regex("""nanunic9379\.github\.io/RidePlan/follow/?#([A-Za-z0-9_-]*)""")
    private val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

    data class Follow(
        val key: FollowKey,
        /** Relay addresses, `wss://` included. */
        val relays: List<String>,
        val name: String?,
        /** Pieces of the route; empty when the link has none. */
        val route: List<List<LatLon>>,
    )

    /**
     * The link for [group]'s followers. [route]: the planned route; the parts inside [zones] are
     * cut out (the route is split there, never joined across a zone) and the rest simplified to
     * [MAX_ROUTE_POINTS]. Null when there is no relay to follow.
     */
    fun build(group: RideGroup, relays: List<String>, name: String?, route: List<LatLon>, zones: List<PrivateZone>): String? {
        val usable = relays.mapNotNull(Relays::normalize).distinct().take(Relays.MAX)
        if (usable.isEmpty()) return null
        val pieces = outsideZones(route, zones)
        return encode(Follow(LiveGroupKeys(group.secret).followKey(), usable, name, simplify(pieces)))
    }

    fun encode(follow: Follow): String {
        val fields = listOf(
            VERSION,
            follow.key.code,
            follow.relays.joinToString(",") { it.removePrefix("wss://") },
            cleanName(follow.name.orEmpty()),
            follow.route.filter { it.size >= 2 }.joinToString(",") { Polyline.encode(it, 5) },
        )
        return PREFIX + b64.encode(fields.joinToString("\n").encodeToByteArray())
    }

    /** The follow link in [text], or null when it is missing, damaged or of an unknown version. */
    fun decode(text: String): Follow? = runCatching {
        val data = pattern.find(text)?.groupValues?.get(1) ?: return null
        if (data.isEmpty() || data.length > MAX_PAYLOAD) return null
        val f = b64.decode(data).decodeToString(throwOnInvalidSequence = true).split('\n')
        if (f.size < 3 || f[0] != VERSION) return null
        val key = FollowKey.parse(f[1]) ?: return null
        val relays = f[2].split(',').filter { it.isNotBlank() }.mapNotNull(Relays::normalize).distinct().take(Relays.MAX)
        if (relays.isEmpty()) return null
        val name = f.getOrNull(3)?.let(::cleanName)?.ifEmpty { null }
        val route = f.getOrNull(4).orEmpty().split(',').filter { it.isNotEmpty() }
            .map { Polyline.decode(it, 5) }.filter { it.size >= 2 }
        Follow(key, relays, name, route)
    }.getOrNull()

    fun isLink(text: String): Boolean = pattern.containsMatchIn(text)

    private fun cleanName(name: String): String = name.filter { !it.isISOControl() }.trim().take(MAX_NAME)

    /** The stretches of [route] outside every zone, in order; a stretch needs two points. */
    internal fun outsideZones(route: List<LatLon>, zones: List<PrivateZone>): List<List<LatLon>> {
        val pieces = mutableListOf<List<LatLon>>()
        var current = mutableListOf<LatLon>()
        for (p in route) {
            if (zones.any { it.contains(p) }) {
                if (current.size >= 2) pieces += current
                current = mutableListOf()
            } else {
                current += p
            }
        }
        if (current.size >= 2) pieces += current
        return pieces
    }

    /** Each piece simplified to its share of [MAX_ROUTE_POINTS], at least its two ends. */
    internal fun simplify(pieces: List<List<LatLon>>): List<List<LatLon>> {
        val total = pieces.sumOf { it.size }
        if (total <= MAX_ROUTE_POINTS) return pieces
        // Very fragmented routes keep the longest pieces only: two points each at least.
        val kept = pieces.sortedByDescending { it.size }.take(MAX_ROUTE_POINTS / 2).toSet()
        return pieces.filter { it in kept }.map { piece ->
            val budget = (MAX_ROUTE_POINTS.toLong() * piece.size / total).toInt().coerceAtLeast(2)
            RideLink.simplify(piece, budget, 20.0, balancedSplits = true)
        }
    }
}
