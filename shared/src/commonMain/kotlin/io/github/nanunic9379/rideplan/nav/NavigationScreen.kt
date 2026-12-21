package io.github.nanunic9379.rideplan.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.intl.Locale
import io.github.nanunic9379.rideplan.resources.voice_button
import io.github.nanunic9379.rideplan.resources.voice_listening
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.nanunic9379.rideplan.MapDefaults
import io.github.nanunic9379.rideplan.StatusBarScrim
import io.github.nanunic9379.rideplan.compactMapOverlay
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.personal.decimalComma
import io.github.nanunic9379.rideplan.personal.RoadSurfacePicker
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.EmergencySettings
import io.github.nanunic9379.rideplan.profile.HairpinWarningMode
import io.github.nanunic9379.rideplan.profile.MAX_OUTING_NOTE
import io.github.nanunic9379.rideplan.profile.RoadSurface
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.VoiceButton
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.live.FriendMarkerLayers
import io.github.nanunic9379.rideplan.live.FriendWarningBanners
import io.github.nanunic9379.rideplan.live.GroupMenuButton
import io.github.nanunic9379.rideplan.live.GroupMenuSheet
import io.github.nanunic9379.rideplan.live.FriendsFeed
import io.github.nanunic9379.rideplan.live.GroupWarningPrefs
import io.github.nanunic9379.rideplan.live.friendWarningSpeech
import io.github.nanunic9379.rideplan.live.rememberLiveFriends
import io.github.nanunic9379.rideplan.resources.emergency_alert_countdown
import io.github.nanunic9379.rideplan.resources.emergency_alert_title
import io.github.nanunic9379.rideplan.resources.emergency_all_clear
import io.github.nanunic9379.rideplan.resources.emergency_call_112
import io.github.nanunic9379.rideplan.resources.emergency_calling
import io.github.nanunic9379.rideplan.resources.emergency_notice
import io.github.nanunic9379.rideplan.resources.emergency_ok
import io.github.nanunic9379.rideplan.resources.emergency_ok_after
import io.github.nanunic9379.rideplan.resources.emergency_say_cancelled
import io.github.nanunic9379.rideplan.resources.emergency_say_countdown
import io.github.nanunic9379.rideplan.resources.emergency_send_now
import io.github.nanunic9379.rideplan.resources.emergency_sent_title
import io.github.nanunic9379.rideplan.resources.emergency_sms
import io.github.nanunic9379.rideplan.resources.emergency_sms_failed
import io.github.nanunic9379.rideplan.resources.emergency_sms_no_place
import io.github.nanunic9379.rideplan.resources.emergency_sms_note
import io.github.nanunic9379.rideplan.resources.emergency_sms_sent
import io.github.nanunic9379.rideplan.resources.fuel_station
import io.github.nanunic9379.rideplan.resources.nav_arrival_bike
import io.github.nanunic9379.rideplan.resources.nav_arrival_note
import io.github.nanunic9379.rideplan.resources.nav_arrival_note_hint
import io.github.nanunic9379.rideplan.resources.nav_arrived_text
import io.github.nanunic9379.rideplan.resources.nav_arrived_title
import io.github.nanunic9379.rideplan.resources.take_me_arrived_start
import io.github.nanunic9379.rideplan.resources.take_me_arrived_text
import io.github.nanunic9379.rideplan.resources.take_me_arrived_title
import io.github.nanunic9379.rideplan.resources.nav_battery_help
import io.github.nanunic9379.rideplan.resources.nav_battery_used
import io.github.nanunic9379.rideplan.resources.nav_battery_used_rate
import io.github.nanunic9379.rideplan.resources.nav_saver_text
import io.github.nanunic9379.rideplan.resources.nav_saver_title
import io.github.nanunic9379.rideplan.resources.nav_saver_turn_off
import io.github.nanunic9379.rideplan.resources.nav_battery_settings
import io.github.nanunic9379.rideplan.resources.nav_battery_text
import io.github.nanunic9379.rideplan.resources.nav_battery_title
import io.github.nanunic9379.rideplan.resources.nav_break_reminder_dismiss
import io.github.nanunic9379.rideplan.resources.nav_break_reminder_no_place
import io.github.nanunic9379.rideplan.resources.nav_break_reminder_text
import io.github.nanunic9379.rideplan.resources.nav_break_reminder_title
import io.github.nanunic9379.rideplan.resources.nav_exit
import io.github.nanunic9379.rideplan.resources.nav_follow_track
import io.github.nanunic9379.rideplan.resources.nav_rejoin_track
import io.github.nanunic9379.rideplan.resources.nav_hairpin_ahead
import io.github.nanunic9379.rideplan.resources.nav_hairpins_series
import io.github.nanunic9379.rideplan.resources.nav_mark_done
import io.github.nanunic9379.rideplan.resources.nav_mute
import io.github.nanunic9379.rideplan.resources.nav_not_now
import io.github.nanunic9379.rideplan.resources.nav_notice_channel
import io.github.nanunic9379.rideplan.resources.nav_notice_stop
import io.github.nanunic9379.rideplan.resources.live_share_stop
import io.github.nanunic9379.rideplan.resources.nav_off_track
import io.github.nanunic9379.rideplan.resources.nav_overview
import io.github.nanunic9379.rideplan.resources.follow_share_text
import io.github.nanunic9379.rideplan.resources.nav_paused_text
import io.github.nanunic9379.rideplan.resources.nav_permission_allow
import io.github.nanunic9379.rideplan.resources.nav_permission_text
import io.github.nanunic9379.rideplan.resources.nav_recenter
import io.github.nanunic9379.rideplan.resources.nav_reroute_failed
import io.github.nanunic9379.rideplan.resources.nav_rerouting
import io.github.nanunic9379.rideplan.resources.nav_resume
import io.github.nanunic9379.rideplan.resources.nav_say_back
import io.github.nanunic9379.rideplan.resources.nav_say_continue
import io.github.nanunic9379.rideplan.resources.nav_say_finish
import io.github.nanunic9379.rideplan.resources.nav_say_follow_track
import io.github.nanunic9379.rideplan.resources.nav_say_in
import io.github.nanunic9379.rideplan.resources.nav_low_range_add
import io.github.nanunic9379.rideplan.resources.nav_low_range_refueled
import io.github.nanunic9379.rideplan.resources.nav_low_range_say
import io.github.nanunic9379.rideplan.resources.nav_low_range_say_finish
import io.github.nanunic9379.rideplan.resources.nav_low_range_title
import io.github.nanunic9379.rideplan.resources.nav_say_off_route
import io.github.nanunic9379.rideplan.resources.nav_say_off_track
import io.github.nanunic9379.rideplan.resources.nav_say_stop
import io.github.nanunic9379.rideplan.resources.nav_say_stop_unnamed
import io.github.nanunic9379.rideplan.resources.nav_skip_stop
import io.github.nanunic9379.rideplan.resources.nav_speed_kmh
import io.github.nanunic9379.rideplan.resources.nav_speed_limit
import io.github.nanunic9379.rideplan.resources.nav_speed_mph
import io.github.nanunic9379.rideplan.resources.nav_speed_over
import io.github.nanunic9379.rideplan.resources.nav_stop_number
import io.github.nanunic9379.rideplan.personal.is24HourClock
import io.github.nanunic9379.rideplan.personal.localMinutesOfDay
import io.github.nanunic9379.rideplan.ride.rememberAllZtl
import io.github.nanunic9379.rideplan.ride.rememberNotesOnRide
import io.github.nanunic9379.rideplan.ride.ZtlZonesLayer
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.resources.nav_eta_plan
import io.github.nanunic9379.rideplan.resources.nav_to_finish_at
import io.github.nanunic9379.rideplan.resources.nav_stop_reached
import io.github.nanunic9379.rideplan.resources.nav_then
import io.github.nanunic9379.rideplan.resources.nav_to_finish
import io.github.nanunic9379.rideplan.resources.nav_unmute
import io.github.nanunic9379.rideplan.ride.distanceKm
import io.github.nanunic9379.rideplan.resources.nav_waiting_gps
import io.github.nanunic9379.rideplan.resources.now_playing_controls_hide
import io.github.nanunic9379.rideplan.resources.now_playing_controls_next
import io.github.nanunic9379.rideplan.resources.now_playing_controls_pause
import io.github.nanunic9379.rideplan.resources.now_playing_controls_play
import io.github.nanunic9379.rideplan.resources.now_playing_controls_reduce
import io.github.nanunic9379.rideplan.resources.now_playing_controls_show
import io.github.nanunic9379.rideplan.ride.EMPTY_FEATURES
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.lineJson
import io.github.nanunic9379.rideplan.ui.Brand
import io.github.nanunic9379.rideplan.ride.pointsJson
import io.github.nanunic9379.rideplan.route.FuelAlong
import io.github.nanunic9379.rideplan.route.FuelRange
import io.github.nanunic9379.rideplan.route.LowRangeWarning
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.CapFontScale
import io.github.nanunic9379.rideplan.ui.Figure
import io.github.nanunic9379.rideplan.ui.CalmOf
import io.github.nanunic9379.rideplan.ui.Motion
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.TabularFigures
import io.github.nanunic9379.rideplan.ui.FitLabel
import io.github.nanunic9379.rideplan.ui.TextScale
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.RenderOptions
import io.github.nanunic9379.rideplan.profile.MapColors
import io.github.nanunic9379.rideplan.ui.MapDaylight
import io.github.nanunic9379.rideplan.ui.rememberDarkMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.include
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.compose.util.DpPadding
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Position

