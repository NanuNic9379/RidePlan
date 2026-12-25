package io.github.nanunic9379.rideplan.live

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import io.github.nanunic9379.rideplan.personal.GroupDivider
import io.github.nanunic9379.rideplan.personal.NavRow
import io.github.nanunic9379.rideplan.personal.RowGroup
import io.github.nanunic9379.rideplan.personal.SectionLabel
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.group_join
import io.github.nanunic9379.rideplan.resources.live_share_offline
import io.github.nanunic9379.rideplan.resources.live_share_zone
import io.github.nanunic9379.rideplan.resources.live_share_zone_area
import io.github.nanunic9379.rideplan.resources.room_share_manage_title
import io.github.nanunic9379.rideplan.resources.group_leave
import io.github.nanunic9379.rideplan.resources.group_link_make
import io.github.nanunic9379.rideplan.resources.group_link_title
import io.github.nanunic9379.rideplan.resources.group_nickname
import io.github.nanunic9379.rideplan.resources.group_not_now
import io.github.nanunic9379.rideplan.resources.groups_age_hours
import io.github.nanunic9379.rideplan.resources.groups_age_min
import io.github.nanunic9379.rideplan.resources.groups_age_sec
import io.github.nanunic9379.rideplan.resources.groups_attach
import io.github.nanunic9379.rideplan.resources.groups_create
import io.github.nanunic9379.rideplan.resources.groups_create_button
import io.github.nanunic9379.rideplan.resources.groups_create_hint
import io.github.nanunic9379.rideplan.resources.groups_create_title
import io.github.nanunic9379.rideplan.resources.groups_detach
import io.github.nanunic9379.rideplan.resources.groups_empty_hint
import io.github.nanunic9379.rideplan.resources.groups_empty_text
import io.github.nanunic9379.rideplan.resources.groups_empty_title
import io.github.nanunic9379.rideplan.resources.groups_have_link
import io.github.nanunic9379.rideplan.resources.groups_invite_more
import io.github.nanunic9379.rideplan.resources.groups_invite_more_sub
import io.github.nanunic9379.rideplan.resources.groups_invite_qr
import io.github.nanunic9379.rideplan.resources.groups_invite_share
import io.github.nanunic9379.rideplan.resources.groups_invite_title
import io.github.nanunic9379.rideplan.resources.groups_invite_warning
import io.github.nanunic9379.rideplan.resources.groups_join_code
import io.github.nanunic9379.rideplan.resources.groups_join_text
import io.github.nanunic9379.rideplan.resources.groups_join_title
import io.github.nanunic9379.rideplan.resources.groups_joined
import io.github.nanunic9379.rideplan.resources.groups_list_hint
import io.github.nanunic9379.rideplan.resources.groups_select_hint
import io.github.nanunic9379.rideplan.resources.groups_select_row
import io.github.nanunic9379.rideplan.profile.RideSelection
import androidx.compose.material3.Checkbox
import io.github.nanunic9379.rideplan.resources.groups_live
import io.github.nanunic9379.rideplan.resources.groups_map_nobody
import io.github.nanunic9379.rideplan.resources.groups_map_open
import io.github.nanunic9379.rideplan.resources.groups_map_sharing
import io.github.nanunic9379.rideplan.resources.groups_map_title
import io.github.nanunic9379.rideplan.resources.groups_member_area
import io.github.nanunic9379.rideplan.resources.groups_member_idle
import io.github.nanunic9379.rideplan.resources.groups_member_seen
import io.github.nanunic9379.rideplan.resources.groups_member_you
import io.github.nanunic9379.rideplan.resources.groups_members
import io.github.nanunic9379.rideplan.resources.groups_name
import io.github.nanunic9379.rideplan.resources.groups_no_rides
import io.github.nanunic9379.rideplan.resources.groups_pick
import io.github.nanunic9379.rideplan.resources.groups_picked
import io.github.nanunic9379.rideplan.resources.groups_ride_existing
import io.github.nanunic9379.rideplan.resources.groups_ride_group
import io.github.nanunic9379.rideplan.resources.groups_ride_in_link
import io.github.nanunic9379.rideplan.resources.groups_section
import io.github.nanunic9379.rideplan.resources.groups_title
import io.github.nanunic9379.rideplan.resources.groups_unnamed
import io.github.nanunic9379.rideplan.resources.group_change
import io.github.nanunic9379.rideplan.resources.groups_use_ride
import io.github.nanunic9379.rideplan.resources.groups_use_ride_sub
import io.github.nanunic9379.rideplan.resources.groups_use_ride_text
import io.github.nanunic9379.rideplan.resources.groups_use_ride_title
import io.github.nanunic9379.rideplan.ride.GroupLink
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import io.github.nanunic9379.rideplan.resources.groups_people

