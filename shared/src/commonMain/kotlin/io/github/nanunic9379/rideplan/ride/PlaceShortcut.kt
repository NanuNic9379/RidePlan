package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SavedPlace

/**
 * "Go to" a saved place from outside the app (#755): a launcher shortcut or a tile of the home screen widget.
 * The intent carries only the place id, never the name or the coordinates; the app looks the place up when it is
 * tapped. The launcher keeps the label of a shortcut, so that is the one thing that leaves the app, and only while
 * the rider has turned "Launcher shortcuts" on.
 */
object PlaceShortcut {
    const val ID_PREFIX = "place-"

    /** The action of every intent that asks for a quick trip to a place. */
    const val ACTION = "io.github.nanunic9379.rideplan.GO_TO_PLACE"
    const val EXTRA_PLACE_ID = "place_id"

    /** Dynamic shortcuts: the launcher menu shows 4. */
    const val DYNAMIC = SavedPlace.QUICK

    fun shortcutId(placeId: String): String = ID_PREFIX + placeId

    /** The place id a shortcut id stands for; null for any other shortcut. */
    fun placeIdOf(shortcutId: String?): String? =
        shortcutId?.takeIf { it.startsWith(ID_PREFIX) }?.removePrefix(ID_PREFIX)?.takeIf { it.isNotBlank() }

    /** What a tapped intent leads to. */
    sealed interface Target {
        /** The intent has no place id: it is not one of ours. */
        data object None : Target

        /** "Saved places" is off in Settings: nothing starts. */
        data object Off : Target

        /** The place was deleted: the app opens the Saved places list and says so. */
        data object Missing : Target
        data class Open(val place: SavedPlace) : Target
    }

    /** Looks up the place named by [placeId] (the intent's extra) among [places]; [enabled] is the "Go to" switch. */
    fun resolve(placeId: String?, places: List<SavedPlace>, enabled: Boolean): Target {
        if (placeId.isNullOrBlank()) return Target.None
        if (!enabled) return Target.Off
        return places.firstOrNull { it.id == placeId }?.let(Target::Open) ?: Target.Missing
    }

    /** A shortcut as the app wants the launcher to hold it. */
    data class Entry(val shortcutId: String, val label: String, val icon: String)

    private fun entry(place: SavedPlace) = Entry(shortcutId(place.id), place.name, place.icon)

    /** The dynamic shortcuts for [places]: the first 4 in the order of the Home row; none when [enabled] is off. */
    fun dynamic(places: List<SavedPlace>, enabled: Boolean): List<Entry> =
        if (enabled) places.take(DYNAMIC).map(::entry) else emptyList()

    /**
     * What to do with the launcher after the places or the switches changed.
     * [dynamic]: the whole new list, or null when it is as before. [refresh]: pinned shortcuts to enable and
     * update with the current label and pin. [deleted] / [off]: pinned shortcuts to disable, with the message
     * of their reason.
     */
    data class Sync(val dynamic: List<Entry>?, val refresh: List<Entry>, val deleted: List<String>, val off: List<String>) {
        val isEmpty: Boolean get() = dynamic == null && refresh.isEmpty() && deleted.isEmpty() && off.isEmpty()
    }

    /**
     * The difference between what the launcher holds and what [places] ask for.
     * [known]: what this run last pushed for each shortcut id (null value: disabled by this run); a missing key
     * means unknown (first run), which is pushed once. Nothing stored in the launcher is trusted.
     * [pinnedIds]: ids of the pinned shortcuts as the launcher reports them (place ones are picked here).
     * [lastDynamic]: the dynamic list this run last pushed, null at the first run.
     */
    fun sync(
        places: List<SavedPlace>,
        enabled: Boolean,
        pinnedIds: List<String>,
        known: Map<String, Entry?>,
        lastDynamic: List<Entry>?,
    ): Sync {
        val wanted = dynamic(places, enabled)
        val byId = places.associateBy { it.id }
        val refresh = mutableListOf<Entry>()
        val deleted = mutableListOf<String>()
        val off = mutableListOf<String>()
        // Disabled by this run already: do not disable again (the launcher would show the message twice).
        fun stillEnabled(id: String) = !known.containsKey(id) || known[id] != null
        for (shortcutId in pinnedIds) {
            val placeId = placeIdOf(shortcutId) ?: continue
            val place = byId[placeId]
            when {
                place == null -> if (stillEnabled(shortcutId)) deleted += shortcutId
                !enabled -> if (stillEnabled(shortcutId)) off += shortcutId
                else -> entry(place).let { if (known[shortcutId] != it) refresh += it }
            }
        }
        return Sync(wanted.takeIf { it != lastDynamic }, refresh, deleted, off)
    }
}
