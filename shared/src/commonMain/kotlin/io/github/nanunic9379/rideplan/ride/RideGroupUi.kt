package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.personal.shareKey
import io.github.nanunic9379.rideplan.personal.storedShareKey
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.rememberCoroutineScope
import io.github.nanunic9379.rideplan.personal.PlatformActions
import io.github.nanunic9379.rideplan.personal.savedRideLink
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.launch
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
import io.github.nanunic9379.rideplan.resources.group_link_give
import io.github.nanunic9379.rideplan.resources.group_link_keep
import io.github.nanunic9379.rideplan.resources.group_link_make
import io.github.nanunic9379.rideplan.resources.group_link_old
import io.github.nanunic9379.rideplan.resources.group_link_sheet_title
import io.github.nanunic9379.rideplan.resources.group_link_text
import io.github.nanunic9379.rideplan.resources.group_link_title
import io.github.nanunic9379.rideplan.resources.group_link_ask
import io.github.nanunic9379.rideplan.resources.group_join_text
import io.github.nanunic9379.rideplan.resources.group_join_title
import io.github.nanunic9379.rideplan.resources.group_change_linked_now
import io.github.nanunic9379.rideplan.resources.group_change_note
import io.github.nanunic9379.rideplan.resources.group_change_title
import io.github.nanunic9379.rideplan.resources.group_change_use
import io.github.nanunic9379.rideplan.resources.group_new_option
import io.github.nanunic9379.rideplan.resources.group_pick_which
import io.github.nanunic9379.rideplan.resources.groups_people
import io.github.nanunic9379.rideplan.live.GroupBadge
import androidx.compose.foundation.clickable
import androidx.compose.material3.RadioButton
import org.jetbrains.compose.resources.pluralStringResource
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
 * With a [choice] (#973) the ride is attached to that group, or to a new one, replacing its earlier link.
 */
internal fun groupKeyToShare(
    groups: RideGroups?, savedId: String?, together: Boolean, nickname: String, rideName: String = "",
    choice: GroupChoice? = null,
): RideGroupKey? {
    if (!together || groups == null || savedId == null) return null
    when (choice) {
        is GroupChoice.Existing -> if (groups.byId(choice.groupId) != null) {
            groups.attach(savedId, choice.groupId)
            return groups.byId(choice.groupId)?.groupKey
        }
        GroupChoice.New -> {
            val group = groups.create(rideName, nickname)
            groups.attach(savedId, group.groupId)
            return group.groupKey
        }
        null -> {}
    }
    return groups.createOrGet(savedId, nickname, rideName).groupKey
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
fun RideGroupCard(group: RideGroup, onLeave: () -> Unit, onRenew: (() -> Unit)? = null) {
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
            // The organiser's "Group link" section: only with its switch in Settings on.
            if (onRenew != null) GroupLinkSection(onRenew, Modifier.padding(top = 8.dp, end = 8.dp))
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

/** "Group link" on the organiser's group card: what the link does, and the way to make a new one. */
@Composable
internal fun GroupLinkSection(onRenew: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(Res.string.group_link_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(Res.string.group_link_text), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onRenew, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control, colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
            Text(stringResource(Res.string.group_link_make))
        }
    }
}

/** What a new link does, in three plain lines, with one button to go on and one to stay as it is. */
@Composable
internal fun RenewLinkSheetContent(onMake: () -> Unit, onKeep: () -> Unit, identity: ShareIdentity? = null) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(Res.string.group_link_sheet_title), style = MaterialTheme.typography.titleLarge)
        for (line in listOf(Res.string.group_link_old, Res.string.group_link_give, Res.string.group_link_ask)) {
            Text(stringResource(line), style = MaterialTheme.typography.bodyLarge)
        }
        identity?.let { NicknameNote(it) }
        Button(onClick = onMake, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
            Text(stringResource(Res.string.group_link_make))
        }
        TextButton(onClick = onKeep, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.group_link_keep))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RenewLinkSheet(onMake: () -> Unit, onKeep: () -> Unit, identity: ShareIdentity? = null) {
    ModalBottomSheet(onDismissRequest = onKeep, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        RenewLinkSheetContent(onMake, onKeep, identity)
    }
}

/**
 * The whole "Make new link" flow for the saved ride [saved] (null = closed): the sheet that says what
 * happens; on "Make new link" the riders still on the old link are told it was renewed (best effort,
 * through the live-sharing hub: same relays and proxy), the group gets a new key and the QR of the
 * ride with the new link opens at once, with the share button. [onClose] runs when it is over.
 */