/** The name of a group as shown: its own, or "Group" while it has none (a link without a name). */
@Composable
fun groupTitle(group: RideGroup): String = group.name.ifBlank { stringResource(Res.string.groups_unnamed) }

/** The stable colour of a group on the map and in the lists ([FriendPalette], by the group's id). */
fun groupColor(groupId: String): Color = riderColor(groupId)

/** The two letters on a group's round badge. */
internal fun groupInitials(name: String): String = riderInitials(name)

/** The round badge of a group: its initials on its colour. */
@Composable
fun GroupBadge(groupId: String, name: String, size: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(Modifier.size(size).background(groupColor(groupId), CircleShape), contentAlignment = Alignment.Center) {
        Text(groupInitials(name), style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1)
    }
}

/** "12 s", "3 min", "1 h": how old the news of a member is. */
@Composable
fun groupAgeText(ageMs: Long): String {
    val s = (ageMs.coerceAtLeast(0) / 1000L).toInt()
    return when {
        s < 60 -> stringResource(Res.string.groups_age_sec, s)
        s < 3600 -> stringResource(Res.string.groups_age_min, s / 60)
        else -> stringResource(Res.string.groups_age_hours, s / 3600)
    }
}

/** One row of the list of groups. [sub]: the line under the name, already worded. */
data class GroupRow(val id: String, val name: String, val sub: String)

