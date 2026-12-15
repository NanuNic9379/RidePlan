package io.github.nanunic9379.rideplan.track

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.log.Circuit
import io.github.nanunic9379.rideplan.log.CircuitCheck
import io.github.nanunic9379.rideplan.log.CircuitSession
import io.github.nanunic9379.rideplan.log.Lap
import io.github.nanunic9379.rideplan.log.LapKind
import io.github.nanunic9379.rideplan.log.LapSplit
import io.github.nanunic9379.rideplan.log.StartFinishLine
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.nav.NavNotice
import io.github.nanunic9379.rideplan.nav.NavigationPlatform
import io.github.nanunic9379.rideplan.personal.GroupDivider
import io.github.nanunic9379.rideplan.personal.NavRow
import io.github.nanunic9379.rideplan.personal.NoteCard
import io.github.nanunic9379.rideplan.personal.RowGroup
import io.github.nanunic9379.rideplan.personal.SectionLabel
import io.github.nanunic9379.rideplan.personal.SubPage
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.loop_cancel
import io.github.nanunic9379.rideplan.resources.nav_notice_channel
import io.github.nanunic9379.rideplan.resources.track_add_circuit
import io.github.nanunic9379.rideplan.resources.track_best_lap
import io.github.nanunic9379.rideplan.resources.track_best_tag
import io.github.nanunic9379.rideplan.resources.track_check_missing
import io.github.nanunic9379.rideplan.resources.track_check_unavailable
import io.github.nanunic9379.rideplan.resources.track_checking
import io.github.nanunic9379.rideplan.resources.track_circuit_name
import io.github.nanunic9379.rideplan.resources.track_circuits
import io.github.nanunic9379.rideplan.resources.track_delete_circuit
import io.github.nanunic9379.rideplan.resources.track_delete_confirm
import io.github.nanunic9379.rideplan.resources.track_end_session
import io.github.nanunic9379.rideplan.resources.track_in_lap
import io.github.nanunic9379.rideplan.resources.track_intro
import io.github.nanunic9379.rideplan.resources.track_lap_n
import io.github.nanunic9379.rideplan.resources.track_laps
import io.github.nanunic9379.rideplan.resources.track_last_lap
import io.github.nanunic9379.rideplan.resources.track_left_circuit
import io.github.nanunic9379.rideplan.resources.track_line_hint
import io.github.nanunic9379.rideplan.resources.track_line_learned
import io.github.nanunic9379.rideplan.resources.track_line_new
import io.github.nanunic9379.rideplan.resources.track_locating
import io.github.nanunic9379.rideplan.resources.track_mode_title
import io.github.nanunic9379.rideplan.resources.track_navigating
import io.github.nanunic9379.rideplan.resources.track_no_circuits
import io.github.nanunic9379.rideplan.resources.track_no_laps
import io.github.nanunic9379.rideplan.resources.track_no_position
import io.github.nanunic9379.rideplan.resources.track_not_circuit
import io.github.nanunic9379.rideplan.resources.track_notice_text
import io.github.nanunic9379.rideplan.resources.track_notice_title
import io.github.nanunic9379.rideplan.resources.track_only_circuit
import io.github.nanunic9379.rideplan.resources.track_open_session
import io.github.nanunic9379.rideplan.resources.track_out_lap
import io.github.nanunic9379.rideplan.resources.track_pit_stop
import io.github.nanunic9379.rideplan.resources.track_pit_stops
import io.github.nanunic9379.rideplan.resources.track_precision
import io.github.nanunic9379.rideplan.resources.track_saving
import io.github.nanunic9379.rideplan.resources.track_session_at
import io.github.nanunic9379.rideplan.resources.track_session_no_permission
import io.github.nanunic9379.rideplan.resources.track_session_not_here
import io.github.nanunic9379.rideplan.resources.track_session_running_text
import io.github.nanunic9379.rideplan.resources.track_session_saved
import io.github.nanunic9379.rideplan.resources.track_sessions_count
import io.github.nanunic9379.rideplan.resources.track_set_line
import io.github.nanunic9379.rideplan.resources.track_start_session
import io.github.nanunic9379.rideplan.resources.track_timed_laps
import io.github.nanunic9379.rideplan.resources.track_too_short
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.coroutines.resume

/**
 * Track mode (#476), reached from the You tab while its switch is on: what it is for, the
 * circuits, adding one at its line and the session running now.
 */
