package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/** The kinds of pin that can be tapped on the map (#401). */
internal enum class PinKind(val layerId: String) {
    FUEL("poi-fuel-markers"),
    CHARGING("poi-charging-markers"),
    VIEWPOINT("poi-viewpoint-markers"),
    SPEED_CAMERA("poi-speed-camera-markers"),
    /** A saved place of the rider (#501); one layer per icon, so its layer ids add the icon key. */
    SAVED_PLACE("saved-place-markers"),
}

/** A tapped pin: where it is and what the tile says about it. */
internal data class MapPin(val kind: PinKind, val point: LatLon, val name: String?, val brand: String?) {
    /** The name to show, falling back to the brand; null when the tile has neither. */
    val title: String? get() = MapPinInfo.title(name, brand)
}

internal object MapPinInfo {
    fun kindOf(layerId: String): PinKind? = PinKind.entries.firstOrNull { it.layerId == layerId }

    /** Name first, then brand; blank values do not count. */
    fun title(name: String?, brand: String?): String? =
        name?.trim()?.takeIf { it.isNotEmpty() } ?: brand?.trim()?.takeIf { it.isNotEmpty() }

    /** Straight-line distance in metres from the rider, null when there is no position. */
    fun distanceM(from: LatLon?, to: LatLon): Double? = from?.let { distanceKm(it, to) * 1000.0 }

    /** "450 m" or "12 km": null when the rider's position is not known. */
    fun distanceText(from: LatLon?, to: LatLon, units: Units, comma: Boolean): String? =
        distanceM(from, to)?.let { Measures.shortDistance(it, units, comma) }

    /** Under this distance "x m away" only looks broken: the place sheet leaves the line out (#589). */
    const val NEAR_M = 50.0

    /** Like [distanceText], but null when the rider is closer than [NEAR_M]. */
    fun awayText(from: LatLon?, to: LatLon, units: Units, comma: Boolean): String? =
        distanceM(from, to)?.takeIf { it >= NEAR_M }?.let { Measures.shortDistance(it, units, comma) }
}
