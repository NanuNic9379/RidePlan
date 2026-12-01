package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.group_join
import io.github.nanunic9379.rideplan.resources.group_join_text
import io.github.nanunic9379.rideplan.resources.group_join_title
import io.github.nanunic9379.rideplan.resources.group_leave
import io.github.nanunic9379.rideplan.resources.group_leave_text
import io.github.nanunic9379.rideplan.resources.group_leave_title
import io.github.nanunic9379.rideplan.resources.group_member
import io.github.nanunic9379.rideplan.resources.group_member_unnamed
import io.github.nanunic9379.rideplan.resources.group_nickname
import io.github.nanunic9379.rideplan.resources.group_not_now
import io.github.nanunic9379.rideplan.resources.group_ride_together
import io.github.nanunic9379.rideplan.resources.group_ride_together_hint
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.social.RideGroups
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import org.jetbrains.compose.resources.stringResource

/**
 * The group key to put in a shared link (#197): the ride's group, created on the first
 * "Ride together"; null when the rider did not choose it or groups are not available here.
 */
internal fun groupKeyToShare(groups: RideGroups?, savedId: String?, together: Boolean, nickname: String): RideGroupKey? {
    if (!together || groups == null || savedId == null) return null
    return groups.createOrGet(savedId, nickname).groupKey
}

/** "Ride together" in the share dialog (#197): the QR and link then carry the group key. */
@Composable
internal fun RideTogetherOption(checked: Boolean, onChange: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ShareOption(stringResource(Res.string.group_ride_together), checked, onChange)
        Text(
            stringResource(Res.string.group_ride_together_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A link with a ride group was opened (#197): join it? The name the others will see starts as
 * the profile name and can be changed. Nothing is sent anywhere by joining.
 */
@Composable
fun JoinGroupDialog(key: RideGroupKey, defaultNickname: String, onJoin: (nickname: String) -> Unit, onDismiss: () -> Unit) {
    var nickname by remember { mutableStateOf(defaultNickname) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Group, contentDescription = null) },
        title = { Text(stringResource(Res.string.group_join_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.group_join_text, key.displayId), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it.take(RideGroup.MAX_NICKNAME) },
                    label = { Text(stringResource(Res.string.group_nickname)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onJoin(nickname) }, shape = Radius.Control) { Text(stringResource(Res.string.group_join)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.group_not_now)) } },
    )
}

/** On the ride's page (#197): the group the rider is in, and the way out (the key is deleted). */
@Composable
fun RideGroupCard(group: RideGroup, onLeave: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    val displayId = remember(group.key) { group.groupKey.displayId }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top, modifier = Modifier.padding(end = 8.dp)) {
                Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(24.dp))
                Text(
                    if (group.nickname.isBlank()) stringResource(Res.string.group_member_unnamed, displayId)
                    else stringResource(Res.string.group_member, displayId, group.nickname),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            TextButton(onClick = { asking = true }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(Res.string.group_leave))
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(Res.string.group_leave_title)) },
        text = { Text(stringResource(Res.string.group_leave_text)) },
        confirmButton = {
            TextButton(onClick = { asking = false; onLeave() }) { Text(stringResource(Res.string.group_leave)) }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(Res.string.route_cancel)) } },
    )
}
