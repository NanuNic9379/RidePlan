package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.NavWarning
import io.github.nanunic9379.rideplan.nav.NavWarningSlot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.resources.follow_confirm_ok
import io.github.nanunic9379.rideplan.resources.follow_confirm_text
import io.github.nanunic9379.rideplan.resources.follow_confirm_title
import io.github.nanunic9379.rideplan.resources.follow_read_only
import io.github.nanunic9379.rideplan.resources.group_quiet
import io.github.nanunic9379.rideplan.resources.group_renewed
import io.github.nanunic9379.rideplan.resources.follow_share
import io.github.nanunic9379.rideplan.resources.follow_switch
import io.github.nanunic9379.rideplan.resources.route_cancel
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.detour_switch
import io.github.nanunic9379.rideplan.nav.Detour
import io.github.nanunic9379.rideplan.resources.friend_speeds_switch
import io.github.nanunic9379.rideplan.resources.friend_warnings_moving_switch
import io.github.nanunic9379.rideplan.resources.friend_warnings_switch
import io.github.nanunic9379.rideplan.resources.friend_warnings_voice_switch
import io.github.nanunic9379.rideplan.resources.friends_empty
import io.github.nanunic9379.rideplan.resources.live_menu_desc
import io.github.nanunic9379.rideplan.resources.live_menu_label
import io.github.nanunic9379.rideplan.resources.live_menu_title
import io.github.nanunic9379.rideplan.resources.live_options
import io.github.nanunic9379.rideplan.resources.live_riders_list
import io.github.nanunic9379.rideplan.resources.live_show_everyone
import io.github.nanunic9379.rideplan.resources.live_share_dismiss
import io.github.nanunic9379.rideplan.resources.live_share_nearby
import io.github.nanunic9379.rideplan.resources.live_share_offline
import io.github.nanunic9379.rideplan.resources.nearby_denied
import io.github.nanunic9379.rideplan.resources.nearby_note
import io.github.nanunic9379.rideplan.resources.nearby_off
import io.github.nanunic9379.rideplan.resources.nearby_settings
import io.github.nanunic9379.rideplan.resources.nearby_switch
import io.github.nanunic9379.rideplan.resources.nearby_unsupported
import io.github.nanunic9379.rideplan.resources.live_share_on
import io.github.nanunic9379.rideplan.resources.live_share_start
import io.github.nanunic9379.rideplan.resources.live_share_stop
import io.github.nanunic9379.rideplan.resources.live_share_stopped_arrived
import io.github.nanunic9379.rideplan.resources.live_share_stopped_time
import io.github.nanunic9379.rideplan.resources.live_share_zone
import io.github.nanunic9379.rideplan.resources.live_share_zone_area
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.listItem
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
                            status.inPrivateZone && status.areaOnly -> Res.string.live_share_zone_area
                            status.inPrivateZone -> Res.string.live_share_zone
                            status.offline && status.nearby -> Res.string.live_share_nearby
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
    NavWarningSlot(NavWarning.SHARE_STOPPED) {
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
}

/**
 * "Share a follow link for people at home" in the group menu (#453): shown only while [enabled]
 * (the switch next to it, off by default), and [onShare] runs only after the rider confirmed the
 * warning that anyone with the link sees the group's live positions.
 */
class FollowLinkActions(
    val enabled: Boolean,
    val onEnabled: (Boolean) -> Unit,
    val onShare: () -> Unit,
)

/**
 * "Riders nearby over Bluetooth" in the group menu (#201): the switch, off by default, with what it
 * does and that it costs battery. [state]: what the phone's Bluetooth can do, shown under the
 * switch while it is on; [denied]: the rider refused the permission the last time.
 */
class NearbyMenuActions(
    val enabled: Boolean,
    val onEnabled: (Boolean) -> Unit,
    val state: NearbyState,
    val denied: Boolean,
    val openSettings: () -> Unit,
)

@Composable
private fun NearbyControl(nearby: NearbyMenuActions, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp)
                .toggleable(value = nearby.enabled, role = Role.Switch, onValueChange = nearby.onEnabled),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(Res.string.nearby_switch), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(Res.string.nearby_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = nearby.enabled, onCheckedChange = null)
        }
        val problem = when {
            !nearby.enabled && nearby.denied -> Res.string.nearby_denied
            !nearby.enabled -> null
            nearby.state == NearbyState.BLUETOOTH_OFF -> Res.string.nearby_off
            nearby.state == NearbyState.UNSUPPORTED -> Res.string.nearby_unsupported
            nearby.state == NearbyState.NO_PERMISSION -> Res.string.nearby_denied
            else -> null
        }
        if (problem != null) {
            Text(stringResource(problem), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            if (problem == Res.string.nearby_off) {
                TextButton(onClick = nearby.openSettings, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.nearby_settings))
                }
            }
        }
    }
}

