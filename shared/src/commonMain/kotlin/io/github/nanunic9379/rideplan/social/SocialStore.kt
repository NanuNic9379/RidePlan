package io.github.nanunic9379.rideplan.social

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.ride.RideGroup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The signer app (NIP-55) that holds the user's key: RidePlan only knows the public key. */
@Serializable
data class SignerInfo(val pubkey: String, val packageName: String, val name: String? = null) {
    val npub: String get() = Nip19.npub(pubkey)
}

/** A ride you published (#3): its address, so the link can be shared again and republished. */
@Serializable
data class PublishedRide(
    val savedId: String,
    val pubkey: String,
    val d: String,
    /** Publishing time of the last version sent, seconds. */
    val createdAt: Long,
    val versionNumber: Int,
    /** Relays that accepted it. */
    val relays: List<String> = emptyList(),
    /** Id of the last event sent, for the `e` tag of a deletion request; null if published by an older app. */
    val eventId: String? = null,
) {
    val address: NostrAddress get() = NostrAddress(RideEvent.KIND, pubkey, d, relays)
}

/** A photo spot's stable public Nostr address and the relays that accepted its latest version. */
@Serializable
data class PublishedPhotoSpot(
    val savedId: String,
    val pubkey: String,
    val d: String,
    val createdAt: Long,
    val relays: List<String> = emptyList(),
) {
    val address: NostrAddress get() = NostrAddress(PhotoSpotEvent.KIND, pubkey, d, relays)
}

/**
 * A ride followed from Nostr (#11): where it lives, which ride in "Your rides" it is, and the
 * last version received ([lastEvent], the signed event), kept when relays do not answer.
 */
@Serializable
data class FollowedRide(
    val savedId: String,
    val kind: Int,
    val pubkey: String,
    val d: String,
    val hints: List<String> = emptyList(),
    val lastEvent: String? = null,
    val lastVersion: Int = 0,
    /** Last time a check reached at least one relay, milliseconds; 0 = never. */
    val checkedAt: Long = 0,
) {
    val address: NostrAddress get() = NostrAddress(kind, pubkey, d, hints)
}

/** A SOCKS5 proxy for relay traffic (#161); the relay name is sent to the proxy, not resolved on the phone. */
data class RelayProxy(val host: String, val port: Int) {
    companion object {
        const val DEFAULT_HOST = "127.0.0.1"
        /** Orbot's SOCKS port. */
        const val DEFAULT_PORT = 9050

        fun of(host: String, port: Int): RelayProxy? {
            val h = host.trim()
            if (h.isEmpty() || h.any { it.isWhitespace() || it == '/' || it == '@' } || port !in 1..65535) return null
            return RelayProxy(h, port)
        }
    }
}

/**
 * Nostr settings and state (#3). [enabled] is off by default: until the user turns it on, and
 * then until they tap Publish or check a ride, nothing goes to any relay.
 */