/** First time: what a group is in one sentence, and the two ways in (Groups, empty). */
@Composable
fun GroupsEmptyContent(onCreate: () -> Unit, onHaveLink: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(AppIcons.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
        Text(stringResource(Res.string.groups_empty_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(Res.string.groups_empty_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onCreate, Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
            Text(stringResource(Res.string.groups_create))
        }
        OutlinedButton(onClick = onHaveLink, Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
            Text(stringResource(Res.string.groups_have_link))
        }
        Text(
            stringResource(Res.string.groups_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One row per group, the sharing state on the row itself. A long press picks a row to leave
 * several groups together; with [selection] active a tap adds or removes the row.
 */
@Composable
fun GroupsListContent(
    rows: List<GroupRow>,
    onOpen: (String) -> Unit,
    selection: RideSelection = RideSelection(),
    onSelect: (String) -> Unit = {},
) {
    val selecting = selection.active
    val pickLabel = stringResource(Res.string.groups_select_row)
    RowGroup {
        rows.forEachIndexed { i, r ->
            if (i > 0) GroupDivider()
            NavRow(
                null, r.name, r.sub,
                onClick = { if (selecting) onSelect(r.id) else onOpen(r.id) },
                onLongClick = { onSelect(r.id) },
                onLongClickLabel = pickLabel,
                selected = if (selecting) r.id in selection else null,
                end = if (selecting) ({}) else null,
                start = {
                    if (selecting) Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Checkbox(checked = r.id in selection, onCheckedChange = null)
                    } else GroupBadge(r.id, r.name)
                },
            )
        }
    }
    Text(
        stringResource(if (selecting) Res.string.groups_select_hint else Res.string.groups_list_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The two fields of a new group, and the one button. */
@Composable
fun CreateGroupContent(defaultNickname: String, onCreate: (name: String, nickname: String) -> Unit, initialName: String = "") {
    var name by remember { mutableStateOf(initialName) }
    var nickname by remember { mutableStateOf(defaultNickname) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(RideGroup.MAX_NAME) },
            label = { Text(stringResource(Res.string.groups_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = nickname,
            onValueChange = { nickname = it.take(RideGroup.MAX_NICKNAME) },
            label = { Text(stringResource(Res.string.group_nickname)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(Res.string.groups_create_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = { onCreate(name, nickname) },
            enabled = RideGroup.cleanName(name).isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) { Text(stringResource(Res.string.groups_create_button)) }
    }
}

/** The invite: QR, link and the share button, with the trust warning always visible. */
@Composable
fun GroupInviteContent(name: String, link: String, code: String, onShare: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.groups_invite_title, name), style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth())
        // Always black on white, even with the dark theme: cameras read it better.
        Box(Modifier.background(Color.White, MaterialTheme.shapes.medium).padding(16.dp)) {
            Image(rememberQrCodePainter(link), contentDescription = stringResource(Res.string.groups_invite_qr), modifier = Modifier.size(200.dp))
        }
        Text(
            "…/group/#" + link.substringAfter("#").take(INVITE_TAIL) + "…" + link.takeLast(INVITE_TAIL),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
        Text(stringResource(Res.string.groups_join_code, code), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onShare != null) {
            Button(onClick = onShare, Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(stringResource(Res.string.groups_invite_share), Modifier.padding(start = 8.dp))
            }
        }
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = Radius.Control) {
            Text(
                stringResource(Res.string.groups_invite_warning),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
        }
    }
}

private const val INVITE_SHOWN = 20
private const val INVITE_TAIL = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInviteSheet(name: String, link: String, code: String, onShare: (() -> Unit)?, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        GroupInviteContent(
            name, link, code, onShare,
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        )
    }
}

/**
 * An invite opened without a ride: the name and a short code to check with the sender, and the
 * name the rider will have in the group. Joining only saves the key on this phone.
 */
@Composable
fun GroupJoinCard(invite: GroupLink.Invite, defaultNickname: String, onJoin: (nickname: String) -> Unit, onDismiss: () -> Unit) {
    var nickname by remember { mutableStateOf(defaultNickname) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.groups_join_title)) },
        text = { GroupJoinBody(invite, nickname, onNickname = { nickname = it }) },
        confirmButton = { Button(onClick = { onJoin(nickname) }, shape = Radius.Control) { Text(stringResource(Res.string.group_join)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.group_not_now)) } },
    )
}

/** What the join card shows: the group, its code, what joining does, and the rider's name in it. */
@Composable
internal fun GroupJoinBody(invite: GroupLink.Invite, nickname: String, onNickname: (String) -> Unit) {
    val name = invite.name.ifBlank { stringResource(Res.string.groups_unnamed) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GroupBadge(invite.key.id, name, 48.dp)
            Column {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(Res.string.groups_join_code, GroupLink.shortCode(invite.key)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(stringResource(Res.string.groups_join_text, name), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = nickname,
            onValueChange = { onNickname(it.take(RideGroup.MAX_NICKNAME)) },
            label = { Text(stringResource(Res.string.group_nickname)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A member as the group page shows them: sharing now (with how old the news is) or not. */
data class MemberRow(
    val name: String,
    val you: Boolean = false,
    val sharing: Boolean = false,
    val ageMs: Long = 0,
    val area: Boolean = false,
    /** The rider's own row only: what their sharing is doing, so a private zone or a missing connection shows. */
    val ownState: ShareLiveState = ShareLiveState.SENDING,
)

/** "Members · N", one row each. Last seen shows only for members who are sharing right now: no history. */
@Composable
fun GroupMembersCard(members: List<MemberRow>) {
    SectionLabel(stringResource(Res.string.groups_members, members.size))
    RowGroup {
        members.forEachIndexed { i, m ->
            if (i > 0) GroupDivider()
            val sub = when {
                m.you && m.sharing -> stringResource(
                    when (m.ownState) {
                        ShareLiveState.HELD_BACK -> Res.string.live_share_zone
                        ShareLiveState.AREA_ONLY -> Res.string.live_share_zone_area
                        ShareLiveState.WAITING -> Res.string.live_share_offline
                        ShareLiveState.SENDING -> Res.string.room_share_manage_title
                    },
                )
                m.sharing && m.area -> stringResource(Res.string.groups_member_area, groupAgeText(m.ageMs))
                m.sharing -> stringResource(Res.string.groups_member_seen, groupAgeText(m.ageMs))
                else -> stringResource(Res.string.groups_member_idle)
            }
            NavRow(
                null,
                if (m.you) stringResource(Res.string.groups_member_you, m.name) else m.name,
                sub,
                onClick = null,
                start = { MemberDot(m.name) },
                end = if (!m.you && m.sharing && !m.area && m.ageMs < LIVE_MS) ({ LiveChip() }) else null,
            )
        }
    }
}

private const val LIVE_MS = 30_000L

@Composable
private fun MemberDot(name: String) {
    Box(Modifier.size(40.dp).background(riderColor(name), CircleShape), contentAlignment = Alignment.Center) {
        Text(riderInitials(name), style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun LiveChip() {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer, shape = Radius.Tag) {
        Text(stringResource(Res.string.groups_live), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** The "Group" section of the group page: invite, use for a ride, new link, leave. */
@Composable
fun GroupActionsSection(
    onInvite: () -> Unit,
    onUseForRide: () -> Unit,
    onRenew: (() -> Unit)?,
    onLeave: () -> Unit,
) {
    SectionLabel(stringResource(Res.string.groups_section))
    RowGroup {
        NavRow(AppIcons.Qr, stringResource(Res.string.groups_invite_more), stringResource(Res.string.groups_invite_more_sub), onClick = onInvite)
        GroupDivider()
        NavRow(AppIcons.Route, stringResource(Res.string.groups_use_ride), stringResource(Res.string.groups_use_ride_sub), onClick = onUseForRide)
        if (onRenew != null) {
            GroupDivider()
            NavRow(AppIcons.Link, stringResource(Res.string.group_link_title), stringResource(Res.string.group_link_make), onClick = onRenew)
        }
    }
    TextButton(
        onClick = onLeave,
        Modifier.fillMaxWidth().heightIn(min = Touch.Min),
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) { Text(stringResource(Res.string.group_leave)) }
}

/** A ride the group can be attached to. [sub]: date and distance, already worded. */
data class RidePick(val id: String, val title: String, val sub: String)

/** Pick a planned ride: its QR and link then carry the group's key. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachRideSheet(
    groupName: String,
    rides: List<RidePick>,
    picked: String?,
    onAttach: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pick by remember(picked) { mutableStateOf(picked) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(Res.string.groups_use_ride_title, groupName), style = MaterialTheme.typography.titleLarge)
            if (rides.isEmpty()) Text(stringResource(Res.string.groups_no_rides), style = MaterialTheme.typography.bodyLarge)
            rides.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Touch.Glove).clickable { pick = r.id },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(r.sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        stringResource(if (pick == r.id) Res.string.groups_picked else Res.string.groups_pick),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (pick == r.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RadioButton(selected = pick == r.id, onClick = { pick = r.id })
                }
            }
            Text(
                stringResource(Res.string.groups_use_ride_text, groupName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { pick?.let(onAttach) },
                enabled = pick != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.groups_attach)) }
        }
    }
}

/** A group the ride page can take: name and how many are in it. */
data class GroupPick(val id: String, val name: String)

/** "Use an existing group" on a ride: pick one, and its key goes in the ride's QR and link. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickGroupSheet(groups: List<GroupPick>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                stringResource(Res.string.groups_ride_existing),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            groups.forEach { g ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Touch.Glove).clickable { onPick(g.id) }.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GroupBadge(g.id, g.name, 36.dp)
                    Text(g.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** On a ride that carries a standalone group: the group, how many are in it, and Detach. */
@Composable
fun RideGroupRow(groupId: String, name: String, people: Int, onOpen: () -> Unit, onDetach: () -> Unit, onChange: (() -> Unit)? = null) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.weight(1f).clickable(onClick = onOpen).heightIn(min = Touch.Glove), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GroupBadge(groupId, name)
                Column {
                    Text(stringResource(Res.string.groups_ride_group, name), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(Res.string.groups_ride_in_link, pluralStringResource(Res.plurals.groups_people, people, people)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (onChange != null) TextButton(onClick = onChange, Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.group_change)) }
            TextButton(onClick = onDetach, Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.groups_detach)) }
        }
    }
}

/** On a ride without a group, when groups exist: the line that offers one of them. */
@Composable
fun UseExistingGroupRow(names: String, onClick: () -> Unit) {
    RowGroup {
        NavRow(AppIcons.Group, stringResource(Res.string.groups_ride_existing), names, onClick = onClick)
    }
}

/** "Groups on the map": one switch per group, and the way into the full list. */
data class MapGroupRow(val id: String, val name: String, val sharing: Int, val on: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsMapSheet(rows: List<MapGroupRow>, onToggle: (String, Boolean) -> Unit, onOpenGroups: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                stringResource(Res.string.groups_map_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            rows.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GroupBadge(r.id, r.name)
                    Column(Modifier.weight(1f)) {
                        Text(r.name, style = MaterialTheme.typography.bodyLarge)
                        Text(mapGroupSub(r.sharing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = r.on, onCheckedChange = { onToggle(r.id, it) })
                }
            }
            TextButton(onClick = onOpenGroups, Modifier.padding(horizontal = 12.dp).heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.groups_map_open))
            }
        }
    }
}

/** "3 sharing" / "Nobody sharing": the line under a group in [GroupsMapSheet]. */
@Composable
fun mapGroupSub(sharing: Int): String =
    if (sharing > 0) stringResource(Res.string.groups_map_sharing, sharing) else stringResource(Res.string.groups_map_nobody)

/** The round Groups button of the map (#835), over the layers one. */
@Composable
fun MapGroupsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.material3.SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier.size(Touch.Glove),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Icon(AppIcons.Group, contentDescription = stringResource(Res.string.groups_title))
    }
}

/**
 * The rider's own row on the page of [groupId]: sharing when [status] is a sharing with that group (and not
 * with another one), with what it is doing (#856). What is heard from other members has no say here.
 */
fun ownMemberRow(name: String, status: ShareStatus?, groupId: String): MemberRow {
    val own = status?.takeIf { it.groupId == groupId }
    return MemberRow(
        name, you = true, sharing = own != null,
        ownState = own?.let { LiveShareIndicator.state(it.inPrivateZone, it.offline, it.areaOnly) } ?: ShareLiveState.SENDING,
    )
}