/**
 * The one control the map keeps for the group (#406, #432): a group icon, the word "Group" and how
 * many riders are on the map. Filled while the rider shares. A tap opens [GroupMenuSheet], where
 * sharing, "Show everyone" and the riders are.
 */
@Composable
fun GroupMenuButton(riders: Int, sharing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.live_menu_desc, riders)
    val mod = modifier.heightIn(min = 64.dp).semantics { contentDescription = description }
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(28.dp))
        val label = stringResource(Res.string.live_menu_label)
        Text(
            if (riders > 0) "$label · $riders" else label,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
    if (sharing) Button(onClick = onClick, modifier = mod, shape = Radius.Control, content = content)
    else FilledTonalButton(onClick = onClick, modifier = mod, shape = Radius.Control, content = content)
}

/**
 * The in-ride group menu (#432): a sheet over the map with the share switch and its status (so
 * "Stop sharing" is two taps away), "Show everyone" and the riders list, each rider with distance,
 * last update and speed (#433). A rider row frames that rider on the map; [onShowSpeeds] is the
 * switch for the speeds, next to them. With [detours] (#407): "Take the fastest way", "Ride there"
 * on each rider, "Back to group route" while one is followed, and their switch.
 * Never shown by itself: only after a tap on [GroupMenuButton].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupMenuSheet(
    hub: LiveShareHub?,
    savedId: String?,
    friends: List<FriendView>?,
    showingEveryone: Boolean,
    onToggleEveryone: () -> Unit,
    showSpeeds: Boolean,
    onShowSpeeds: (Boolean) -> Unit,
    onShow: (FriendView) -> Unit,
    onDismiss: () -> Unit,
    /** Detours from the group route (#407); null when the ride cannot have them. */
    detours: GroupDetourActions? = null,
    /** "Follow from home" links (#453); null when the ride has no group to follow. */
    follow: FollowLinkActions? = null,
    /** "Stopped" and "fell behind" warnings (#200) and their voice; the switches call [onWarnings]. */
    warnings: GroupWarningPrefs = GroupWarningPrefs(),
    onWarnings: (GroupWarningPrefs) -> Unit = {},
    /** Bluetooth between nearby bikes (#201); null where the phone or platform cannot. */
    nearby: NearbyMenuActions? = null,
    /** What to say when nobody is listed: see [GroupEmptyNote]. */
    emptyNote: GroupEmptyNote = GroupEmptyNote.YET,
) {
    var confirmFollow by remember { mutableStateOf(false) }
    // The switches of the group (#522) are in a sheet of their own: the menu keeps sharing, "Show everyone" and the riders.
    var options by remember { mutableStateOf(false) }
    val hasOptions = nearby != null || detours != null || follow != null || friends != null
    if (options) GroupOptionsSheet(
        nearby = nearby,
        detours = detours,
        follow = follow,
        showWarnings = friends != null,
        warnings = warnings,
        onWarnings = onWarnings,
        showSpeedsSwitch = !friends.isNullOrEmpty(),
        showSpeeds = showSpeeds,
        onShowSpeeds = onShowSpeeds,
        onShare = { confirmFollow = true },
        onDismiss = { options = false },
    )
    if (confirmFollow && follow != null) {
        AlertDialog(
            onDismissRequest = { confirmFollow = false },
            title = { Text(stringResource(Res.string.follow_confirm_title)) },
            text = { FollowConfirmText() },
            confirmButton = {
                TextButton(onClick = { confirmFollow = false; follow.onShare() }, Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.follow_confirm_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmFollow = false }, Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.route_cancel))
                }
            },
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "title") {
                Text(stringResource(Res.string.live_menu_title), style = MaterialTheme.typography.titleLarge)
            }
            if (hub != null && savedId != null) item(key = "share") { ShareControl(hub, savedId, Modifier.fillMaxWidth()) }
            if (hasOptions) item(key = "options") {
                FilledTonalButton(
                    onClick = { options = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    shape = Radius.Control,
                ) {
                    Text(stringResource(Res.string.live_options), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Icon(AppIcons.Chevron, contentDescription = null)
                }
            }
            if (!friends.isNullOrEmpty()) item(key = "everyone") {
                val mod = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                val label: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    Text(stringResource(Res.string.live_show_everyone), style = MaterialTheme.typography.titleMedium)
                }
                if (showingEveryone) Button(onClick = onToggleEveryone, modifier = mod, shape = Radius.Control, content = label)
                else FilledTonalButton(onClick = onToggleEveryone, modifier = mod, shape = Radius.Control, content = label)
            }
            if (detours != null) {
                if (detours.active != null) item(key = "resume") {
                    ResumeGroupRouteButton(detours.onResume, Modifier.fillMaxWidth())
                }
                if (detours.enabled && detours.active != Detour.Fastest) item(key = "fastest") {
                    FastestWayButton(detours.onFastest, Modifier.fillMaxWidth())
                }
            }
            if (friends != null) {
                item(key = "riders") {
                    Text(stringResource(Res.string.live_riders_list), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                }
                if (friends.isEmpty()) {
                    item(key = "empty") {
                        Text(stringResource(emptyNote.text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp))
                    }
                } else {
                    items(friends, key = { "f:" + it.id }) { f ->
                        val goTo = detours?.takeIf { it.enabled }?.let { d -> { d.onGoTo(f) } }
                        Box(listItem()) { FriendRow(f, showSpeeds, onGoTo = goTo) { onShow(f) } }
                    }
                }
            }
            item(key = "close") {
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 64.dp), shape = Radius.Control) {
                    Text(stringResource(Res.string.close), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** Why nobody is listed in the group menu. */
enum class GroupEmptyNote(val text: org.jetbrains.compose.resources.StringResource) {
    /** Nothing heard yet: normal at the start. */
    YET(Res.string.friends_empty),
    /** Nobody heard for a while, and no notice of a new link. */
    QUIET(Res.string.group_quiet),
    /** The organiser renewed the link: ask them for the new one. */
    RENEWED(Res.string.group_renewed),
    ;

    companion object {
        fun of(renewed: Boolean, quiet: Boolean) = if (renewed) RENEWED else if (quiet) QUIET else YET
    }
}

/** The follow confirmation: who sees what, and that followers only watch. */
@Composable
internal fun FollowConfirmText() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.follow_confirm_text))
        Text(stringResource(Res.string.follow_read_only), style = MaterialTheme.typography.titleSmall)
    }
}

