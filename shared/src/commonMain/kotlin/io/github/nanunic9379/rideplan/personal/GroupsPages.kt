package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.live.AttachRideSheet
import io.github.nanunic9379.rideplan.live.CreateGroupContent
import io.github.nanunic9379.rideplan.live.GroupActionsSection
import io.github.nanunic9379.rideplan.live.GroupInviteSheet
import io.github.nanunic9379.rideplan.live.GroupMembersCard
import io.github.nanunic9379.rideplan.live.GroupRow
import io.github.nanunic9379.rideplan.live.GroupsEmptyContent
import io.github.nanunic9379.rideplan.live.GroupsListContent
import io.github.nanunic9379.rideplan.live.MemberRow
import io.github.nanunic9379.rideplan.live.RidePick
import io.github.nanunic9379.rideplan.live.RoomShareCard
import io.github.nanunic9379.rideplan.live.ShareStop
import io.github.nanunic9379.rideplan.live.groupTitle
import io.github.nanunic9379.rideplan.live.leftText
import io.github.nanunic9379.rideplan.live.rememberGroupMembers
import io.github.nanunic9379.rideplan.live.ticking
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.group_leave
import io.github.nanunic9379.rideplan.resources.group_leave_text
import io.github.nanunic9379.rideplan.resources.group_leave_title
import io.github.nanunic9379.rideplan.resources.groups_create_title
import io.github.nanunic9379.rideplan.resources.groups_joined
import io.github.nanunic9379.rideplan.resources.groups_new
import io.github.nanunic9379.rideplan.resources.groups_people
import io.github.nanunic9379.rideplan.resources.groups_row_idle
import io.github.nanunic9379.rideplan.resources.groups_row_sharing
import io.github.nanunic9379.rideplan.resources.groups_title
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.GroupLink
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.RenewLinkSheet
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.LinkDialog
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** "4 people · you are sharing, 52 min left": the line under a group, so nobody wonders if they are visible. */
@Composable
internal fun groupSubtitle(groupId: String, people: Int, platform: PlatformActions?): String {
    val hub = platform?.roomShare?.hub
    ticking()
    val count = pluralStringResource(Res.plurals.groups_people, people, people)
    val mine = hub?.status?.takeIf { it.room && it.groupId == groupId }
    return if (mine != null) stringResource(Res.string.groups_row_sharing, count, leftText(hub.roomRemainingMs() ?: 0L))
    else stringResource(Res.string.groups_row_idle, count)
}

/** Everybody the rider knows to be in the group: the rider and the names heard so far. */
internal fun peopleIn(groups: io.github.nanunic9379.rideplan.social.RideGroups, groupId: String): Int = 1 + groups.membersSeen(groupId).size

/** Groups (#835): the list, or what a group is and the two ways in. */
@Composable
fun GroupsPage(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?, importActions: ImportActions?) {
    val groups = platform?.nostr?.groups
    var link by remember { mutableStateOf(false) }
    SubPage(
        stringResource(Res.string.groups_title),
        onBack = { rides.back() },
        actions = { if (groups != null) TextButton(onClick = { rides.open(Dest.GroupNew) }) { Text(stringResource(Res.string.groups_new)) } },
    ) {
        val all = groups?.all().orEmpty()
        if (all.isEmpty()) {
            GroupsEmptyContent(onCreate = { rides.open(Dest.GroupNew) }, onHaveLink = { link = true })
        } else {
            val rows = all.map { g -> GroupRow(g.groupId, groupTitle(g), groupSubtitle(g.groupId, peopleIn(groups!!, g.groupId), platform)) }
            GroupsListContent(rows, onOpen = { rides.open(Dest.GroupDetail(it)) })
        }
    }
    if (link && importActions != null) LinkDialog(importActions, onDismiss = { link = false })
}

/** New group: a name and your name in it; the invite opens right after. */
@Composable
fun GroupNewPage(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val groups = platform?.nostr?.groups
    SubPage(stringResource(Res.string.groups_create_title), onBack = { rides.back() }) {
        CreateGroupContent(defaultNickname = store.data.profile.name, onCreate = { name, nickname ->
            if (groups != null) {
                val g = groups.create(name, nickname)
                // The page of the new group takes the place of this one, with the invite already open.
                rides.stack = rides.stack.dropLast(1) + Dest.GroupDetail(g.groupId, invite = true)
            }
        })
    }
}

