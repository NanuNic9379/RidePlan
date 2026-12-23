package io.github.nanunic9379.rideplan.social

import androidx.compose.runtime.Stable
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.ride.RideGroupKey

/**
 * Join and leave ride groups (#197, part of #16), one per saved ride, kept in [SocialStore]
 * (nostr.json: on this phone only, never in the backup). Nothing here goes over the network:
 * sending positions to the group is #198 and #199, which read [groupFor].
 */
@Stable
class RideGroups(private val store: SocialStore, private val now: () -> Long) {

    /** The group the rider joined for saved ride [savedRideId], with its secret and nickname. */
    fun groupFor(savedRideId: String): RideGroup? =
        store.data.groupFor(savedRideId)?.takeIf { RideGroupKey.parse(it.key) != null }

    /**
     * "Ride together" from the share screen: the group of [savedRideId], created with a new
     * random key when there is none yet. The organizer is a member, named [nickname].
     */
    fun createOrGet(savedRideId: String, nickname: String): RideGroup {
        groupFor(savedRideId)?.let { return it }
        val group = RideGroup(
            savedId = savedRideId,
            key = RideGroupKey.random().code,
            nickname = RideGroup.cleanNickname(nickname),
            organizer = true,
            joinedAt = now(),
        )
        store.update { it.withGroup(group) }
        return group
    }

    /**
     * "Make new link" (group link renewal): the organizer's group of [savedRideId] gets a new random
     * secret, same nickname. The old secret is forgotten at once, so the old link, its QR and every
     * follow link made from it stop reaching this phone's group; riders must be given the new link.
     * Null when the rider is not the organizer of a group of that ride: nobody else can renew it.
     */
    fun renew(savedRideId: String): RideGroup? {
        val old = groupFor(savedRideId)?.takeIf { it.organizer } ?: return null
        val group = old.copy(key = RideGroupKey.random().code, joinedAt = now())
        store.update { it.withGroup(group) }
        return group
    }

    /** Joins the group of a link opened for [savedRideId] (replaces any earlier group of that ride). */
    fun join(savedRideId: String, key: RideGroupKey, nickname: String): RideGroup {
        val old = groupFor(savedRideId)
        val group = RideGroup(
            savedId = savedRideId,
            key = key.code,
            nickname = RideGroup.cleanNickname(nickname),
            organizer = old?.organizer == true && old.key == key.code,
            joinedAt = now(),
        )
        store.update { it.withGroup(group) }
        return group
    }

    /** The rider is already in the group [key] for [savedRideId]: no need to ask again. */
    fun isMember(savedRideId: String, key: RideGroupKey): Boolean = groupFor(savedRideId)?.key == key.code

    /** Leaves the group of [savedRideId]: its secret is deleted from the phone. */
    fun leave(savedRideId: String) = store.update { it.withoutGroup(savedRideId) }

    /** Groups of rides no longer saved are left too. */
    fun keepOnly(savedIds: Set<String>) = store.update { d -> d.copy(groups = d.groups.filter { it.savedId in savedIds }) }
}
