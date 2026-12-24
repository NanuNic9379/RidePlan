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

        /** A checked reference, or null when there is neither a usable nickname nor a key. */
        fun of(nickname: String?, key: String?): RiderRef? {
            val nick = nickname.orEmpty().filter { !it.isISOControl() }.trim().take(MAX_NICKNAME).trim()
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
 */
data class ShareIdentity(val me: RiderRef?, val share: Boolean = true) {
    /** [ref] is this rider: the same key, or, with no key on either side, the same nickname. */
    fun isMe(ref: RiderRef?): Boolean {
        val mine = me ?: return false
        ref ?: return false
        return if (ref.key != null || mine.key != null) ref.key == mine.key else ref.nickname == mine.nickname
    }

    /** The nickname that goes with a ride now: null when the switch is off or there is none. */
    val sent: RiderRef? get() = me.takeIf { share }

    /**
     * [ride] as it leaves the phone: "Created by" is kept (this rider's own rides are stamped now,
     * and shown as unknown when the switch is off), "Received from" becomes this rider.
     */
    fun stamp(ride: Ride): Ride {
        val creator = ride.creator ?: me.takeIf { ride.isOwn }
        return ride.copy(creator = creator?.takeUnless { isMe(it) && !share }, receivedFrom = sent)
    }
}

/** Created by and Received from, as the ride page shows them (#847). */
sealed interface RideCredit {
    /** This rider. */
    data object You : RideCredit

    /** Somebody else, by [RiderRef.nickname] and [RiderRef.fingerprint]; the nickname may be empty. */
    data class Rider(val ref: RiderRef) : RideCredit

    data object Unknown : RideCredit

    companion object {
        fun of(ref: RiderRef?, identity: ShareIdentity?): RideCredit = when {
            ref == null -> Unknown
            identity?.isMe(ref) == true -> You
            else -> Rider(ref)
        }
    }
}

/**
 * The rows of the Details card on the ride page (#847).
 * [receivedFrom]: null = no row (a ride this rider planned). [timesRidden]: 0 = no row; the full
 * times view is #848.
 */
data class RideDetails(val createdBy: RideCredit, val receivedFrom: RideCredit?, val timesRidden: Int) {
    companion object {
        fun of(ride: Ride, timesRidden: Int, identity: ShareIdentity?): RideDetails {
            val own = ride.isOwn
            val created = if (own) RideCredit.You else RideCredit.of(ride.creator, identity)
            val received = when {
                own -> null
                ride.source == Ride.Source.RIDEPLAN_LINK || ride.receivedFrom != null -> RideCredit.of(ride.receivedFrom, identity)
                else -> null
            }
            return RideDetails(created, received, timesRidden)
        }
    }
}
