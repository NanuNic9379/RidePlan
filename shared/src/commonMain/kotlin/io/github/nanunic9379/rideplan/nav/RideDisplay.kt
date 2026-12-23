package io.github.nanunic9379.rideplan.nav

import androidx.compose.animation.AnimatedContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.DisposableEffect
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
import io.github.nanunic9379.rideplan.cockpit.RideLayouts
import io.github.nanunic9379.rideplan.cockpit.RideScreenLayout
import io.github.nanunic9379.rideplan.cockpit.RideSize
import io.github.nanunic9379.rideplan.cockpit.RideSlot
import io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile
import io.github.nanunic9379.rideplan.cockpit.chipState
import io.github.nanunic9379.rideplan.cockpit.cockpitNav
import io.github.nanunic9379.rideplan.live.FriendRow
import io.github.nanunic9379.rideplan.live.FriendView
import io.github.nanunic9379.rideplan.live.friendAgeText
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.cockpit.GroupInfo
import io.github.nanunic9379.rideplan.resources.friend_stopped
import io.github.nanunic9379.rideplan.resources.friend_no_signal
import io.github.nanunic9379.rideplan.resources.friend_show
import io.github.nanunic9379.rideplan.live.friendDistanceText
import io.github.nanunic9379.rideplan.live.friendSpeedText
import io.github.nanunic9379.rideplan.live.RiderBadge
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.key
import androidx.compose.ui.draw.alpha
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

/** Height of the bottom controls with their gaps: friends are pinned above it. The Report button (#732) is a little taller than a glove target. */
internal val RideDisplayControlsHeight = ReportButtonSize + 16.dp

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
    // Nothing is built while the app is stopped (screen off or another app on top): ON_STOP / ON_START.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var visible by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) visible = true else if (event == Lifecycle.Event.ON_STOP) visible = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(session, active, visible) {
        if (!active || !visible) return@LaunchedEffect
        while (true) {
            val now = Clock.System.now().toEpochMilliseconds()
            snapshot = CockpitSnapshotProvider.build(CockpitInput(now, session.cockpitNav(), bikeNow, friendsNow))
            delay(CockpitUpdatePolicy.intervalMs(surfaceVisible = visible, batterySaving = session.saving) ?: return@LaunchedEffect)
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
    detailColor: Color? = null,
    detailLines: Int = 1,
    /** Only the value (#641): no name above it and no words under it; the spoken text keeps them. */
    compact: Boolean = false,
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
            if (!compact) Text(label, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = sub), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.Bottom) {
                if (tilde && state != ChipState.UNAVAILABLE) Text("~", style = TabularFigures.merge(TextStyle(fontSize = (figureSize * 0.6f).sp, fontWeight = FontWeight.ExtraBold)))
                Text(
                    figure,
                    style = TabularFigures.merge(TextStyle(fontSize = figureSize.sp, fontWeight = FontWeight.ExtraBold, lineHeight = (figureSize + 2).sp)),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            val line = if (state == ChipState.UNAVAILABLE) detail ?: words else detail ?: words.takeIf { tilde }
            if (line != null && !compact) Text(line, style = TabularFigures.merge(TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = detailColor ?: sub)), maxLines = detailLines, overflow = TextOverflow.Ellipsis)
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
private fun SpeedChip(
    snapshot: CockpitSnapshot,
    gpsLost: Boolean,
    modifier: Modifier = Modifier,
    showLimit: Boolean = true,
    figure: Int = 56,
    limitSize: androidx.compose.ui.unit.Dp = 80.dp,
    /** Null = fills the width given (an extended chip, #641). */
    chipWidth: androidx.compose.ui.unit.Dp? = 148.dp,
    compact: Boolean = false,
) {
    val widthMod = if (chipWidth == null) Modifier.fillMaxWidth() else Modifier.width(chipWidth)
    val units = LocalUnits.current
    val speed = snapshot.speedMps
    val limit = snapshot.speedLimitKmh
    val shown = speedShown(speed.current, limit.current, units)
    val unit = stringResource(if (units == Units.MILES) Res.string.nav_speed_mph else Res.string.nav_speed_kmh)
    val speedLabel = stringResource(Res.string.ride_display_chip_speed)
    Column(modifier, horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showLimit) shown.limit?.let { LimitSign(it, shown.over, unit, size = limitSize) }
        if (shown.speed != null) {
            val over = shown.over
            Surface(
                shape = Radius.Card,
                color = if (over) RideInk.Over else RideInk.Glass,
                contentColor = Color.White,
                modifier = widthMod.border(BorderStroke(2.dp, if (over) Color.White else RideInk.Line), Radius.Card)
                    .semantics(mergeDescendants = true) { contentDescription = "$speedLabel ${shown.speed} $unit" },
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    if (!compact) Text(stringResource(Res.string.ride_display_chip_speed), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = RideInk.Label))
                    Text(
                        "${shown.speed}",
                        style = TabularFigures.merge(TextStyle(fontSize = figure.sp, fontWeight = FontWeight.ExtraBold, lineHeight = (figure + 2).sp)),
                        maxLines = 1,
                    )
                    if (!compact) Text(unit, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = RideInk.Label))
                }
            }
        } else {
            RideChip(
                stringResource(Res.string.ride_display_chip_speed), "—", ChipState.UNAVAILABLE, widthMod,
                detail = if (gpsLost || speed.state == CockpitState.UNAVAILABLE) stringResource(Res.string.ride_display_no_gps) else null,
                figureSize = 40, compact = compact,
            )
        }
    }
}

