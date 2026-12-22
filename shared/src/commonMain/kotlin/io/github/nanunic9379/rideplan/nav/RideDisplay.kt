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
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import io.github.nanunic9379.rideplan.resources.nav_skip_stop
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

/** The Ride Display palette (design "Ride Display esploso"): dark glass on the map, one orange accent. */
internal object RideInk {
    val Glass = Color(0xE00E0D0B)
    val Line = Color(0xFF6B655A)
    val Label = Color(0xFFE3DED3)
    val Accent = Color(0xFFFFB366)
    val Button = Color(0xFF1C1A17)
    val Over = Color(0xFFD92D20)
}

/**
 * A chip is a piece of the layer of data: dark glass, a small label, one big figure and a line of
 * words under it (design: 13 / [figureSize] / 14 sp). Never touchable. [tilde] marks a figure that
 * is always an estimate, in the figure itself; the words say it too.
 */
@Composable
private fun RideChip(
    label: String,
    figure: String,
    state: ChipState,
    modifier: Modifier = Modifier,
    detail: String? = null,
    figureSize: Int = 30,
    tilde: Boolean = false,
    fill: Color = RideInk.Glass,
    ink: Color = Color.White,
    sub: Color = RideInk.Label,
) {
    // A long figure ("3:54 AM") takes a smaller size rather than being cut.
    val figureSize = if (figure.length > 5 && figureSize > 30) 30 else figureSize
    val old = state == ChipState.STALE || state == ChipState.UNAVAILABLE
    val words = when (state) {
        ChipState.ESTIMATED -> stringResource(Res.string.ride_display_estimate)
        ChipState.UNAVAILABLE -> stringResource(Res.string.ride_display_unavailable)
        else -> null
    }
    val shape = Radius.Card
    // Old and unknown values get a dashed border: a different shape, not only a different colour.
    val border = if (old) Modifier.drawBehind {
        drawRoundRect(
            RideInk.Line, cornerRadius = CornerRadius(16.dp.toPx()),
            style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
        )
    } else Modifier.border(BorderStroke(2.dp, RideInk.Line), shape)
    val spoken = listOfNotNull(label, if (state == ChipState.UNAVAILABLE) null else figure, detail, words).joinToString(", ")
    Surface(
        modifier = modifier.then(border).semantics(mergeDescendants = true) { contentDescription = spoken },
        shape = shape,
        color = fill,
        contentColor = if (old) ink.copy(alpha = 0.78f) else ink,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(label, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = sub), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.Bottom) {
                if (tilde && state != ChipState.UNAVAILABLE) Text("~", style = TabularFigures.merge(TextStyle(fontSize = (figureSize * 0.6f).sp, fontWeight = FontWeight.ExtraBold)))
                Text(
                    figure,
                    style = TabularFigures.merge(TextStyle(fontSize = figureSize.sp, fontWeight = FontWeight.ExtraBold, lineHeight = (figureSize + 2).sp)),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            val line = if (state == ChipState.UNAVAILABLE) detail ?: words else detail ?: words.takeIf { tilde }
            if (line != null) Text(line, style = TabularFigures.merge(TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = sub)), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val speedLabel = stringResource(Res.string.ride_display_chip_speed)
    Column(modifier, horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.limit?.let { LimitSign(it, shown.over, unit, size = 80.dp) }
        if (shown.speed != null) {
            val over = shown.over
            Surface(
                shape = Radius.Card,
                color = if (over) RideInk.Over else RideInk.Glass,
                contentColor = Color.White,
                modifier = Modifier.width(148.dp).border(BorderStroke(2.dp, if (over) Color.White else RideInk.Line), Radius.Card)
                    .semantics(mergeDescendants = true) { contentDescription = "$speedLabel ${shown.speed} $unit" },
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(stringResource(Res.string.ride_display_chip_speed), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = RideInk.Label))
                    Text(
                        "${shown.speed}",
                        style = TabularFigures.merge(TextStyle(fontSize = 56.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 58.sp)),
                        maxLines = 1,
                    )
                    Text(unit, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = RideInk.Label))
                }
            }
        } else {
            RideChip(
                stringResource(Res.string.ride_display_chip_speed), "—", ChipState.UNAVAILABLE, Modifier.width(148.dp),
                detail = if (gpsLost || speed.state == CockpitState.UNAVAILABLE) stringResource(Res.string.ride_display_no_gps) else null,
                figureSize = 40,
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
    RideChip(label, clock, state, modifier.width(170.dp), detail = if (state == ChipState.STALE) seenText(age) else left, figureSize = 38)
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
    RideChip(label, info.name ?: "#${info.number}", state, modifier.width(146.dp), detail = detail, figureSize = 21)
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
        label, distanceText(km * 1000.0), state, modifier.width(150.dp),
        detail = if (state == ChipState.STALE) seenText(range.ageMs(snapshot.atMs)) else null,
        figureSize = 30, tilde = true,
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
        modifier.width(170.dp).heightIn(min = RideTouch).clickable(role = Role.Button, onClickLabel = stringResource(Res.string.ride_display_group_riders, info.total), onClick = onClick),
        detail = detail, figureSize = 44,
    )
}

/** A small status pill under the banner (design 13): glass, 2 dp line, 14 sp bold. Not touchable. */
@Composable
private fun StatusPill(text: String, modifier: Modifier = Modifier, dot: Color? = null) {
    Row(
        modifier.height(32.dp).background(RideInk.Glass, CircleShape).border(BorderStroke(2.dp, RideInk.Line), CircleShape).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot != null) Box(Modifier.size(10.dp).background(dot, CircleShape))
        Text(text, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White), maxLines = 1)
    }
}

