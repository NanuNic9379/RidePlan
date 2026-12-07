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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.live_menu_close
import io.github.nanunic9379.rideplan.resources.live_menu_desc
import io.github.nanunic9379.rideplan.resources.live_riders_list
import io.github.nanunic9379.rideplan.resources.live_show_everyone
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

/**
 * The live-share controls folded into one button (#406): a group icon with how many riders are on
 * the map. Filled while the rider shares or the menu is open; a tap opens [LiveSharePanel].
 */
@Composable
fun LiveShareMenuButton(riders: Int, sharing: Boolean, expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(if (expanded) Res.string.live_menu_close else Res.string.live_menu_desc, riders)
    val mod = modifier.heightIn(min = 64.dp).semantics { contentDescription = description }
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(28.dp))
        Text("$riders", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
    }
    if (sharing || expanded) Button(onClick = onClick, modifier = mod, shape = Radius.Control, content = content)
    else FilledTonalButton(onClick = onClick, modifier = mod, shape = Radius.Control, content = content)
}

/**
 * What the menu of [LiveShareMenuButton] shows when open: the share switch with its status, "Show
 * everyone" (the map keeps all riders and you in view until it is moved by hand) and the riders list.
 */
@Composable
fun LiveSharePanel(
    hub: LiveShareHub?,
    savedId: String?,
    showingEveryone: Boolean,
    canShowEveryone: Boolean,
    onToggleEveryone: () -> Unit,
    onOpenList: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hub != null && savedId != null) ShareControl(hub, savedId, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canShowEveryone) {
                val mod = Modifier.weight(1f).heightIn(min = 64.dp)
                val label: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    Text(stringResource(Res.string.live_show_everyone), style = MaterialTheme.typography.titleMedium)
                }
                if (showingEveryone) Button(onClick = onToggleEveryone, modifier = mod, shape = Radius.Control, content = label)
                else FilledTonalButton(onClick = onToggleEveryone, modifier = mod, shape = Radius.Control, content = label)
            }
            if (onOpenList != null) {
                FilledTonalButton(onClick = onOpenList, modifier = Modifier.weight(1f).heightIn(min = 64.dp), shape = Radius.Control) {
                    Text(stringResource(Res.string.live_riders_list), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
