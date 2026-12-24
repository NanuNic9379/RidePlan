package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.social.Nip19
import kotlinx.serialization.Serializable

/**
 * Who a rider is on a ride's details (#847): a nickname and, when the rider has a Nostr identity,
 * its public key. Nothing else about a person ever travels with a ride.
 */
@Serializable
data class RiderRef(val nickname: String = "", val key: String? = null) {
    /** A short form of the key to tell two riders with the same nickname apart, "npub1x7k…q4f"; null without a key. */
    val fingerprint: String?
        get() = key?.let { k -> runCatching { Nip19.npub(k) }.getOrNull()?.let { it.take(9) + "…" + it.takeLast(3) } }

    companion object {
        const val MAX_NICKNAME = 40
        private val hexKey = Regex("[0-9a-f]{64}")

        /**
         * A nickname as it may travel (#847): no controls, format characters (bidi overrides and
         * isolates, zero-width, BOM), line or paragraph separators or unpaired surrogates; spaces
         * collapsed; at most [MAX_NICKNAME] code points.
         */
        fun cleanNickname(text: String?): String {
            val raw = text.orEmpty()
            val out = StringBuilder()
            var i = 0
            var points = 0
            while (i < raw.length && points < MAX_NICKNAME * 2) {
                val c = raw[i]
                val pair = c.isHighSurrogate() && i + 1 < raw.length && raw[i + 1].isLowSurrogate()
                when {
                    pair -> {
                        // Supplementary-plane format characters (tag characters, shorthand format controls) vanish too.
                        val cp = ((c.code - 0xD800) shl 10) + (raw[i + 1].code - 0xDC00) + 0x10000
                        if (!isSupplementaryFormat(cp)) { out.append(c).append(raw[i + 1]); points++ }
                        i += 2
                        continue
                    }
                    c.isSurrogate() -> {}
                    c.category == CharCategory.FORMAT || c.category == CharCategory.LINE_SEPARATOR ||
                        c.category == CharCategory.PARAGRAPH_SEPARATOR || c.category == CharCategory.CONTROL -> {
                        // Tabs and line breaks are spaces; the rest vanishes.
                        if (c == '\t' || c == '\n' || c == '\r' || c.category == CharCategory.LINE_SEPARATOR || c.category == CharCategory.PARAGRAPH_SEPARATOR) out.append(' ')
                    }
                    else -> { out.append(c); points++ }
                }
                i++
            }
            val spaced = out.toString().replace(Regex("\\s+"), " ").trim()
            var count = 0
            var end = 0
            while (end < spaced.length && count < MAX_NICKNAME) {
                end += if (spaced[end].isHighSurrogate() && end + 1 < spaced.length) 2 else 1
                count++
            }
            return spaced.substring(0, end).trim()
        }

        /** Format characters outside the basic plane: tag characters, shorthand format controls, musical formatting. */
        private fun isSupplementaryFormat(cp: Int): Boolean =
            cp in 0xE0001..0xE007F || cp in 0x1BCA0..0x1BCA3 || cp in 0x1D173..0x1D17A

        /** A checked reference, or null when there is neither a usable nickname nor a key. */
        fun of(nickname: String?, key: String?): RiderRef? {
            val nick = cleanNickname(nickname)
            val pk = key?.lowercase()?.takeIf { hexKey.matches(it) }
            return if (nick.isEmpty() && pk == null) null else RiderRef(nick, pk)
        }
    }
}

/**
 * The rider as the details of the rides they send show them (#847).
 * [me]: the nickname and key of this phone ([RiderRef.of] of the profile name and the Nostr key).
 * [share]: the settings switch "Share my nickname with rides I create or send"; off, this rider is
 * sent as unknown, including on a ride they only forward.
 * [storedKey]: the public key kept on this phone even while Nostr is off (then [me] has no key), so a
 * stored creator that is this rider is still recognised and dropped when the switch is off.
 */
data class ShareIdentity(val me: RiderRef?, val share: Boolean = true, val storedKey: String? = null) {
    /** [ref] is this rider: the same public key. A nickname alone never proves it. */
    fun isMe(ref: RiderRef?): Boolean {
        val k = me?.key ?: return false
        return ref?.key == k
    }

    /**
     * [ref] is this rider for the purpose of dropping a stored creator: the same key, the stored key
     * even with Nostr off, or, when this phone has no key at all, the same profile nickname.
     */
    private fun isMeForStamp(ref: RiderRef?): Boolean {
        if (ref == null) return false
        // A keyless creator (stamped before this phone had a key) is this rider when the nickname matches.
        if (ref.key == null) return me?.nickname.orEmpty().let { it.isNotEmpty() && ref.nickname == it }
        return ref.key == (me?.key ?: storedKey)
    }

    /** The nickname and key that go with a ride now: null when the switch is off or there is nothing to send. */
    val sent: RiderRef? get() = me.takeIf { share }

    /**
     * [ride] as it leaves the phone, the one gate every export goes through: "Created by" is kept
     * (a ride made here is stamped with this rider, or left unknown when the switch is off), and
     * "Received from" becomes this rider.
     */
    fun stamp(ride: Ride): Ride {
        val creator = if (ride.creator == null && ride.isOwn) sent else ride.creator?.takeUnless { isMeForStamp(it) && !share }
        return ride.copy(creator = creator, receivedFrom = sent)
    }
}

/** [identity] stamps the ride; without one nothing about who made or sent it leaves. */
fun Ride.stampedFor(identity: ShareIdentity?): Ride = identity?.stamp(this) ?: copy(creator = null, receivedFrom = null)

/** Created by and Received from, as the ride page shows them (#847). None of it is verified. */
sealed interface RideCredit {
    /** This phone made the ride. */
    data object You : RideCredit

    /** Somebody else, by [RiderRef.nickname] and [RiderRef.fingerprint]; the nickname may be empty. */
    data class Rider(val ref: RiderRef) : RideCredit

    data object Unknown : RideCredit
}

/**
 * The rows of the Details card on the ride page (#847).
 * [receivedFrom]: null = no row. [timesRidden]: 0 = no row; the full times view is #848.
 */
data class RideDetails(val createdBy: RideCredit, val receivedFrom: RideCredit?, val timesRidden: Int) {
    companion object {
        /** "You" only for a ride made on this phone; a received ride's creator is never "You". */
        fun of(ride: Ride, timesRidden: Int): RideDetails {
            val created = if (ride.isOwn) RideCredit.You else ride.creator?.let { RideCredit.Rider(it) } ?: RideCredit.Unknown
            val received = when {
                ride.receivedFrom != null -> RideCredit.Rider(ride.receivedFrom)
                ride.isOwn -> null
                ride.source == Ride.Source.RIDEPLAN_LINK -> RideCredit.Unknown
                else -> null
            }
            return RideDetails(created, received, timesRidden)
        }
    }
}