@Composable
private fun ArrivalChip(snapshot: CockpitSnapshot, modifier: Modifier = Modifier, figure: Int = 38, compact: Boolean = false) {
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
    RideChip(label, clock, state, modifier.width(170.dp), detail = if (state == ChipState.STALE) seenText(age) else left, figureSize = figure, compact = compact)
}

@Composable
private fun NextStopChip(snapshot: CockpitSnapshot, modifier: Modifier = Modifier, wide: Boolean = false, compact: Boolean = false) {
    val stop = snapshot.nextStop
    val info = stop.value
    val label = stringResource(Res.string.ride_display_chip_next_stop)
    val width = Modifier.width(if (wide) 170.dp else 146.dp)
    if (info == null) {
        RideChip(label, "—", ChipState.UNAVAILABLE, modifier.then(width), compact = compact)
        return
    }
    val state = stop.chipState()
    val age = stop.ageMs(snapshot.atMs)
    val asOf = localMinutesOfDay() - (if (state == ChipState.STALE) ((age ?: 0L) / 60_000L).toInt() else 0)
    val etaMin = info.seconds?.let { NavEta.clockAfter(asOf, it) }
    val clock = etaMin?.let { StopPlan.timeText(it, is24HourClock()) }
    // Late or early against the plan, in words and sign, never only a colour.
    val status = if (state == ChipState.STALE || etaMin == null) NavEta.Status.NONE else NavEta.status(etaMin, info.plannedMinutes)
    val delta = if (status == NavEta.Status.LATE || status == NavEta.Status.EARLY) etaMin?.let { NavEta.deltaText(it, info.plannedMinutes) }?.let { "$it min" } else null
    val detail = if (state == ChipState.STALE) seenText(age) else listOfNotNull(distanceText(info.distanceM), clock, delta).joinToString(" · ")
    val tint = when (status) {
        NavEta.Status.LATE -> Color(0xFFFF8A80)
        NavEta.Status.EARLY -> Color(0xFF7BD88F)
        else -> null
    }
    RideChip(label, info.name ?: "#${info.number}", state, modifier.then(width), detail = detail, figureSize = 21, detailColor = tint, detailLines = 2, compact = compact)
}

@Composable
private fun RangeChip(snapshot: CockpitSnapshot, modifier: Modifier = Modifier, wide: Boolean = false, figure: Int = 30, compact: Boolean = false) {
    val range = snapshot.rangeLeftKm
    val km = range.value
    val label = stringResource(Res.string.ride_display_chip_range)
    if (km == null) {
        RideChip(label, "—", ChipState.UNAVAILABLE, modifier, compact = compact)
        return
    }
    val state = range.chipState()
    RideChip(
        label, distanceText(km * 1000.0), state, modifier.width(if (wide) 160.dp else 150.dp),
        detail = if (state == ChipState.STALE) seenText(range.ageMs(snapshot.atMs)) else null,
        figureSize = figure, tilde = true, compact = compact,
    )
}