@Composable
fun TrackModePage(
    store: ProfileStore,
    rides: RideScreenState,
    navigation: NavigationPlatform?,
    fetchCircuit: (suspend (String) -> String)?,
) {
    val data = store.data
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Circuit?>(null) }
    val session = rides.circuitSession
    SubPage(stringResource(Res.string.track_mode_title), onBack = { rides.back() }) {
        session?.let { SessionCard(it, rides) }
        // The start button comes first (#522): with one circuit it is right here, with more each row has its own.
        val only = data.circuits.singleOrNull()
        if (only != null) {
            val busy = session?.active == true || navigation == null || rides.navigating
            Button(
                onClick = {
                    val nav = navigation ?: return@Button
                    scope.launch { startSession(store, rides, nav, only) }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) {
                Icon(AppIcons.Play, contentDescription = null)
                Text(stringResource(Res.string.track_start_session), Modifier.padding(start = 8.dp))
            }
        }

        SectionLabel(stringResource(Res.string.track_circuits))
        if (data.circuits.isEmpty()) {
            Text(stringResource(Res.string.track_no_circuits), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val busy = session?.active == true || navigation == null
            RowGroup {
                data.circuits.forEachIndexed { i, c ->
                    if (i > 0) GroupDivider()
                    val sessions = sessionsOn(data, c)
                    NavRow(
                        AppIcons.Loop,
                        c.name,
                        listOf(
                            pluralStringResource(Res.plurals.track_sessions_count, sessions, sessions),
                            stringResource(if (c.line.bearingDeg != null) Res.string.track_line_learned else Res.string.track_line_new),
                        ).joinToString(" · "),
                        onClick = null,
                        end = {
                            Row {
                                IconButton(
                                    onClick = {
                                        val nav = navigation ?: return@IconButton
                                        scope.launch { startSession(store, rides, nav, c) }
                                    },
                                    enabled = !busy && !rides.navigating,
                                    modifier = Modifier.size(Touch.Glove),
                                ) { Icon(AppIcons.Play, contentDescription = stringResource(Res.string.track_start_session)) }
                                IconButton(onClick = { deleting = c }, modifier = Modifier.size(Touch.Glove)) {
                                    Icon(AppIcons.Delete, contentDescription = stringResource(Res.string.track_delete_circuit))
                                }
                            }
                        },
                    )
                }
            }
            if (rides.navigating) {
                Text(stringResource(Res.string.track_navigating), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (adding) {
            AddCircuitCard(store, navigation, fetchCircuit) { adding = false }
        } else {
            Button(
                onClick = { adding = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) {
                Icon(AppIcons.Add, contentDescription = null)
                Text(stringResource(Res.string.track_add_circuit), Modifier.padding(start = 8.dp))
            }
        }
        // What track mode is, where it works and how precise it is: below what you do with it.
        NoteCard(AppIcons.Info, stringResource(Res.string.track_intro), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
        NoteCard(AppIcons.Warning, stringResource(Res.string.track_only_circuit), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
        NoteCard(AppIcons.Info, stringResource(Res.string.track_precision), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(Res.string.track_delete_circuit)) },
            text = { Text(stringResource(Res.string.track_delete_confirm, c.name)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    if (rides.circuitSession?.circuit?.id == c.id && rides.circuitSession?.active == true) rides.circuitSession?.finish()
                    store.update { it.deleteCircuit(c.id) }
                }) { Text(stringResource(Res.string.track_delete_circuit)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(Res.string.loop_cancel)) } },
        )
    }
}

/** The sessions of [c] in the log: the outings of its ride with laps of this circuit. */
private fun sessionsOn(data: ProfileData, c: Circuit): Int =
    data.tracks.count { it.circuit?.circuitId == c.id }

private suspend fun startSession(store: ProfileStore, rides: RideScreenState, navigation: NavigationPlatform, c: Circuit) {
    if (rides.circuitSession?.active == true || rides.navigating) return
    val notice = NavNotice(
        title = getString(Res.string.track_notice_title, c.name),
        text = getString(Res.string.track_notice_text),
        stop = getString(Res.string.track_end_session),
        channel = getString(Res.string.nav_notice_channel),
    )
    val runner = CircuitSessionRunner(c, navigation, store, store.data.settings.leanStats, notice)
    rides.circuitSession = runner
    runner.start()
}

@Composable
private fun SessionCard(session: CircuitSessionRunner, rides: RideScreenState) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(Res.string.track_session_at, session.circuit.name),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            when (session.state) {
                CircuitSessionRunner.State.STARTING -> Busy(stringResource(Res.string.track_locating))
                CircuitSessionRunner.State.NO_PERMISSION -> Text(stringResource(Res.string.track_session_no_permission))
                CircuitSessionRunner.State.NOT_HERE -> Text(stringResource(Res.string.track_session_not_here, session.circuit.name))
                CircuitSessionRunner.State.RUNNING -> {
                    Text(stringResource(Res.string.track_session_running_text))
                    // Only standing in the pits (#475): no numbers while riding.
                    session.pitLap?.let { lap ->
                        Text(stringResource(Res.string.track_last_lap), style = MaterialTheme.typography.labelLarge)
                        Text(
                            (if (lap.uncertain) "≈ " else "") + LapSplit.format(lap.seconds),
                            style = MaterialTheme.typography.displaySmall,
                        )
                    }
                }
                CircuitSessionRunner.State.SAVING -> Busy(stringResource(Res.string.track_saving))
                CircuitSessionRunner.State.ENDED -> {
                    if (session.leftCircuit) Text(stringResource(Res.string.track_left_circuit))
                    Text(stringResource(if (session.saved != null) Res.string.track_session_saved else Res.string.track_too_short))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    session.active -> Button(
                        onClick = { session.finish() },
                        modifier = Modifier.heightIn(min = Touch.Glove),
                        shape = Radius.Control,
                    ) { Text(stringResource(if (session.state == CircuitSessionRunner.State.RUNNING) Res.string.track_end_session else Res.string.loop_cancel)) }
                    session.state != CircuitSessionRunner.State.SAVING -> {
                        session.saved?.let { (rideId, day) ->
                            Button(
                                onClick = {
                                    rides.circuitSession = null
                                    rides.open(Dest.Outing(rideId, day))
                                },
                                modifier = Modifier.heightIn(min = Touch.Glove),
                                shape = Radius.Control,
                            ) { Text(stringResource(Res.string.track_open_session)) }
                        }
                        TextButton(
                            onClick = { session.close(); rides.circuitSession = null },
                            modifier = Modifier.heightIn(min = Touch.Glove),
                        ) { Text(stringResource(Res.string.close)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Busy(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(text)
    }
}

private enum class AddStep { NAME, LOCATING, CHECKING, NO_POSITION, NOT_A_CIRCUIT, UNAVAILABLE }

/**
 * Adding a circuit: its name, then the line where the rider stands, accepted only where
 * OpenStreetMap has a race track (#475): never a stopwatch for the road.
 */
@Composable
private fun AddCircuitCard(
    store: ProfileStore,
    navigation: NavigationPlatform?,
    fetchCircuit: (suspend (String) -> String)?,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(AddStep.NAME) }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.track_add_circuit), style = MaterialTheme.typography.titleMedium)
            if (navigation == null || fetchCircuit == null) {
                Text(stringResource(Res.string.track_check_missing))
                TextButton(onClick = onDone, modifier = Modifier.heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.close)) }
                return@Column
            }
            val working = step == AddStep.LOCATING || step == AddStep.CHECKING
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text(stringResource(Res.string.track_circuit_name)) },
                singleLine = true,
                enabled = !working,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(Res.string.track_line_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when (step) {
                AddStep.LOCATING -> Busy(stringResource(Res.string.track_locating))
                AddStep.CHECKING -> Busy(stringResource(Res.string.track_checking))
                AddStep.NO_POSITION -> Text(stringResource(Res.string.track_no_position), color = MaterialTheme.colorScheme.error)
                AddStep.NOT_A_CIRCUIT -> Text(stringResource(Res.string.track_not_circuit), color = MaterialTheme.colorScheme.error)
                AddStep.UNAVAILABLE -> Text(stringResource(Res.string.track_check_unavailable), color = MaterialTheme.colorScheme.error)
                AddStep.NAME -> Unit
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        scope.launch {
                            step = AddStep.LOCATING
                            val fix = navigation.accurateFix()
                            if (fix == null) {
                                step = AddStep.NO_POSITION
                                return@launch
                            }
                            step = AddStep.CHECKING
                            when (CircuitCheck.check(fix.point, fetchCircuit)) {
                                CircuitCheck.Outcome.CIRCUIT -> {
                                    val c = Circuit(
                                        id = ProfileData.newId(),
                                        name = name.trim(),
                                        line = StartFinishLine(fix.point.lat, fix.point.lon),
                                        createdAt = store.time(),
                                    )
                                    store.update { it.addCircuit(c) }
                                    onDone()
                                }
                                CircuitCheck.Outcome.NOT_A_CIRCUIT -> step = AddStep.NOT_A_CIRCUIT
                                CircuitCheck.Outcome.UNAVAILABLE -> step = AddStep.UNAVAILABLE
                            }
                        }
                    },
                    enabled = !working && name.isNotBlank(),
                    modifier = Modifier.heightIn(min = Touch.Glove),
                    shape = Radius.Control,
                ) {
                    Icon(AppIcons.MyLocation, contentDescription = null)
                    Text(stringResource(Res.string.track_set_line), Modifier.padding(start = 8.dp))
                }
                TextButton(onClick = onDone, enabled = !working, modifier = Modifier.heightIn(min = Touch.Glove)) {
                    Text(stringResource(Res.string.loop_cancel))
                }
            }
        }
    }
}

