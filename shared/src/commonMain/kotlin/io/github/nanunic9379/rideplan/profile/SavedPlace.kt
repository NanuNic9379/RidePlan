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
) {
    val point: LatLon get() = LatLon(lat, lon)

    companion object {
        const val MAX_NAME = 30

        /** Places kept; the quick row is meant for a few. */
        const val MAX_PLACES = 12

        /** Places in the Explore row, in the order the rider saved them. */
        const val QUICK = 4

        /** A place with a clean name; a blank one falls back to [defaultName]. */
        fun of(id: String, name: String, point: LatLon, defaultName: String): SavedPlace =
            SavedPlace(id, name.trim().take(MAX_NAME).ifBlank { defaultName }, point.lat, point.lon)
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