@Serializable
data class SocialData(
    val enabled: Boolean = false,
    val relays: List<String> = Relays.DEFAULTS.map { it.url },
    val signer: SignerInfo? = null,
    val published: List<PublishedRide> = emptyList(),
    val publishedPhotoSpots: List<PublishedPhotoSpot> = emptyList(),
    val followed: List<FollowedRide> = emptyList(),
    /** Relay origins explicitly approved from addresses shared by other riders. */
    val approvedRelayHints: List<String> = emptyList(),
    /**
     * Ride groups joined (#197), one per saved ride: key and nickname. Only in this file, which
     * stays off the backup; never part of a published ride.
     */
    val groups: List<RideGroup> = emptyList(),
    /** What the rider chose to show on Nostr (#193); nothing leaves the phone until Publish profile. */
    val profile: OwnProfile = OwnProfile(),
    /** Show the author's nickname, bike and links on followed rides. Turning it off stops reading profiles. */
    val showAuthors: Boolean = true,
    /** Profiles of ride authors, read from relays, newest first. */
    val authors: List<AuthorProfile> = emptyList(),
    /** Show the backup and restore entries of the key kept on this phone (#96). On by default. */
    val keyBackup: Boolean = true,
    /** Report, mute and hide (#196): the muted list, who you follow and the reports seen. */
    val moderation: ModerationData = ModerationData(),
    /** Show the stars of shared rides and let the rider rate them (#194). On by default. */
    val ratings: Boolean = true,
    /** Ask for a rating at the next app open after a ride that followed a shared ride (#194). */
    val askAfterRide: Boolean = true,
    /** Show and write comments on shared rides (#195). Off = no list and no field. */
    val comments: Boolean = true,
    /** Coordinates of the shared rides already asked about: never asked twice for one ride. */
    val ratingAsked: List<String> = emptyList(),
    /** The rider's own latest rating of each shared ride, by address, so the page shows it at once. */
    val myRatings: Map<String, RideRating> = emptyMap(),
    /** Comments the rider deleted: hidden on this phone at once, whatever the relays do. */
    val deletedEvents: List<String> = emptyList(),
) {
    /** The address of the shared ride behind saved ride [savedId]: followed or published by the rider. */
    fun rideAddressFor(savedId: String): NostrAddress? = followedFor(savedId)?.address?.takeIf { it.kind == RideEvent.KIND } ?: publishedFor(savedId)?.address
    /** Check the followed rides once a day in the background, on Wi-Fi only (#160). Off by default. */
    val dailyCheck: Boolean = false,
    /** Send relay traffic through a SOCKS proxy such as Orbot/Tor (#161). Off by default. */
    val proxyEnabled: Boolean = false,
    val proxyHost: String = RelayProxy.DEFAULT_HOST,
    val proxyPort: Int = RelayProxy.DEFAULT_PORT,
) {
    /** The proxy to use, or null when it is off or its address is not usable: never a silent direct fallback while on. */
    val relayProxy: RelayProxy? get() = if (proxyEnabled) RelayProxy.of(proxyHost, proxyPort) else null

    fun authorFor(pubkey: String): AuthorProfile? = authors.firstOrNull { it.pubkey == pubkey }
    fun withAuthor(a: AuthorProfile) = copy(authors = (listOf(a) + authors.filter { it.pubkey != a.pubkey }).take(MAX_AUTHORS))

    fun groupFor(savedId: String): RideGroup? = groups.firstOrNull { it.savedId == savedId }
    fun withGroup(g: RideGroup) = copy(groups = listOf(g) + groups.filter { it.savedId != g.savedId })
    fun withoutGroup(savedId: String) = copy(groups = groups.filter { it.savedId != savedId })

    fun publishedFor(savedId: String): PublishedRide? = published.firstOrNull { it.savedId == savedId }
    fun publishedPhotoSpotFor(savedId: String): PublishedPhotoSpot? = publishedPhotoSpots.firstOrNull { it.savedId == savedId }
    fun followedFor(savedId: String): FollowedRide? = followed.firstOrNull { it.savedId == savedId }

    fun withPublished(p: PublishedRide) = copy(published = listOf(p) + published.filter { it.savedId != p.savedId })
    fun withoutPublished(savedId: String) = copy(published = published.filter { it.savedId != savedId })
    fun withPublishedPhotoSpot(p: PublishedPhotoSpot) = copy(publishedPhotoSpots = listOf(p) + publishedPhotoSpots.filter { it.savedId != p.savedId })
    fun withFollowed(f: FollowedRide) = copy(followed = listOf(f) + followed.filter { it.savedId != f.savedId && it.address.coordinate != f.address.coordinate })

    /** Rides deleted from "Your rides" no longer need their Nostr state. */
    fun keepOnly(savedIds: Set<String>) = copy(
        published = published.filter { it.savedId in savedIds },
        followed = followed.filter { it.savedId in savedIds },
        groups = groups.filter { it.savedId in savedIds },
    )
}

private const val MAX_AUTHORS = 100

/** [SocialData] in its own file (nostr.json), next to the profile, never in the backup. */
@Stable
class SocialStore(private val read: () -> String?, private val write: (String) -> Unit) {
    var data by mutableStateOf(load())
        private set

    fun update(change: (SocialData) -> SocialData) {
        val fresh = change(data)
        if (fresh == data) return
        data = fresh
        write(encode(fresh))
    }

    /** "Delete all data": back to the defaults. */
    fun wipe() = update { SocialData() }

    private fun load(): SocialData = read()?.let { runCatching { decode(it) }.getOrNull() } ?: SocialData()

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun encode(data: SocialData): String = json.encodeToString(SocialData.serializer(), data)
        fun decode(text: String): SocialData = json.decodeFromString(SocialData.serializer(), text)
    }
}
