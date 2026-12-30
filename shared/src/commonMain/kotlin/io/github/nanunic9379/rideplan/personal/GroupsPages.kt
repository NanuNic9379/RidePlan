package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.nanunic9379.rideplan.profile.RideSelection
import io.github.nanunic9379.rideplan.social.RideGroups
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.resources.rides_selected
import io.github.nanunic9379.rideplan.resources.rides_select_exit
import io.github.nanunic9379.rideplan.resources.snack_groups_left
import io.github.nanunic9379.rideplan.resources.groups_leave_many_title
import io.github.nanunic9379.rideplan.resources.groups_leave_many_text
import io.github.nanunic9379.rideplan.resources.groups_leave_sharing
import io.github.nanunic9379.rideplan.resources.groups_leave_action
import io.github.nanunic9379.rideplan.resources.groups_row_idle
import io.github.nanunic9379.rideplan.resources.groups_people
import io.github.nanunic9379.rideplan.resources.groups_leave_selected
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
import io.github.nanunic9379.rideplan.live.ownMemberRow
import io.github.nanunic9379.rideplan.resources.group_renewed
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

/**
 * Leaves every group of [ids] together: the sharing to one of them ends first, as when one group
 * is left, then all of them go in one store write. The snackbar's Undo puts the groups back from a
 * snapshot, in their places; it does not start sharing again. [sharingGroupId]: the group the
 * rider is sharing with now, if any. [rideIds]: the saved rides that still exist, so Undo does not
 * link a group to a ride deleted meanwhile.
 */
internal fun leaveSelectedGroups(
    groups: RideGroups,
    ids: Set<String>,
    sharingGroupId: String?,
    stopSharing: () -> Unit,
    message: String,
    undoSnackbar: (String, () -> Unit) -> Unit,
    rideIds: Set<String>? = null,
) {
    val held = ids.filterTo(HashSet()) { groups.byId(it) != null }
    if (held.isEmpty()) return
    if (sharingGroupId != null && sharingGroupId in held) stopSharing()
    val left = groups.leaveGroups(held) ?: return
    undoSnackbar(message) { groups.restore(left, rideIds) }
}

/** Groups (#835): the list, or what a group is and the two ways in. A long press picks groups to leave. */
@Composable
fun GroupsPage(
    store: ProfileStore,
    rides: RideScreenState,
    platform: PlatformActions?,
    importActions: ImportActions?,
    undoSnackbar: (String, () -> Unit) -> Unit = { _, _ -> },
) {
    val groups = platform?.nostr?.groups
    val hub = platform?.roomShare?.hub
    var link by remember { mutableStateOf(false) }
    val all = groups?.all().orEmpty()
    val selection = rides.groupSelection
    // A group that went away (left on another page, or by Undo of something else) cannot stay picked.
    LaunchedEffect(all.map { it.groupId }) { rides.groupSelection = rides.groupSelection.keepOnly(all.mapTo(HashSet()) { it.groupId }) }
    DisposableEffect(Unit) { onDispose { rides.groupSelection = RideSelection() } }
    val picking = selection.active && groups != null
    // Picking can end without the dialog (a widget tap, a group that goes): the question goes with it.
    var confirmLeave by remember(picking) { mutableStateOf(false) }
    SubPage(
        if (picking) pluralStringResource(Res.plurals.rides_selected, selection.count, selection.count) else stringResource(Res.string.groups_title),
        onBack = { if (picking) rides.groupSelection = RideSelection() else rides.back() },
        backIcon = if (picking) AppIcons.Close else AppIcons.Back,
        backLabel = if (picking) stringResource(Res.string.rides_select_exit) else null,
        actions = {
            if (picking) LeaveGroupsAction(onClick = { confirmLeave = true })
            else if (groups != null) {
                TextButton(onClick = { rides.open(Dest.GroupNew) }) { Text(stringResource(Res.string.groups_new)) }
            }
        },
    ) {
        if (all.isEmpty()) {
            GroupsEmptyContent(onCreate = { rides.open(Dest.GroupNew) }, onHaveLink = { link = true })
        } else {
            val rows = all.map { g -> GroupRow(g.groupId, groupTitle(g), groupSubtitle(g.groupId, peopleIn(groups!!, g.groupId), platform)) }
            GroupsListContent(
                rows,
                onOpen = { rides.open(Dest.GroupDetail(it)) },
                selection = selection,
                onSelect = { rides.groupSelection = rides.groupSelection.toggle(it) },
            )
        }
    }
    if (link && importActions != null) LinkDialog(importActions, onDismiss = { link = false })
    if (confirmLeave && picking) {
        val n = selection.count
        val message = pluralStringResource(Res.plurals.snack_groups_left, n, n)
        val sharingId = hub?.status?.groupId
        val sharingNames = all.filter { it.groupId in selection && it.groupId == sharingId }.map { groupTitle(it) }
        LeaveGroupsDialog(
            count = n,
            sharingNames = sharingNames,
            onConfirm = {
                confirmLeave = false
                val ids = selection.ids
                rides.groupSelection = RideSelection()
                if (groups != null) leaveSelectedGroups(
                    groups, ids, sharingId, { hub?.stopSharing(ShareStop.BY_RIDER) }, message, undoSnackbar,
                    rideIds = store.data.rides.mapTo(HashSet()) { it.id },
                )
            },
            onDismiss = { confirmLeave = false },
        )
    }
}

