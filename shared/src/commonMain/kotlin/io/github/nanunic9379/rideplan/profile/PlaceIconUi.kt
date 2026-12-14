package io.github.nanunic9379.rideplan.profile

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.place_icon_food
import io.github.nanunic9379.rideplan.resources.place_icon_garage
import io.github.nanunic9379.rideplan.resources.place_icon_home
import io.github.nanunic9379.rideplan.resources.place_icon_pin
import io.github.nanunic9379.rideplan.resources.place_icon_star
import io.github.nanunic9379.rideplan.resources.place_icon_viewpoint
import io.github.nanunic9379.rideplan.resources.place_icon_work
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.StringResource

/** The flat icon of a saved place (#501), for the pills and the list. */
val PlaceIcon.vector: ImageVector
    get() = when (this) {
        PlaceIcon.PIN -> AppIcons.Pin
        PlaceIcon.HOME -> AppIcons.Home
        PlaceIcon.WORK -> AppIcons.Luggage
        PlaceIcon.GARAGE -> AppIcons.Garage
        PlaceIcon.FOOD -> AppIcons.Coffee
        PlaceIcon.VIEWPOINT -> AppIcons.Landscape
        PlaceIcon.STAR -> AppIcons.Star
    }

/** The pin drawn on the map for a saved place with this icon (#501). */
val PlaceIcon.marker: ImageVector get() = PlaceMarkers.getValue(this)

private val PlaceMarkers: Map<PlaceIcon, ImageVector> by lazy {
    PlaceIcon.entries.associateWith { AppIcons.placeMarker("PlaceMarker-${it.key}", it.vector) }
}

/** The name of the icon, spoken by TalkBack. */
val PlaceIcon.label: StringResource
    get() = when (this) {
        PlaceIcon.PIN -> Res.string.place_icon_pin
        PlaceIcon.HOME -> Res.string.place_icon_home
        PlaceIcon.WORK -> Res.string.place_icon_work
        PlaceIcon.GARAGE -> Res.string.place_icon_garage
        PlaceIcon.FOOD -> Res.string.place_icon_food
        PlaceIcon.VIEWPOINT -> Res.string.place_icon_viewpoint
        PlaceIcon.STAR -> Res.string.place_icon_star
    }