/** The follow confirmation as the rider sees it (screenshot tests). */
@Composable
fun FollowConfirmPreview() {
    androidx.compose.material3.Surface(
        Modifier.padding(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(Res.string.follow_confirm_title), style = MaterialTheme.typography.headlineSmall)
            FollowConfirmText()
        }
    }
}

/** One switch of the group menu: the whole row toggles it, at least 64 dp high. */
@Composable
private fun MenuSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** The switches of the group (#522): bluetooth, detours, the follow link, the rider warnings and the speeds. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupOptionsSheet(
    nearby: NearbyMenuActions?,
    detours: GroupDetourActions?,
    follow: FollowLinkActions?,
    showWarnings: Boolean,
    warnings: GroupWarningPrefs,
    onWarnings: (GroupWarningPrefs) -> Unit,
    showSpeedsSwitch: Boolean,
    showSpeeds: Boolean,
    onShowSpeeds: (Boolean) -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "title") { Text(stringResource(Res.string.live_options), style = MaterialTheme.typography.titleLarge) }
            if (nearby != null) item(key = "nearby") { NearbyControl(nearby, Modifier.fillMaxWidth()) }
            if (detours != null) item(key = "detours") { MenuSwitch(stringResource(Res.string.detour_switch), detours.enabled, detours.onEnabled) }
            if (follow != null) {
                item(key = "follow-switch") { MenuSwitch(stringResource(Res.string.follow_switch), follow.enabled, follow.onEnabled) }
                if (follow.enabled) item(key = "follow-share") {
                    FilledTonalButton(
                        onClick = onShare,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        shape = Radius.Control,
                    ) {
                        Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(24.dp))
                        Text(stringResource(Res.string.follow_share), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            // The warnings are about the riders (#200).
            if (showWarnings) {
                item(key = "warnings") {
                    MenuSwitch(stringResource(Res.string.friend_warnings_switch), warnings.shown) { onWarnings(warnings.copy(shown = it)) }
                }
                if (warnings.shown) item(key = "warnings-moving") {
                    MenuSwitch(stringResource(Res.string.friend_warnings_moving_switch), warnings.moving) { onWarnings(warnings.copy(moving = it)) }
                }
                if (warnings.shown) item(key = "warnings-voice") {
                    MenuSwitch(stringResource(Res.string.friend_warnings_voice_switch), warnings.spoken) { onWarnings(warnings.copy(spoken = it)) }
                }
            }
            if (showSpeedsSwitch) item(key = "speeds") { MenuSwitch(stringResource(Res.string.friend_speeds_switch), showSpeeds, onShowSpeeds) }
            item(key = "close") {
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 64.dp), shape = Radius.Control) {
                    Text(stringResource(Res.string.close), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