/** One group: who is in it, share my position, invite, attach to a ride, leave. */
@Composable
fun GroupDetailPage(
    store: ProfileStore,
    rides: RideScreenState,
    platform: PlatformActions?,
    importActions: ImportActions?,
    groupId: String,
    joined: Boolean,
    invite: Boolean,
) {
    val groups = platform?.nostr?.groups
    val group = groups?.byId(groupId)
    if (groups == null || group == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val hub = platform.roomShare?.hub
    val scope = rememberCoroutineScope()
    var inviting by remember { mutableStateOf(invite) }
    var attaching by remember { mutableStateOf(false) }
    var renewing by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val name = groupTitle(group)
    val live = rememberGroupMembers(hub, listOf(groupId))
    // Names only are remembered, so a member who stopped still shows as "Not sharing".
    val heard = live.map { it.view.nickname }
    LaunchedEffect(heard) { if (heard.isNotEmpty()) groups.noteMembers(groupId, heard) }
    val me = group.nickname.ifBlank { store.data.profile.name }
    val members = buildList {
        add(MemberRow(me.ifBlank { name }, you = true))
        val sharing = live.associateBy { it.view.nickname }
        groups.membersSeen(groupId).union(sharing.keys).filter { it != me }.forEach { n ->
            val v = sharing[n]?.view
            add(MemberRow(n, sharing = v != null, ageMs = v?.ageMs ?: 0, area = v?.approximate == true))
        }
    }
    SubPage(name, onBack = { rides.back() }) {
        if (joined) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = io.github.nanunic9379.rideplan.ui.Radius.Control) {
                Text(
                    stringResource(Res.string.groups_joined, name, group.nickname),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
        }
        GroupMembersCard(members)
        RoomShareCard(
            platform.roomShare, store.data.settings, groupId, name,
            onExplained = { store.editSettings { copy(roomShareExplained = true) } },
            allowed = store.data.settings.groupsOn,
        )
        GroupActionsSection(
            onInvite = { inviting = true },
            onUseForRide = { attaching = true },
            onRenew = if (group.organizer && store.data.settings.groupLinkRenewal) ({ renewing = true }) else null,
            onLeave = { leaving = true },
        )
    }
    if (inviting) {
        val link = GroupLink.encode(group.name, group.groupKey)
        GroupInviteSheet(name, link, GroupLink.shortCode(group.groupKey), importActions?.shareText?.let { send -> { send(link) } }, onDismiss = { inviting = false })
    }
    if (renewing) RenewLinkSheet(
        onKeep = { renewing = false },
        onMake = {
            renewing = false
            val renewed = groups.renewGroup(groupId)
            // The notice is sealed with the old key, so it goes on after the key is replaced.
            if (renewed != null) hub?.let { h -> scope.launch { runCatching { h.announceRenewal(group) } } }
            if (renewed != null) inviting = true
        },
    )
    if (attaching) {
        val picks = store.data.rides.map { saved ->
            RidePick(saved.id, title(saved), rideLine(saved))
        }
        AttachRideSheet(name, picks, groups.ridesOf(groupId).firstOrNull(), onAttach = { rideId -> groups.attach(rideId, groupId); attaching = false }, onDismiss = { attaching = false })
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(Res.string.group_leave_title)) },
        text = { Text(stringResource(Res.string.group_leave_text)) },
        confirmButton = {
            TextButton(onClick = {
                leaving = false
                // Leaving also ends the sharing with this group, before its key is gone.
                if (hub?.status?.groupId == groupId) hub.stopSharing(ShareStop.BY_RIDER)
                groups.leaveGroup(groupId)
                rides.back()
            }) { Text(stringResource(Res.string.group_leave)) }
        },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

/** Date and distance of a ride, the line under its name in the picker. */
@Composable
private fun rideLine(saved: io.github.nanunic9379.rideplan.profile.SavedRide): String = buildList {
    saved.date?.let { add(dateText(it * 86_400_000L)) }
    add(distanceText(saved.km))
}.joinToString(" · ")
