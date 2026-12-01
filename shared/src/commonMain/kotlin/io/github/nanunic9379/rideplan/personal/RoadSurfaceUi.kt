package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.RoadSurface
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.surface_damp
import io.github.nanunic9379.rideplan.resources.surface_dry
import io.github.nanunic9379.rideplan.resources.surface_mixed
import io.github.nanunic9379.rideplan.resources.surface_title
import io.github.nanunic9379.rideplan.resources.surface_unknown
import io.github.nanunic9379.rideplan.resources.surface_wet
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The options in the order shown; null is "Not specified", last so a stray tap lands on a real answer less often. */
private val SurfaceOptions: List<RoadSurface?> = RoadSurface.entries + null

/** The words for a road surface; null is "Not specified". */
fun surfaceText(surface: RoadSurface?): StringResource = when (surface) {
    RoadSurface.DRY -> Res.string.surface_dry
    RoadSurface.DAMP -> Res.string.surface_damp
    RoadSurface.WET -> Res.string.surface_wet
    RoadSurface.MIXED -> Res.string.surface_mixed
    null -> Res.string.surface_unknown
}

/**
 * The road surface of an outing (#296 D1): one tap, cells of at least [minCellHeight]. Only the
 * rider says it; "Not specified" is the default and nothing is ever guessed. It stays on the phone
 * and in the backup, never in a shared ride.
 */
@Composable
fun RoadSurfacePicker(
    selected: RoadSurface?,
    modifier: Modifier = Modifier,
    minCellHeight: Dp = Touch.Min,
    onSelect: (RoadSurface?) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(Res.string.surface_title))
        ChoiceGrid(
            SurfaceOptions.map { stringResource(surfaceText(it)) },
            SurfaceOptions.indexOf(selected),
            minCellHeight = minCellHeight,
        ) { i -> onSelect(SurfaceOptions[i]) }
    }
}
