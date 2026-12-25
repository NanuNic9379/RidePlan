package io.github.nanunic9379.rideplan.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.member_card_area
import io.github.nanunic9379.rideplan.resources.member_card_area_note
import io.github.nanunic9379.rideplan.resources.member_card_go
import io.github.nanunic9379.rideplan.resources.member_card_live
import io.github.nanunic9379.rideplan.resources.member_card_open_group
import io.github.nanunic9379.rideplan.resources.member_card_seen
import io.github.nanunic9379.rideplan.resources.member_card_shares_note
import io.github.nanunic9379.rideplan.resources.groups_unnamed
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * Who a tap on a marker opened (#863): the member as the map shows them, and the group they belong to
 * when it is a group of its own ([groupId], [groupName]); null for a ride friend without one.
 */
data class MemberCardInfo(val view: FriendView, val groupId: String? = null, val groupName: String? = null)

/** The pure rules of the member card (#863). */
object MemberCard {
    /**
     * Where "Go there" leads: the last position, or the middle of the area when only the area is shared
     * (then [FriendView.point] already is that middle).
     */
    fun routeTarget(f: FriendView): LatLon = f.point

    /** True when the route can only go to the middle of an area: the card says so. */
    fun targetIsArea(f: FriendView): Boolean = f.approximate

    /** "Open group" needs a group page to open: a ride friend without a group of their own has none. */
    fun canOpenGroup(info: MemberCardInfo): Boolean = info.groupId != null

    /** The distance chip: not for an area, where a distance would imply a point. */
    fun showsDistance(f: FriendView): Boolean = !f.approximate

    /** The member behind marker [id] among [members], or null when they are gone (the card then closes). */
    fun find(id: String?, members: List<FriendView>, groupOf: (FriendView) -> Pair<String, String?>?): MemberCardInfo? {
        if (id == null) return null
        val view = members.firstOrNull { it.id == id } ?: return null
        val group = groupOf(view)
        return MemberCardInfo(view, group?.first, group?.second)
    }
}

/** The sheet opened by a tap on a member's marker (#863). Opening it sends nothing to anyone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberCardSheet(info: MemberCardInfo, onGoThere: (() -> Unit)?, onOpenGroup: (() -> Unit)?, onDismiss: () -> Unit, sharesOnGoThere: Boolean = false) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            MemberCardContent(info, onGoThere, onOpenGroup.takeIf { MemberCard.canOpenGroup(info) }, onClose = onDismiss, sharesOnGoThere = sharesOnGoThere)
        }
    }
}

/** The body of the member card, also drawn by the screenshot tests. */
@Composable
fun MemberCardContent(info: MemberCardInfo, onGoThere: (() -> Unit)?, onOpenGroup: (() -> Unit)?, onClose: () -> Unit, sharesOnGoThere: Boolean = false) {
    val f = info.view
    val age = friendAgeText(f.ageMs)
    val status = when {
        f.approximate -> stringResource(Res.string.member_card_area, age)
        f.stale -> stringResource(Res.string.member_card_seen, age)
        else -> stringResource(Res.string.member_card_live, age)
    }
    val distance = friendDistanceText(f).takeIf { MemberCard.showsDistance(f) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RiderBadge(f.nickname, f.picture, 48.dp, colorSeed = f.colorSeed ?: f.nickname)
            Column(Modifier.weight(1f)) {
                Text(f.nickname, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(info.groupName, status).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(Touch.Min)) {
                Icon(AppIcons.Close, contentDescription = stringResource(Res.string.close))
            }
        }
        if (distance != null) {
            Surface(shape = Radius.Control, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text(distance, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
        if (onGoThere != null && sharesOnGoThere) {
            Text(
                stringResource(Res.string.member_card_shares_note, info.groupName ?: stringResource(Res.string.groups_unnamed), f.nickname),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onGoThere != null || onOpenGroup != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (onGoThere != null) {
                    Button(onClick = onGoThere, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = Radius.Control) {
                        Text(stringResource(Res.string.member_card_go), style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (onOpenGroup != null) {
                    OutlinedButton(onClick = onOpenGroup, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = Radius.Control) {
                        Text(stringResource(Res.string.member_card_open_group), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        if (onGoThere != null && MemberCard.targetIsArea(f)) {
            Text(stringResource(Res.string.member_card_area_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
