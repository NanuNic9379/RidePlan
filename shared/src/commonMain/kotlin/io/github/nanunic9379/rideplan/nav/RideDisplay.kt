package io.github.nanunic9379.rideplan.nav

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.cockpit.ChipState
import io.github.nanunic9379.rideplan.cockpit.CockpitInput
import io.github.nanunic9379.rideplan.cockpit.CockpitRegistry
import io.github.nanunic9379.rideplan.cockpit.CockpitSnapshot
import io.github.nanunic9379.rideplan.cockpit.CockpitSnapshotProvider
import io.github.nanunic9379.rideplan.cockpit.CockpitState
import io.github.nanunic9379.rideplan.cockpit.CockpitUpdatePolicy
import io.github.nanunic9379.rideplan.cockpit.RideDisplayItem
import io.github.nanunic9379.rideplan.cockpit.RideDisplayLayout
import io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile
import io.github.nanunic9379.rideplan.cockpit.chipState
import io.github.nanunic9379.rideplan.cockpit.cockpitNav
import io.github.nanunic9379.rideplan.live.FriendRow
import io.github.nanunic9379.rideplan.live.FriendView
import io.github.nanunic9379.rideplan.live.friendAgeText
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.personal.is24HourClock
import io.github.nanunic9379.rideplan.personal.localMinutesOfDay
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.live_menu_label
import io.github.nanunic9379.rideplan.resources.nav_exit
import io.github.nanunic9379.rideplan.resources.nav_mute
import io.github.nanunic9379.rideplan.resources.nav_overview
import io.github.nanunic9379.rideplan.resources.nav_recenter
import io.github.nanunic9379.rideplan.resources.nav_speed_kmh
import io.github.nanunic9379.rideplan.resources.nav_speed_mph
import io.github.nanunic9379.rideplan.resources.nav_unmute
import io.github.nanunic9379.rideplan.resources.now_playing_controls_hide
import io.github.nanunic9379.rideplan.resources.now_playing_controls_next
import io.github.nanunic9379.rideplan.resources.now_playing_controls_pause
import io.github.nanunic9379.rideplan.resources.now_playing_controls_play
import io.github.nanunic9379.rideplan.resources.now_playing_controls_reduce
import io.github.nanunic9379.rideplan.resources.now_playing_controls_show
import io.github.nanunic9379.rideplan.resources.ride_display_change
import io.github.nanunic9379.rideplan.resources.ride_display_change_desc
import io.github.nanunic9379.rideplan.resources.ride_display_chip_arrival
import io.github.nanunic9379.rideplan.resources.ride_display_chip_group
import io.github.nanunic9379.rideplan.resources.ride_display_chip_next_stop
import io.github.nanunic9379.rideplan.resources.ride_display_chip_range
import io.github.nanunic9379.rideplan.resources.ride_display_chip_speed
import io.github.nanunic9379.rideplan.resources.ride_display_classic
import io.github.nanunic9379.rideplan.resources.ride_display_classic_note
import io.github.nanunic9379.rideplan.resources.ride_display_cover
import io.github.nanunic9379.rideplan.resources.ride_display_estimate
import io.github.nanunic9379.rideplan.resources.ride_display_gps_lost
import io.github.nanunic9379.rideplan.resources.ride_display_group_behind
import io.github.nanunic9379.rideplan.resources.ride_display_group_menu
import io.github.nanunic9379.rideplan.resources.ride_display_group_panel_hint
import io.github.nanunic9379.rideplan.resources.ride_display_group_riders
import io.github.nanunic9379.rideplan.resources.ride_display_group_together
import io.github.nanunic9379.rideplan.resources.ride_display_menu
import io.github.nanunic9379.rideplan.resources.ride_display_menu_title
import io.github.nanunic9379.rideplan.resources.ride_display_no_gps
import io.github.nanunic9379.rideplan.resources.ride_display_profile_essential
import io.github.nanunic9379.rideplan.resources.ride_display_profile_essential_note
import io.github.nanunic9379.rideplan.resources.ride_display_profile_group
import io.github.nanunic9379.rideplan.resources.ride_display_profile_group_note
import io.github.nanunic9379.rideplan.resources.ride_display_profile_sport
import io.github.nanunic9379.rideplan.resources.ride_display_profile_sport_note
import io.github.nanunic9379.rideplan.resources.ride_display_profile_touring
import io.github.nanunic9379.rideplan.resources.ride_display_profile_touring_note
import io.github.nanunic9379.rideplan.resources.ride_display_seen
import io.github.nanunic9379.rideplan.resources.ride_display_sheet_hint
import io.github.nanunic9379.rideplan.resources.ride_display_sheet_title
import io.github.nanunic9379.rideplan.resources.ride_display_unavailable
import io.github.nanunic9379.rideplan.resources.voice_button
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Motion
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.TabularFigures
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** Every touch target of the Ride Display: gloves (#638). */
private val RideTouch = 64.dp

/** The folded music bubble: a round cover, as big as a glove target. */
private val RideBubble = 64.dp

/** The open music card closes by itself this long after the last touch: shorter than the classic 30 s, the rider is busy. */
private const val RIDE_BUBBLE_FOLD_MS = 8_000L

/** One turn of the cover takes this long: slow enough not to catch the eye. */
private const val COVER_TURN_MS = 8_000

/** The profile as a word, and what it shows in a few words. */
private fun RideDisplayProfile.nameRes(): StringResource = when (this) {
    RideDisplayProfile.ESSENTIAL -> Res.string.ride_display_profile_essential
    RideDisplayProfile.TOURING -> Res.string.ride_display_profile_touring
    RideDisplayProfile.SPORT -> Res.string.ride_display_profile_sport
    RideDisplayProfile.GROUP -> Res.string.ride_display_profile_group
}

private fun RideDisplayProfile.noteRes(): StringResource = when (this) {
    RideDisplayProfile.ESSENTIAL -> Res.string.ride_display_profile_essential_note
    RideDisplayProfile.TOURING -> Res.string.ride_display_profile_touring_note
    RideDisplayProfile.SPORT -> Res.string.ride_display_profile_sport_note
    RideDisplayProfile.GROUP -> Res.string.ride_display_profile_group_note
}

/** The name of [profile] in the app language; shared with the settings page. */
@Composable
fun rideDisplayProfileName(profile: RideDisplayProfile): String = stringResource(profile.nameRes())

/**
 * The cockpit snapshot of this navigation, rebuilt only while the Ride Display is [active] and
 * shown (#637): off = nothing runs. Slower with the battery saver; it reads state the session
 * already holds and never wakes the screen or changes the GPS rate.
 */
@Composable
internal fun rememberCockpitSnapshot(session: NavigationSession, bike: Bike?, friends: List<FriendView>?, active: Boolean): CockpitSnapshot {
    var snapshot by remember(session) { mutableStateOf(CockpitSnapshot.Empty) }
    val bikeNow by rememberUpdatedState(bike)
    val friendsNow by rememberUpdatedState(friends)
    LaunchedEffect(session, active) {
        if (!active) return@LaunchedEffect
        while (true) {
            val now = Clock.System.now().toEpochMilliseconds()
            snapshot = CockpitSnapshotProvider.build(CockpitInput(now, session.cockpitNav(), bikeNow, friendsNow))
            delay(CockpitUpdatePolicy.intervalMs(surfaceVisible = true, batterySaving = session.saving) ?: return@LaunchedEffect)
        }
    }
    return snapshot
}

/** A chip is a piece of the layer of data: a border, a label, a figure and words. Never touchable. */
@Composable
private fun RideChip(
    label: String,
    figure: String,
    state: ChipState,
    modifier: Modifier = Modifier,
    detail: String? = null,
    figureSize: Int = 32,
) {
    val scheme = MaterialTheme.colorScheme
    val old = state == ChipState.STALE || state == ChipState.UNAVAILABLE
    val ink = if (old) scheme.onSurface.copy(alpha = 0.78f) else scheme.onSurface
    val words = when (state) {
        ChipState.ESTIMATED -> stringResource(Res.string.ride_display_estimate)
        ChipState.UNAVAILABLE -> stringResource(Res.string.ride_display_unavailable)
        else -> null
    }
    val shape = Radius.Card
    val line = scheme.onSurface
    // Old and unknown values get a dashed border: a different shape, not only a different colour.
    val border = if (old) Modifier.drawBehind {
        drawRoundRect(
            line, cornerRadius = CornerRadius(16.dp.toPx()),
            style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
        )
    } else Modifier.border(BorderStroke(2.dp, line), shape)
    val spoken = listOfNotNull(label, if (state == ChipState.UNAVAILABLE) null else figure, detail, words).joinToString(", ")
    Surface(
        modifier = modifier.then(border).semantics(mergeDescendants = true) { contentDescription = spoken },
        shape = shape,
        color = scheme.surface.copy(alpha = if (old) 0.9f else 0.96f),
        contentColor = ink,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(
                listOfNotNull(label, words.takeIf { state == ChipState.ESTIMATED }).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                (if (state == ChipState.ESTIMATED) "~" else "") + figure,
                style = TabularFigures.merge(TextStyle(fontSize = figureSize.sp, fontWeight = FontWeight.Medium, lineHeight = (figureSize + 4).sp)),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val sub = when (state) {
                ChipState.UNAVAILABLE -> detail ?: words
                else -> detail
            }
            if (sub != null) Text(sub, style = MaterialTheme.typography.labelLarge.merge(TabularFigures), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "seen 3 min ago" for a value that is older than its max age. */
@Composable
private fun seenText(ageMs: Long?): String = stringResource(Res.string.ride_display_seen, friendAgeText(ageMs ?: 0L))

/** The clock [seconds] from the time the value was known, so an old arrival does not move while it is old. */
@Composable
private fun arrivalClock(seconds: Double, pauseMinutes: Int, ageMs: Long?): String {
    val asOf = localMinutesOfDay() - ((ageMs ?: 0L) / 60_000L).toInt()
    return StopPlan.timeText(NavEta.finishClock(asOf, seconds, pauseMinutes), is24HourClock())
}

@Composable
private fun SpeedChip(snapshot: CockpitSnapshot, gpsLost: Boolean, modifier: Modifier = Modifier) {
    val units = LocalUnits.current
    val speed = snapshot.speedMps
    val limit = snapshot.speedLimitKmh
    val shown = speedShown(speed.current, limit.current, units)
    val unit = stringResource(if (units == Units.MILES) Res.string.nav_speed_mph else Res.string.nav_speed_kmh)
    Column(modifier, horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.limit?.let { LimitSign(it, shown.over, unit) }
        if (shown.speed != null) {
            val over = shown.over
            Surface(
                shape = Radius.Card,
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                contentColor = if (over) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurface,
                shadowElevation = 4.dp,
                modifier = Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface), Radius.Card)
                    .semantics(mergeDescendants = true) { contentDescription = "${shown.speed} $unit" },
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${shown.speed}",
                        style = TabularFigures.merge(TextStyle(fontSize = 56.sp, fontWeight = FontWeight.Medium, lineHeight = 60.sp)),
                        maxLines = 1,
                    )
                    Text(unit, style = MaterialTheme.typography.labelLarge)
                }
            }
        } else {
            RideChip(
                stringResource(Res.string.ride_display_chip_speed), "—", ChipState.UNAVAILABLE,
                detail = if (gpsLost || speed.state == CockpitState.UNAVAILABLE) stringResource(Res.string.ride_display_no_gps) else null,
                figureSize = 48,
            )
        }
    }
}

@Composable
private fun ArrivalChip(snapshot: CockpitSnapshot, modifier: Modifier = Modifier) {
    val eta = snapshot.eta
    val info = eta.value
    val label = stringResource(Res.string.ride_display_chip_arrival)
    val state = eta.chipState()
    if (info == null) {
        RideChip(label, "—", ChipState.UNAVAILABLE, modifier)
        return
    }
    val age = eta.ageMs(snapshot.atMs)
    val clock = arrivalClock(info.remainingSeconds, info.pauseMinutes, if (state == ChipState.STALE) age else 0L)
    val left = listOfNotNull(
        durationText(info.remainingSeconds),
        snapshot.remainingM.value?.let { distanceText(it) },
    ).joinToString(" · ")
    RideChip(label, clock, state, modifier, detail = if (state == ChipState.STALE) seenText(age) else left)
}

@Composable
private fun NextStopChip(snapshot: CockpitSnapshot, modifier: Modifier = Modifier) {
    val stop = snapshot.nextStop
    val info = stop.value
    val label = stringResource(Res.string.ride_display_chip_next_stop)
    if (info == null) {
        RideChip(label, "—", ChipState.UNAVAILABLE, modifier)
        return
    }
    val state = stop.chipState()
    val age = stop.ageMs(snapshot.atMs)
    val asOf = localMinutesOfDay() - (if (state == ChipState.STALE) ((age ?: 0L) / 60_000L).toInt() else 0)
    val clock = info.seconds?.let { StopPlan.timeText(NavEta.clockAfter(asOf, it), is24HourClock()) }
    val detail = if (state == ChipState.STALE) seenText(age) else listOfNotNull(distanceText(info.distanceM), clock).joinToString(" · ")
    RideChip(label, info.name ?: "#${info.number}", state, modifier.widthIn(max = 190.dp), detail = detail, figureSize = 22)
}

@Composable
private fun RangeChip(snapshot: CockpitSnapshot, modifier: Modifier = Modifier) {
    val range = snapshot.rangeLeftKm
    val km = range.value
    val label = stringResource(Res.string.ride_display_chip_range)
    if (km == null) {
        RideChip(label, "—", ChipState.UNAVAILABLE, modifier)
        return
    }
    val state = range.chipState()
    RideChip(
        label, distanceText(km * 1000.0), state, modifier,
        detail = if (state == ChipState.STALE) seenText(range.ageMs(snapshot.atMs)) else null,
    )
}

@Composable
private fun GroupChip(snapshot: CockpitSnapshot, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val group = snapshot.group
    val info = group.value
    val label = stringResource(Res.string.ride_display_chip_group)
    if (info == null) {
        RideChip(label, "—", ChipState.UNAVAILABLE, modifier)
        return
    }
    val state = group.chipState()
    val detail = when {
        state == ChipState.STALE -> seenText(group.ageMs(snapshot.atMs))
        info.behind > 0 -> stringResource(Res.string.ride_display_group_behind, info.behind)
        else -> stringResource(Res.string.ride_display_group_together)
    }
    // The one chip that can be touched besides Change and Menu: it opens the compact panel.
    RideChip(
        label, "${info.total}", state,
        modifier.heightIn(min = RideTouch).clickable(role = Role.Button, onClickLabel = stringResource(Res.string.ride_display_group_riders, info.total), onClick = onClick),
        detail = detail, figureSize = 32,
    )
}

/** GPS lost (#638): said in words, under the banner, with when the last position was known. */
@Composable
internal fun GpsLostPill(session: NavigationSession, snapshot: CockpitSnapshot, modifier: Modifier = Modifier) {
    if (session.update == null || session.paused || session.permission == false) return
    val age = session.fixAgeMs() ?: return
    // The snapshot ticks once a second (five with the saver), which also re-evaluates this.
    if (snapshot.atMs == 0L || age <= CockpitRegistry.GPS_MAX_AGE_MS) return
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
    ) {
        Text(
            stringResource(Res.string.ride_display_gps_lost, friendAgeText(age)),
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

/**
 * The Ride Display layer over the map (#638): chips for [profile] on the two edges, "Change" and
 * "Menu" at the bottom. Nothing in the middle: the map, the route and the arrow stay free. In
 * [landscape] the controls sit at the right corner and the chips on the two short sides.
 */
@Composable
fun BoxScope.RideDisplayLayer(
    snapshot: CockpitSnapshot,
    profile: RideDisplayProfile,
    landscape: Boolean,
    gpsLost: Boolean,
    onChange: () -> Unit,
    onMenu: () -> Unit,
    onGroup: () -> Unit,
    /** Shown above the controls only while the map is not following the rider. */
    onRecenter: (() -> Unit)?,
) {
    val items = RideDisplayLayout.items(profile, snapshot)
    val controlsWidth = if (landscape) Modifier.width(320.dp) else Modifier.fillMaxWidth()
    Column(
        Modifier.align(Alignment.BottomStart).padding(bottom = RideTouch + 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (RideDisplayItem.SPEED in items) SpeedChip(snapshot, gpsLost)
    }
    Column(
        Modifier.align(Alignment.BottomEnd).padding(bottom = RideTouch + 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        if (RideDisplayItem.GROUP in items) GroupChip(snapshot, onGroup)
        if (RideDisplayItem.RANGE in items) RangeChip(snapshot)
        if (RideDisplayItem.NEXT_STOP in items) NextStopChip(snapshot)
        if (RideDisplayItem.ARRIVAL in items) ArrivalChip(snapshot)
    }
    Column(
        Modifier.align(if (landscape) Alignment.BottomEnd else Alignment.BottomStart).then(controlsWidth),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onRecenter != null) {
            Button(onClick = onRecenter, Modifier.heightIn(min = RideTouch).align(Alignment.End), shape = Radius.Control) {
                Text(stringResource(Res.string.nav_recenter), style = MaterialTheme.typography.titleMedium)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val name = stringResource(profile.nameRes())
            val label = stringResource(Res.string.ride_display_change, name)
            val description = stringResource(Res.string.ride_display_change_desc, name)
            FilledTonalButton(
                onClick = onChange,
                modifier = Modifier.weight(1f).heightIn(min = RideTouch).semantics { contentDescription = description },
                shape = Radius.Control,
            ) { Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            FilledTonalIconButton(onClick = onMenu, modifier = Modifier.size(RideTouch), shape = Radius.Control) {
                Icon(AppIcons.More, contentDescription = stringResource(Res.string.ride_display_menu))
            }
        }
    }
}

/**
 * "Change": three or four big choices and the Classic navigation switch (#639). Choosing a
 * profile applies it at once and closes the sheet; nothing here touches the navigation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideProfileSheet(
    profile: RideDisplayProfile,
    groupActive: Boolean,
    onProfile: (RideDisplayProfile) -> Unit,
    onClassic: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.ride_display_sheet_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(Res.string.ride_display_sheet_hint), style = MaterialTheme.typography.bodyMedium)
            for (p in RideDisplayLayout.profiles(groupActive)) {
                val selected = p == profile
                val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(p.nameRes()), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(p.noteRes()), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (selected) Icon(AppIcons.Check, contentDescription = null)
                }
                val mod = Modifier.fillMaxWidth().heightIn(min = RideTouch).semantics { role = Role.RadioButton; this.selected = selected }
                if (selected) Button(onClick = { onProfile(p) }, modifier = mod, shape = Radius.Control, content = content)
                else FilledTonalButton(onClick = { onProfile(p) }, modifier = mod, shape = Radius.Control, content = content)
            }
            SwitchRow(stringResource(Res.string.ride_display_classic), stringResource(Res.string.ride_display_classic_note), checked = false, onChecked = { onClassic() })
        }
    }
}

@Composable
private fun SwitchRow(title: String, note: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = RideTouch)
            .clickable(role = Role.Switch) { onChecked(!checked) }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(note, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * "Menu" (#616): what the scattered buttons of the classic screen were, in one place: route and
 * recenter, voice, mute, group and exit. Big rows, no typing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideMenuSheet(
    muted: Boolean,
    following: Boolean,
    voice: Boolean,
    listening: Boolean,
    groupMenu: Boolean,
    onOverview: () -> Unit,
    onRecenter: () -> Unit,
    onMute: () -> Unit,
    onVoice: () -> Unit,
    onGroupMenu: () -> Unit,
    onClassic: () -> Unit,
    onExit: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.ride_display_menu_title), style = MaterialTheme.typography.titleLarge)
            val row = Modifier.fillMaxWidth().heightIn(min = RideTouch)
            FilledTonalButton(onClick = if (following) onOverview else onRecenter, modifier = row, shape = Radius.Control) {
                Text(stringResource(if (following) Res.string.nav_overview else Res.string.nav_recenter), style = MaterialTheme.typography.titleMedium)
            }
            FilledTonalButton(onClick = onMute, modifier = row, shape = Radius.Control) {
                Text(stringResource(if (muted) Res.string.nav_unmute else Res.string.nav_mute), style = MaterialTheme.typography.titleMedium)
            }
            if (voice) FilledTonalButton(onClick = onVoice, modifier = row, shape = Radius.Control) {
                Icon(AppIcons.Mic, contentDescription = null, tint = if (listening) MaterialTheme.colorScheme.error else androidx.compose.material3.LocalContentColor.current)
                Text(stringResource(Res.string.voice_button), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
            if (groupMenu) FilledTonalButton(onClick = onGroupMenu, modifier = row, shape = Radius.Control) {
                Icon(AppIcons.Group, contentDescription = null)
                Text(stringResource(Res.string.live_menu_label), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
            SwitchRow(stringResource(Res.string.ride_display_classic), stringResource(Res.string.ride_display_classic_note), checked = false, onChecked = { onClassic() })
            Button(
                onClick = onExit,
                modifier = row,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.nav_exit), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/**
 * The group panel (#638): opened by the "In group" chip, one row of 64 dp or more per person. A
 * person with no recent news is shown as such ("seen 3 min ago"), never as stopped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideGroupPanel(
    friends: List<FriendView>,
    showSpeeds: Boolean,
    onShow: (FriendView) -> Unit,
    onGroupMenu: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item(key = "title") {
                Text(stringResource(Res.string.live_menu_label) + " · " + friends.size, style = MaterialTheme.typography.titleLarge)
            }
            items(friends, key = { it.id }) { f -> FriendRow(f, showSpeeds) { onShow(f) } }
            item(key = "menu") {
                FilledTonalButton(onClick = onGroupMenu, Modifier.fillMaxWidth().heightIn(min = RideTouch), shape = Radius.Control) {
                    Text(stringResource(Res.string.ride_display_group_menu), style = MaterialTheme.typography.titleMedium)
                }
            }
            item(key = "hint") {
                Text(stringResource(Res.string.ride_display_group_panel_hint), Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * The music bubble of the Ride Display (#431, #638): fixed at the left (it cannot be dragged, #616),
 * a round album cover that turns slowly while the music plays. Folded: the cover alone; a tap opens a
 * narrow card that folds back after a few seconds; a long press hides it until the next track.
 * The cover stands still when the track is paused, when the phone has animations off and with the
 * battery saver: the same picture, no motion.
 */
@Composable
fun RideMusicBubble(
    info: NowPlayingInfo,
    spin: Boolean,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playLabel = stringResource(Res.string.now_playing_controls_play)
    val pauseLabel = stringResource(Res.string.now_playing_controls_pause)
    val nextLabel = stringResource(Res.string.now_playing_controls_next)
    var fold by remember { mutableStateOf(NowPlayingFold()) }
    LaunchedEffect(fold) {
        if (!fold.expanded) return@LaunchedEffect
        delay(RIDE_BUBBLE_FOLD_MS)
        fold = fold.folded()
    }
    // The angle is kept when the music pauses, and goes on from there.
    val angle = remember { Animatable(0f) }
    LaunchedEffect(spin && info.isPlaying) {
        if (!(spin && info.isPlaying)) return@LaunchedEffect
        while (true) {
            angle.animateTo(angle.value + 360f, tween(COVER_TURN_MS, easing = LinearEasing))
            angle.snapTo(angle.value % 360f)
        }
    }
    val cover: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { size ->
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Box(Modifier.size(size).graphicsLayer { rotationZ = angle.value }.clip(CircleShape)) {
                val art = info.artwork
                if (art != null) Image(art, contentDescription = stringResource(Res.string.ride_display_cover), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else GenericDisc()
            }
            if (!info.isPlaying) {
                // Paused: the angle stays, and a play sign says so.
                Box(Modifier.size(size * 0.5f).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.32f))
                }
            }
        }
    }
    val ring = if (info.isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    if (!fold.expanded) {
        Box(
            modifier.size(RideBubble).border(BorderStroke(3.dp, ring), CircleShape).padding(3.dp).clip(CircleShape).combinedClickable(
                onClickLabel = stringResource(Res.string.now_playing_controls_show),
                onLongClickLabel = stringResource(Res.string.now_playing_controls_hide),
                role = Role.Button,
                onLongClick = onHide,
                onClick = { fold = fold.touched() },
            ).semantics { contentDescription = listOfNotNull(info.title, info.artist).joinToString(" · ") },
        ) { cover(RideBubble - 6.dp) }
        return
    }
    Surface(
        modifier = modifier.width(176.dp).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) fold = fold.touched()
                }
            }
        },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(Res.string.now_playing_controls_reduce), role = Role.Button) { fold = fold.folded() },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cover(40.dp)
                Column(Modifier.weight(1f)) {
                    Text(info.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    info.artist?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { fold = fold.touched(); onToggle() }, enabled = info.canToggle,
                    modifier = Modifier.size(RideTouch), shape = CircleShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) {
                    Icon(if (info.isPlaying) AppIcons.Pause else AppIcons.Play, contentDescription = if (info.isPlaying) pauseLabel else playLabel)
                }
                Button(
                    onClick = { fold = fold.touched(); onNext() }, enabled = info.canSkipNext,
                    modifier = Modifier.size(RideTouch), shape = CircleShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) { Text("⏭", Modifier.semantics { contentDescription = nextLabel }, style = MaterialTheme.typography.titleLarge) }
            }
        }
    }
}

/** A record, for a track whose player gives no cover: never an invented cover. */
@Composable
private fun GenericDisc() {
    val dark = MaterialTheme.colorScheme.inverseSurface
    val light = MaterialTheme.colorScheme.inverseOnSurface
    val label = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        val c = center
        val r = size.minDimension / 2
        drawCircle(dark, r, c)
        for (k in listOf(0.82f, 0.66f)) drawCircle(light.copy(alpha = 0.28f), r * k, c, style = Stroke(1.5.dp.toPx()))
        drawCircle(label, r * 0.36f, c)
        // Off centre, so that the turning can be seen.
        drawCircle(light, r * 0.07f, Offset(c.x + r * 0.2f, c.y - r * 0.1f))
        drawCircle(dark, r * 0.06f, c)
    }
}