@Composable
internal fun GroupLinkRenewalHost(
    store: ProfileStore,
    rides: RideScreenState,
    actions: ImportActions?,
    platform: PlatformActions?,
    saved: SavedRide?,
    onClose: () -> Unit,
) {
    var qr by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val groups = platform?.nostr?.groups
    val identity = store.data.shareIdentity(platform.shareKey(), platform.storedShareKey())
    if (saved != null && qr == null && groups != null) {
        RenewLinkSheet(
            onKeep = onClose,
            identity = identity,
            onMake = {
                val old = groups.groupFor(saved.id)
                val renewed = groups.renew(saved.id)
                if (old != null && renewed != null) {
                    // The notice is sealed with the old key, so it goes on after the key is replaced.
                    platform.roomShare?.hub?.let { hub -> scope.launch { runCatching { hub.announceRenewal(old) } } }
                    val out = SharePreview.of(saved.toRide(), store.data.privateZones, trimEnds = true).ride
                        .stampedFor(identity)
                    qr = savedRideLink(store, rides, saved, out, renewed.groupKey)
                } else onClose()
            },
        )
    }
    qr?.let { link -> QrDialog(link, actions?.shareText, onDismiss = { qr = null; onClose() }) }
}

/** The organiser's group card with its "Group link" section, and the confirmation sheet under it (screenshot tests). */
@Composable
fun GroupLinkRenewalPreview() {
    val group = RideGroup("preview", RideGroupKey.of(ByteArray(RideGroupKey.SIZE) { it.toByte() }).code, "Anna", organizer = true)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        RideGroupCard(group, onLeave = {}, onRenew = {})
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = Radius.Sheet) {
            RenewLinkSheetContent(onMake = {}, onKeep = {})
        }
    }
}

/**
 * "Ride together" with groups the rider already has (#973): one row per group (name, how many are in
 * it) and "New group", single choice. The note says what the ride's earlier group loses.
 */
@Composable
internal fun ExistingGroupChoice(
    options: List<GroupOption>,
    choice: GroupChoice,
    attachedId: String?,
    attachedName: String?,
    onChoice: (GroupChoice) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(Res.string.group_pick_which), style = MaterialTheme.typography.titleSmall)
        options.forEach { o ->
            GroupChoiceRow(o.name, pluralStringResource(Res.plurals.groups_people, o.people, o.people), choice == GroupChoice.Existing(o.id)) {
                onChoice(GroupChoice.Existing(o.id))
            }
        }
        GroupChoiceRow(stringResource(Res.string.group_new_option), null, choice == GroupChoice.New) { onChoice(GroupChoice.New) }
        if (attachedName != null && leavesGroup(attachedId, choice)) {
            Text(
                stringResource(Res.string.group_change_note, attachedName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GroupChoiceRow(title: String, sub: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Min).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * "Change group" on a ride that has one (#973): the groups to pick from, the current one marked, what
 * the old group loses, and the way to go on. Uses the same attach as Groups, "Link a ride".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChangeGroupSheet(options: List<GroupOption>, currentId: String, onUse: (String) -> Unit, onDismiss: () -> Unit) {
    val current = options.firstOrNull { it.id == currentId }
    var picked by remember { mutableStateOf(currentId) }
    val pickedName = options.firstOrNull { it.id == picked }?.name.orEmpty()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(Res.string.group_change_title), style = MaterialTheme.typography.titleLarge)
            options.forEach { o ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Touch.Glove).clickable { picked = o.id },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadioButton(selected = picked == o.id, onClick = null)
                    GroupBadge(o.id, o.name, 36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(o.name, style = MaterialTheme.typography.bodyLarge)
                        val people = pluralStringResource(Res.plurals.groups_people, o.people, o.people)
                        Text(
                            if (o.id == currentId) people + " · " + stringResource(Res.string.group_change_linked_now) else people,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (current != null) Text(stringResource(Res.string.group_change_note, current.name), style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = { onUse(picked) },
                enabled = picked != currentId,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.group_change_use, pickedName)) }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.route_cancel))
            }
        }
    }
}

/** The groups the rider already has as options (#973), newest first; empty when the switch is off or there are none. */
@Composable
internal fun groupOptionsOf(groups: RideGroups?, offer: Boolean): List<GroupOption> {
    if (!offer || groups == null) return emptyList()
    return groups.all().map { GroupOption(it.groupId, io.github.nanunic9379.rideplan.live.groupTitle(it), io.github.nanunic9379.rideplan.personal.peopleIn(groups, it.groupId)) }
}