/** Navigation colours: kept here so the redesign can replace them in one place. */
private object NavColors {
    // Same orange as the planned route, so the line does not change colour when you start (#300).
    val Route = Brand.Orange
    val Ridden = Color(0xFF00897B)
    /** The road back to a GPX track (#108). */
    val Guide = Color(0xFF1A73E8)
    val RouteCasing = Color(0xFF7A3300)
    val Me = Color(0xFF1A73E8)
    val MeStroke = Color.White
    val Stop = Color.White
    val StopStroke = Color(0xFF1C1B26)
    /** Ahead of the planned time (#107). */
    val Early = Color(0xFF2E9E5B)
    /** The speed limit sign (#31): red ring on white, all red when riding faster. */
    val LimitRing = Color(0xFFD32F2F)
    val LimitFace = Color.White
    val LimitText = Color(0xFF1C1B26)
    val LimitOverText = Color.White
}

/** Big touch targets: usable with gloves. */
private val ButtonHeight = 64.dp

/**
 * The now playing bubble (#431): a round icon until tapped, then the track and its controls, which
 * fold back to the icon [NOW_PLAYING_COLLAPSE_MS] after the last touch or with the fold button.
 * A long press on the icon calls [onHide] (until the next track, see [NowPlayingHide]).
 * Public so :androidApp tests can drive it.
 */
@Composable
fun NowPlayingBubble(
    info: NowPlayingInfo,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playLabel = stringResource(Res.string.now_playing_controls_play)
    val pauseLabel = stringResource(Res.string.now_playing_controls_pause)
    val nextLabel = stringResource(Res.string.now_playing_controls_next)
    var fold by remember { mutableStateOf(NowPlayingFold()) }
    // Each touch is a new value, so the wait starts again; it ends folded whatever the time says (see NowPlayingFold).
    LaunchedEffect(fold) {
        if (!fold.expanded) return@LaunchedEffect
        delay(NOW_PLAYING_COLLAPSE_MS)
        fold = fold.folded()
    }
    if (!fold.expanded) {
        Surface(
            modifier = modifier.size(56.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 4.dp,
        ) {
            Box(
                Modifier.fillMaxSize().clip(CircleShape).combinedClickable(
                    onClickLabel = stringResource(Res.string.now_playing_controls_show),
                    onLongClickLabel = stringResource(Res.string.now_playing_controls_hide),
                    role = Role.Button,
                    onLongClick = onHide,
                    onClick = { fold = fold.touched() },
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.MusicNote, contentDescription = stringResource(Res.string.now_playing_controls_show))
            }
        }
        return
    }
    Surface(
        modifier = modifier.widthIn(max = 340.dp).pointerInput(Unit) {
            // Any touch on the open controls, a drag included, restarts the wait.
            awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) fold = fold.touched()
                }
            }
        },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                listOfNotNull(info.title, info.artist?.takeIf { it.isNotBlank() }).joinToString(" · "),
                Modifier.widthIn(max = 140.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = { fold = fold.touched(); onToggle() },
                enabled = info.canToggle,
                modifier = Modifier.size(ButtonHeight),
                shape = CircleShape,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) {
                Text(
                    if (info.isPlaying) "Ⅱ" else "▶",
                    Modifier.semantics { contentDescription = if (info.isPlaying) pauseLabel else playLabel },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Button(
                onClick = { fold = fold.touched(); onNext() },
                enabled = info.canSkipNext,
                modifier = Modifier.size(ButtonHeight),
                shape = CircleShape,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) {
                Text("⏭", Modifier.semantics { contentDescription = nextLabel }, style = MaterialTheme.typography.titleLarge)
            }
            // Folds back to the round icon, which sits at this end of the screen.
            IconButton(onClick = { fold = fold.folded() }, modifier = Modifier.size(ButtonHeight)) {
                Icon(AppIcons.Chevron, contentDescription = stringResource(Res.string.now_playing_controls_reduce))
            }
        }
    }
}

/**
 * Turn-by-turn navigation of [ride] (#5): the map follows you and turns with the road, the
 * banner shows the next maneuver, the voice announces it. Location is used only while
 * navigating, also with the screen off or another app open (#65), with an ongoing notification.
 * Exit and Back ask first (#66): [exitAsked] shows the question, [onAskExit] changes it.
 * [onMarkDone]: marks the ride as done (null if it is not saved), with the selected bike, note,
 * road surface (#296 D1, null when not specified) and the road recorded on the way (#299).
 */
