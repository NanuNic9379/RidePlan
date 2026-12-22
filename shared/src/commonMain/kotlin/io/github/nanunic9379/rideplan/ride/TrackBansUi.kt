package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.route_bans_title
import io.github.nanunic9379.rideplan.resources.track_bans_motorroad
import io.github.nanunic9379.rideplan.resources.track_bans_motorway
import io.github.nanunic9379.rideplan.resources.track_bans_no_access
import io.github.nanunic9379.rideplan.resources.track_bans_partial
import io.github.nanunic9379.rideplan.resources.track_bans_roads
import io.github.nanunic9379.rideplan.resources.track_bans_title
import io.github.nanunic9379.rideplan.resources.track_bans_unchecked
import io.github.nanunic9379.rideplan.resources.track_recompute
import io.github.nanunic9379.rideplan.resources.track_recompute_help
import io.github.nanunic9379.rideplan.resources.track_recomputed
import io.github.nanunic9379.rideplan.resources.track_recomputed_undo
import io.github.nanunic9379.rideplan.route.BanKind
import io.github.nanunic9379.rideplan.route.ClosureOnRide
import io.github.nanunic9379.rideplan.route.ClosureRule
import io.github.nanunic9379.rideplan.route.MonthDay
import androidx.compose.ui.text.intl.Locale
import io.github.nanunic9379.rideplan.personal.dateText
import io.github.nanunic9379.rideplan.profile.civilDate
import kotlin.time.Clock
import io.github.nanunic9379.rideplan.resources.closure_closed
import io.github.nanunic9379.rideplan.resources.closure_date
import io.github.nanunic9379.rideplan.resources.closure_partly_period
import io.github.nanunic9379.rideplan.resources.closure_unknown
import io.github.nanunic9379.rideplan.resources.closure_unnamed
import io.github.nanunic9379.rideplan.resources.closure_where
import io.github.nanunic9379.rideplan.route.TrackBans
import io.github.nanunic9379.rideplan.route.unroutedTrack
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Where the ban check of a track stands (#9). */
internal sealed interface BanCheck {
    data object Running : BanCheck

    /** No road data on the phone for this track, or no part of it could be matched. */
    data object Unchecked : BanCheck

    data class Done(val bans: TrackBans) : BanCheck
}

/**
 * The ban check of an imported track drawn as it is (#9): roads closed to motorcycles and, for a
 * bike under 150 cc ([noMotorways]), motorways. [check] runs on the phone's road data (null = the
 * platform cannot check). Says nothing for a computed route: the engine already kept to the rules.
 * [onRecompute] (#76): the rider asked to turn the track into stops routed on legal roads; null
 * where there is no engine to route it.
 */
@Composable
fun TrackBansSection(
    ride: Ride,
    noMotorways: Boolean,
    check: (suspend (track: List<LatLon>, noMotorways: Boolean) -> TrackBans?)?,
    onRecompute: ((TrackBans) -> Unit)? = null,
) {
    val state = rememberBanCheck(ride, noMotorways, check) ?: return
    TrackBansContent(state, onRecompute = onRecompute)
}

/** The ban check of [ride]'s track as it stands; null for a ride that is not a track drawn as it is. */
@Composable
internal fun rememberBanCheck(
    ride: Ride,
    noMotorways: Boolean,
    check: (suspend (track: List<LatLon>, noMotorways: Boolean) -> TrackBans?)?,
): BanCheck? {
    val applies = ride.unroutedTrack && ride.track.size >= 2
    val track = ride.track
    var state by remember(track, noMotorways) { mutableStateOf<BanCheck>(BanCheck.Running) }
    LaunchedEffect(track, noMotorways, check, applies) {
        if (!applies) return@LaunchedEffect
        state = BanCheck.Running
        val result = check?.let { runCatching { it(track, noMotorways) }.getOrNull() }
        state = if (result == null) BanCheck.Unchecked else BanCheck.Done(result)
    }
    return if (applies) state else null
}

/**
 * After "Recompute on roads" (#76): the ride on screen is routed from the imported track, and
 * [onUndo] puts the original track back. Nothing is shown when there is no [original].
 */
@Composable
fun TrackRecomputedSection(original: Ride?, onUndo: () -> Unit) {
    if (original == null) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(Res.string.track_recomputed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onUndo, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
            Text(stringResource(Res.string.track_recomputed_undo))
        }
    }
}

/**
 * Roads closed to a bike under 150 cc that a computed route still uses (#77, `motorroad=yes`):
 * the engine's motorcycle profile cannot ban them, so the route is checked after it is computed.
 * Nothing is shown when there are none or the bike may use them.
 */