/**
 * A fix good enough for a line (#476): asks for the permission, then waits up to [timeoutMs] for
 * one within [ACCURATE_M]; the best seen if none is, null when there is no position at all.
 */
private suspend fun NavigationPlatform.accurateFix(timeoutMs: Long = 30_000): Fix? {
    if (!requestLocation()) return null
    var best: Fix? = null
    return try {
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                startLocation { fix ->
                    val acc = fix.accuracyM ?: Double.MAX_VALUE
                    if (acc <= (best?.accuracyM ?: Double.MAX_VALUE)) best = fix
                    if (acc <= ACCURATE_M && cont.isActive) cont.resume(fix)
                }
            }
        } ?: best?.takeIf { (it.accuracyM ?: Double.MAX_VALUE) <= io.github.nanunic9379.rideplan.log.TrackRecorder.MAX_ACCURACY_M }
    } finally {
        stopLocation()
    }
}

private const val ACCURATE_M = 15.0

/**
 * The laps of a track session on its outing (#476): the best one, the list with out and in laps
 * and the pit stops, and how precise the times are. Per-lap curves and lean come later (#477).
 */
@Composable
fun LapsSection(session: CircuitSession) {
    SectionLabel(stringResource(Res.string.track_laps))
    if (session.timed.isEmpty() && session.laps.isEmpty()) {
        Text(stringResource(Res.string.track_no_laps), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val best = session.best
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LapFact(stringResource(Res.string.track_best_lap), best?.let { LapSplit.format(it.seconds) } ?: "–", Modifier.weight(1f))
        LapFact(stringResource(Res.string.track_timed_laps), "${session.timed.size}", Modifier.weight(1f))
        LapFact(stringResource(Res.string.track_pit_stops), "${session.pitStops}", Modifier.weight(1f))
    }
    if (session.timed.isEmpty()) {
        Text(stringResource(Res.string.track_no_laps), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    RowGroup {
        var number = 0
        session.laps.forEachIndexed { i, lap ->
            if (i > 0 && lap.stint != session.laps[i - 1].stint) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    stringResource(Res.string.track_pit_stop),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            } else if (i > 0) GroupDivider()
            if (lap.kind == LapKind.TIMED) number++
            LapRow(lap, number, lap === best)
        }
    }
    NoteCard(AppIcons.Info, stringResource(Res.string.track_precision), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun LapRow(lap: Lap, number: Int, isBest: Boolean) {
    val label = when (lap.kind) {
        LapKind.OUT -> stringResource(Res.string.track_out_lap)
        LapKind.IN -> stringResource(Res.string.track_in_lap)
        LapKind.TIMED -> stringResource(Res.string.track_lap_n, number)
    }
    val timed = lap.kind == LapKind.TIMED
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (timed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(distanceText(lap.km), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isBest) {
            Text(
                stringResource(Res.string.track_best_tag),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, Radius.Control).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Text(
            (if (lap.uncertain) "≈ " else "") + LapSplit.format(lap.seconds),
            style = if (timed) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (timed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LapFact(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
