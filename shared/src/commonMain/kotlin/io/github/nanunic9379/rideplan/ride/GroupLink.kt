package io.github.nanunic9379.rideplan.ride

import kotlin.io.encoding.Base64

/**
 * The invite to a group that has no ride (#835): `https://nanunic9379.github.io/RidePlan/group/#<payload>` (a page that opens the app), or `rideplan://group#<payload>` / `rideplan://group?d=<payload>` (the web page's intent link, #388); all are read. Like a ride link it
 * keeps everything after the "#", so no server ever sees it. The payload is the base64url of
 * three lines: `g1`, the group's name, and the group key ([RideGroupKey.code]). The key lives only
 * here, as in the QR of a ride that carries a group.
 */
object GroupLink {
    private const val VERSION = "g1"
    /** The link that is shared: a web page that opens the app, tappable in chat apps. */
    const val PREFIX = "https://nanunic9379.github.io/RidePlan/group/#"

    /** The same invite for the app itself (the page's button). */
    const val APP_PREFIX = "rideplan://group#"

    /** The group an invite names and the key that opens it. */
    class Invite(val name: String, val key: RideGroupKey) {
        /** Never the key. */
        override fun toString(): String = "Invite($name, ${key.id})"
    }

    private val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

    // Messengers can upper-case the scheme or host, or turn "#" into "%23": accepted too. The payload is matched as is.
    private val pattern = Regex("""(?:rideplan://group/?\?d=|(?:rideplan://group|nanunic9379\.github\.io/RidePlan/group)/?(?:#|%23))([A-Za-z0-9_-]{1,400})""", RegexOption.IGNORE_CASE)

    /** "7QD-31F": six characters of the key's id, for the sender and the receiver to compare. */
    fun shortCode(key: RideGroupKey): String = key.id.uppercase().let { it.take(3) + "-" + it.drop(3).take(3) }

    fun isLink(text: String): Boolean = pattern.containsMatchIn(text)

    fun encode(name: String, key: RideGroupKey): String =
        PREFIX + b64.encode("$VERSION\n${RideGroup.cleanName(name).replace('\n', ' ')}\n${key.code}".encodeToByteArray())

    /** The invite in [text] (a link, alone or inside a message); null when it is not one or is damaged. */
    fun parse(text: String): Invite? {
        val data = pattern.find(text)?.groupValues?.get(1) ?: return null
        val lines = runCatching { b64.decode(data).decodeToString() }.getOrNull()?.split('\n') ?: return null
        if (lines.size != 3 || lines[0] != VERSION) return null
        val key = RideGroupKey.parse(lines[2]) ?: return null
        return Invite(RideGroup.cleanName(lines[1]), key)
    }
}