@Composable
fun MotorroadsSection(ride: Ride) {
    if (ride.motorroads.isEmpty()) return
    TrackBansContent(BanCheck.Done(TrackBans(ride.motorroads, 0.0, 0.0)), Res.string.route_bans_title)
}

@Composable
private fun TrackBansLines(
    state: BanCheck,
    title: StringResource = Res.string.track_bans_title,
    onRecompute: ((TrackBans) -> Unit)? = null,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (state) {
        BanCheck.Running -> Unit
        BanCheck.Unchecked -> Text(stringResource(Res.string.track_bans_unchecked), style = MaterialTheme.typography.bodySmall, color = muted)
        is BanCheck.Done -> {
            val bans = state.bans
            if (bans.isEmpty) {
                if (bans.partial) Text(stringResource(Res.string.track_bans_partial), style = MaterialTheme.typography.bodySmall, color = muted)
                return
            }
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { heading() },
                )
                for (kind in BanKind.entries) {
                    val metres = bans.metres(kind)
                    if (metres <= 0) continue
                    val length = distanceText(metres / 1000)
                    val text = when (kind) {
                        BanKind.MOTORWAY -> stringResource(Res.string.track_bans_motorway, length)
                        BanKind.NO_ACCESS -> stringResource(Res.string.track_bans_no_access, length)
                        BanKind.MOTORROAD -> stringResource(Res.string.track_bans_motorroad, length)
                    }
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(AppIcons.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(text, style = MaterialTheme.typography.bodyMedium)
                            val names = bans.names(kind)
                            if (names.isNotEmpty()) {
                                Text(stringResource(Res.string.track_bans_roads, names.joinToString(", ")), style = MaterialTheme.typography.bodySmall, color = muted)
                            }
                        }
                    }
                }
                if (bans.partial) Text(stringResource(Res.string.track_bans_partial), style = MaterialTheme.typography.bodySmall, color = muted)
            }
            if (onRecompute != null) {
                // Recompute on roads (#76): an explicit action, the original track can come back.
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { onRecompute(bans) }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                        Text(stringResource(Res.string.track_recompute))
                    }
                    Text(stringResource(Res.string.track_recompute_help), style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
    }
}

/** The day the ride starts (#145): the ride's own day, today until the rider picks one. */
internal fun rideDayMillis(ride: Ride): Long =
    ride.date?.let { it * 86_400_000L } ?: (Clock.System.now().toEpochMilliseconds().floorDiv(86_400_000L) * 86_400_000L)

internal fun rideMonthDay(ride: Ride): MonthDay {
    val (d, m, _) = civilDate(rideDayMillis(ride))
    return MonthDay(m, d)
}

/** Where each day of the ride starts, in km: just 0 for a ride that is not split into days. */
internal fun rideDayStarts(ride: Ride): List<Double> =
    if (Stages.active(ride)) Stages.split(ride).map { it.startKm }.ifEmpty { listOf(0.0) } else listOf(0.0)

/** The closures a track goes over that are closed on the ride day (#145), in the track-ban block. */
@Composable
private fun TrackClosedRows(closed: List<ClosureOnRide>, ride: Ride) {
    val language = Locale.current.language
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val date = dateText(rideDayMillis(ride))
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (c in closed) {
            val name = c.closure.name(language) ?: stringResource(Res.string.closure_unnamed)
            val rule = c.rule
            val text = when {
                rule is ClosureRule.Seasonal && rule.closed.isNotEmpty() -> stringResource(Res.string.closure_closed, name, periodsText(rule.closed))
                rule is ClosureRule.Seasonal && rule.partly.isNotEmpty() -> stringResource(Res.string.closure_partly_period, name, periodsText(rule.partly))
                else -> stringResource(Res.string.closure_unknown, name)
            }
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Snowflake, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(Res.string.closure_where, distanceText(c.fromKm), distanceText(c.toKm)), style = MaterialTheme.typography.bodySmall, color = muted)
                    if (ride.date == null) Text(stringResource(Res.string.closure_date, date), style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
    }
}

/**
 * The track-ban block: roads the bike may not use (#9) and, for a track drawn as it is, the
 * [closed] roads it goes over on the ride day (#145; [ride] gives the day).
 */
@Composable
internal fun TrackBansContent(
    state: BanCheck,
    title: StringResource = Res.string.track_bans_title,
    onRecompute: ((TrackBans) -> Unit)? = null,
    closed: List<ClosureOnRide> = emptyList(),
    ride: Ride? = null,
) {
    if (closed.isEmpty() || ride == null) {
        TrackBansLines(state, title, onRecompute)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TrackBansLines(state, title, onRecompute)
        TrackClosedRows(closed, ride)
    }
}
