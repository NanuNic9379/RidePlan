package io.github.nanunic9379.rideplan.live

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.is24HourClock
import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.room_share_1h
import io.github.nanunic9379.rideplan.resources.room_share_30min
import io.github.nanunic9379.rideplan.resources.room_share_card_active
import io.github.nanunic9379.rideplan.resources.room_share_city
import io.github.nanunic9379.rideplan.resources.room_share_exact
import io.github.nanunic9379.rideplan.resources.room_share_explain_ok
import io.github.nanunic9379.rideplan.resources.room_share_explain_text
import io.github.nanunic9379.rideplan.resources.room_share_explain_title
import io.github.nanunic9379.rideplan.resources.room_share_extend
import io.github.nanunic9379.rideplan.resources.room_share_extend_note
import io.github.nanunic9379.rideplan.resources.room_share_follow_warning
import io.github.nanunic9379.rideplan.resources.room_share_for
import io.github.nanunic9379.rideplan.resources.room_share_hint
import io.github.nanunic9379.rideplan.resources.room_share_left
import io.github.nanunic9379.rideplan.resources.room_share_manage
import io.github.nanunic9379.rideplan.resources.room_share_manage_sub
import io.github.nanunic9379.rideplan.resources.room_share_manage_title
import io.github.nanunic9379.rideplan.resources.room_share_manage_with
import io.github.nanunic9379.rideplan.resources.room_share_no_relays
import io.github.nanunic9379.rideplan.resources.room_share_not_now
import io.github.nanunic9379.rideplan.resources.room_share_permission
import io.github.nanunic9379.rideplan.resources.room_share_pill
import io.github.nanunic9379.rideplan.resources.room_share_pill_desc
import io.github.nanunic9379.rideplan.resources.room_share_precision
import io.github.nanunic9379.rideplan.resources.room_share_start
import io.github.nanunic9379.rideplan.resources.room_share_stop
import io.github.nanunic9379.rideplan.resources.room_share_title
import io.github.nanunic9379.rideplan.resources.room_share_tonight
import io.github.nanunic9379.rideplan.resources.room_share_who_city
import io.github.nanunic9379.rideplan.resources.room_share_who_exact
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.route.durationFormatter
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** "1 h 05 min" or "42 min": the time left, rounded up to the minute, in the app language. */
@Composable
internal fun leftText(ms: Long): String =
    durationFormatter()(((ms.coerceAtLeast(0) + 59_999L) / 60_000L).toInt())

/** The time of day of [wallMs] (epoch ms) on this phone's clock. */
@Composable
internal fun clockText(wallMs: Long): String {
    val minutes = (((wallMs + localUtcOffsetMinutes(wallMs) * 60_000L) / 60_000L) % 1440L).toInt()
    return StopPlan.timeText(minutes, is24HourClock())
}

/** Recomposes every [everyMs] so a countdown moves on. */
@Composable
internal fun ticking(everyMs: Long = 15_000L): Int {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(everyMs); tick++ } }
    return tick
}

/**
 * On the ride's page, under the group (#617): share the position with the group outside a ride,
 * or see that it is shared and manage it. Shown only while the switch in Settings is on; the
 * platform decides whether it can share at all ([actions] null = nothing is drawn).
 */
@Composable
fun RoomShareCard(
    actions: RoomShareActions?,
    settings: AppSettings,
    groupId: String,
    roomName: String,
    onExplained: () -> Unit,
    /** The switch that allows this card: "Share my position in groups", or "Groups" for a group page (#835). */
    allowed: Boolean = settings.roomShare,
) {
    if (actions == null || !allowed) return
    val hub = actions.hub
    val mine = hub.status?.takeIf { it.room && it.groupId == groupId }
    var starting by remember { mutableStateOf(false) }
    var explaining by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
    if (mine != null) ticking()
    RoomShareCardContent(
        roomName = roomName,
        left = mine?.endsAtWallMs?.let { wall -> stringResource(Res.string.room_share_left, leftText(hub.roomRemainingMs() ?: 0L), clockText(wall)) },
        active = mine != null,
        onStart = { if (settings.roomShareExplained) starting = true else explaining = true },
        onManage = { managing = true },
    )
    if (explaining) RoomShareExplanation(
        onContinue = { explaining = false; onExplained(); starting = true },
        onDismiss = { explaining = false },
    )
    if (starting) RoomShareStartSheet(actions, settings, groupId, roomName, onDismiss = { starting = false })
    if (managing) RoomShareManageSheet(hub, onDismiss = { managing = false })
}

/** The card itself, without any state: what it says and its one action (also for screenshots). */
@Composable
internal fun RoomShareCardContent(roomName: String, active: Boolean, left: String?, onStart: () -> Unit, onManage: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(24.dp))
                Column {
                    Text(
                        if (active) stringResource(Res.string.room_share_card_active) else stringResource(Res.string.room_share_hint, roomName),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (active && left != null) {
                        Text(left, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (active) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onManage),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.room_share_manage), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(Res.string.room_share_manage_sub),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Button(onClick = onStart, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = Radius.Control) {
                    Text(stringResource(Res.string.room_share_title))
                }
            }
        }
    }
}

/**
 * The same sharing from the map of a ride with a group (#617): one button over the map that
 * starts it (the same explanation and start sheet as the ride page) or, while this ride's group is
 * being shared with, stops it at once. Drawn only with the switch in Settings on.
 */
