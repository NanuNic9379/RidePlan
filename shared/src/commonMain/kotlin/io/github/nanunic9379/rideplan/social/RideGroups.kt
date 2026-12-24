package io.github.nanunic9379.rideplan.social

import androidx.compose.runtime.Stable
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.ride.RideGroupKey

/** The groups a batch leave took away, with their places, ride links and names heard: what Undo needs. */
data class LeftGroups(
    val groups: List<IndexedValue<RideGroup>>,
    val links: Map<String, String>,
    val members: Map<String, List<String>>,
)

/**
 * Ride groups (#197, part of #16; on their own since #835), kept in [SocialStore] (nostr.json: on
 * this phone only, never in the backup). A group is its own record: name, secret and the rider's
 * nickname. A saved ride only carries an optional link to one ([SocialData.groupLinks]). Nothing
 * here goes over the network: sending positions to a group is #198, #199 and #617, which read
 * [groupFor] and [byId].
 */
@Stable
class RideGroups(private val store: SocialStore, private val now: () -> Long) {

    /** Every group the rider created or joined, newest first. */
    fun all(): List<RideGroup> = store.data.groups.filter { RideGroupKey.parse(it.key) != null }

    /** The group with its own id [groupId], with its secret and nickname. */
    fun byId(groupId: String): RideGroup? = store.data.groupById(groupId)?.takeIf { RideGroupKey.parse(it.key) != null }

    /**
     * What the live hub asks for with an id: a group's own id, or a saved ride's id (navigation and
     * the ride map ask by ride). The two never clash: group ids start with [RideGroup.GROUP_PREFIX].
     */
    fun resolve(id: String): RideGroup? = byId(id) ?: groupFor(id)

    /** The group the rider attached to saved ride [savedRideId], with its secret and nickname. */
    fun groupFor(savedRideId: String): RideGroup? =
        store.data.groupFor(savedRideId)?.takeIf { RideGroupKey.parse(it.key) != null }

    /** The names seen in [groupId] so far, the rider's own left out. */
    fun membersSeen(groupId: String): List<String> {
        val me = byId(groupId)?.nickname.orEmpty()
        return store.data.groupMembers[groupId].orEmpty().filter { it != me }
    }

    /** Remembers the nicknames heard in [groupId]: names only, nothing else. */
    fun noteMembers(groupId: String, names: Collection<String>) = store.update { it.withMembersSeen(groupId, names) }

    /** The saved rides that carry [groupId]. */
    fun ridesOf(groupId: String): List<String> = store.data.groupLinks.filterValues { it == groupId }.keys.toList()

    /** The group already held with this [key], whatever ride or none it came from. */
    fun withKey(key: RideGroupKey): RideGroup? = store.data.groups.firstOrNull { it.key == key.code }

    /**
     * A group of its own, with a new random key: the rider is its organiser and a member, named
     * [nickname]. Nothing is sent. [name] is cleaned and cut like a nickname.
     */
    fun create(name: String, nickname: String): RideGroup {
        val group = RideGroup(
            savedId = RideGroup.newId(),
            key = RideGroupKey.random().code,
            nickname = RideGroup.cleanNickname(nickname),
            organizer = true,
            joinedAt = now(),
            name = RideGroup.cleanName(name),
        )
        store.update { it.withGroup(group) }
        return group
    }

    /**
     * Joins the group of an invite without a ride (#835): saves its key and the name the sender gave
     * it. A group already held with that key only gets the new nickname. Nothing is sent.
     */
    fun joinStandalone(key: RideGroupKey, name: String, nickname: String): RideGroup {
        val old = withKey(key)
        val group = (old ?: RideGroup(savedId = RideGroup.newId(), key = key.code, joinedAt = now()))
            .copy(
                nickname = RideGroup.cleanNickname(nickname),
                name = old?.name?.ifBlank { null } ?: RideGroup.cleanName(name),
            )
        store.update { it.withGroup(group) }
        return group
    }

    /**
     * "Ride together" from the share screen: the group of [savedRideId], created with a new random
     * key (named [name], the ride's) when the ride has none yet. The organizer is a member, named
     * [nickname]. The group is attached to the ride.
     */
    fun createOrGet(savedRideId: String, nickname: String, name: String = ""): RideGroup {
        groupFor(savedRideId)?.let { return it }
        val group = create(name, nickname)
        attach(savedRideId, group.groupId)
        return group
    }

    /** The saved ride carries [groupId]: its QR and link hold that group's key. Replaces an earlier one. */
    fun attach(savedRideId: String, groupId: String) {
        if (byId(groupId) == null) return
        store.update { it.withGroupLink(savedRideId, groupId) }
    }

