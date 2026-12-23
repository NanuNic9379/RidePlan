package io.github.nanunic9379.rideplan.widget

import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.SavedPlace
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One saved place as the home screen widget knows it (#755): the id the tap carries, the name and the
 * pin the rider picked. Never the coordinates: the app looks the place up when the tile is tapped.
 */
@Serializable
data class WidgetPlace(val id: String, val name: String, val icon: String)

/**
 * The saved places the launcher widgets read (#755): a private preferences entry of its own, outside every backup,
 * written only while a widget is placed. [enabled] is the rider's "Go to" switch (`quickPlaces`): off, there are no
 * names in it at all. [hideAll] is "Hide data on home screen widgets": it hides names like the per-widget switch.
 */
@Serializable
data class WidgetPlaces(
    val version: Int = 1,
    val enabled: Boolean = false,
    val hideAll: Boolean = false,
    val places: List<WidgetPlace> = emptyList(),
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

        fun decode(text: String?): WidgetPlaces? {
            if (text.isNullOrBlank()) return null
            return runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
        }

        /** From the profile, in the order of the Home row; with the switch off no place is kept. */
        fun from(data: ProfileData): WidgetPlaces {
            val on = data.settings.quickPlaces
            return WidgetPlaces(
                enabled = on,
                hideAll = data.settings.widgetHideSensitive,
                places = if (on) data.places.take(SavedPlace.MAX_PLACES).map { WidgetPlace(it.id, it.name, it.icon) } else emptyList(),
            )
        }
    }
}

/** What a slot of a Custom widget asks for in the "Places" group of the picker. */
sealed interface WidgetPlaceSlot {
    /** The first place not already on the widget. */
    data object Next : WidgetPlaceSlot

    /** This place; if it was deleted meanwhile the slot falls back to the next free one. */
    data class Named(val placeId: String) : WidgetPlaceSlot
}

object WidgetPlaceSlots {
    const val PREFIX = "place:"

    /** The saved text of a slot that names [placeId]. */
    fun slotId(placeId: String): String = PREFIX + placeId

    /** null: not a place slot (a number, or an id this version does not know). */
    fun parse(slotId: String): WidgetPlaceSlot? = when {
        slotId == WidgetSlot.PLACE_NEXT.id -> WidgetPlaceSlot.Next
        slotId.startsWith(PREFIX) && slotId.length > PREFIX.length -> WidgetPlaceSlot.Named(slotId.removePrefix(PREFIX))
        else -> null
    }

    fun isPlace(slotId: String): Boolean = parse(slotId) != null
}

/** Which place each tile shows, and how many tiles a size holds (#755). */
object WidgetPlaceLayout {
    /** Tiles of a widget of [size]: 1, 3, 3, 6, 9, and 12 at 4x4 (one more row). */
    fun cap(size: WidgetSize): Int = size.maxSlots

    /** The Places preset: the first [cap] places in the order of the Home row. */
    fun forPreset(places: List<WidgetPlace>, size: WidgetSize): List<WidgetPlace> = places.take(cap(size))

    /** One entry per slot: null for a slot that is not a place, else the place it shows, null inside [Resolved] when none is left. */
    class Resolved(val place: WidgetPlace?)

    /**
     * The places of the first [cap] slots of a Custom widget. A named place keeps its tile; "next" and a named
     * place that was deleted take the first place that no other tile shows, in the order of the Home row, so no place
     * appears twice. A place shown twice by name is shown once; the second slot behaves as "next".
     */
    fun resolve(slotIds: List<String>, places: List<WidgetPlace>, size: WidgetSize): List<Resolved?> {
        val slots = slotIds.take(cap(size)).map { WidgetPlaceSlots.parse(it) }
        val byId = places.associateBy { it.id }
        val used = mutableSetOf<String>()
        val out = arrayOfNulls<Resolved>(slots.size)
        // Named places first, so a "next" slot before them never takes their place.
        slots.forEachIndexed { i, slot ->
            if (slot is WidgetPlaceSlot.Named) byId[slot.placeId]?.takeIf { used.add(it.id) }?.let { out[i] = Resolved(it) }
        }
        slots.forEachIndexed { i, slot ->
            if (slot != null && out[i] == null) out[i] = Resolved(places.firstOrNull { used.add(it.id) })
        }
        return out.toList()
    }

    /** The label of a tile when names are hidden: "Place 3"-style numbering starts at 1. */
    fun number(index: Int): Int = index + 1
}
