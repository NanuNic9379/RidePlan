package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SavedRide

/**
 * Home-screen shortcut of one saved ride (#170). The shortcut carries only the ride id (never
 * coordinates) and the name the rider chose; the app looks the ride up when it is tapped.
 */
object RideShortcut {
    const val ID_PREFIX = "ride-"

    /** Launcher shortcut id of [rideId]. */
    fun shortcutId(rideId: String): String = ID_PREFIX + rideId

    /** The ride id a shortcut id stands for; null for any other shortcut. */
    fun rideIdOf(shortcutId: String?): String? =
        shortcutId?.takeIf { it.startsWith(ID_PREFIX) }?.removePrefix(ID_PREFIX)?.takeIf { it.isNotBlank() }

    /** What a tapped shortcut leads to. */
    sealed interface Target {
        /** The intent has no ride id: it is not one of ours. */
        data object None : Target
        data class Open(val ride: SavedRide) : Target
        /** The ride was deleted: the app shows the Rides list and says so. */
        data object Missing : Target
    }

    /** Looks up the ride named by [rideId] (the intent's extra) among [rides]. */
    fun resolve(rideId: String?, rides: List<SavedRide>): Target {
        if (rideId.isNullOrBlank()) return Target.None
        return rides.firstOrNull { it.id == rideId }?.let(Target::Open) ?: Target.Missing
    }

    /** A pinned shortcut as the launcher holds it. */
    data class Pinned(val shortcutId: String, val label: String)

    /** What to do with the pinned ride shortcuts after the saved rides changed. */
    data class Sync(val disable: List<String>, val rename: List<Pinned>)

    /**
     * Pinned shortcuts of deleted rides are disabled; those of renamed rides get the new name.
     * A ride without a name of its own keeps the label it was pinned with.
     */
    fun sync(pinned: List<Pinned>, rides: List<SavedRide>): Sync {
        val byId = rides.associateBy { it.id }
        val disable = mutableListOf<String>()
        val rename = mutableListOf<Pinned>()
        for (shortcut in pinned) {
            val id = rideIdOf(shortcut.shortcutId) ?: continue
            val ride = byId[id]
            if (ride == null) {
                disable += shortcut.shortcutId
                continue
            }
            val name = ride.name?.trim()?.takeIf { it.isNotEmpty() }
            if (name != null && name != shortcut.label) rename += Pinned(shortcut.shortcutId, name)
        }
        return Sync(disable, rename)
    }
}
