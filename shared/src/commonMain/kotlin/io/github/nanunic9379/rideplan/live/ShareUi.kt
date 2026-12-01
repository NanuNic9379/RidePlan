package io.github.nanunic9379.rideplan.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.live_share_dismiss
import io.github.nanunic9379.rideplan.resources.live_share_offline
import io.github.nanunic9379.rideplan.resources.live_share_on
import io.github.nanunic9379.rideplan.resources.live_share_start
import io.github.nanunic9379.rideplan.resources.live_share_stop
import io.github.nanunic9379.rideplan.resources.live_share_stopped_arrived
import io.github.nanunic9379.rideplan.resources.live_share_stopped_time
import io.github.nanunic9379.rideplan.resources.live_share_zone
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import org.jetbrains.compose.resources.stringResource

/**
 * "Share my position with the group" during navigation (#199): off until the rider turns it on.
 * While sharing, "Stop sharing" stays on screen with what is happening (sending, held back in a
 * private zone, no connection).
 */
@Composable
fun ShareControl(hub: LiveShareHub, savedId: String, modifier: Modifier = Modifier) {
    val status = hub.status?.takeIf { it.savedId == savedId }
    if (status == null) {
        FilledTonalButton(
            onClick = { hub.startSharing(savedId) },
            modifier = modifier.heightIn(min = 64.dp),
            shape = Radius.Control,
        ) {
            Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(24.dp))
            Text(stringResource(Res.string.live_share_start), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp))
            Switch(checked = false, onCheckedChange = null)
        }
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.large,
            modifier = modifier,
        ) {
            Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(
                        when {
                            status.inPrivateZone -> Res.string.live_share_zone
                            status.offline -> Res.string.live_share_offline
                            else -> Res.string.live_share_on
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Button(
                    onClick = { hub.stopSharing(ShareStop.BY_RIDER) },
                    modifier = Modifier.heightIn(min = 64.dp),
                    shape = Radius.Control,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text(stringResource(Res.string.live_share_stop), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

/** Sharing stopped by itself (#199): at the finish or after the maximum time. Gone with a tap. */
@Composable
fun ShareStoppedBanner(hub: LiveShareHub, modifier: Modifier = Modifier) {
    val text = when (hub.lastStop) {
        ShareStop.ARRIVED -> Res.string.live_share_stopped_arrived
        ShareStop.MAX_TIME -> Res.string.live_share_stopped_time
        else -> return
    }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = { hub.lastStop = null }, Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
                Text(stringResource(Res.string.live_share_dismiss))
            }
        }
    }
}