/**
 * GPS under the banner (#638): a small "GPS" pill while the signal is good; when it is lost, the
 * words and when the last position was known (never only a colour), as before.
 */
@Composable
internal fun GpsLostPill(session: NavigationSession, snapshot: CockpitSnapshot, modifier: Modifier = Modifier) {
    if (session.update == null || session.paused || session.permission == false) return
    val age = session.fixAgeMs() ?: return
    // The snapshot ticks once a second (five with the saver), which also re-evaluates this.
    if (snapshot.atMs == 0L || age <= CockpitRegistry.GPS_MAX_AGE_MS) {
        StatusPill("GPS", modifier, dot = Color(0xFF7BD88F))
        return
    }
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
    /** Height of the screen area: the stop and range chips sit at the design's fractions of it. */
    height: androidx.compose.ui.unit.Dp,
    onChange: () -> Unit,
    onMenu: () -> Unit,
    onGroup: () -> Unit,
    /** Shown above the controls only while the map is not following the rider. */
    onRecenter: (() -> Unit)?,
) {
    val items = RideDisplayLayout.items(profile, snapshot)
    val controlsWidth = if (landscape) Modifier.width(320.dp) else Modifier.fillMaxWidth()
    val bottomRoom = RideTouch + 16.dp
    Column(
        Modifier.align(Alignment.BottomStart).padding(bottom = bottomRoom),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (RideDisplayItem.SPEED in items) SpeedChip(snapshot, gpsLost)
    }
    Column(
        Modifier.align(Alignment.BottomEnd).padding(bottom = bottomRoom),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        if (RideDisplayItem.GROUP in items) GroupChip(snapshot, onGroup)
        if (RideDisplayItem.ARRIVAL in items) ArrivalChip(snapshot)
    }
    // The corridor in front of the arrow stays free: the stop chip is on the left, the range on the right.
    if (RideDisplayItem.NEXT_STOP in items) NextStopChip(snapshot, Modifier.align(Alignment.TopStart).offset(y = height * 0.34f))
    if (RideDisplayItem.RANGE in items) RangeChip(snapshot, Modifier.align(Alignment.TopEnd).offset(y = height * 0.47f))
    Column(
        Modifier.align(if (landscape) Alignment.BottomEnd else Alignment.BottomStart).then(controlsWidth),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onRecenter != null) {
            Button(onClick = onRecenter, Modifier.heightIn(min = RideTouch).align(Alignment.End), shape = Radius.Card) {
                Text(stringResource(Res.string.nav_recenter), style = MaterialTheme.typography.titleMedium)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val name = stringResource(profile.nameRes())
            val label = stringResource(Res.string.ride_display_change, name)
            val description = stringResource(Res.string.ride_display_change_desc, name)
            RideButton(onClick = onChange, accent = true, modifier = Modifier.weight(1f).semantics { contentDescription = description }) {
                Text(label, style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RideButton(onClick = onMenu, accent = false, modifier = Modifier.size(RideTouch)) {
                Icon(AppIcons.More, contentDescription = stringResource(Res.string.ride_display_menu), tint = Color.White)
            }
        }
    }
}

/** The two bottom buttons of the design: 64 dp high, dark, a 2 dp line (orange for "Change"). */
@Composable
private fun RideButton(onClick: () -> Unit, accent: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.heightIn(min = RideTouch)
            .background(RideInk.Button, Radius.Card)
            .border(BorderStroke(2.dp, if (accent) RideInk.Accent else RideInk.Line), Radius.Card)
            .clip(Radius.Card)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * "Change": three or four big choices (#639). Choosing a
 * profile applies it at once and closes the sheet; nothing here touches the navigation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideProfileSheet(
    profile: RideDisplayProfile,
    groupActive: Boolean,
    onProfile: (RideDisplayProfile) -> Unit,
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
        }
    }
}

/**
 * "Menu" (#616): the buttons that are not on the map, in one place: route and
 * recenter, voice, mute, skip stop, group and exit. Big rows, no typing.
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
    /** Skips the next stop (null when there is none, or while the route is being recalculated). */
    onSkipStop: (() -> Unit)?,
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
            if (onSkipStop != null) FilledTonalButton(onClick = onSkipStop, modifier = row, shape = Radius.Control) {
                Text(stringResource(Res.string.nav_skip_stop), style = MaterialTheme.typography.titleMedium)
            }
            if (groupMenu) FilledTonalButton(onClick = onGroupMenu, modifier = row, shape = Radius.Control) {
                Icon(AppIcons.Group, contentDescription = null)
                Text(stringResource(Res.string.live_menu_label), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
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
    val ring = if (info.isPlaying) RideInk.Accent else RideInk.Line
    if (!fold.expanded) {
        Box(
            modifier.size(RideBubble).background(RideInk.Button, CircleShape).border(BorderStroke(3.dp, ring), CircleShape).padding(3.dp).clip(CircleShape).combinedClickable(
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
        shape = RoundedCornerShape(20.dp),
        color = Color(0xF00E0D0B),
        contentColor = Color.White,
        border = BorderStroke(2.dp, RideInk.Accent),
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(Res.string.now_playing_controls_reduce), role = Role.Button) { fold = fold.folded() },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cover(44.dp)
                Column(Modifier.weight(1f)) {
                    Text(info.title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    info.artist?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = RideInk.Label), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { fold = fold.touched(); onToggle() }, enabled = info.canToggle,
                    modifier = Modifier.weight(1f).height(RideTouch), shape = Radius.Card,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = RideInk.Button, contentColor = Color.White),
                    border = BorderStroke(2.dp, RideInk.Accent),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) {
                    Icon(if (info.isPlaying) AppIcons.Pause else AppIcons.Play, contentDescription = if (info.isPlaying) pauseLabel else playLabel)
                }
                OutlinedButton(
                    onClick = { fold = fold.touched(); onNext() }, enabled = info.canSkipNext,
                    modifier = Modifier.weight(1f).height(RideTouch), shape = Radius.Card,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = RideInk.Button, contentColor = Color.White),
                    border = BorderStroke(2.dp, RideInk.Line),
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