@Composable
private fun GroupChip(snapshot: CockpitSnapshot, onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val group = snapshot.group
    val info = group.value
    val label = stringResource(Res.string.ride_display_chip_group)
    if (info == null) {
        RideChip(label, "—", ChipState.UNAVAILABLE, modifier, compact = compact)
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
        detail = detail, figureSize = 44, compact = compact,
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
        // "GPS" is the same abbreviation in every language of the app, so it stays a literal.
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

/** Extra room between the landscape chips and the screen edge, on top of the window insets. */
private val LandscapeEdge = 8.dp

/**
 * The Ride Display layer over the map (#638): the four slots of [layout] on the two edges, "Change"
 * and "Menu" at the bottom (#641). Nothing in the middle: the map, the route and the arrow stay
 * free. In [landscape] the controls sit at the right corner and the chips on the two short sides.
 * An extended chip takes the slot beside it; a covered slot draws nothing.
 */
@Composable
fun BoxScope.RideDisplayLayer(
    snapshot: CockpitSnapshot,
    profile: RideDisplayProfile,
    landscape: Boolean,
    gpsLost: Boolean,
    /** Height of the screen area: the top chips sit at the design's fractions of it. */
    height: androidx.compose.ui.unit.Dp,
    onChange: () -> Unit,
    onMenu: () -> Unit,
    onGroup: () -> Unit,
    /** Shown above the controls only while the map is not following the rider. */
    onRecenter: (() -> Unit)?,
    /** The next cheap fill-up (#743), above the controls; null = none. */
    extra: (@Composable () -> Unit)? = null,
    /** What the slots hold: the factory layout of [profile] unless the rider made a copy (#641). */
    layout: RideScreenLayout = RideLayouts.default(profile),
    /** The Report button (#732) in the corner of every layout; null = road condition reports are off. */
    onReport: (() -> Unit)? = null,
    /** False until the position is known: the button is there but cannot save a report from nowhere. */
    reportEnabled: Boolean = true,
    /** Landscape only: how far down the turn banner reaches, so the chips never cover the next turn. */
    topInset: androidx.compose.ui.unit.Dp = 80.dp,
) {
    val covered = RideLayouts.covered(layout)
    val limitPlaced = RideDisplayItem.SPEED_LIMIT in layout.items
    val bottomRoom = (if (onReport != null) ReportButtonSize else RideTouch) + 16.dp
    val name = stringResource(profile.nameRes())
    val changeDescription = stringResource(Res.string.ride_display_change_desc, name)
    val controls: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RideButton(
                onClick = onChange, accent = true,
                modifier = (if (landscape) Modifier.width(210.dp) else Modifier.weight(1f)).semantics { contentDescription = changeDescription },
            ) {
                Text(name, style = TextStyle(fontSize = if (landscape) 19.sp else 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RideButton(onClick = onMenu, accent = false, modifier = Modifier.size(RideTouch)) {
                Icon(AppIcons.More, contentDescription = stringResource(Res.string.ride_display_menu), tint = Color.White)
            }
            if (onReport != null) ReportButton(onReport, reportEnabled)
        }
    }
    /** The chip of one slot; nothing for an empty or covered slot or a value with nothing to say. */
    @Composable
    fun Slot(slot: RideSlot, modifier: Modifier = Modifier) {
        val config = layout[slot]
        val item = config.item ?: return
        if (slot in covered || !RideLayouts.visible(item, snapshot)) return
        RideSlotChip(item, config.size, snapshot, gpsLost, onGroup, landscape, limitPlaced, modifier)
    }
    if (landscape) {
        // The design's landscape (844 x 390): the left slots under the banner and at the bottom, the
        // right ones stacked under the banner; the buttons at the bottom right. The middle, where the road climbs, stays free.
        Column(Modifier.align(Alignment.TopStart).padding(start = LandscapeEdge, top = topInset + 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Slot(RideSlot.TOP_START)
        }
        // The limit sign sits beside the speed, at the bottom: under the top chip it would cover the speed on a short screen.
        Row(Modifier.align(Alignment.BottomStart).padding(start = LandscapeEdge, bottom = LandscapeEdge), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Slot(RideSlot.BOTTOM_START)
            if (!limitPlaced && RideDisplayItem.SPEED in layout.items) SpeedLimit(snapshot, 70.dp)
        }
        Column(Modifier.align(Alignment.TopEnd).padding(end = LandscapeEdge, top = topInset + 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
            Slot(RideSlot.TOP_END)
            Slot(RideSlot.BOTTOM_END)
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = LandscapeEdge, bottom = LandscapeEdge), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
            if (onRecenter != null) {
                Button(onClick = onRecenter, Modifier.heightIn(min = RideTouch), shape = Radius.Card) {
                    Text(stringResource(Res.string.nav_recenter), style = MaterialTheme.typography.titleMedium)
                }
            }
            extra?.let { Box(Modifier.width(300.dp)) { it() } }
            controls()
        }
        return
    }
    Box(Modifier.align(Alignment.BottomStart).padding(bottom = bottomRoom)) { Slot(RideSlot.BOTTOM_START) }
    Box(Modifier.align(Alignment.BottomEnd).padding(bottom = bottomRoom)) { Slot(RideSlot.BOTTOM_END) }
    // The corridor in front of the arrow stays free: the top slots are on the two sides, at different heights.
    Box(Modifier.align(Alignment.TopStart).offset(y = height * 0.34f)) { Slot(RideSlot.TOP_START) }
    Box(Modifier.align(Alignment.TopEnd).offset(y = height * 0.47f)) { Slot(RideSlot.TOP_END) }
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onRecenter != null) {
            Button(onClick = onRecenter, Modifier.heightIn(min = RideTouch).align(Alignment.End), shape = Radius.Card) {
                Text(stringResource(Res.string.nav_recenter), style = MaterialTheme.typography.titleMedium)
            }
        }
        extra?.invoke()
        controls()
    }
}

/**
 * One item in one slot (#641). Compact is the value alone, standard what it always was, extended
 * a wider chip with a bigger figure (it fills the width of the two slots in portrait).
 */
@Composable
private fun RideSlotChip(
    item: RideDisplayItem,
    size: RideSize,
    snapshot: CockpitSnapshot,
    gpsLost: Boolean,
    onGroup: () -> Unit,
    landscape: Boolean,
    limitPlaced: Boolean,
    modifier: Modifier,
) {
    val compact = size == RideSize.COMPACT
    val extended = size == RideSize.EXTENDED
    val m = when {
        extended && !landscape -> modifier.fillMaxWidth()
        extended -> modifier.width(220.dp)
        else -> modifier
    }
    when (item) {
        RideDisplayItem.SPEED -> SpeedChip(
            snapshot, gpsLost, m, showLimit = !limitPlaced && !landscape,
            figure = when { extended -> 72; compact -> 44; landscape -> 52; else -> 56 },
            chipWidth = if (extended) null else 148.dp, compact = compact,
        )
        RideDisplayItem.SPEED_LIMIT -> SpeedLimit(snapshot, if (extended) 104.dp else if (compact) 64.dp else 80.dp)
        RideDisplayItem.ARRIVAL -> ArrivalChip(snapshot, m, figure = when { extended -> 48; landscape -> 34; compact -> 30; else -> 38 }, compact = compact)
        RideDisplayItem.NEXT_STOP -> NextStopChip(snapshot, m, wide = extended, compact = compact)
        RideDisplayItem.RANGE -> RangeChip(snapshot, m, wide = extended, figure = if (extended) 40 else if (landscape) 26 else 30, compact = compact)
        RideDisplayItem.GROUP -> GroupChip(snapshot, onGroup, m, compact = compact)
    }
}

/** The round speed limit sign alone (landscape puts it under the range chip, apart from the speed). */
@Composable
private fun SpeedLimit(snapshot: CockpitSnapshot, size: androidx.compose.ui.unit.Dp) {
    val units = LocalUnits.current
    val shown = speedShown(snapshot.speedMps.current, snapshot.speedLimitKmh.current, units)
    val unit = stringResource(if (units == Units.MILES) Res.string.nav_speed_mph else Res.string.nav_speed_kmh)
    shown.limit?.let { LimitSign(it, shown.over, unit, size = size) }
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
 * The rider in front of the group, from the positions the app already has: the friend furthest
 * ahead on the route, only when they are ahead of you and their position is recent. Null otherwise;
 * nobody is called leader on a guess.
 */
internal fun groupLeaderId(friends: List<FriendView>): String? =
    friends.filter { !it.stale && (it.gapM ?: 0.0) > 0.0 }.maxByOrNull { it.gapM ?: 0.0 }?.id

/** "In group: 5 · 1 behind" for the head of the panel. */
@Composable
private fun groupSummary(total: Int, behind: Int): String {
    val head = stringResource(Res.string.ride_display_chip_group) + ": " + total
    return if (behind > 0) head + " · " + stringResource(Res.string.ride_display_group_behind, behind) else head
}

/**
 * The group panel (#638, design 11): opened by the "In group" chip, dark sheet, one row of 64 dp per
 * person: badge, name (a star for the rider in front), how far ahead or behind and how fast, and when
 * they were last seen. A person with no recent news is dashed and shown as such ("seen 3 min ago"),
 * never as stopped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideGroupPanel(
    friends: List<FriendView>,
    summary: GroupInfo?,
    showSpeeds: Boolean,
    onShow: (FriendView) -> Unit,
    onGroupMenu: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = RideInk.Button,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        RideGroupPanelBody(friends, summary, showSpeeds, onShow, onGroupMenu)
    }
}

/** The content of the group panel, apart from the sheet that holds it. */
@Composable
fun RideGroupPanelBody(
    friends: List<FriendView>,
    summary: GroupInfo?,
    showSpeeds: Boolean,
    onShow: (FriendView) -> Unit,
    onGroupMenu: () -> Unit,
) {
    val leader = remember(friends) { groupLeaderId(friends) }
    LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "title") {
                Text(
                    groupSummary(summary?.total ?: (friends.size + 1), summary?.behind ?: 0),
                    Modifier.fillMaxWidth(),
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = RideInk.Label, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                )
            }
            items(friends, key = { it.id }) { f -> RideGroupRow(f, showSpeeds, f.id == leader) { onShow(f) } }
            item(key = "menu") {
                RideButton(onClick = onGroupMenu, accent = false, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.ride_display_group_menu), style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
                }
            }
            item(key = "hint") {
                Text(stringResource(Res.string.ride_display_group_panel_hint), Modifier.padding(bottom = 12.dp), style = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Color(0xFFC9C3B8)))
            }
        }
}

