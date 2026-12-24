package io.github.nanunic9379.rideplan.live

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.app_logo
import io.github.nanunic9379.rideplan.resources.share_live_card_app
import io.github.nanunic9379.rideplan.resources.share_live_card_with
import io.github.nanunic9379.rideplan.resources.share_live_pill_desc
import io.github.nanunic9379.rideplan.resources.share_live_prolong
import io.github.nanunic9379.rideplan.resources.share_live_state_area
import io.github.nanunic9379.rideplan.resources.share_live_state_held
import io.github.nanunic9379.rideplan.resources.share_live_state_sending
import io.github.nanunic9379.rideplan.resources.share_live_state_waiting
import io.github.nanunic9379.rideplan.resources.room_share_left
import io.github.nanunic9379.rideplan.resources.room_share_stop
import io.github.nanunic9379.rideplan.ui.Radius
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** What the live position is doing right now. The three states are told apart by the dot's shape, not by colour. */
enum class ShareLiveState { SENDING, HELD_BACK, WAITING, AREA_ONLY }

/** The shape of the dot of each state: solid, a ring, a dashed ring. */
enum class ShareDotShape { SOLID, RING, DASHED }

object LiveShareIndicator {
    /** Height of the row kept free under the status bar while sharing (dp). */
    const val ROW_DP = 40

    /** A private zone beats a missing connection: in a zone nothing is sent whatever the network does. */
    fun state(inPrivateZone: Boolean, offline: Boolean, areaOnly: Boolean = false): ShareLiveState = when {
        inPrivateZone && areaOnly -> ShareLiveState.AREA_ONLY
        inPrivateZone -> ShareLiveState.HELD_BACK
        offline -> ShareLiveState.WAITING
        else -> ShareLiveState.SENDING
    }

    fun dot(state: ShareLiveState): ShareDotShape = when (state) {
        ShareLiveState.SENDING -> ShareDotShape.SOLID
        ShareLiveState.HELD_BACK, ShareLiveState.AREA_ONLY -> ShareDotShape.RING
        ShareLiveState.WAITING -> ShareDotShape.DASHED
    }

    /** The minutes left, rounded up, never below 1 while some time is left: "0 min" is never shown for a running share. */
    fun minutesLeft(ms: Long): Int = if (ms <= 0L) 0 else ((ms + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
}

@Composable
private fun LiveDot(shape: ShareDotShape) {
    val color = MaterialTheme.colorScheme.primary
    val d = 10.dp
    when (shape) {
        ShareDotShape.SOLID -> Box(Modifier.size(d).clip(CircleShape).background(color))
        ShareDotShape.RING -> Box(Modifier.size(d).border(2.dp, color, CircleShape))
        ShareDotShape.DASHED -> Box(
            Modifier.size(d).drawBehind {
                val w = 2.dp.toPx()
                drawCircle(
                    color,
                    radius = (size.minDimension - w) / 2f,
                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 1.6f, w * 1.5f))),
                )
            },
        )
    }
}

/** The pill: a 32 dp capsule inside a 48 dp touch area. */
@Composable
internal fun LiveSharePill(state: ShareLiveState, timeText: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.requiredHeight(48.dp)
            .semantics(mergeDescendants = true) { contentDescription = description; role = Role.Button }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = CircleShape,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 2.dp,
        ) {
            Row(
                Modifier.heightIn(min = 32.dp).padding(start = 10.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiveDot(LiveShareIndicator.dot(state))
                Text(timeText, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
private fun stateWords(state: ShareLiveState): String = stringResource(
    when (state) {
        ShareLiveState.SENDING -> Res.string.share_live_state_sending
        ShareLiveState.HELD_BACK -> Res.string.share_live_state_held
        ShareLiveState.AREA_ONLY -> Res.string.share_live_state_area
        ShareLiveState.WAITING -> Res.string.share_live_state_waiting
    },
)

/** The card a tap opens: who, time left, what is happening, Prolong (when possible) and Stop. */
@Composable
internal fun LiveShareCard(
    who: String,
    state: ShareLiveState,
    left: String,
    endsAt: String,
    canExtend: Boolean,
    onExtend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = Radius.Card,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 8.dp,
        modifier = modifier.width(312.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(Res.drawable.app_logo), contentDescription = null, modifier = Modifier.size(22.dp).clip(Radius.Control))
                Text(stringResource(Res.string.share_live_card_app), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(Res.string.share_live_card_with, who), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(Res.string.room_share_left, left, endsAt), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveDot(LiveShareIndicator.dot(state))
                Text(stateWords(state), style = MaterialTheme.typography.bodyMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canExtend) OutlinedButton(
                    onClick = onExtend,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = Radius.Control,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                ) { Text(stringResource(Res.string.share_live_prolong), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                Button(
                    onClick = onStop,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = Radius.Control,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                ) { Text(stringResource(Res.string.room_share_stop), maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/**
 * The always-visible sign that the position is shared (alternative A of the canvas): a small pill
 * in a 40 dp row under the status bar, right-aligned; a tap opens a card with Prolong and Stop.
 * The caller keeps the row free ([LiveShareIndicator.ROW_DP]) so nothing is covered. No animation.
 * Not drawn during navigation, which has its own control.
 */
@Composable
fun LiveShareIndicatorHost(hub: LiveShareHub, modifier: Modifier = Modifier) {
    ticking()
    val status = hub.status?.takeIf { it.room } ?: return
    var open by remember { mutableStateOf(false) }
    val state = LiveShareIndicator.state(status.inPrivateZone, status.offline, status.areaOnly)
    val ms = hub.roomRemainingMs() ?: 0L
    val left = leftText(ms)
    val who = status.roomName.orEmpty()
    val minutes = LiveShareIndicator.minutesLeft(ms)
    val pillText = minutesText(minutes)
    val description = stringResource(Res.string.share_live_pill_desc, who, left)
    Box(modifier.fillMaxSize()) {
        if (open) Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = false }
                .background(Color.Black.copy(alpha = 0.4f)),
        )
        Column(Modifier.align(Alignment.TopEnd).padding(horizontal = 12.dp), horizontalAlignment = Alignment.End) {
            Box(Modifier.height(LiveShareIndicator.ROW_DP.dp), contentAlignment = Alignment.CenterEnd) {
                LiveSharePill(state, pillText, description, onClick = { open = !open })
            }
            if (open) {
                LiveShareCard(
                    who = who,
                    state = state,
                    left = left,
                    endsAt = status.endsAtWallMs?.let { clockText(it) }.orEmpty(),
                    canExtend = hub.canExtendRoomSharing(),
                    onExtend = { hub.extendRoomSharing(); open = false },
                    onStop = { hub.stopSharing(ShareStop.BY_RIDER); open = false },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** "58 min" in the pill; past an hour it reads "1 h 05 min", as everywhere else. */
@Composable
private fun minutesText(minutes: Int): String = leftText(minutes * 60_000L)
