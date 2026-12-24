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
     * Ride groups (#197, #835): key, name and nickname of each, on their own or attached to a ride.
     * Only in this file, which stays off the backup; never part of a published ride.
     */
    val groups: List<RideGroup> = emptyList(),
    /**
     * The group each saved ride carries (#835), by saved ride id: the group id. A ride holds at most
     * one group; a group can be on several rides. Deleting a ride only drops its link.
     */
    val groupLinks: Map<String, String> = emptyMap(),
    /**
     * Nicknames seen in each group (#835), by group id, so the group page can say who is in it and
     * who is not sharing right now. Names only: no position, no time, no key. Cut at [MAX_MEMBERS].
     */
    val groupMembers: Map<String, List<String>> = emptyMap(),
    /** The groups made before groups existed on their own were moved to ids of their own (#835), once. */
    val groupsMigrated: Boolean = false,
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
    /**
     * Browse the rides other riders published, from Explore (#98). On unless the rider turns it off,
     * but it only works while [enabled] is on: so it is on by default only when Nostr is.
     */
    val exploreRides: Boolean = true,
    /** Check the followed rides once a day in the background, on Wi-Fi only (#160). Off by default. */
    val dailyCheck: Boolean = false,
    /** Send relay traffic through a SOCKS proxy such as Orbot/Tor (#161). Off by default. */
    val proxyEnabled: Boolean = false,
    val proxyHost: String = RelayProxy.DEFAULT_HOST,
    val proxyPort: Int = RelayProxy.DEFAULT_PORT,
) {
    /** Explore rides is available: Nostr is on and so is its own switch (#98). */
    val exploreOn: Boolean get() = enabled && exploreRides

    /** The proxy to use, or null when it is off or its address is not usable: never a silent direct fallback while on. */
    val relayProxy: RelayProxy? get() = if (proxyEnabled) RelayProxy.of(proxyHost, proxyPort) else null

    /** The address of the shared ride behind saved ride [savedId]: followed or published by the rider. */
    fun rideAddressFor(savedId: String): NostrAddress? = followedFor(savedId)?.address?.takeIf { it.kind == RideEvent.KIND } ?: publishedFor(savedId)?.address

    fun authorFor(pubkey: String): AuthorProfile? = authors.firstOrNull { it.pubkey == pubkey }
    fun withAuthor(a: AuthorProfile) = copy(authors = (listOf(a) + authors.filter { it.pubkey != a.pubkey }).take(MAX_AUTHORS))

    /**
     * Gives the groups made before groups existed on their own (#835) an id of their own and links
     * their ride to them, named after the ride ([rideName]). Once only ([groupsMigrated]), so running
     * it again changes nothing; two rides that held the same key end up sharing one group.
     */
    fun migrateGroups(rideName: (String) -> String? = { null }): SocialData {
        if (groupsMigrated) return this
        val byKey = LinkedHashMap<String, RideGroup>()
        val links = LinkedHashMap(groupLinks)
        for (g in groups) {
            if (g.savedId.startsWith(RideGroup.GROUP_PREFIX)) { byKey.getOrPut(g.key) { g }; continue }
            val id = RideGroup.GROUP_PREFIX + g.id
            val named = g.name.ifBlank { rideName(g.savedId)?.let(RideGroup::cleanName).orEmpty() }
            val kept = byKey[g.key]
            byKey[g.key] = (kept ?: g.copy(savedId = id, name = named)).let { it.copy(name = it.name.ifBlank { named }, organizer = it.organizer || g.organizer) }
            links[g.savedId] = byKey.getValue(g.key).savedId
        }
        return copy(groups = byKey.values.toList(), groupLinks = links, groupsMigrated = true)
    }

    /** The group by its own id (#835). */
    fun groupById(groupId: String): RideGroup? = groups.firstOrNull { it.savedId == groupId }

    /** The group carried by saved ride [savedRideId], null when it has none. */
    fun groupFor(savedRideId: String): RideGroup? = groupLinks[savedRideId]?.let(::groupById)

    /** Adds or replaces a group (by its id), keeping its place in the list when it is already there. */
    fun withGroup(g: RideGroup) =
        if (groups.any { it.savedId == g.savedId }) copy(groups = groups.map { if (it.savedId == g.savedId) g else it })
        else copy(groups = listOf(g) + groups)

    /** Deletes the group and the links to it: its key goes with it. */
    fun withoutGroup(groupId: String) = withoutGroups(setOf(groupId))

    /** [withoutGroup] for several groups in one step. */
    fun withoutGroups(groupIds: Set<String>) = copy(
        groups = groups.filter { it.savedId !in groupIds },
        groupLinks = groupLinks.filterValues { it !in groupIds },
        groupMembers = groupMembers - groupIds,
    )

    /**
     * Puts back what [left] took away: each group at the place it had, its ride links (only for
     * rides in [rideIds] when given, and never over a link made meanwhile) and the names heard.
     */
    fun withGroupsRestored(left: LeftGroups, rideIds: Set<String>? = null): SocialData {
        val list = groups.toMutableList()
        for ((index, g) in left.groups.sortedBy { it.index }) {
            if (list.none { it.savedId == g.savedId }) list.add(index.coerceAtMost(list.size), g)
        }
        val held = list.mapTo(HashSet()) { it.savedId }
        val links = left.links.filter { (ride, group) -> group in held && ride !in groupLinks && (rideIds == null || ride in rideIds) }
        return copy(
            groups = list,
            groupLinks = groupLinks + links,
            groupMembers = left.members.filterKeys { it in held && it !in groupMembers } + groupMembers,
        )
    }

    /** Remembers [names] as members of [groupId]; a group that is not held is ignored. */
    fun withMembersSeen(groupId: String, names: Collection<String>): SocialData {
        if (groupById(groupId) == null) return this
        val known = groupMembers[groupId].orEmpty()
        val added = names.map { it.trim().take(RideGroup.MAX_NICKNAME) }.filter { it.isNotEmpty() && it !in known }.distinct()
        return if (added.isEmpty()) this else copy(groupMembers = groupMembers + (groupId to (known + added).take(MAX_MEMBERS)))
    }

    /** The ride carries [groupId]; null detaches it. The group itself is never touched. */
    fun withGroupLink(savedRideId: String, groupId: String?) = copy(
        groupLinks = if (groupId == null) groupLinks - savedRideId else groupLinks + (savedRideId to groupId),
    )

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
        // A group never goes with its ride (#835): only the link does.
        groupLinks = groupLinks.filterKeys { it in savedIds },
    )
}

private const val MAX_AUTHORS = 100
private const val MAX_MEMBERS = 50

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