@Composable
private fun RideGroupRow(f: FriendView, showSpeed: Boolean, leader: Boolean, onClick: () -> Unit) {
    val distance = friendDistanceText(f)
    val speed = if (showSpeed && !f.stale) f.speedKmh?.takeIf { !f.stopped }?.let { friendSpeedText(f) } else null
    val line = when {
        f.stale -> stringResource(Res.string.friend_no_signal)
        f.stopped -> listOfNotNull(stringResource(Res.string.friend_stopped), distance).joinToString(" · ")
        else -> listOfNotNull(distance, speed).joinToString(" · ")
    }
    val age = friendAgeText(f.ageMs)
    val shape = Radius.Card
    val border = if (f.stale) Modifier.drawBehind {
        drawRoundRect(RideInk.Line, cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
    } else Modifier.border(BorderStroke(2.dp, RideInk.Line), shape)
    val show = stringResource(Res.string.friend_show)
    Row(
        Modifier.fillMaxWidth().heightIn(min = RideTouch).alpha(if (f.stale) 0.8f else 1f)
            .background(Color(0xFF0E0D0B), shape).then(border).clip(shape)
            .clickable(onClickLabel = show, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RiderBadge(f.nickname, f.picture, 44.dp, faded = false)
        Column(Modifier.weight(1f)) {
            Text(f.nickname + if (leader) " ★" else "", style = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, style = TextStyle(fontSize = 14.sp, color = RideInk.Label), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(if (f.stale) "⏱ $age" else age, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White), maxLines = 1)
    }
}

/**
 * A friend who is off the screen (design 11): a pill with their badge and the gap along the route
 * ("−2.4 km" behind, "+1.2 km" ahead), pinned to the edge in their direction. A tap frames them.
 * [project] gives the screen position (dp) of a point, null when the map cannot say yet.
 */
@Composable
fun BoxScope.FriendEdgeIndicators(
    friends: List<FriendView>,
    project: (LatLon) -> androidx.compose.ui.unit.DpOffset?,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    topInset: androidx.compose.ui.unit.Dp,
    bottomInset: androidx.compose.ui.unit.Dp,
    onShow: (FriendView) -> Unit,
) {
    val pillW = 168.dp
    val pillH = 56.dp
    val w = width.value
    val h = height.value
    for (f in friends) {
        val at = project(f.point) ?: continue
        val x = at.x.value
        val y = at.y.value
        val off = x < 0f || x > w || y < topInset.value || y > h - bottomInset.value
        if (!off) continue
        key(f.id) {
            // From the middle of the free area towards the friend, stopped at the edge of it.
            val cx = w / 2f
            val cy = (topInset.value + h - bottomInset.value) / 2f
            val dx = x - cx
            val dy = y - cy
            val hx = (w / 2f - pillW.value / 2f - 12f).coerceAtLeast(1f)
            val hy = ((h - bottomInset.value - topInset.value) / 2f - pillH.value / 2f).coerceAtLeast(1f)
            val t = minOf(if (dx == 0f) Float.MAX_VALUE else hx / kotlin.math.abs(dx), if (dy == 0f) Float.MAX_VALUE else hy / kotlin.math.abs(dy))
            val px = cx + dx * t
            val py = cy + dy * t
            val angle = (kotlin.math.atan2(dy.toDouble(), dx.toDouble()) * 180.0 / kotlin.math.PI).toFloat()
            val gap = f.gapM
            val gapText = when {
                gap != null -> (if (gap < 0) "−" else "+") + distanceText(kotlin.math.abs(gap))
                f.straightM != null -> distanceText(f.straightM)
                else -> null
            }
            val spoken = listOfNotNull(f.nickname, friendDistanceText(f)).joinToString(", ")
            val show = stringResource(Res.string.friend_show)
            Row(
                Modifier.align(Alignment.TopStart).offset(x = (px - pillW.value / 2f).dp, y = (py - pillH.value / 2f).dp)
                    .width(pillW).height(pillH)
                    .background(Color(0xE60E0D0B), RoundedCornerShape(28.dp))
                    .border(BorderStroke(2.dp, RideInk.Accent), RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
                    .clickable(onClickLabel = show, role = Role.Button, onClick = { onShow(f) })
                    .semantics(mergeDescendants = true) { contentDescription = spoken }
                    .padding(start = 6.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RiderBadge(f.nickname, f.picture, 40.dp, faded = f.stale)
                if (gapText != null) Text(gapText, Modifier.weight(1f), style = TabularFigures.merge(TextStyle(fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                else Spacer(Modifier.weight(1f))
                Icon(AppIcons.Chevron, contentDescription = null, tint = RideInk.Accent, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = angle })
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
    // Calm swap (#616): the card fades in over the bubble, which stays until it is covered, so no
    // empty frame appears in either direction. Reduced motion: Motion.calmIn is None, an instant swap.
    AnimatedContent(
        targetState = fold.expanded,
        modifier = modifier,
        transitionSpec = { Motion.calmIn togetherWith ExitTransition.None using SizeTransform(clip = false) { _, _ -> Motion.spatial() } },
        label = "rideMusicBubble",
    ) { expanded ->
    if (!expanded) {
        Box(
            Modifier.size(RideBubble).background(RideInk.Button, CircleShape).border(BorderStroke(3.dp, ring), CircleShape).padding(3.dp).clip(CircleShape).combinedClickable(
                onClickLabel = stringResource(Res.string.now_playing_controls_show),
                onLongClickLabel = stringResource(Res.string.now_playing_controls_hide),
                role = Role.Button,
                onLongClick = onHide,
                onClick = { fold = fold.touched() },
            ).semantics { contentDescription = listOfNotNull(info.title, info.artist).joinToString(" · ") },
        ) { cover(RideBubble - 6.dp) }
    } else Surface(
        modifier = Modifier.width(176.dp).pointerInput(Unit) {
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
                ) { Icon(AppIcons.Next, contentDescription = nextLabel, modifier = Modifier.size(32.dp)) }
            }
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