/** Leave, in the top bar while groups are picked: red, with the door icon and its own spoken name. */
@Composable
internal fun LeaveGroupsAction(onClick: () -> Unit) {
    val label = stringResource(Res.string.groups_leave_selected)
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = Touch.Min).semantics { contentDescription = label },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) {
        Icon(AppIcons.Leave, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.groups_leave_action))
    }
}

/** One question for all the picked groups; a group the rider is sharing with is named, as sharing stops with it. */
@Composable
internal fun LeaveGroupsDialog(count: Int, sharingNames: List<String>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(Res.plurals.groups_leave_many_title, count, count)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.groups_leave_many_text))
                sharingNames.forEach { name ->
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = Radius.Control) {
                        Text(
                            stringResource(Res.string.groups_leave_sharing, name),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.groups_leave_action), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
        },
    )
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
    // A member on an old link hears nothing and sees nobody: if the organiser's notice reached this phone, say so (#856).
    var linkRenewed by remember(groupId, hub?.keyIdOf(groupId)) { mutableStateOf(false) }
    LaunchedEffect(hub, groupId, hub?.keyIdOf(groupId)) { hub?.renewedOf(groupId)?.collect { linkRenewed = it } }
    val members = buildList {
        add(ownMemberRow(me.ifBlank { name }, hub?.status, groupId))
        val sharing = live.associateBy { it.view.nickname }
        groups.membersSeen(groupId).union(sharing.keys).filter { it != me }.forEach { n ->
            val v = sharing[n]?.view
            add(MemberRow(n, sharing = v != null, ageMs = v?.ageMs ?: 0, area = v?.approximate == true))
        }
    }
    SubPage(name, onBack = { rides.back() }) {
        // "Nothing is shared until you turn it on" is false once this rider shares with the group (#966).
        if (joined && hub?.status?.groupId != groupId) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = io.github.nanunic9379.rideplan.ui.Radius.Control) {
                Text(
                    stringResource(Res.string.groups_joined, name, group.nickname),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
        }
        if (linkRenewed && !group.organizer) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = io.github.nanunic9379.rideplan.ui.Radius.Control) {
                Text(
                    stringResource(Res.string.group_renewed),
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

/** The Groups page with three groups picked, one of them sharing; [dialog] adds the question. For the screenshot tests. */
@Composable
fun GroupsSelectingPreview(dialog: Boolean) {
    val crew = "g-1a2b3c4d"
    val bari = "g-9c8d7e6f"
    val people = listOf(2, 3, 4, 5, 7, 9).associateWith { pluralStringResource(Res.plurals.groups_people, it, it) }
    val idle = people.mapValues { (_, text) -> stringResource(Res.string.groups_row_idle, text) }
    val rows = listOf(
        GroupRow("g-0", "Bari - Roma", idle.getValue(4)),
        GroupRow(crew, "Sunday Crew", stringResource(Res.string.groups_row_sharing, people.getValue(4), "52 min")),
        GroupRow("g-2", "Group", idle.getValue(2)),
        GroupRow("g-3", "Mountain buddies", idle.getValue(7)),
        GroupRow(bari, "Bari - Roma", idle.getValue(3)),
        GroupRow("g-5", "Weekend", idle.getValue(5)),
        GroupRow("g-6", "Dolomiti", idle.getValue(9)),
    )
    val selection = RideSelection(setOf(crew, "g-2", bari))
    SubPage(
        pluralStringResource(Res.plurals.rides_selected, selection.count, selection.count),
        onBack = {},
        backIcon = AppIcons.Close,
        backLabel = stringResource(Res.string.rides_select_exit),
        actions = { LeaveGroupsAction(onClick = {}) },
    ) {
        GroupsListContent(rows, onOpen = {}, selection = selection)
    }
    if (dialog) LeaveGroupsDialog(count = selection.count, sharingNames = listOf("Sunday Crew"), onConfirm = {}, onDismiss = {})
}
