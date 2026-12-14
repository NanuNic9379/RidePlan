package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PlanDraft
import kotlinx.serialization.Serializable

/**
 * A place the rider goes to often (#170): home, work. Unlike a private zone it keeps the exact
 * coordinates, since navigation has to arrive there. It lives only in the profile on the phone:
 * never in a shared ride, a link, a log line or a report.
 */
@Serializable
data class SavedPlace(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    /**
     * The pin the rider picked (#501), as the [PlaceIcon.key]. A text key, not an enum, so a place
     * saved before icons existed (no key: [PlaceIcon.PIN]) or by a newer version still loads.
     */
    val icon: String = PlaceIcon.PIN.key,
) {
    val point: LatLon get() = LatLon(lat, lon)

    /** The icon of the pin; an unknown key reads as the plain pin. */
    val pin: PlaceIcon get() = PlaceIcon.of(icon)

    companion object {
        const val MAX_NAME = 30

        /** Places kept; the quick row is meant for a few. */
        const val MAX_PLACES = 12

        /** Places in the Explore row, in the order the rider saved them. */
        const val QUICK = 4

        /** A place with a clean name; a blank one falls back to [defaultName]. */
        fun of(id: String, name: String, point: LatLon, defaultName: String, icon: PlaceIcon = PlaceIcon.PIN): SavedPlace =
            SavedPlace(id, name.trim().take(MAX_NAME).ifBlank { defaultName }, point.lat, point.lon, icon.key)
    }
}

/**
 * The small set of pins a saved place can wear (#501): on the map and in the list the rider
 * knows a place by its icon before reading its name. [key] is what the profile stores.
 */
enum class PlaceIcon(val key: String) {
    PIN("pin"),
    HOME("home"),
    WORK("work"),
    GARAGE("garage"),
    FOOD("food"),
    VIEWPOINT("viewpoint"),
    STAR("star");

    companion object {
        /** The icon stored under [key]; the plain pin when the key is unknown or missing. */
        fun of(key: String?): PlaceIcon = entries.firstOrNull { it.key == key } ?: PIN
    }
}

/** What "Go to" does with a saved place (#170). */
object QuickTrip {
    /**
     * The trip from [here] to [place]: a two-point plan. Nothing in it is saved to the rides;
     * the riding mode is fixed by the caller (Fast).
     */
    fun draft(here: LatLon, place: SavedPlace): PlanDraft =
        PlanDraft().withStartHere(here).withPlace(place.name, place.point)

    /** The places shown in the Explore row: none when the switch is off. */
    fun row(places: List<SavedPlace>, enabled: Boolean): List<SavedPlace> =
        if (enabled) places.take(SavedPlace.QUICK) else emptyList()
}
