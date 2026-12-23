package io.github.nanunic9379.rideplan.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import io.github.nanunic9379.rideplan.resources.group_join
import io.github.nanunic9379.rideplan.resources.group_not_now
import io.github.nanunic9379.rideplan.resources.groups_join_title
import io.github.nanunic9379.rideplan.resources.groups_map_title
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.SubPage
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.groups_create_title
import io.github.nanunic9379.rideplan.resources.groups_joined
import io.github.nanunic9379.rideplan.resources.groups_new
import io.github.nanunic9379.rideplan.resources.groups_people
import io.github.nanunic9379.rideplan.resources.groups_row_idle
import io.github.nanunic9379.rideplan.resources.groups_row_sharing
import io.github.nanunic9379.rideplan.resources.groups_title
import io.github.nanunic9379.rideplan.resources.room_share_left
import io.github.nanunic9379.rideplan.ride.GroupLink
import io.github.nanunic9379.rideplan.ride.RideGroupKey
import io.github.nanunic9379.rideplan.ride.RenewLinkSheetContent
import io.github.nanunic9379.rideplan.ui.Radius
import androidx.compose.material3.TextButton
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// Screens of the groups on their own (#835) without a store, a hub or a map: for the screenshot tests.

private val PreviewKey = RideGroupKey.of(ByteArray(RideGroupKey.SIZE) { (it * 7 + 3).toByte() })
private val OtherKey = RideGroupKey.of(ByteArray(RideGroupKey.SIZE) { (it * 5 + 11).toByte() })
private const val CrewId = "g-1a2b3c4d"
private const val BuddiesId = "g-5e6f7a8b"

/** Groups, first time: one sentence on what a group is, and the two ways in. */
@Composable
fun GroupsEmptyPreview() {
    SubPage(stringResource(Res.string.groups_title), onBack = {}, actions = { TextButton(onClick = {}) { Text(stringResource(Res.string.groups_new)) } }) {
        GroupsEmptyContent(onCreate = {}, onHaveLink = {})
    }
}

/** Groups with two groups: the sharing state shows on the row. */
@Composable
fun GroupsListPreview() {
    SubPage(stringResource(Res.string.groups_title), onBack = {}, actions = { TextButton(onClick = {}) { Text(stringResource(Res.string.groups_new)) } }) {
        val four = pluralStringResource(Res.plurals.groups_people, 4, 4)
        val two = pluralStringResource(Res.plurals.groups_people, 2, 2)
        GroupsListContent(
            listOf(
                GroupRow(CrewId, "Sunday Crew", stringResource(Res.string.groups_row_sharing, four, "52 min")),
                GroupRow(BuddiesId, "Mountain buddies", stringResource(Res.string.groups_row_idle, two)),
            ),
            onOpen = {},
        )
    }
}

/** New group: a name, your name in it, and what Create does. */
@Composable
fun CreateGroupPreview() {
    SubPage(stringResource(Res.string.groups_create_title), onBack = {}) {
        CreateGroupContent(defaultNickname = "Nico", onCreate = { _, _ -> }, initialName = "Sunday Crew")
    }
}

/** The invite sheet that opens after Create: QR, link, share, and the trust warning. */
@Composable
fun GroupInvitePreview() {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = Radius.Sheet) {
        GroupInviteContent(
            "Sunday Crew", GroupLink.encode("Sunday Crew", PreviewKey), GroupLink.shortCode(PreviewKey), onShare = {},
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
        )
    }
}

/** An invite opened without a ride: the card that asks whether to join. */
@Composable
fun GroupJoinPreview() {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = Radius.Card, modifier = Modifier.padding(16.dp)) {
        var nickname by remember { mutableStateOf("Marco") }
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(Res.string.groups_join_title), style = MaterialTheme.typography.headlineSmall)
            GroupJoinBody(GroupLink.Invite("Sunday Crew", PreviewKey), nickname) { nickname = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) { Text(stringResource(Res.string.group_not_now)) }
                Button(onClick = {}, shape = Radius.Control) { Text(stringResource(Res.string.group_join)) }
            }
        }
    }
}