@Composable
fun NavigationScreen(
    ride: Ride,
    platform: NavigationPlatform,
    onExit: () -> Unit,
    exitAsked: Boolean,
    onAskExit: (Boolean) -> Unit,
    onMarkDone: ((Bike?, String?, RoadSurface?, RecordedRide) -> Unit)? = null,
    /** Arrived at the start of a saved ride (#402): offers to start that ride; null = a normal arrival. */
    continueWith: Pair<String, () -> Unit>? = null,
    bikes: List<Bike> = emptyList(),
    defaultBike: Bike? = null,
    /** The app theme: the map uses it only when it cannot tell day from night. */
    appDark: Boolean = false,
    /** Map colours: by default light by day and dark from dusk, where the rider is. */
    mapColors: MapColors = MapColors.DAYLIGHT,
    /** Speed cameras (#13); null = none known. */
    roadNotes: (suspend () -> io.github.nanunic9379.rideplan.route.RoadNotes?)? = null,
    breakReminderMinutes: Int = 120,
    /** Recenter on the rider this long after the last map gesture (#423); off = only the Recenter button. */
    autoRecenter: Boolean = true,
    hairpinWarnings: HairpinWarningMode = HairpinWarningMode.SOUND,
    /** Warn this many metres before a possible ZTL (#287); zero = off. */
    ztlWarningM: Int = 500,
    /** Warn once when the arrival moves past sunset (#231). */
    sunsetWarnings: Boolean = true,
    fuelStations: (suspend (List<LatLon>) -> List<FuelStation>?)? = null,
    nowPlayingEnabled: Boolean = false,
    /** Voice commands (#227): the microphone button, when the rider turned them on and the phone can recognize speech offline. */
    voiceEnabled: Boolean = false,
    /** Which press of the headset media button opens the microphone (#227). */
    voiceButton: VoiceButton = VoiceButton.DOUBLE,
    /** Sensors for the lean statistics (#296), the rider's opt-in. */
    recordLean: Boolean = false,
    /** Keep the raw data of the ride when it is marked as done (#296 A6), the rider's second opt-in. */
    keepRawRide: Boolean = false,
    /** Crash alert (#229, #310): the rider's contacts and choices. */
    emergency: EmergencySettings = EmergencySettings(),
    /** Friends riding with you (#200); null = not sharing, no friends on the map. */
    friendsFeed: FriendsFeed? = null,
    /** The saved ride being navigated, null when it is not saved: it tells the ride group (#197). */
    savedId: String? = null,
    /** Sharing the position with the ride group (#199); null = not available on this platform. */
    liveShare: io.github.nanunic9379.rideplan.live.LiveShareHub? = null,
    /** Riders' speeds in the group menu (#433); the switch next to them calls [onRiderSpeeds]. */
    riderSpeeds: Boolean = true,
    onRiderSpeeds: (Boolean) -> Unit = {},
    /** Detours from the group route in the group menu (#407); the switch next to them calls [onGroupDetours]. */
    groupDetours: Boolean = true,
    onGroupDetours: (Boolean) -> Unit = {},
    /** "Stopped" and "fell behind" warnings (#200), shown and said; switches in the group menu. */
    groupWarnings: GroupWarningPrefs = GroupWarningPrefs(),
    onGroupWarnings: (GroupWarningPrefs) -> Unit = {},
    /** "Share a follow link for people at home" in the group menu (#453); the switch calls [onFollowLinks]. */
    followLinks: Boolean = false,
    onFollowLinks: (Boolean) -> Unit = {},
    /** The system share sheet for a text; null hides the follow link. */
    shareText: ((String) -> Unit)? = null,
    /** Bluetooth between nearby bikes (#201); null where the platform cannot, and the switch is hidden. */
    nearby: io.github.nanunic9379.rideplan.live.NearbyBluetoothActions? = null,
    /** The rider's switch for [nearby], off by default; it calls [onNearbyBluetooth]. */
    nearbyBluetooth: Boolean = false,
    onNearbyBluetooth: (Boolean) -> Unit = {},
    /** Battery saver (#172): off, automatic at low battery, or always. */
    batterySaver: io.github.nanunic9379.rideplan.profile.BatterySaverMode = io.github.nanunic9379.rideplan.profile.BatterySaverMode.OFF,
    /** The app is in the small floating window (#439): only the next turn is shown, the rest keeps running. */
    /** Ride Display (#638): few large figures over the full map. Off = the classic screen, unchanged. */
    rideDisplay: Boolean = false,
    rideDisplayProfile: io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile = io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile.ESSENTIAL,
    /** The rider chose another profile (#639): only a setting changes, never the navigation. */
    onRideDisplayProfile: (io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile) -> Unit = {},
    /** "Classic navigation" switch of the profile sheet and the menu. */
    onRideDisplay: (Boolean) -> Unit = {},
    inPictureInPicture: Boolean = false,
) {
    // Only a ride with a group (#197) and relays to reach it can share.
    val shareHub = liveShare?.takeIf { savedId != null && it.groupFor(savedId) != null }
    var selectedBikeId by remember(bikes, defaultBike) { mutableStateOf(defaultBike?.id ?: bikes.firstOrNull()?.id) }
    var arrivalNote by remember { mutableStateOf("") }
    var arrivalSurface by remember { mutableStateOf<RoadSurface?>(null) }
    var bikeMenuExpanded by remember { mutableStateOf(false) }
    DisposableEffect(platform, nowPlayingEnabled) {
        platform.observeNowPlaying(nowPlayingEnabled)
        onDispose { platform.observeNowPlaying(false) }
    }
    val nowPlaying = platform.nowPlaying?.value
    val scope = rememberCoroutineScope()
    val units = LocalUnits.current
    val comma = decimalComma()
    val latestExit by rememberUpdatedState(onExit)
    val session = remember(ride) {
        NavigationSession(
            ride, platform, scope,
            say = { speech(it, units) },
            noticeTexts = { noticeTexts() },
            distance = { Measures.shortDistance(it, units, comma) },
            breakReminderMinutes = breakReminderMinutes,
            recordLean = recordLean,
            keepRawRide = keepRawRide,
            emergency = emergency,
            emergencyTexts = { emergencyTexts() },
            bikeRangeKm = (defaultBike ?: bikes.firstOrNull())?.rangeKm,
            voiceSay = { voiceText(it, units) },
            voiceLanguage = Locale.current.language,
            onVoiceEnd = { latestExit() },
            sharing = shareHub,
            shareId = savedId,
            batterySaver = batterySaver,
        )
    }
    val update = session.update
    val navRide = session.ride
    // Bends are found off the main thread: on a long ride it takes long enough to drop frames.
    val hairpinEvents by produceState(emptyList<HairpinWarning>(), navRide) {
        value = withContext(Dispatchers.Default) { Hairpins.warnings(navRide.line) }
    }
    val announcedHairpins = remember(navRide, hairpinWarnings) { mutableSetOf<Int>() }
    var stations by remember(navRide) { mutableStateOf<List<FuelStation>?>(null) }
    LaunchedEffect(navRide, fuelStations) { stations = runCatching { fuelStations?.invoke(navRide.line) }.getOrNull() }
    val fuelReport = remember(stations, navRide) { stations?.let { FuelAlong.report(navRide.line, it, navRide.lengthKm) } }
    val fuelStops = fuelReport?.stations
    SideEffect { session.fuelStations = fuelStops.orEmpty() }
    // The headset or intercom button (#227): only while this screen is navigating and voice commands are on.
    val buttonOn = voiceEnabled && voiceButton != VoiceButton.OFF && platform.voiceInput != null
    DisposableEffect(session, buttonOn, voiceButton) {
        platform.setVoiceButton(if (buttonOn) ({ session.listen() }) else null, voiceButton != VoiceButton.SINGLE)
        onDispose { platform.setVoiceButton(null) }
    }
    val nextFuel = fuelStops?.firstOrNull { it.km * 1000 > (session.update?.alongM ?: 0.0) + 100 }
    // Low range (#109): the last station that can be reached before a long stretch without fuel.
    val rangeWarning = remember(fuelReport, update?.alongM, session.rangeLeftKm) {
        val left = session.rangeLeftKm
        val along = update?.alongM
        if (fuelReport == null || left == null || along == null) null
        else FuelRange.warning(fuelReport.stations, fuelReport.totalKm, along / 1000, left)
    }
    val announcedRange = remember(session) { mutableSetOf<io.github.nanunic9379.rideplan.route.FuelStation>() }
    LaunchedEffect(rangeWarning?.station?.station) {
        val w = rangeWarning ?: return@LaunchedEffect
        if (!announcedRange.add(w.station.station)) return@LaunchedEffect
        session.speakBreakReminder(lowRangeSay(w, units))
    }
    LaunchedEffect(session.breakReminderDue) {
        if (session.breakReminderDue) session.speakBreakReminder(getString(Res.string.nav_break_reminder_text))
    }
    LaunchedEffect(update?.alongM, update?.speedMps, update?.offRoute, session.muted, hairpinEvents, hairpinWarnings) {
        val u = update ?: return@LaunchedEffect
        if (u.offRoute || session.rerouting || session.muted || hairpinWarnings == HairpinWarningMode.OFF) return@LaunchedEffect
        val distanceM = Hairpins.warningDistanceM(u.speedMps)
        val index = hairpinEvents.indexOfFirst { it.fromM - u.alongM in -20.0..distanceM }
        if (index < 0 || !announcedHairpins.add(index)) return@LaunchedEffect
        if (hairpinWarnings == HairpinWarningMode.SOUND) {
            platform.warningSound()
        } else {
            val event = hairpinEvents[index]
            val text = if (event.isSeries) {
                getString(Res.string.nav_hairpins_series, kotlin.math.ceil((event.toM - event.fromM) / 1000.0).toInt().coerceAtLeast(1))
            } else getString(Res.string.nav_hairpin_ahead)
            platform.speak(text)
        }
    }
    DisposableEffect(session) {
        onAskExit(false)
        session.start()
        onDispose { session.close() }
    }
    val line = session.ride.line
    // Positions measured without scaling, like [RouteLine]: they compare with the metres along the line.
    val notes = rememberNotesOnRide(session.ride.line, totalKm = null, roadNotes)
    val cameras = notes?.cameras.orEmpty()
    val ztl = notes?.ztl.orEmpty()
    // Zones off the route too (#287): a detour or a wrong turn can lead into one.
    val allZtl = rememberAllZtl(roadNotes)
    // Battery saver (#172): the screen also wakes before the hairpins and cameras it warns about.
    val alertPoints = remember(hairpinEvents, hairpinWarnings, cameras) {
        (if (hairpinWarnings == HairpinWarningMode.OFF) emptyList() else hairpinEvents.map { it.fromM }) + cameras.map { it.km * 1000 }
    }
    SideEffect { session.alertPointsM = alertPoints }
    val pose = rememberRiderPose(update, session.navigator.route.line, glide = !session.saving)
    // The rider's choice for the group warnings (#200), switches in the group menu.
    var warningPrefs by remember(groupWarnings) { mutableStateOf(groupWarnings) }
    // Friends on the map (#200): their warnings are said like the break reminder, unless muted
    // or the rider turned the voice of the group warnings off.
    val friends = rememberLiveFriends(
        friendsFeed, ride, savedId,
        me = update?.position,
        // On a detour (#407) the gaps stay along the group's route; yours is unknown until back on it.
        myAlongM = update?.takeIf { !it.offRoute && session.detour == null }?.alongM,
        route = session.plannedRoute.line,
        warnings = warningPrefs,
        onWarning = { if (warningPrefs.speaks) session.speakBreakReminder(friendWarningSpeech(it, units)) },
    )
    // Ride Display (#638): the data layer is built only while it is on and the app is not in the small window.
    val groupActive = shareHub != null || friends != null
    val rideOn = rideDisplay && !inPictureInPicture
    val rideProfile = io.github.nanunic9379.rideplan.cockpit.RideDisplayLayout.effective(rideDisplayProfile, groupActive)
    val cockpit = rememberCockpitSnapshot(session, defaultBike ?: bikes.firstOrNull(), friends?.friends, active = rideOn)
    var profileSheet by remember { mutableStateOf(false) }
    var menuSheet by remember { mutableStateOf(false) }
    var groupPanel by remember { mutableStateOf(false) }
    // The group controls live in one menu (#406, #432), opened by a tap on the "Group" button.
    var groupMenuOpen by remember { mutableStateOf(false) }
    var showSpeeds by remember(riderSpeeds) { mutableStateOf(riderSpeeds) }
    var showDetours by remember(groupDetours) { mutableStateOf(groupDetours) }
    var showFollow by remember(followLinks) { mutableStateOf(followLinks) }
    // Bluetooth between nearby bikes (#201): only for a ride with a group, while the switch is on
    // and the permissions are granted. Asked only when the rider turns it on.
    val nearbyActions = nearby?.takeIf { shareHub != null }
    var nearbyOn by remember(nearbyBluetooth) { mutableStateOf(nearbyBluetooth) }
    var nearbyDenied by remember { mutableStateOf(false) }
    val noRadio = remember { kotlinx.coroutines.flow.MutableStateFlow(io.github.nanunic9379.rideplan.live.NearbyState.UNSUPPORTED) }
    val nearbyState by (nearbyActions?.radio?.state ?: noRadio).collectAsState()
    DisposableEffect(shareHub, nearbyActions, nearbyOn, nearbyState) {
        shareHub?.nearby = nearbyActions?.takeIf { nearbyOn && it.hasPermission() }?.radio
        onDispose { shareHub?.nearby = null }
    }
    val followText = stringResource(Res.string.follow_share_text, FOLLOW_LINK_SLOT)
    io.github.nanunic9379.rideplan.live.FollowDetourRider(session, friends?.friends)
    // "Show everyone" (#406): all friends and you stay framed until the map is moved by hand.
    var everyone by remember { mutableStateOf(false) }
    // True once the camera sits on the rider: the dot is then drawn by Compose at the focal
    // point, in the same frame as the camera, instead of by a map source that lags behind it.
    var locked by remember { mutableStateOf(false) }
    // Light by day, dark from dusk (checked every minute): the rider, else the ride start.
    val darkMap = rememberDarkMap(mapColors, appDark) {
        MapDaylight.position(update?.position ?: platform.lastKnownPosition(), null, 0.0, line.firstOrNull())
    }
    val state = rememberMapState(
        baseStyle = BaseStyle.Uri(MapDefaults.styleFor(darkMap)),
        initialCameraPosition = CameraPosition(
            center = Position(latitude = line.first().lat, longitude = line.first().lon),
            zoom = 15.0,
            pitch = 45.0,
        ),
    ) {
        ZtlZonesLayer(allZtl)
        NavLayers(session.ride, session.navigator.route.line, pose, showDot = !locked, guide = session.guide?.route?.line?.points.orEmpty())
        ZtlLayer(ztl)
        SpeedCameraLayer(cameras)
        friends?.let { FriendMarkerLayers(it.friends, glide = !session.saving) }
    }
    // Follows the rider until the map is moved by hand or "Route" is tapped (#37).
    var follow by remember { mutableStateOf(true) }
    // Set by "Route": the whole ride is framed once the follow loop below has stopped,
    // otherwise its per-frame camera updates would cancel the animation straight away.
    var overview by remember { mutableStateOf(false) }
    var maneuverExpanded by remember { mutableStateOf(false) }
    // Set by a tap on a friend in the list (#200): that friend and you are framed once.
    var focus by remember { mutableStateOf<List<LatLon>?>(null) }
    LaunchedEffect(state) {
        snapshotFlow { state.cameraMoveReason }.collect {
            if (it == CameraMoveReason.Gesture) {
                follow = false
                overview = false
                focus = null
                everyone = false
            }
        }
    }
    // After the last gesture the map goes back to the rider by itself (#423); every new gesture
    // moves the camera again and restarts the wait. Not while the route overview or a friend is framed.
    LaunchedEffect(state, follow, overview, focus, autoRecenter) {
        if (follow || overview || focus != null || !autoRecenter) return@LaunchedEffect
        snapshotFlow { state.cameraPosition to state.cameraMoveReason }
            .filter { it.second == CameraMoveReason.Gesture }
            .collectLatest {
                delay(AUTO_RECENTER_MS)
                follow = true
            }
    }
    // The camera rides with the pose every frame instead of easing to each GPS fix (#291):
    // when following starts again it blends from where the map is to the rider first.
    LaunchedEffect(state, follow, overview, focus, everyone) {
        locked = false
        if (!follow) {
            val points = focus
            if (everyone) {
                // Re-fitted whenever a friend or the rider moves, so nobody leaves the view.
                snapshotFlow { listOfNotNull(session.update?.position) + friends?.friends.orEmpty().map { it.point } }.collectLatest { all ->
                    if (all.isNotEmpty()) {
                        val pad = FOCUS_PAD_DEG
                        state.animateCameraToBounds(
                            BoundingBox(all.minOf { it.lon } - pad, all.minOf { it.lat } - pad, all.maxOf { it.lon } + pad, all.maxOf { it.lat } + pad),
                            CameraFit(bearing = 0.0, pitch = 0.0, fitPadding = DpPadding(top = 200.dp, bottom = 240.dp, left = 32.dp, right = 32.dp)),
                        )
                    }
                }
            } else if (points != null && points.isNotEmpty()) {
                val pad = FOCUS_PAD_DEG
                state.animateCameraToBounds(
                    BoundingBox(points.minOf { it.lon } - pad, points.minOf { it.lat } - pad, points.maxOf { it.lon } + pad, points.maxOf { it.lat } + pad),
                    CameraFit(bearing = 0.0, pitch = 0.0, fitPadding = DpPadding(top = 200.dp, bottom = 240.dp, left = 32.dp, right = 32.dp)),
                )
            } else if (overview) {
                val (sw, ne) = session.ride.bounds()
                state.animateCameraToBounds(
                    BoundingBox(sw.lon, sw.lat, ne.lon, ne.lat),
                    CameraFit(bearing = 0.0, pitch = 0.0, fitPadding = DpPadding(top = 200.dp, bottom = 240.dp, left = 32.dp, right = 32.dp)),
                )
            }
            return@LaunchedEffect
        }
        val from = state.cameraPosition
        val start = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val t = ((frame - start) / 1_000_000.0 / RECENTER_MS).coerceIn(0.0, 1.0)
            val target = pose.camera() ?: continue
            state.setCameraPosition(if (t >= 1.0) target else blendCamera(from, target, t))
            if (t >= 1.0) break
        }
        locked = true
        snapshotFlow { pose.camera() }.collect { target -> if (target != null) state.setCameraPosition(target) }
    }

    // A long press on the round icon hides it until the next track (#431); Settings turns it off for good.
    var nowPlayingHide by remember(ride) { mutableStateOf(NowPlayingHide()) }
    val density = LocalDensity.current
    var mediaOffset by remember(ride, density) { mutableStateOf(Offset(0f, with(density) { 168.dp.toPx() })) }
    Box(Modifier.fillMaxSize()) {
        // Scale bar and compass below the manoeuvre banner instead of over it (#300).
        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            state = state,
            renderOptions = if (session.saving) SaverRender else RenderOptions.Standard,
        ) { include(NavMapOverlay) }
        if (locked && pose.position != null) RiderChevron(Modifier.fillMaxSize())
        // Clock and battery stay readable over a light map (#300).
        StatusBarScrim()
        // Large system text (#118): the overlay stops growing at TextScale.NAVIGATION_MAX (see
        // there why), and the banners on top and the bar below share the height instead of
        // overlapping. The bar keeps up to 60 % (it holds Exit and the speed) and scrolls beyond
        // that with its bottom in view; the banners scroll in the room left above it. At the
        // default text size the layout is left as it always was.
        val shareHeight = density.fontScale > 1f
        CapFontScale(TextScale.NAVIGATION_MAX) { BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)) {
            // Landscape: banner and bar on the left, the road stays visible on the right.
            val panel = if (maxWidth > maxHeight) Modifier.width(380.dp) else Modifier.fillMaxWidth()
            var barHeight by remember { mutableStateOf(0.dp) }
            val bannerRoom = (maxHeight - barHeight - 8.dp).coerceAtLeast(maxHeight * 0.4f)
            val bannerFit = if (shareHeight) Modifier.heightIn(max = bannerRoom).verticalScroll(rememberScrollState()) else Modifier
            val navWarnings = remember { NavWarnings() }
            CompositionLocalProvider(LocalNavWarnings provides navWarnings) {
            Column(Modifier.align(Alignment.TopStart).then(panel).then(bannerFit)) {
                Banner(session, onExit, maneuverExpanded, { maneuverExpanded = !maneuverExpanded }, calm = rideOn)
                if (rideOn) GpsLostPill(session, cockpit, Modifier.padding(top = 6.dp))
                // While riding only calm fades (#463): nothing slides or grows under the rider's eye.
                AnimatedVisibility(session.breakReminderDue, enter = Motion.calmIn, exit = Motion.calmOut) {
                    NavWarningSlot(NavWarning.BREAK) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.padding(top = 6.dp),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(stringResource(Res.string.nav_break_reminder_title), style = MaterialTheme.typography.titleMedium)
                                val placeName = nextFuel?.station?.name ?: nextFuel?.station?.brand
                                Text(placeName ?: if (nextFuel != null) stringResource(Res.string.fuel_station) else stringResource(Res.string.nav_break_reminder_no_place), style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = session::dismissBreakReminder, Modifier.align(Alignment.End).heightIn(min = ButtonHeight)) {
                                    Text(stringResource(Res.string.nav_break_reminder_dismiss))
                                }
                            }
                        }
                    }
                }
                CalmOf(rangeWarning) { w ->
                    val gap = Measures.shortDistance(w.gapKm * 1000, units, comma)
                    val toStation = Measures.shortDistance(w.toStationKm * 1000, units, comma)
                    val isStop = navRide.stops.any { distanceKm(it.point, w.station.station.point) < 0.03 }
                    NavWarningSlot(NavWarning.LOW_RANGE) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.padding(top = 6.dp),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(stringResource(Res.string.nav_low_range_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (w.toFinish) stringResource(Res.string.nav_low_range_say_finish, toStation)
                                    else stringResource(Res.string.nav_low_range_say, gap, toStation),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                w.station.station.label?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                                FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { session.refueled(); announcedRange.clear() }, Modifier.heightIn(min = ButtonHeight)) {
                                        Text(stringResource(Res.string.nav_low_range_refueled))
                                    }
                                    if (!isStop && session.navigator.route.canReroute) {
                                        TextButton(onClick = { session.addFuelStop(w.station) }, Modifier.heightIn(min = ButtonHeight)) {
                                            Text(stringResource(Res.string.nav_low_range_add))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                SpeedCameraBanner(session, cameras, platform)
                ZtlBanner(session, ztl, allZtl, platform, ztlWarningM)
                SunsetBanner(session, navRide.stops.lastOrNull()?.point, platform, sunsetWarnings)
                friends?.let { FriendWarningBanners(it) }
                io.github.nanunic9379.rideplan.live.DetourBanner(session, Modifier.padding(top = 6.dp))
                shareHub?.let { io.github.nanunic9379.rideplan.live.ShareStoppedBanner(it, Modifier.padding(top = 6.dp)) }
                NavWarningsMore(navWarnings)
                AnimatedVisibility(session.saving, enter = Motion.calmIn, exit = Motion.calmOut) { BatterySaverChip(session::declineSaver, Modifier.padding(top = 6.dp)) }
            }
            }
            if (nowPlayingEnabled && nowPlaying != null && nowPlayingHide.shows(nowPlaying)) {
                if (rideOn) RideMusicBubble(
                    info = nowPlaying,
                    spin = !Motion.reduced && !session.saving,
                    onToggle = platform::toggleNowPlaying,
                    onNext = platform::skipNowPlaying,
                    onHide = { nowPlayingHide = nowPlayingHide.hide(nowPlaying) },
                    // Fixed at the left (#616): not draggable, clear of the route that climbs from the arrow.
                    modifier = Modifier.align(Alignment.CenterStart),
                ) else NowPlayingBubble(
                    info = nowPlaying,
                    onToggle = platform::toggleNowPlaying,
                    onNext = platform::skipNowPlaying,
                    onHide = { nowPlayingHide = nowPlayingHide.hide(nowPlaying) },
                    modifier = Modifier.align(Alignment.TopEnd)
                        .offset { IntOffset(mediaOffset.x.toInt(), mediaOffset.y.toInt()) }
                        .pointerInput(maxWidth, maxHeight) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                val minX = -(maxWidth.toPx() - 64f).coerceAtLeast(0f)
                                val maxY = (maxHeight.toPx() - 156.dp.toPx()).coerceAtLeast(0f)
                                mediaOffset = Offset(
                                    (mediaOffset.x + drag.x).coerceIn(minX, 0f),
                                    (mediaOffset.y + drag.y).coerceIn(0f, maxY),
                                )
                            }
                        },
                )
            }
            if (rideOn) RideDisplayLayer(
                snapshot = cockpit,
                profile = rideProfile,
                landscape = maxWidth > maxHeight,
                gpsLost = (session.fixAgeMs() ?: 0L) > io.github.nanunic9379.rideplan.cockpit.CockpitRegistry.GPS_MAX_AGE_MS,
                onChange = { profileSheet = true },
                onMenu = { menuSheet = true },
                onGroup = { groupPanel = true },
                onRecenter = if (follow) null else ({ overview = false; focus = null; everyone = false; follow = true }),
            ) else Column(
                Modifier.align(Alignment.BottomStart).then(panel).then(
                    if (shareHeight) Modifier
                        .heightIn(max = maxHeight * 0.6f)
                        .onSizeChanged { barHeight = with(density) { it.height.toDp() } }
                        .verticalScroll(rememberScrollState(), reverseScrolling = true)
                    else Modifier,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                val groupMenu = shareHub != null || friends != null
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (groupMenu) GroupMenuButton(
                        riders = friends?.friends?.size ?: 0,
                        sharing = shareHub?.status?.savedId == savedId && shareHub?.status != null,
                        onClick = { groupMenuOpen = true },
                    )
                    if (follow) {
                        FilledTonalButton(
                            onClick = {
                                follow = false
                                focus = null
                                everyone = false
                                overview = true
                            },
                            modifier = Modifier.heightIn(min = ButtonHeight),
                            shape = Radius.Control,
                        ) { Text(stringResource(Res.string.nav_overview), style = MaterialTheme.typography.titleMedium) }
                    } else {
                        Button(onClick = { overview = false; focus = null; everyone = false; follow = true },modifier = Modifier.heightIn(min = ButtonHeight), shape = Radius.Control) {
                            Text(stringResource(Res.string.nav_recenter), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                BottomBar(session, { onAskExit(true) }, voiceEnabled && platform.voiceInput != null, Modifier.fillMaxWidth())
            }
        } }
        // Over the map, not instead of it: voice, recording and the camera keep running.
        if (inPictureInPicture) PipNavigation(session)
    }

    if (groupMenuOpen && (shareHub != null || friends != null)) {
        GroupMenuSheet(
            hub = shareHub,
            savedId = savedId,
            friends = friends?.friends,
            showingEveryone = everyone,
            onToggleEveryone = {
                if (everyone) {
                    everyone = false
                } else {
                    // Stays in navigation: only the camera stops following until "Recenter".
                    follow = false
                    overview = false
                    focus = null
                    everyone = true
                }
                groupMenuOpen = false
            },
            showSpeeds = showSpeeds,
            onShowSpeeds = { showSpeeds = it; onRiderSpeeds(it) },
            warnings = warningPrefs,
            onWarnings = { p ->
                warningPrefs = p
                // Off: the banners on screen go too.
                if (!p.shown) friends?.warnings?.clear()
                onGroupWarnings(p)
            },
            onShow = { f ->
                groupMenuOpen = false
                follow = false
                overview = false
                everyone = false
                // The friend and you in one view; the friend alone when your position is unknown.
                focus = listOfNotNull(f.point, update?.position)
            },
            onDismiss = { groupMenuOpen = false },
            detours = io.github.nanunic9379.rideplan.live.GroupDetourActions(
                enabled = showDetours,
                onEnabled = { showDetours = it; onGroupDetours(it) },
                active = session.detour,
                onGoTo = { f ->
                    groupMenuOpen = false
                    session.goToRider(f.id, f.nickname, f.point)
                },
                onFastest = {
                    groupMenuOpen = false
                    session.takeFastestWay()
                },
                onResume = {
                    groupMenuOpen = false
                    session.resumeGroupRoute()
                },
            ),
            follow = if (shareHub != null && shareText != null) io.github.nanunic9379.rideplan.live.FollowLinkActions(
                enabled = showFollow,
                onEnabled = { showFollow = it; onFollowLinks(it) },
                onShare = {
                    // The group route, not a detour: followers see where the group rides.
                    shareHub.followLink(savedId, ride.name, session.plannedRoute.line.points)?.let { link ->
                        groupMenuOpen = false
                        shareText(followText.replace(FOLLOW_LINK_SLOT, link))
                    }
                },
            ) else null,
            nearby = nearbyActions?.let { a ->
                io.github.nanunic9379.rideplan.live.NearbyMenuActions(
                    enabled = nearbyOn,
                    onEnabled = { on ->
                        if (!on) {
                            nearbyOn = false
                            onNearbyBluetooth(false)
                        } else scope.launch {
                            val granted = a.hasPermission() || a.requestPermission()
                            nearbyDenied = !granted
                            if (granted) {
                                nearbyOn = true
                                onNearbyBluetooth(true)
                            }
                        }
                    },
                    state = nearbyState,
                    denied = nearbyDenied,
                    openSettings = a.openSettings,
                )
            },
        )
    }

    // Ride Display sheets (#638, #639). They only change settings and the camera: the session, the
    // voice and the recording are never touched by choosing a profile or the classic view.
    if (rideOn && profileSheet) RideProfileSheet(
        profile = rideProfile,
        groupActive = groupActive,
        onProfile = { onRideDisplayProfile(it); profileSheet = false },
        onClassic = { profileSheet = false; onRideDisplay(false) },
        onDismiss = { profileSheet = false },
    )
    if (rideOn && menuSheet) RideMenuSheet(
        muted = session.muted,
        following = follow,
        voice = voiceEnabled && platform.voiceInput != null,
        listening = session.listening,
        groupMenu = shareHub != null || friends != null,
        onOverview = {
            menuSheet = false
            follow = false
            focus = null
            everyone = false
            overview = true
        },
        onRecenter = { menuSheet = false; overview = false; focus = null; everyone = false; follow = true },
        onMute = { menuSheet = false; session.toggleMute() },
        onVoice = { menuSheet = false; session.listen() },
        onGroupMenu = { menuSheet = false; groupMenuOpen = true },
        onClassic = { menuSheet = false; onRideDisplay(false) },
        onExit = { menuSheet = false; onAskExit(true) },
        onDismiss = { menuSheet = false },
    )
    if (rideOn && groupPanel && friends != null) RideGroupPanel(
        friends = friends.friends,
        showSpeeds = showSpeeds,
        onShow = { f ->
            groupPanel = false
            follow = false
            overview = false
            everyone = false
            focus = listOfNotNull(f.point, update?.position)
        },
        onGroupMenu = { groupPanel = false; groupMenuOpen = true },
        onDismiss = { groupPanel = false },
    )

    // One dialog only (#300): when the ride can still be marked as done, it is offered here
    // next to "End" instead of in a second dialog right after.
    if (exitAsked) EndNavigationDialog(
        onEnd = { onAskExit(false); onExit() },
        onKeep = { onAskExit(false) },
        onEndDone = if (shouldAskCompletionAfterEarlyExit(session.arrived, onMarkDone != null)) ({ surface ->
            onAskExit(false)
            onMarkDone?.invoke(null, null, surface, session.recorded())
            onExit()
        }) else null,
    )

    if (session.batteryPrompt) {
        AlertDialog(
            onDismissRequest = { session.continueAfterBatteryPrompt(openSettings = false) },
            title = { Text(stringResource(Res.string.nav_battery_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(Res.string.nav_battery_text))
                    TextButton(onClick = session::openBatteryHelp, Modifier.heightIn(min = ButtonHeight)) {
                        Text(stringResource(Res.string.nav_battery_help))
                    }
                }
            },
            confirmButton = {
                Button(onClick = { session.continueAfterBatteryPrompt(openSettings = true) }, Modifier.heightIn(min = ButtonHeight), shape = Radius.Control) {
                    FitLabel(stringResource(Res.string.nav_battery_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { session.continueAfterBatteryPrompt(openSettings = false) }, Modifier.heightIn(min = ButtonHeight)) {
                    Text(stringResource(Res.string.nav_not_now))
                }
            },
        )
    }

    if (session.arrived && continueWith != null) {
        AlertDialog(
            onDismissRequest = session::dismissArrival,
            title = { Text(stringResource(Res.string.take_me_arrived_title)) },
            text = { Text(stringResource(Res.string.take_me_arrived_text, continueWith.first)) },
            confirmButton = {
                Button(onClick = { session.dismissArrival(); continueWith.second() }, Modifier.heightIn(min = ButtonHeight), shape = Radius.Control) {
                    Text(stringResource(Res.string.take_me_arrived_start))
                }
            },
            dismissButton = {
                TextButton(onClick = { session.dismissArrival(); onExit() }, Modifier.heightIn(min = ButtonHeight)) {
                    Text(stringResource(Res.string.nav_exit))
                }
            },
        )
    } else if (session.arrived) {
        AlertDialog(
            onDismissRequest = session::dismissArrival,
            title = { Text(stringResource(Res.string.nav_arrived_title)) },
            text = if (onMarkDone != null) ({
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(Res.string.nav_arrived_text))
                    session.batteryUse?.let { BatteryUsedText(it) }
                    if (bikes.size > 1) {
                        Box {
                            OutlinedButton(onClick = { bikeMenuExpanded = true }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                                Text(bikes.firstOrNull { it.id == selectedBikeId }?.name ?: stringResource(Res.string.nav_arrival_bike))
                            }
                            DropdownMenu(expanded = bikeMenuExpanded, onDismissRequest = { bikeMenuExpanded = false }) {
                                bikes.forEach { bike ->
                                    DropdownMenuItem(
                                        text = { Text(bike.name) },
                                        onClick = { selectedBikeId = bike.id; bikeMenuExpanded = false },
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = arrivalNote,
                        onValueChange = { arrivalNote = it.take(MAX_OUTING_NOTE) },
                        label = { Text(stringResource(Res.string.nav_arrival_note)) },
                        placeholder = { Text(stringResource(Res.string.nav_arrival_note_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    RoadSurfacePicker(arrivalSurface, minCellHeight = Touch.Glove) { arrivalSurface = it }
                }
            }) else null,
            confirmButton = {
                if (onMarkDone != null) {
                    Button(onClick = {
                        onMarkDone(bikes.firstOrNull { it.id == selectedBikeId }, arrivalNote.trim().takeIf { it.isNotEmpty() }, arrivalSurface, session.recorded())
                        session.dismissArrival()
                        onExit()
                    }, Modifier.heightIn(min = ButtonHeight), shape = Radius.Control) {
                        Text(stringResource(Res.string.nav_mark_done))
                    }
                } else {
                    Button(onClick = { session.dismissArrival(); onExit() }, Modifier.heightIn(min = ButtonHeight), shape = Radius.Control) {
                        Text(stringResource(Res.string.nav_exit))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = session::dismissArrival, Modifier.heightIn(min = ButtonHeight)) {
                    Text(stringResource(Res.string.nav_not_now))
                }
            },
        )
    }

    session.alert?.let { a -> CrashAlert(a, emergency, session, platform) }
}

/** The map capped at [BatterySaver.MAP_FPS] while the battery saver is on (#172). */
private val SaverRender = RenderOptions(RenderOptions.Standard) { maximumFps = BatterySaver.MAP_FPS }

/** "Battery saver on" under the banner (#172), with a button that turns it off for this ride. */
@Composable
private fun BatterySaverChip(onTurnOff: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier,
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(stringResource(Res.string.nav_saver_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(Res.string.nav_saver_text), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onTurnOff, Modifier.heightIn(min = ButtonHeight)) {
                Text(stringResource(Res.string.nav_saver_turn_off))
            }
        }
    }
}

/** What the ride used of the battery (#172), in the arrival dialog. */
@Composable
private fun BatteryUsedText(use: BatteryUse) {
    val used = "${use.used}%"
    val time = durationText(use.minutes * 60.0)
    val rate = use.perHour
    Text(
        if (rate == null) stringResource(Res.string.nav_battery_used, used, time)
        else stringResource(Res.string.nav_battery_used_rate, used, time, "$rate%"),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The crash alarm (#229): over everything, one huge button to stop it. */
@Composable
private fun CrashAlert(a: EmergencyAlert, emergency: EmergencySettings, session: NavigationSession, platform: NavigationPlatform) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(AppIcons.Warning, contentDescription = null, Modifier.size(56.dp))
                Text(
                    stringResource(if (a.sent) Res.string.emergency_sent_title else Res.string.emergency_alert_title),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive },
                )
                val names = emergency.contacts.joinToString(", ") { it.name.ifBlank { it.phone } }
                if (!a.sent) {
                    Text("${a.secondsLeft}", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(Res.string.emergency_alert_countdown, a.secondsLeft, names), textAlign = TextAlign.Center)
                } else {
                    val o = a.outcome
                    if (o == null) CircularProgressIndicator()
                    else {
                        if (o.smsSent > 0) Text(stringResource(Res.string.emergency_sms_sent, o.smsSent, o.smsSent + o.smsFailed), textAlign = TextAlign.Center)
                        else if (o.smsFailed > 0) Text(stringResource(Res.string.emergency_sms_failed), textAlign = TextAlign.Center)
                        if (o.calling) Text(stringResource(Res.string.emergency_calling), textAlign = TextAlign.Center)
                    }
                }
                Button(
                    onClick = session::imOk,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    shape = Radius.Control,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Text(
                        stringResource(if (a.sent) Res.string.emergency_ok_after else Res.string.emergency_ok),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                if (!a.sent) OutlinedButton(onClick = session::alertNow, Modifier.fillMaxWidth().heightIn(min = ButtonHeight), shape = Radius.Control) {
                    Text(stringResource(Res.string.emergency_send_now))
                }
                OutlinedButton(onClick = { platform.dial("112") }, Modifier.fillMaxWidth().heightIn(min = ButtonHeight), shape = Radius.Control) {
                    Icon(AppIcons.Phone, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.emergency_call_112))
                }
            }
        }
    }
}

suspend fun emergencyTexts() = EmergencyTexts(
    title = getString(Res.string.emergency_alert_title),
    notice = getString(Res.string.emergency_notice),
    countdown = { getString(Res.string.emergency_say_countdown, it) },
    message = { place, note ->
        val base = if (place != null) getString(Res.string.emergency_sms, place) else getString(Res.string.emergency_sms_no_place)
        if (note.isBlank()) base else base + "\n" + getString(Res.string.emergency_sms_note, note)
    },
    allClear = getString(Res.string.emergency_all_clear),
    cancelled = getString(Res.string.emergency_say_cancelled),
)

/** Road, stops and your position. */
@Composable
private fun NavLayers(ride: Ride, line: RouteLine, pose: RiderPose, showDot: Boolean, guide: List<LatLon>) {
    // The whole road is drawn once in the "ridden" colour; only the part still ahead is redrawn on
    // top as the rider moves, in steps small enough to stay hidden under the position dot, and
    // built off the main thread so long rides do not drop frames.
    val all = remember(line) { GeoJsonData.JsonString(line.points.lineGeoJson()) }
    val step by remember(line) { derivedStateOf { (pose.alongM / PROGRESS_STEP_M).toLong() } }
    val ahead by produceState(all, line, step) {
        value = withContext(Dispatchers.Default) {
            GeoJsonData.JsonString(remainingRoute(line, step * PROGRESS_STEP_M).lineGeoJson())
        }
    }
    val ridden = rememberGeoJsonSource(all)
    val remaining = rememberGeoJsonSource(ahead)
    val stops = rememberGeoJsonSource(GeoJsonData.JsonString(pointsJson(ride.stops.drop(1).map { it.point })))
    LineLayer(id = "nav-ridden-casing", source = ridden, color = const(NavColors.RouteCasing), width = const(10.dp))
    LineLayer(id = "nav-ridden", source = ridden, color = const(NavColors.Ridden), width = const(6.dp))
    LineLayer(id = "nav-route", source = remaining, color = const(NavColors.Route), width = const(6.dp))
    // The road back to a GPX track (#108), under the stops and the rider.
    val back = rememberGeoJsonSource(GeoJsonData.JsonString(guide.lineGeoJson()))
    LineLayer(id = "nav-guide", source = back, color = const(NavColors.Guide), width = const(5.dp))
    CircleLayer(
        id = "nav-stops", source = stops, color = const(NavColors.Stop), radius = const(7.dp),
        strokeColor = const(NavColors.StopStroke), strokeWidth = const(3.dp),
    )
    RiderDot(pose, showDot)
}

/** The position dot: its own composable, so only it is redrawn on every frame. */
@Composable
private fun RiderDot(pose: RiderPose, visible: Boolean) {
    val position = rememberGeoJsonSource(
        GeoJsonData.JsonString(pointsJson(if (visible) listOfNotNull(pose.position) else emptyList())),
    )
    CircleLayer(
        id = "nav-me", source = position, color = const(NavColors.Me), radius = const(10.dp),
        strokeColor = const(NavColors.MeStroke), strokeWidth = const(3.dp),
    )
}

/**
 * The rider while the camera follows: an arrow pointing the way, drawn at the camera's focal
 * point (the middle of the map below [NavPadding]) so it never trails the map by a frame.
 * The camera is turned to the rider's heading, so the arrow always points up.
 */
@Composable
private fun RiderChevron(modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val top = NAV_TOP
        val y = top + (maxHeight - top) / 2
        Canvas(
            Modifier.size(RIDER_SIZE)
                .offset(x = maxWidth / 2 - RIDER_SIZE / 2, y = y - RIDER_SIZE / 2),
        ) {
            val w = size.width
            val h = size.height
            val arrow = Path().apply {
                moveTo(w / 2, h * 0.08f)
                lineTo(w * 0.88f, h * 0.9f)
                lineTo(w / 2, h * 0.68f)
                lineTo(w * 0.12f, h * 0.9f)
                close()
            }
            drawCircle(Color.White, radius = w / 2)
            drawCircle(NavColors.Me, radius = w / 2 - 3.dp.toPx())
            scale(0.62f) {
                drawPath(arrow, Color.White, style = Fill)
            }
        }
    }
}

private val RIDER_SIZE = 30.dp
/** Where the follow link goes in its share text (#453). */
private const val FOLLOW_LINK_SLOT = "@@link@@"
private const val PROGRESS_STEP_M = 8.0
private const val RECENTER_MS = 700.0

/** Quiet time after the last map gesture before the camera goes back to the rider (#423). */
private const val AUTO_RECENTER_MS = 8_000L
/** Margin around a friend framed from the list (#200), degrees: a few hundred metres. */
private const val FOCUS_PAD_DEG = 0.003
private const val NAV_PITCH = 45.0

/** Rider in the lower part of the screen: more road ahead is visible. */
private val NAV_TOP = 260.dp
private val NavPadding = DpPadding(top = NAV_TOP)
private val NavMapOverlay = compactMapOverlay(topClearance = NAV_TOP)

private fun RiderPose.camera(): CameraPosition? {
    val p = position ?: return null
    return CameraPosition(
        center = Position(latitude = p.lat, longitude = p.lon),
        zoom = zoom, bearing = bearing, pitch = NAV_PITCH, padding = NavPadding,
    )
}

/** Eased mix of two camera positions, [t] from 0 to 1. */
private fun blendCamera(from: CameraPosition, to: CameraPosition, t: Double): CameraPosition {
    val e = t * t * (3 - 2 * t)
    fun mix(a: Double, b: Double) = a + (b - a) * e
    return CameraPosition(
        center = Position(
            latitude = mix(from.center.latitude, to.center.latitude),
            longitude = mix(from.center.longitude, to.center.longitude),
        ),
        zoom = mix(from.zoom, to.zoom),
        bearing = (from.bearing + RiderMotion.angleDelta(from.bearing, to.bearing) * e + 360) % 360,
        pitch = mix(from.pitch, to.pitch),
        padding = to.padding,
    )
}

/** The part of the route still ahead of [distanceM] metres. */
internal fun remainingRoute(line: RouteLine, distanceM: Double): List<LatLon> = splitRouteAt(line, distanceM).second

/** Split the route at the rider's progress so the completed and remaining parts read differently. */
internal fun splitRouteAt(line: RouteLine, distanceM: Double): Pair<List<LatLon>, List<LatLon>> {
    val points = line.points
    if (points.size < 2) return emptyList<LatLon>() to points
    val at = distanceM.coerceIn(0.0, line.length)
    if (at <= 0.0) return emptyList<LatLon>() to points
    if (at >= line.length) return points to emptyList()

    val next = line.along.indexOfFirst { it >= at }.coerceIn(1, points.lastIndex)
    val split = line.pointAt(at)!!
    return (points.take(next) + split) to (listOf(split) + points.drop(next))
}

private fun List<LatLon>.lineGeoJson(): String = if (size >= 2) lineJson(this) else EMPTY_FEATURES

/**
 * Off a GPX track (#108): turn by turn along the road back to it when the phone has road data there,
 * otherwise an arrow and the distance to the nearest point ahead on the track.
 */
@Composable
private fun OffTrack(session: NavigationSession, u: NavUpdate, onToggle: () -> Unit, expanded: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val g = session.guideUpdate
    val next = g?.next
    val toNext = g?.distanceToNextM
    if (g != null && g.onRoute && next != null && toNext != null) {
        val last = next.maneuver.isArrival
        TurnBanner(
            sign = if (last) TurnSign.STRAIGHT else next.maneuver.sign,
            distance = distanceText(toNext),
            text = if (last) stringResource(Res.string.nav_rejoin_track) else next.maneuver.instruction,
            street = if (last) null else next.maneuver.streets.firstOrNull(),
            then = g.then,
            expanded = expanded,
            onToggle = onToggle,
        )
        return
    }
    val rejoin = u.rejoin
    val text = stringResource(Res.string.nav_off_track, distanceText(rejoin?.distanceM ?: u.offsetM))
    Surface(color = scheme.errorContainer, contentColor = scheme.onErrorContainer, shape = MaterialTheme.shapes.large, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (rejoin != null) {
                // The camera is turned to the heading, so the arrow is relative to where the bike points.
                Text("2191", Modifier.rotate(TrackGuide.relativeBearing(rejoin, u.bearing).toFloat()), style = MaterialTheme.typography.displaySmall)
            }
            Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

/**
 * Next maneuver, or what the navigation is doing (waiting for GPS, recalculating, off track).
 * [calm] (Ride Display, #616 #638): the banner keeps one size and one place (it neither grows nor
 * shrinks on a tap), and the next stop leaves for a chip of its own.
 */
@Composable
private fun Banner(session: NavigationSession, onExit: () -> Unit, expandedIn: Boolean, onToggleIn: () -> Unit, calm: Boolean = false) {
    val expanded = expandedIn && !calm
    val onToggle = if (calm) ({}) else onToggleIn
    val u = session.update
    val route = session.navigator.route
    val scheme = MaterialTheme.colorScheme
    when {
        session.permission == false -> Message(stringResource(Res.string.nav_permission_text), scheme.errorContainer, scheme.onErrorContainer) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = session::start, Modifier.heightIn(min = ButtonHeight), shape = Radius.Control) { Text(stringResource(Res.string.nav_permission_allow)) }
                OutlinedButton(onClick = onExit, Modifier.heightIn(min = ButtonHeight), shape = Radius.Control) { Text(stringResource(Res.string.nav_exit)) }
            }
        }
        session.paused -> Message(stringResource(Res.string.nav_paused_text), scheme.surface, scheme.onSurface) {
            Button(onClick = session::start, Modifier.heightIn(min = ButtonHeight), shape = Radius.Control) { Text(stringResource(Res.string.nav_resume)) }
        }
        u == null -> Message(stringResource(Res.string.nav_waiting_gps), scheme.surface, scheme.onSurface)
        session.rerouting -> Message(stringResource(Res.string.nav_rerouting), scheme.tertiaryContainer, scheme.onTertiaryContainer)
        u.offRoute && session.rerouteFailed -> Message(stringResource(Res.string.nav_reroute_failed), scheme.errorContainer, scheme.onErrorContainer)
        u.offRoute && !route.canReroute -> OffTrack(session, u, onToggle, expanded)
        u.finished -> TurnBanner(TurnSign.ARRIVE, distanceText(u.remainingM), stringResource(Res.string.nav_arrived_title), null, expanded, onToggle, alwaysThen = calm)
        u.next != null && u.distanceToNextM != null -> TurnBanner(
            sign = u.next.maneuver.sign,
            distance = distanceText(u.distanceToNextM),
            text = u.next.maneuver.instruction,
            street = u.next.maneuver.streets.firstOrNull(),
            then = u.then,
            expanded = expanded,
            onToggle = onToggle,
            alwaysThen = calm,
        )
        else -> TurnBanner(TurnSign.STRAIGHT, distanceText(u.remainingM), stringResource(Res.string.nav_follow_track), null, expanded, onToggle, alwaysThen = calm)
    }
    val arrival = u?.lastArrival
    if (u != null && arrival != null && !arrival.finish && u.alongM - arrival.along < 300) {
        Surface(color = scheme.secondaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(top = 6.dp)) {
            Text(
                stringResource(Res.string.nav_stop_reached, arrival.stop.name ?: "·"),
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
    val nextStop = session.navigator.nextStop
    if (!calm && u != null && nextStop != null) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        ) {
            Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(nextStop.stop.name ?: stringResource(Res.string.nav_stop_number, nextStop.index + 1), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(distanceText((nextStop.along - u.alongM).coerceAtLeast(0.0)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Big enough to hit with gloves on.
                FilledTonalButton(
                    onClick = session::skipNextStop,
                    enabled = !session.rerouting,
                    modifier = Modifier.padding(vertical = 6.dp).heightIn(min = ButtonHeight),
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.nav_skip_stop)) }
            }
        }
    }
}

/** Public only so the screenshot tests in :androidApp can render it. */
@Composable
fun TurnBanner(
    sign: TurnSign,
    distance: String,
    text: String,
    then: PlacedManeuver?,
    expanded: Boolean,
    onToggle: () -> Unit,
    /** Road to take: collapsed, the arrow already says which way, so only the name is shown. */
    street: String? = null,
    /** Ride Display (#616): fixed size and place, and the "then" strip is always there when there is one. */
    alwaysThen: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    // Dark on light, light on dark: the most contrast in direct sunlight. Orange stays the route's.
    Surface(color = scheme.inverseSurface, contentColor = scheme.inverseOnSurface, shape = MaterialTheme.shapes.large, shadowElevation = 4.dp, modifier = if (alwaysThen) Modifier else Modifier.clickable(onClick = onToggle)) {
        Column {
            Row(Modifier.padding(if (expanded) 12.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TurnArrow(sign, scheme.inverseOnSurface, Modifier.size(if (expanded) 64.dp else 40.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    // The distance to the turn rolls down as it changes; the speed below does not,
                    // as a number that moves every second would be harder to read at a glance.
                    Figure(distance, TextStyle(fontSize = if (expanded) 36.sp else 26.sp, fontWeight = FontWeight.Medium, lineHeight = if (expanded) 40.sp else 30.sp).merge(TabularFigures))
                    Text(
                        if (expanded || street.isNullOrBlank()) text else street,
                        style = if (expanded) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                        maxLines = if (expanded) 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                        // TalkBack reads the next maneuver when it changes; the distance is left out as it changes every second (#117).
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            if ((expanded || alwaysThen) && then != null) {
                Surface(color = scheme.inverseOnSurface.copy(alpha = 0.12f), contentColor = scheme.inverseOnSurface) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(Res.string.nav_then), style = MaterialTheme.typography.titleSmall)
                        TurnArrow(then.maneuver.sign, scheme.inverseOnSurface, Modifier.padding(start = 8.dp).size(28.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, color: Color, content: Color, actions: (@Composable () -> Unit)? = null) {
    Surface(color = color, contentColor = content, shape = MaterialTheme.shapes.large, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            actions?.invoke()
        }
    }
}

/** Speed, what is left to the finish, mute and exit. */
@Composable
private fun BottomBar(session: NavigationSession, onExit: () -> Unit, voice: Boolean, modifier: Modifier) {
    val u = session.update
    Surface(modifier, shape = MaterialTheme.shapes.large, shadowElevation = 4.dp) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (u != null) {
                val units = LocalUnits.current
                val shown = speedShown(u.speedMps, u.speedLimitKmh, units)
                val nowMin = localMinutesOfDay()
                val h24 = is24HourClock()
                val nextMark = session.navigator.nextStop
                val nextSeconds = nextMark?.let { session.navigator.secondsBetween(u.alongM, it.along) }
                if (nextMark != null) {
                    val eta = nextSeconds?.let { NavEta.clockAfter(nowMin, it) }
                    val planned = nextMark.stop.plan?.time
                    val status = if (eta != null) NavEta.status(eta, planned) else NavEta.Status.NONE
                    val statusColor = when (status) {
                        NavEta.Status.LATE -> MaterialTheme.colorScheme.error
                        NavEta.Status.EARLY -> NavColors.Early
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    val name = nextMark.stop.name ?: stringResource(Res.string.nav_stop_number, nextMark.index + 1)
                    val distance = distanceText((nextMark.along - u.alongM).coerceAtLeast(0.0))
                    val clock = eta?.let { StopPlan.timeText(it, h24) }
                    val plan = planned?.let { stringResource(Res.string.nav_eta_plan, StopPlan.timeText(it, h24)) }
                    val delta = if (eta != null) NavEta.deltaText(eta, planned) else null
                    val planPart = plan?.let { p -> "($p" + (delta?.let { " · $it min" } ?: "") + ")" }
                    Text(
                        listOfNotNull(name, distance, clock, planPart).joinToString(" · "),
                        style = MaterialTheme.typography.titleMedium.merge(TabularFigures),
                        color = statusColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val unit = stringResource(if (units == Units.MILES) Res.string.nav_speed_mph else Res.string.nav_speed_kmh)
                val speedColor by animateColorAsState(
                    if (shown.over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    Motion.feedback(),
                    label = "speed",
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Figure(
                            shown.speed?.toString() ?: "–",
                            style = TabularFigures.merge(TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Medium, lineHeight = 36.sp)),
                            color = speedColor,
                        )
                        Text(unit, style = MaterialTheme.typography.labelMedium)
                    }
                    shown.limit?.let { limit ->
                        Spacer(Modifier.width(12.dp))
                        LimitSign(limit, shown.over, unit)
                    }
                    Spacer(Modifier.width(20.dp))
                    Column(Modifier.weight(1f)) {
                        val parts = listOfNotNull(distanceText(u.remainingM), u.remainingSeconds?.let { durationText(it) })
                        Text(parts.joinToString(" · "), style = MaterialTheme.typography.titleLarge.merge(TabularFigures))
                        val finishClock = u.remainingSeconds?.let {
                            StopPlan.timeText(NavEta.finishClock(nowMin, it, NavEta.pauseMinutes(session.navigator.upcomingStops)), h24)
                        }
                        Text(
                            if (finishClock != null) stringResource(Res.string.nav_to_finish_at, finishClock) else stringResource(Res.string.nav_to_finish),
                            style = MaterialTheme.typography.labelLarge.merge(TabularFigures),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = session::toggleMute, Modifier.weight(1f).heightIn(min = ButtonHeight), shape = Radius.Control) {
                    Text(stringResource(if (session.muted) Res.string.nav_unmute else Res.string.nav_mute), style = MaterialTheme.typography.titleMedium)
                }
                if (voice) {
                    val label = stringResource(if (session.listening) Res.string.voice_listening else Res.string.voice_button)
                    FilledTonalIconButton(
                        onClick = session::listen,
                        modifier = Modifier.size(ButtonHeight).semantics { contentDescription = label },
                        shape = Radius.Control,
                    ) { Icon(AppIcons.Mic, null, tint = if (session.listening) MaterialTheme.colorScheme.error else LocalContentColor.current) }
                }
                Button(
                    onClick = onExit,
                    modifier = Modifier.weight(1f).heightIn(min = ButtonHeight),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    shape = Radius.Control,
                ) {
                    Text(stringResource(Res.string.nav_exit), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** Round speed limit sign (#31); filled red when riding faster than the limit. No sound. */
@Composable
internal fun LimitSign(limit: Int, over: Boolean, unit: String) {
    val description = stringResource(Res.string.nav_speed_limit, "$limit $unit") +
        if (over) ", " + stringResource(Res.string.nav_speed_over) else ""
    // A road sign has a fixed shape: with large text (#118) the whole sign grows with the text,
    // as far as the navigation overlay lets it (TextScale.NAVIGATION_MAX), so the digits stay inside.
    val grow = LocalDensity.current.fontScale.coerceIn(1f, TextScale.NAVIGATION_MAX)
    Box(
        Modifier.size(54.dp * grow)
            .background(if (over) NavColors.LimitRing else NavColors.LimitFace, CircleShape)
            .border(6.dp, NavColors.LimitRing, CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$limit",
            color = if (over) NavColors.LimitOverText else NavColors.LimitText,
            fontSize = if (limit >= 100) 18.sp else 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** Current speed and limit as shown, in the unit of the settings (#31). */
internal data class SpeedShown(val speed: Int?, val limit: Int?, val over: Boolean)

/**
 * [speedMps] from the GPS, [limitKmh] of the road (null = unknown: no sign). Over the limit when
 * the speed on screen is higher than the number on the sign, so what is seen always agrees.
 */
internal fun speedShown(speedMps: Double?, limitKmh: Int?, units: Units): SpeedShown {
    val speed = speedMps?.takeIf { it >= 0 }?.let { Measures.speed(it * 3.6, units) }
    // Signs in mph are multiples of 5: a 70 km/h road reads 45, not 43 (#300).
    val limit = limitKmh?.takeIf { it > 0 }?.let { Measures.speed(it.toDouble(), units) }
        ?.let { if (units == Units.MILES) maxOf(5, (it + 2) / 5 * 5) else it }
    return SpeedShown(speed, limit, over = speed != null && limit != null && speed > limit)
}

/** Distance on screen, [m] metres, in the unit of the settings (#15): see [Measures.shortDistance]. */
@Composable
internal fun distanceText(m: Double): String = Measures.shortDistance(m, LocalUnits.current, decimalComma())

/** Distance for the voice, [m] metres, rounded the way it is said: see [Measures.spoken]. */
internal fun spokenText(m: Double, units: Units): String = Measures.spoken(m, units, decimalComma())

/** Words of the background notification (#65), in the app language. */
internal suspend fun noticeTexts() = NoticeTexts(
    waiting = getString(Res.string.nav_waiting_gps),
    rerouting = getString(Res.string.nav_rerouting),
    followTrack = getString(Res.string.nav_follow_track),
    arrived = getString(Res.string.nav_arrived_title),
    toFinish = getString(Res.string.nav_to_finish),
    stop = getString(Res.string.nav_notice_stop),
    channel = getString(Res.string.nav_notice_channel),
    stopSharing = getString(Res.string.live_share_stop),
)

/** The low-range warning (#109) as the voice says it. */
internal suspend fun lowRangeSay(w: LowRangeWarning, units: Units): String {
    val toStation = spokenText(w.toStationKm * 1000, units)
    return if (w.toFinish) getString(Res.string.nav_low_range_say_finish, toStation)
    else getString(Res.string.nav_low_range_say, spokenText(w.gapKm * 1000, units), toStation)
}

/** What the voice says for [a], in the app language and [units]. */
internal suspend fun speech(a: Announcement, units: Units = Units.KM): String? = when (a) {
    is Announcement.Start -> a.maneuver?.let { it.verbalPre ?: it.instruction }
        ?: getString(Res.string.nav_say_follow_track, spokenText(a.remainingM, units))
    is Announcement.Turn -> {
        val m = a.maneuver
        if (a.stage == Stage.NOW) m.verbalPre ?: m.instruction
        else getString(Res.string.nav_say_in, spokenText(a.distanceM.toDouble(), units), m.verbalAlert ?: m.verbalPre ?: m.instruction)
    }
    // Valhalla says "Continue for 12 kilometers": in miles the app says it itself (#15).
    is Announcement.Continue -> a.distanceM?.takeIf { units == Units.MILES }
        ?.let { getString(Res.string.nav_say_continue, spokenText(it, units)) } ?: a.text
    is Announcement.Arrived -> when {
        a.stop.finish -> getString(Res.string.nav_say_finish)
        a.stop.stop.name != null -> getString(Res.string.nav_say_stop, a.stop.stop.name)
        else -> getString(Res.string.nav_say_stop_unnamed)
    }
    is Announcement.OffRoute -> getString(if (a.canReroute) Res.string.nav_say_off_route else Res.string.nav_say_off_track)
    Announcement.BackOnRoute -> getString(Res.string.nav_say_back)
}?.takeIf { it.isNotBlank() }