@Composable
fun RoomShareMapButton(
    actions: RoomShareActions?,
    settings: AppSettings,
    groupId: String,
    roomName: String,
    onExplained: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (actions == null || !settings.roomShare) return
    val hub = actions.hub
    val mine = hub.status?.takeIf { it.room && it.groupId == groupId }
    var starting by remember { mutableStateOf(false) }
    var explaining by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(if (mine != null) Res.string.room_share_stop else Res.string.room_share_title)
    Surface(
        onClick = { if (mine != null) hub.stopSharing(ShareStop.BY_RIDER) else if (settings.roomShareExplained) starting = true else explaining = true },
        shape = Radius.Control,
        color = if (mine != null) scheme.errorContainer else scheme.surfaceContainerHigh,
        contentColor = if (mine != null) scheme.onErrorContainer else scheme.onSurface,
        shadowElevation = 3.dp,
        modifier = modifier.heightIn(min = Touch.Glove),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(24.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (explaining) RoomShareExplanation(
        onContinue = { explaining = false; onExplained(); starting = true },
        onDismiss = { explaining = false },
    )
    if (starting) RoomShareStartSheet(actions, settings, groupId, roomName, onDismiss = { starting = false })
}

/** Shown once, before the first sharing: five lines on who sees what, and how it ends. */
@Composable
private fun RoomShareExplanation(onContinue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Group, contentDescription = null) },
        title = { Text(stringResource(Res.string.room_share_explain_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(Res.string.room_share_explain_text), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { Button(onClick = onContinue, shape = Radius.Control) { Text(stringResource(Res.string.room_share_explain_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.room_share_not_now)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomShareStartSheet(
    actions: RoomShareActions,
    settings: AppSettings,
    groupId: String,
    roomName: String,
    onDismiss: () -> Unit,
) {
    val hub = actions.hub
    val scope = rememberCoroutineScope()
    val durations = RoomShareDuration.entries
    val precisions = SharePrecision.entries
    var duration by remember { mutableStateOf(settings.roomShareDuration) }
    var precision by remember { mutableStateOf(settings.roomSharePrecision) }
    var denied by remember { mutableStateOf(false) }
    val reachable = remember { hub.groupFor(groupId) != null }
    val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
    val length = RoomSharePolicy.durationMs(duration, now, localUtcOffsetMinutes(now))
    val ends = clockText(now + length)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(Res.string.room_share_title), style = MaterialTheme.typography.titleLarge)
            Text(roomName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(Res.string.room_share_for), style = MaterialTheme.typography.labelLarge)
            ChoiceGrid(
                listOf(Res.string.room_share_30min, Res.string.room_share_1h, Res.string.room_share_tonight).map { stringResource(it) },
                durations.indexOf(duration),
            ) { duration = durations[it] }
            Text(stringResource(Res.string.room_share_precision), style = MaterialTheme.typography.labelLarge)
            ChoiceGrid(
                listOf(Res.string.room_share_exact, Res.string.room_share_city).map { stringResource(it) },
                precisions.indexOf(precision),
            ) { precision = precisions[it] }
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = Radius.Control) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(if (precision == SharePrecision.CITY) Res.string.room_share_who_city else Res.string.room_share_who_exact, ends, roomName),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (settings.followLinks) {
                        Text(stringResource(Res.string.room_share_follow_warning), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (!reachable) Text(stringResource(Res.string.room_share_no_relays), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            if (denied) Text(stringResource(Res.string.room_share_permission), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            Button(
                onClick = {
                    scope.launch {
                        if (!actions.request()) { denied = true; return@launch }
                        val at = kotlin.time.Clock.System.now().toEpochMilliseconds()
                        val ms = RoomSharePolicy.durationMs(duration, at, localUtcOffsetMinutes(at))
                        if (hub.startRoomSharing(groupId, roomName, ms, precision)) onDismiss()
                    }
                },
                enabled = reachable,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.room_share_start)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomShareManageSheet(hub: LiveShareHub, onDismiss: () -> Unit) {
    ticking()
    val status = hub.status?.takeIf { it.room }
    if (status == null) { LaunchedEffect(Unit) { onDismiss() }; return }
    val left = hub.roomRemainingMs() ?: 0L
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(Res.string.room_share_manage_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(
                    Res.string.room_share_manage_with,
                    status.roomName.orEmpty(),
                    stringResource(if (status.precision == SharePrecision.CITY) Res.string.room_share_city else Res.string.room_share_exact),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            status.endsAtWallMs?.let { wall ->
                Text(
                    stringResource(Res.string.room_share_left, leftText(left), clockText(wall)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            OutlinedButton(
                onClick = { hub.extendRoomSharing() },
                enabled = hub.canExtendRoomSharing(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.room_share_extend)) }
            Text(stringResource(Res.string.room_share_extend_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = { hub.stopSharing(ShareStop.BY_RIDER); onDismiss() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = Radius.Control,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(stringResource(Res.string.room_share_stop)) }
        }
    }
}

/**
 * The always-visible sign that the position is shared (#617): a capsule at the top of the app
 * with the room, the time left and Stop. A tap opens the sheet to prolong or stop. Not drawn
 * during navigation, which has its own control.
 */
@Composable
fun RoomSharePill(hub: LiveShareHub, modifier: Modifier = Modifier) {
    ticking()
    val status = hub.status?.takeIf { it.room } ?: return
    var managing by remember { mutableStateOf(false) }
    val left = leftText(hub.roomRemainingMs() ?: 0L)
    val description = stringResource(Res.string.room_share_pill_desc)
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.extraLarge,
        shadowElevation = 4.dp,
        modifier = modifier.padding(horizontal = 12.dp).fillMaxWidth().semantics { contentDescription = description }
            .heightIn(min = 48.dp).clickable { managing = true },
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.room_share_pill, status.roomName.orEmpty(), left),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            TextButton(onClick = { hub.stopSharing(ShareStop.BY_RIDER) }, Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(Res.string.room_share_stop), color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
    if (managing) RoomShareManageSheet(hub, onDismiss = { managing = false })
}
