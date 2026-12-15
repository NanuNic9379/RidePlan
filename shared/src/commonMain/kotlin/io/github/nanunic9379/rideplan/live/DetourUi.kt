package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.NavWarning
import io.github.nanunic9379.rideplan.nav.NavWarningSlot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.nav.Detour
import io.github.nanunic9379.rideplan.nav.NavigationSession
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.detour_dismiss
import io.github.nanunic9379.rideplan.resources.detour_failed
import io.github.nanunic9379.rideplan.resources.detour_fastest
import io.github.nanunic9379.rideplan.resources.detour_fastest_hint
import io.github.nanunic9379.rideplan.resources.detour_go
import io.github.nanunic9379.rideplan.resources.detour_go_desc
import io.github.nanunic9379.rideplan.resources.detour_on_hold
import io.github.nanunic9379.rideplan.resources.detour_resume
import io.github.nanunic9379.rideplan.resources.detour_to_finish
import io.github.nanunic9379.rideplan.resources.detour_to_rider
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * The detours of the group menu (#407): what is active and what to do. [enabled] is the rider's
 * switch, shown in the menu next to the buttons; off, only "Back to group route" stays.
 */
class GroupDetourActions(
    val enabled: Boolean,
    val onEnabled: (Boolean) -> Unit,
    val active: Detour?,
    val onGoTo: (FriendView) -> Unit,
    val onFastest: () -> Unit,
    val onResume: () -> Unit,
)

/** "Ride there" on a rider's row (#407): glove-size, read out with the rider's name. */
@Composable
internal fun GoToRiderButton(f: FriendView, onClick: () -> Unit) {
    val description = stringResource(Res.string.detour_go_desc, f.nickname)
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = Touch.Glove).semantics { contentDescription = description },
        shape = Radius.Control,
    ) { Text(stringResource(Res.string.detour_go), style = MaterialTheme.typography.titleSmall) }
}

/** "Back to group route" while a detour is followed (#407). */
@Composable
internal fun ResumeGroupRouteButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = Touch.Glove), shape = Radius.Control) {
        Text(stringResource(Res.string.detour_resume), style = MaterialTheme.typography.titleMedium)
    }
}

/** "Take the fastest way" with what it does, in plain words (#407). */
@Composable
internal fun FastestWayButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp), shape = Radius.Control) {
            Text(stringResource(Res.string.detour_fastest), style = MaterialTheme.typography.titleMedium)
        }
        Text(stringResource(Res.string.detour_fastest_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * On the map while a detour is followed (#407): where the road goes now, that the group route is
 * on hold and the button to go back to it. Also the short note when a detour could not be found.
 */
@Composable
fun DetourBanner(session: NavigationSession, modifier: Modifier = Modifier) {
    val d = session.detour
    if (d != null) {
        NavWarningSlot(NavWarning.DETOUR) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = MaterialTheme.shapes.large,
                modifier = modifier,
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    val title = when (d) {
                        is Detour.ToRider -> stringResource(Res.string.detour_to_rider, d.nickname)
                        Detour.Fastest -> stringResource(Res.string.detour_to_finish)
                    }
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(Res.string.detour_on_hold), style = MaterialTheme.typography.bodyMedium)
                    ResumeGroupRouteButton(session::resumeGroupRoute, Modifier.align(Alignment.End).padding(top = 4.dp))
                }
            }
        }
    } else if (session.detourFailed) {
        NavWarningSlot(NavWarning.DETOUR) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.large,
                modifier = modifier,
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(stringResource(Res.string.detour_failed), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = session::dismissDetourFailed, Modifier.align(Alignment.End).heightIn(min = Touch.Glove)) {
                        Text(stringResource(Res.string.detour_dismiss))
                    }
                }
            }
        }
    }
}

/**
 * Keeps the road of "Go to this rider" on the rider as their position arrives (#407); the session
 * decides when it is worth a new road. A rider without signal keeps their last known place.
 */
@Composable
fun FollowDetourRider(session: NavigationSession, friends: List<FriendView>?) {
    val id = (session.detour as? Detour.ToRider)?.id ?: return
    val point = friends?.firstOrNull { it.id == id }?.takeIf { !it.stale }?.point ?: return
    LaunchedEffect(id, point) { session.moveDetourTarget(id, point) }
}
