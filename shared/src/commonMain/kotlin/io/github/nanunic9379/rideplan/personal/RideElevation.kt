package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.elevation_gain_label
import io.github.nanunic9379.rideplan.resources.elevation_max_label
import io.github.nanunic9379.rideplan.ride.Elevation
import io.github.nanunic9379.rideplan.ride.ElevationStats
import org.jetbrains.compose.resources.stringResource

/**
 * Elevation gain and highest point of a ride (#84): what the platform's DEM tiles on the phone say
 * about the whole route, or null when any part of it is not covered (nothing is shown then), the rider
 * turned the numbers off, or the ride has no real road shape. Nothing is downloaded from here.
 */
@Composable
internal fun rememberRideElevation(settings: AppSettings, saved: SavedRide, platform: PlatformActions?): ElevationStats? {
    val actions = platform?.elevation
    val on = actions != null && settings.elevationOnSheet && saved.hasRoadShape
    val stats by produceState<ElevationStats?>(null, saved.id, saved.routeShape, saved.track.size, on) {
        value = if (on && actions != null) actions.stats(saved.shape) else null
    }
    return stats.takeIf { on }
}

/** The two figures next to the distance and the time of a ride. */
@Composable
internal fun ElevationTiles(stats: ElevationStats) {
    val imperial = LocalUnits.current == Units.MILES
    val language = androidx.compose.ui.text.intl.Locale.current.language
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile(Elevation.gainText(stats.gainM, imperial, language), stringResource(Res.string.elevation_gain_label), Modifier.weight(1f))
        StatTile(Elevation.lengthText(stats.maxM, imperial, language), stringResource(Res.string.elevation_max_label), Modifier.weight(1f))
    }
}