    /** Detach: only the link between ride and group goes; the group stays. */
    fun detach(savedRideId: String) = store.update { it.withGroupLink(savedRideId, null) }

    /** Shows or hides the members of [groupId] on the map; local to this phone. */
    fun setOnMap(groupId: String, on: Boolean) {
        val g = store.data.groupById(groupId) ?: return
        if (g.onMap != on) store.update { it.withGroup(g.copy(onMap = on)) }
    }

    /**
     * "Make new link" (group link renewal): the organizer's group [groupId] gets a new random
     * secret, same nickname and name. The old secret is forgotten at once, so the old link, its QR
     * and every follow link made from it stop reaching this phone's group; riders must be given the
     * new link. Null when the rider is not the organizer of that group: nobody else can renew it.
     */
    fun renewGroup(groupId: String): RideGroup? {
        val old = byId(groupId)?.takeIf { it.organizer } ?: return null
        val group = old.copy(key = RideGroupKey.random().code, joinedAt = now())
        store.update { it.withGroup(group) }
        return group
    }

    /** [renewGroup] for the group saved ride [savedRideId] carries. */
    fun renew(savedRideId: String): RideGroup? = groupFor(savedRideId)?.let { renewGroup(it.groupId) }

    /**
     * Joins the group of a ride link opened for [savedRideId] (#197): a group the rider already holds
     * with that key is reused, else a new one named [name] (the ride's) is made; it replaces any
     * group the ride carried.
     */
    fun join(savedRideId: String, key: RideGroupKey, nickname: String, name: String = ""): RideGroup {
        val old = withKey(key)
        val group = (old ?: RideGroup(savedId = RideGroup.newId(), key = key.code, joinedAt = now(), name = RideGroup.cleanName(name)))
            .copy(nickname = RideGroup.cleanNickname(nickname))
        store.update { it.withGroup(group).withGroupLink(savedRideId, group.groupId) }
        return group
    }

    /** The rider is already in the group [key] for [savedRideId]: no need to ask again. */
    fun isMember(savedRideId: String, key: RideGroupKey): Boolean = groupFor(savedRideId)?.key == key.code

    /** The rider already holds the group [key]. */
    fun isMember(key: RideGroupKey): Boolean = withKey(key) != null

    /** Leaves the group saved ride [savedRideId] carries: its secret is deleted from the phone. */
    fun leave(savedRideId: String) {
        val g = groupFor(savedRideId) ?: return
        leaveGroup(g.groupId)
    }

    /** Leaves [groupId]: its secret is deleted and every ride that carried it is detached. */
    fun leaveGroup(groupId: String) {
        store.update { it.withoutGroup(groupId) }
        onLeft?.invoke(setOf(groupId))
    }

    /** Called with the ids of the groups just left, so what the phone kept about them can go too (#892). */
    var onLeft: ((Set<String>) -> Unit)? = null

    /**
     * Leaves every group of [groupIds] in one store write. Returns what was taken away, so [restore]
     * can put it back; null when the rider held none of them.
     */
    fun leaveGroups(groupIds: Set<String>): LeftGroups? {
        val d = store.data
        val gone = d.groups.withIndex().filter { it.value.savedId in groupIds }
        if (gone.isEmpty()) return null
        val ids = gone.mapTo(HashSet()) { it.value.savedId }
        val left = LeftGroups(gone, d.groupLinks.filterValues { it in ids }, d.groupMembers.filterKeys { it in ids })
        store.update { it.withoutGroups(ids) }
        onLeft?.invoke(ids)
        return left
    }

    /** Undo of [leaveGroups]: the groups come back in their places, with their keys. Sharing is not restarted. */
    fun restore(left: LeftGroups, rideIds: Set<String>? = null) = store.update { it.withGroupsRestored(left, rideIds) }

    /** Deleted rides lose their link to a group; the group itself stays (#835). */
    fun keepOnly(savedIds: Set<String>) = store.update { d -> d.copy(groupLinks = d.groupLinks.filterKeys { it in savedIds }) }

    /**
     * Moves the groups made before #835 to ids of their own, named after their ride ([rideName]).
     * Once only. True when there were groups to move, so the app can keep the Groups switch on for
     * a rider who already used ride groups.
     */
    fun migrateLegacy(rideName: (String) -> String?): Boolean {
        if (store.data.groupsMigrated) return false
        val had = store.data.groups.any { !it.savedId.startsWith(RideGroup.GROUP_PREFIX) }
        store.update { it.migrateGroups(rideName) }
        return had
    }
}
