package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.personal.decimalComma
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nav_arrived_title
import io.github.nanunic9379.rideplan.resources.nav_follow_track
import io.github.nanunic9379.rideplan.resources.nav_off_track
import io.github.nanunic9379.rideplan.resources.nav_paused_text
import io.github.nanunic9379.rideplan.resources.nav_permission_text
import io.github.nanunic9379.rideplan.resources.nav_reroute_failed
import io.github.nanunic9379.rideplan.resources.nav_rerouting
import io.github.nanunic9379.rideplan.resources.nav_waiting_gps
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.ui.TabularFigures
import org.jetbrains.compose.resources.stringResource

/** Navigation in the small floating window when the rider leaves the app (#439). */
object NavPip {
    /** A turn banner is wider than tall. */
    const val ASPECT_WIDTH = 3
    const val ASPECT_HEIGHT = 2

    /**
     * Whether the phone should keep the app in a floating window when the rider leaves it: only
     * while navigating, and only when the setting is on. Anywhere else leaving the app does what
     * it always did.
     */
    fun wanted(navigating: Boolean, enabled: Boolean): Boolean = navigating && enabled
}

/** What the floating window shows: the next turn, or what the navigation is doing instead. */
internal sealed interface PipView {
    data object NoPermission : PipView
    data object Paused : PipView
    data object Waiting : PipView
    data object Rerouting : PipView
    data object RerouteFailed : PipView
    data class Arrived(val remainingM: Double) : PipView
    data class Follow(val remainingM: Double) : PipView
    data class OffTrack(val distanceM: Double) : PipView

    /** [label] is the road to take, or the instruction when the road has no name. */
    data class Turn(val sign: TurnSign, val distanceM: Double, val label: String) : PipView
}

/**
 * The same choices as the banner of the full screen, without anything to tap. [guide] is the
 * position on a track that cannot be re-routed, while the rider is away from it.
 */
internal fun pipView(
    permission: Boolean?,
    paused: Boolean,
    update: NavUpdate?,
    rerouting: Boolean,
    rerouteFailed: Boolean,
    canReroute: Boolean,
    guide: NavUpdate?,
): PipView {
    val u = update
    return when {
        permission == false -> PipView.NoPermission
        paused -> PipView.Paused
        u == null -> PipView.Waiting
        rerouting -> PipView.Rerouting
        u.offRoute && rerouteFailed -> PipView.RerouteFailed
        u.offRoute && !canReroute -> {
            val next = guide?.next
            val toNext = guide?.distanceToNextM
            if (guide != null && guide.onRoute && next != null && toNext != null && !next.maneuver.isArrival) {
                PipView.Turn(next.maneuver.sign, toNext, pipLabel(next.maneuver.streets.firstOrNull(), next.maneuver.instruction))
            } else {
                PipView.OffTrack(u.rejoin?.distanceM ?: u.offsetM)
            }
        }
        u.finished -> PipView.Arrived(u.remainingM)
        u.next != null && u.distanceToNextM != null ->
            PipView.Turn(u.next.maneuver.sign, u.distanceToNextM, pipLabel(u.next.maneuver.streets.firstOrNull(), u.next.maneuver.instruction))
        else -> PipView.Follow(u.remainingM)
    }
}

/** The road to take if it has a name (the arrow already says which way), else the instruction. */
internal fun pipLabel(street: String?, instruction: String): String = street?.takeIf { it.isNotBlank() } ?: instruction

/**
 * The compact layout of the floating window: the next turn in large, high-contrast type, nothing
 * to tap (the system only lets the rider move it, enlarge it or close it).
 */
@Composable
internal fun PipNavigation(session: NavigationSession, modifier: Modifier = Modifier) {
    val view = pipView(
        permission = session.permission,
        paused = session.paused,
        update = session.update,
        rerouting = session.rerouting,
        rerouteFailed = session.rerouteFailed,
        canReroute = session.navigator.route.canReroute,
        guide = session.guideUpdate,
    )
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.fillMaxSize(), color = scheme.inverseSurface, contentColor = scheme.inverseOnSurface) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
            // The arrow takes about half of the height, so the window can be resized from tiny to large.
            val arrow = (maxHeight * 0.5f).coerceIn(24.dp, 120.dp)
            val big = (maxHeight.value * 0.28f).coerceIn(14f, 44f).sp
            val small = (maxHeight.value * 0.14f).coerceIn(10f, 22f).sp
            when (view) {
                is PipView.Turn -> TurnRow(view.sign, pipDistance(view.distanceM), view.label, arrow, big, small)
                is PipView.Arrived -> TurnRow(TurnSign.ARRIVE, pipDistance(view.remainingM), stringResource(Res.string.nav_arrived_title), arrow, big, small)
                is PipView.Follow -> TurnRow(TurnSign.STRAIGHT, pipDistance(view.remainingM), stringResource(Res.string.nav_follow_track), arrow, big, small)
                is PipView.OffTrack -> PipMessage(stringResource(Res.string.nav_off_track, pipDistance(view.distanceM)), big)
                PipView.NoPermission -> PipMessage(stringResource(Res.string.nav_permission_text), small)
                PipView.Paused -> PipMessage(stringResource(Res.string.nav_paused_text), small)
                PipView.Waiting -> PipMessage(stringResource(Res.string.nav_waiting_gps), big)
                PipView.Rerouting -> PipMessage(stringResource(Res.string.nav_rerouting), big)
                PipView.RerouteFailed -> PipMessage(stringResource(Res.string.nav_reroute_failed), small)
            }
        }
    }
}

@Composable
private fun pipDistance(m: Double): String = Measures.shortDistance(m, LocalUnits.current, decimalComma())

@Composable
private fun TurnRow(sign: TurnSign, distance: String, label: String, arrow: Dp, big: TextUnit, small: TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TurnArrow(sign, MaterialTheme.colorScheme.inverseOnSurface, Modifier.size(arrow))
        Column(Modifier.weight(1f)) {
            Text(
                distance,
                style = TextStyle(fontSize = big, fontWeight = FontWeight.Medium, lineHeight = big * 1.1f).merge(TabularFigures),
                maxLines = 1,
            )
            Text(label, style = TextStyle(fontSize = small, lineHeight = small * 1.2f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PipMessage(text: String, size: TextUnit) {
    Text(text, style = TextStyle(fontSize = size, lineHeight = size * 1.2f, fontWeight = FontWeight.Medium), maxLines = 4, overflow = TextOverflow.Ellipsis)
}