/** The page of one group; [sharing] shows the card with the countdown. */
@Composable
fun GroupDetailPreview(sharing: Boolean) {
    SubPage("Sunday Crew", onBack = {}) {
        GroupMembersCard(
            listOf(
                MemberRow("Nico", you = true, sharing = sharing),
                MemberRow("Marco", sharing = true, ageMs = 12_000),
                MemberRow("Luca", sharing = true, ageMs = 60_000, area = true),
                MemberRow("Giulia"),
            ),
        )
        RoomShareCardContent(
            "Sunday Crew", active = sharing,
            left = if (sharing) stringResource(Res.string.room_share_left, "52 min", "18:42") else null,
            onStart = {}, onManage = {},
        )
        GroupActionsSection(onInvite = {}, onUseForRide = {}, onRenew = {}, onLeave = {})
    }
}

/** Just after joining from a link: the page says so, and nothing is shared yet. */
@Composable
fun GroupJoinedPreview() {
    SubPage("Sunday Crew", onBack = {}) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = Radius.Control) {
            Text(stringResource(Res.string.groups_joined, "Sunday Crew", "Marco"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().padding(12.dp))
        }
        GroupMembersCard(listOf(MemberRow("Nico"), MemberRow("Marco", you = true)))
        RoomShareCardContent("Sunday Crew", active = false, left = null, onStart = {}, onManage = {})
    }
}

/** A ride with a group attached: the sharing card names the group, and Detach only drops the link. */
@Composable
fun RideGroupAttachedPreview() {
    SubPage("Stelvio day trip", onBack = {}) {
        RoomShareCardContent("Sunday Crew", active = false, left = null, onStart = {}, onManage = {})
        RideGroupRow(CrewId, "Sunday Crew", 4, onOpen = {}, onDetach = {})
    }
}

/** A ride with no group while groups exist: the one new line next to Ride together. */
@Composable
fun RideGroupOfferPreview() {
    SubPage("Lake loop", onBack = {}) {
        UseExistingGroupRow("Sunday Crew, Mountain buddies", onClick = {})
    }
}

/** The "Make a new link" sheet of a group's page, as in a ride's (the sheet is shared). */
@Composable
fun GroupRenewPreview() {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = Radius.Sheet) {
        RenewLinkSheetContent(onMake = {}, onKeep = {})
    }
}

/** The sheet of the map's Groups button: one switch per group. */
@Composable
fun GroupsMapPreview() {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = Radius.Sheet) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            Text(stringResource(Res.string.groups_map_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            listOf(MapGroupRow(CrewId, "Sunday Crew", 3, true), MapGroupRow(BuddiesId, "Mountain buddies", 0, false)).forEach { r ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GroupBadge(r.id, r.name)
                    Column(Modifier.weight(1f)) {
                        Text(r.name, style = MaterialTheme.typography.bodyLarge)
                        Text(mapGroupSub(r.sharing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = r.on, onCheckedChange = {})
                }
            }
        }
    }
}

/** The live-sharing pill under the status bar (collapsed) or with its card open (expanded). */
@Composable
fun LiveShareIndicatorPreview(expanded: Boolean, state: ShareLiveState = ShareLiveState.SENDING) {
    Box(Modifier.fillMaxWidth().height(640.dp).padding(horizontal = 12.dp)) {
        Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
            Box(Modifier.height(LiveShareIndicator.ROW_DP.dp), contentAlignment = Alignment.CenterEnd) {
                LiveSharePill(state, "58 min", "Sharing with Sunday Crew, 58 min left", onClick = {})
            }
            if (expanded) LiveShareCard("Sunday Crew", state, "58 min", "18:42", canExtend = true, onExtend = {}, onStop = {}, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** The card of a member tapped on the map (#863): exact position with both buttons, or only the area. */
@Composable
fun MemberCardPreview(area: Boolean) {
    val view = FriendView(
        id = "$CrewId:a1", nickname = "Marco Rossi", point = io.github.nanunic9379.rideplan.ride.LatLon(45.46, 9.19),
        speedKmh = null, stopped = false, ageMs = if (area) 120_000L else 20_000L, stale = false,
        straightM = 1_200.0, gapM = null, approximate = area, colorSeed = CrewId,
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = Radius.Sheet) {
        Column(Modifier.padding(top = 16.dp)) {
            MemberCardContent(MemberCardInfo(view, CrewId, "Sunday Crew"), onGoThere = {}, onOpenGroup = {}, onClose = {})
        }
    }
}
