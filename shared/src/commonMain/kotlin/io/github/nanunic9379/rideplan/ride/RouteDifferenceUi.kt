package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.route_diff_detail
import io.github.nanunic9379.rideplan.resources.route_diff_gpx
import io.github.nanunic9379.rideplan.resources.route_diff_hide
import io.github.nanunic9379.rideplan.resources.route_diff_never
import io.github.nanunic9379.rideplan.resources.route_diff_open_gpx
import io.github.nanunic9379.rideplan.resources.route_diff_reason_data
import io.github.nanunic9379.rideplan.resources.route_diff_reason_own_bike
import io.github.nanunic9379.rideplan.resources.route_diff_reason_sender_bike
import io.github.nanunic9379.rideplan.resources.route_diff_reason_settings
import io.github.nanunic9379.rideplan.resources.route_diff_reason_unknown
import io.github.nanunic9379.rideplan.resources.route_diff_title
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * "Your route differs from the organiser's" (#105) on the ride sheet of a ride received by link:
 * by how much, the likely reason, and the organiser's GPX file as the way to ride exactly their road.
 * [enabled]: the warning is on (Settings); [onEnabled] turns it off from here. "Hide" only hides it
 * for this ride. [openFile]: opens a GPX file; null = not offered.
 */
@Composable
fun RouteDifferenceSection(
    ride: Ride,
    enabled: Boolean,
    onEnabled: ((Boolean) -> Unit)?,
    openFile: (() -> Unit)?,
    /** The rider hid the warning for this ride: the "things to know" list drops its card. */
    onHidden: () -> Unit = {},
) {
    if (!enabled) return
    var hidden by remember(ride.sent) { mutableStateOf(false) }
    if (hidden) return
    val diff = remember(ride.sent, ride.route, ride.stops, ride.sharedOptions) { RouteDifference.of(ride) } ?: return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(AppIcons.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            Text(
                stringResource(Res.string.route_diff_title, distanceText(diff.diffKm)),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(stringResource(Res.string.route_diff_detail, distanceText(diff.ownKm), distanceText(diff.senderKm)), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(diff.reason.text), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(Res.string.route_diff_gpx), style = MaterialTheme.typography.bodySmall, color = muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (openFile != null) {
                TextButton(onClick = openFile, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(stringResource(Res.string.route_diff_open_gpx))
                }
            }
            TextButton(onClick = { hidden = true; onHidden() }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.route_diff_hide))
            }
            if (onEnabled != null) {
                TextButton(onClick = { onEnabled(false) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(stringResource(Res.string.route_diff_never))
                }
            }
        }
    }
}

/** What to tell the rider about why the route differs from the sender's. */
internal val RouteDifference.Reason.text: org.jetbrains.compose.resources.StringResource
    get() = when (this) {
        RouteDifference.Reason.OWN_SMALL_BIKE -> Res.string.route_diff_reason_own_bike
        RouteDifference.Reason.SENDER_SMALL_BIKE -> Res.string.route_diff_reason_sender_bike
        RouteDifference.Reason.SETTINGS -> Res.string.route_diff_reason_settings
        RouteDifference.Reason.ROAD_DATA -> Res.string.route_diff_reason_data
        RouteDifference.Reason.UNKNOWN -> Res.string.route_diff_reason_unknown
    }
