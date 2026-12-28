package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.near_stop_go
import io.github.nanunic9379.rideplan.resources.near_stop_next
import io.github.nanunic9379.rideplan.resources.near_stop_next_unnamed
import io.github.nanunic9379.rideplan.resources.near_stop_not_yet
import io.github.nanunic9379.rideplan.resources.near_stop_reached
import io.github.nanunic9379.rideplan.resources.near_stop_reached_unnamed
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/** The countdown by a stop (#1001): where guidance goes next, with "Not yet" and "Go now" for gloved hands. */
@Composable
fun NearStopCard(near: NearStop, onNotYet: () -> Unit, onGo: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // The seconds are for the eye: read aloud one by one they would cover the turns.
                Box(Modifier.size(64.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { near.secondsLeft * 1000f / NearStopCountdown.COUNT_MS },
                        modifier = Modifier.size(64.dp),
                        strokeWidth = 6.dp,
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Text(near.secondsLeft.toString(), style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        near.next?.let { stringResource(Res.string.near_stop_next, it.substringBefore(',')) } ?: stringResource(Res.string.near_stop_next_unnamed),
                        style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        near.mark.stop.name?.let { stringResource(Res.string.near_stop_reached, it.substringBefore(',')) }
                            ?: stringResource(Res.string.near_stop_reached_unnamed),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onNotYet, Modifier.weight(1f).heightIn(min = Touch.Glove), shape = Radius.Control) {
                    Text(stringResource(Res.string.near_stop_not_yet), textAlign = TextAlign.Center)
                }
                Button(onGo, Modifier.weight(1f).heightIn(min = Touch.Glove), shape = Radius.Control) {
                    Text(stringResource(Res.string.near_stop_go), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** The card with example data, for the screenshot tests. */
@Composable
fun NearStopCardPreview() {
    val stop = Stop("Vieste", LatLon(41.882, 16.171))
    NearStopCard(NearStop(StopMark(2, stop, 1000.0, arrival = true, finish = false), 180.0, 42, "Peschici"), {}, {})
}
