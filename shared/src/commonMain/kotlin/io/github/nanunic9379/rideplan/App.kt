package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.personal.keepUnsavedNavigation
import io.github.nanunic9379.rideplan.personal.shareKey
import io.github.nanunic9379.rideplan.personal.storedShareKey
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.SideEffect
import io.github.nanunic9379.rideplan.ui.AppScreen
import io.github.nanunic9379.rideplan.ui.Motion
import io.github.nanunic9379.rideplan.ui.reducedMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import org.maplibre.compose.util.DpPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.BackupActions
import io.github.nanunic9379.rideplan.profile.HomeButton
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.QuickTrip
import io.github.nanunic9379.rideplan.profile.PhotoSpot
import io.github.nanunic9379.rideplan.profile.SavedRow
import io.github.nanunic9379.rideplan.profile.ThemeMode
import io.github.nanunic9379.rideplan.profile.WelcomeScreen
import io.github.nanunic9379.rideplan.personal.withTankLitres
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.profile.nextStopWait
import io.github.nanunic9379.rideplan.resources.pin_fuel
import io.github.nanunic9379.rideplan.resources.pin_charging
import io.github.nanunic9379.rideplan.resources.pin_viewpoint
import io.github.nanunic9379.rideplan.resources.pin_saved_place
import io.github.nanunic9379.rideplan.resources.pin_distance_away
import io.github.nanunic9379.rideplan.resources.pin_take_me_there
import io.github.nanunic9379.rideplan.resources.speed_camera_marker_title
import io.github.nanunic9379.rideplan.personal.decimalComma
import io.github.nanunic9379.rideplan.profile.unitsFor
import io.github.nanunic9379.rideplan.profile.endOdometerLive
import io.github.nanunic9379.rideplan.profile.markRefuelled
import io.github.nanunic9379.rideplan.profile.markRefuelledOnTheWay
import io.github.nanunic9379.rideplan.profile.moveRefuelOnTheWay
import io.github.nanunic9379.rideplan.personal.MainNavBar
import io.github.nanunic9379.rideplan.personal.PersonalArea
import io.github.nanunic9379.rideplan.personal.recogniseOutings
import io.github.nanunic9379.rideplan.personal.PlatformActions
import io.github.nanunic9379.rideplan.personal.TourCatalog
import io.github.nanunic9379.rideplan.personal.TourFeatures
import io.github.nanunic9379.rideplan.personal.LocalTourTargets
import io.github.nanunic9379.rideplan.personal.TourOverlay
import io.github.nanunic9379.rideplan.personal.TourTarget
import io.github.nanunic9379.rideplan.personal.TourTargets
import io.github.nanunic9379.rideplan.personal.tourTarget
import io.github.nanunic9379.rideplan.personal.TourOfferDialog
import io.github.nanunic9379.rideplan.personal.WhatsNewDialog
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.ImportFab
import io.github.nanunic9379.rideplan.ride.ImportStatus
import io.github.nanunic9379.rideplan.personal.editSettings
import io.github.nanunic9379.rideplan.ride.JoinGroupDialog
import io.github.nanunic9379.rideplan.ride.RideLayers
import io.github.nanunic9379.rideplan.ride.RoadConditionDetailSheet
import io.github.nanunic9379.rideplan.ride.RoadConditionLayers
import io.github.nanunic9379.rideplan.ride.RoadConditionPinSize
import io.github.nanunic9379.rideplan.ride.conditionKey
import io.github.nanunic9379.rideplan.route.RoadConditionItem
import io.github.nanunic9379.rideplan.ride.RoadConditionsInput
import io.github.nanunic9379.rideplan.ride.rememberRoadConditionItems
import io.github.nanunic9379.rideplan.ride.RoadNotesLayers
import io.github.nanunic9379.rideplan.ride.LezSheet
import io.github.nanunic9379.rideplan.ride.LezZonesLayer
import io.github.nanunic9379.rideplan.ride.ZtlPlanning
import io.github.nanunic9379.rideplan.ride.ZtlSheet
import io.github.nanunic9379.rideplan.ride.ZtlZonesLayer
import io.github.nanunic9379.rideplan.ride.rememberRoadZones
import io.github.nanunic9379.rideplan.profile.ztlVehicle
import io.github.nanunic9379.rideplan.route.Lez
import io.github.nanunic9379.rideplan.route.Ztl
import io.github.nanunic9379.rideplan.route.ZtlMap
import io.github.nanunic9379.rideplan.ride.rememberNotesOnRide
import io.github.nanunic9379.rideplan.ride.SpeedCameraInfoDialog
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.QuickPlacesRow
import io.github.nanunic9379.rideplan.ride.QuickTripHost
import io.github.nanunic9379.rideplan.ride.goTo
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.RideSheet
import io.github.nanunic9379.rideplan.ride.StopHandles
import io.github.nanunic9379.rideplan.personal.updateNotice
import io.github.nanunic9379.rideplan.ride.StopToolbar
import io.github.nanunic9379.rideplan.ride.StopUndoStack
import io.github.nanunic9379.rideplan.ride.Stages
import io.github.nanunic9379.rideplan.ride.RidePlanInput
import io.github.nanunic9379.rideplan.ride.SplitPrefs
import io.github.nanunic9379.rideplan.route.RidePlan
import io.github.nanunic9379.rideplan.route.RidePlanAdvisor
import io.github.nanunic9379.rideplan.ride.withStopsRestored
import io.github.nanunic9379.rideplan.resources.snack_undo
import io.github.nanunic9379.rideplan.resources.ride_plan_added
import io.github.nanunic9379.rideplan.resources.ride_plan_end_moved
import io.github.nanunic9379.rideplan.resources.ride_plan_day_end_name
import io.github.nanunic9379.rideplan.resources.map_add_stop_centre
import io.github.nanunic9379.rideplan.resources.stop_removed
import io.github.nanunic9379.rideplan.ride.rememberStopInteractions
import io.github.nanunic9379.rideplan.ride.stopsEditable
import io.github.nanunic9379.rideplan.ride.withStopAdded
import io.github.nanunic9379.rideplan.ride.withStopHere
import io.github.nanunic9379.rideplan.ride.withStopMoved
import io.github.nanunic9379.rideplan.ride.withStopRemoved
import io.github.nanunic9379.rideplan.ride.withStopReordered
import io.github.nanunic9379.rideplan.ride.fitRide
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.route.OffroadLayers
import io.github.nanunic9379.rideplan.route.offroadColors
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.FuelMap
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.withRefuelStop
import io.github.nanunic9379.rideplan.route.SpeedCamera
import io.github.nanunic9379.rideplan.nav.NavWarningHints
import io.github.nanunic9379.rideplan.nav.NavigationPlatform
import io.github.nanunic9379.rideplan.nav.NavigationScreen
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onSizeChanged
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.keep_sharing_snackbar
import io.github.nanunic9379.rideplan.resources.room_share_ended
import io.github.nanunic9379.rideplan.resources.room_share_stop
import io.github.nanunic9379.rideplan.resources.plan_title
import io.github.nanunic9379.rideplan.resources.ride_default_name
import io.github.nanunic9379.rideplan.resources.plan_locating
import io.github.nanunic9379.rideplan.nav.LocationGate
import io.github.nanunic9379.rideplan.nav.LocationGateDialog
import io.github.nanunic9379.rideplan.resources.explore_locate
import io.github.nanunic9379.rideplan.resources.explore_locate_failed
import io.github.nanunic9379.rideplan.resources.photo_spots_tap_map
import io.github.nanunic9379.rideplan.resources.stop_edit_done
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.time.Clock
import io.github.nanunic9379.rideplan.personal.NewPhotoSpotSheet
import io.github.nanunic9379.rideplan.personal.PhotoSpotSheet
import io.github.nanunic9379.rideplan.profile.PhotoSpotKind
import io.github.nanunic9379.rideplan.profile.SpotWindow
import io.github.nanunic9379.rideplan.profile.savePhotoSpotAndShow
import io.github.nanunic9379.rideplan.profile.visiblePhotoSpots
import io.github.nanunic9379.rideplan.profile.PhotoLayerHint
import io.github.nanunic9379.rideplan.resources.photo_layer_empty_photo
import io.github.nanunic9379.rideplan.resources.photo_layer_empty_photographer
import io.github.nanunic9379.rideplan.resources.photo_layer_manage
import io.github.nanunic9379.rideplan.resources.photo_layer_off_photo
import io.github.nanunic9379.rideplan.resources.photo_layer_off_photographer
import io.github.nanunic9379.rideplan.ride.pointsJson
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds
import org.maplibre.compose.map.MapState
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import io.github.nanunic9379.rideplan.ride.PlanDraft
import io.github.nanunic9379.rideplan.ride.PlanLeaveDialog
import io.github.nanunic9379.rideplan.ride.PlanSheet
import io.github.nanunic9379.rideplan.ride.LoopLayers
import io.github.nanunic9379.rideplan.ride.LoopSetup
import io.github.nanunic9379.rideplan.ride.LoopSheet
import io.github.nanunic9379.rideplan.ride.fitLoops
import io.github.nanunic9379.rideplan.ride.PlanTopBar
import io.github.nanunic9379.rideplan.ride.canRemoveStop
import io.github.nanunic9379.rideplan.ride.currentPosition
import io.github.nanunic9379.rideplan.ride.freshPositionIfAllowed
import org.maplibre.compose.camera.CameraMoveReason
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.profile.countsOdometer
import io.github.nanunic9379.rideplan.resources.auto_ride_name
import io.github.nanunic9379.rideplan.resources.err_destination_busy
import io.github.nanunic9379.rideplan.resources.nav_ride_held
import io.github.nanunic9379.rideplan.resources.crash_report_title
import io.github.nanunic9379.rideplan.resources.crash_report_text
import io.github.nanunic9379.rideplan.resources.crash_report_share
import io.github.nanunic9379.rideplan.resources.crash_report_dismiss
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.camera.CameraAnimation
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.map.MaplibreMap
import io.github.nanunic9379.rideplan.profile.MapColors
import io.github.nanunic9379.rideplan.ui.MapDaylight
import io.github.nanunic9379.rideplan.ui.rememberDarkMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.include
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

/**
 * The app (#41): it opens on the home screen with your rides; the map comes
 * when you open a ride or choose "Explore". A ride opened from a link goes straight to the map.
 *
 * [rides]: ride imported from a file or link (#27, #5), handled by the platform.
 * [store]: profile and rides saved on the phone; null = map only, as before.
 * [importActions]: how to import on this platform; null = buttons hidden.
 * [routeActions]: data download and route calculation (#3); null = not available.
 * [overlay]: platform-specific elements on top of everything (e.g. the update banner, #30).
 */
@Composable
fun App(
    rides: RideScreenState = remember { RideScreenState() },
    store: ProfileStore? = null,
    importActions: ImportActions? = null,
    routeActions: RouteActions? = null,
    backupActions: BackupActions? = null,
    mapViews: MapViewMemory? = null,
    /** Turn-by-turn navigation on this platform (#5); null = no "Navigate" button. */
    navigation: NavigationPlatform? = null,
    platform: PlatformActions? = null,
    /** Friends riding with you (#200): their positions on the navigation and ride maps; null = none. */
    friendsFeed: io.github.nanunic9379.rideplan.live.FriendsFeed? = null,
    /** Sharing the position with the ride group while navigating (#199); null = not on this platform. */
    liveShare: io.github.nanunic9379.rideplan.live.LiveShareHub? = null,
    /** The app is in the small floating window (#439): navigation shows only the next turn. */
    inPictureInPicture: Boolean = false,
    /** Road-condition reports (#732, epic #623); null = not available on this platform. */
    roadConditions: io.github.nanunic9379.rideplan.route.RoadConditionReporter? = null,
    /**
     * The opening animation plays over the app, which loads underneath meanwhile; the platform
     * decides when (a cold start from the launcher icon, see [io.github.nanunic9379.rideplan.ui.OpeningIntroGate]).
     */
    openingIntro: Boolean = false,
    onOpeningIntroDone: () -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    // Sharing never outlives the navigation (#199), unless it goes on as a timed room sharing (#972).
    if (liveShare != null) {
        val keep = store?.data?.settings?.keepSharingAfterNavigation != false
        val duration = store?.data?.settings?.roomShareDuration ?: io.github.nanunic9379.rideplan.live.RoomShareDuration.ONE_HOUR
        // The ride being navigated names the sharing when its group has no name of its own.
        val navigatedId = rides.savedId
        val navigatedTitle = store?.data?.rides?.firstOrNull { it.id == navigatedId }?.let { io.github.nanunic9379.rideplan.profile.title(it) }
        SideEffect {
            liveShare.keepAfterNavigation = duration.takeIf { keep }
            liveShare.roomNameOf = { id ->
                // The id of a saved ride, or of the group itself on the way to a rider ("Go there").
                platform?.nostr?.groups?.resolve(id)?.name?.takeIf { it.isNotBlank() }
                    ?: navigatedTitle.takeIf { id == navigatedId }
            }
        }
    }
    LaunchedEffect(liveShare, rides.navigating) {
        if (!rides.navigating && liveShare != null) {
            liveShare.stopSharing(io.github.nanunic9379.rideplan.live.ShareStop.NAVIGATION_ENDED, remember = false)
            liveShare.lastStop = null
        }
        // Only now: the end of the navigation before would turn it into a timed sharing again.
        if (rides.navigating) {
            rides.sharingFor?.takeIf { it == rides.savedId }?.let { liveShare?.resumeNavigationSharing(it) }
            rides.sharingFor = null
        }
    }
    val settings = store?.data?.settings
    // The road-condition reports live in their own file but travel with the backup and go with a wipe (#732).
    SideEffect { store?.roadConditions = roadConditions?.backup }
    // Fuel prices and toll rates (#436): the downloaded file, at most once a day, or the built-in values.
    val priceUpdates = platform?.prices
    val autoPrices = settings?.autoPrices != false
    LaunchedEffect(priceUpdates, autoPrices, rides.ride != null) { if (autoPrices) priceUpdates?.refresh() }
    val downloadedPrices = priceUpdates?.downloaded
    val prices = remember(autoPrices, downloadedPrices) {
        io.github.nanunic9379.rideplan.route.PriceBooks.effective(autoPrices, downloadedPrices)
    }
    val dark = when (settings?.theme) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        else -> isSystemInDarkTheme()
    }
    // Reduce motion (#463): the switch in Settings or animations removed on the phone.
    val reduceMotion = settings?.reduceMotion == true || reducedMotion()
    SideEffect { Motion.reduced = reduceMotion }
    // The profile colour (#539) is the accent of the app; the first one is RidePlan orange, unchanged.
    val accent = store?.data?.profile?.color?.takeIf { it > 0 }
        ?.let { io.github.nanunic9379.rideplan.personal.AvatarColors.getOrNull(it) }
    RidePlanTheme(dark = dark, accent = accent) {
      val region = platform?.region ?: androidx.compose.ui.text.intl.Locale.current.region
      val units = (settings ?: io.github.nanunic9379.rideplan.profile.AppSettings()).unitsFor(region)
      CompositionLocalProvider(
        LocalUnits provides units,
        io.github.nanunic9379.rideplan.personal.LocalFuelUnits provides io.github.nanunic9379.rideplan.profile.Regions.fuel(units, region),
      ) {
        val snackbar = remember { SnackbarHostState() }
        val ride = rides.ride
        // Sharing in a room outside a ride (#617) lives only while its switch is on, and the rider is told when it ends.
        if (liveShare != null) {
            val roomShareOn = settings?.roomShare == true
            val groupsOn = settings?.groupsOn == true
            val groupsStore = platform?.nostr?.groups
            LaunchedEffect(liveShare, roomShareOn, groupsOn) {
                // A group's own page needs Groups (#835); the card of a ride needs "Share my position in groups" or Groups.
                val shared = liveShare.status?.takeIf { it.room }?.groupId
                val onRide = shared != null && groupsStore?.ridesOf(shared).orEmpty().isNotEmpty()
                if (!groupsOn && (!roomShareOn || !onRide)) liveShare.stopRoomSharing(io.github.nanunic9379.rideplan.live.ShareStop.DISABLED)
            }
            val roomEnded = stringResource(Res.string.room_share_ended)
            // Sharing went on after navigation (#972): say until when, with a way to stop.
            val continued = liveShare.continued
            val continuedText = continued?.let {
                stringResource(Res.string.keep_sharing_snackbar, it.roomName.orEmpty(), it.endsAtWallMs?.let { wall -> io.github.nanunic9379.rideplan.live.clockText(wall) }.orEmpty())
            }
            val stopLabel = stringResource(Res.string.room_share_stop)
            LaunchedEffect(continued) {
                if (continued != null && continuedText != null) {
                    val result = snackbar.showSnackbar(continuedText, actionLabel = stopLabel, duration = androidx.compose.material3.SnackbarDuration.Long)
                    liveShare.continued = null
                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) liveShare.stopRoomSharing(io.github.nanunic9379.rideplan.live.ShareStop.BY_RIDER)
                }
            }
            val stop = liveShare.lastStop
            LaunchedEffect(stop) {
                if (stop != null && liveShare.lastStopWasRoom) {
                    liveShare.lastStop = null
                    liveShare.lastStopWasRoom = false
                    snackbar.showSnackbar(roomEnded)
                }
            }
        }
        // Every opened ride ends up in "Your rides" and stays up to date (route, preferences, name).
        // A ride received by link waits in "Received" until you keep or discard it (#48, #21).
        // A ride being planned (#33) is saved only on "Done", when the plan ends.
        val notices = rememberCoroutineScope()
        // "Ask me after each ride" (group link renewal): only for a group the rider organises, with both switches on.
        if (store != null) {
            var rodeSaved by remember { mutableStateOf<String?>(null) }
            var askRenew by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(rides.navigating) {
                if (rides.navigating) rodeSaved = rides.savedId
                else rodeSaved?.let { id ->
                    rodeSaved = null
                    val s = store.data.settings
                    if (s.groupLinkRenewal && s.groupLinkAskAfterRide && platform?.nostr?.groups?.groupFor(id)?.organizer == true) askRenew = id
                }
            }
            io.github.nanunic9379.rideplan.ride.GroupLinkRenewalHost(
                store, rides, importActions, platform, askRenew?.let { id -> store.data.rides.firstOrNull { it.id == id } }, onClose = { askRenew = null },
            )
        }
        // The last crash (#388): asked once per start; nothing is sent unless the rider shares it.
        platform?.crashReport?.let { crash ->
            var askedAlready by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            // Dialogs wait for the opening animation: a window would cover it.
            if (crash.enabled && crash.pending && !askedAlready && !openingIntro) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { askedAlready = true },
                    title = { Text(stringResource(Res.string.crash_report_title)) },
                    text = { Text(stringResource(Res.string.crash_report_text)) },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { askedAlready = true; crash.share() }) {
                            Text(stringResource(Res.string.crash_report_share))
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = { askedAlready = true; crash.dismiss() }) {
                            Text(stringResource(Res.string.crash_report_dismiss))
                        }
                    },
                )
            }
        }
        // A ride opened during navigation waits for its end (#399): say so, the rider may have tapped a link.
        LaunchedEffect(rides.held) {
            if (rides.held != null) snackbar.showSnackbar(getString(Res.string.nav_ride_held))
        }
        // A place another app opened in RidePlan (#699) goes to the map; during navigation it is
        // dropped with a message, never replacing the guidance (#399).
        LaunchedEffect(rides.incoming) {
            if (rides.incoming == null) return@LaunchedEffect
            if (rides.navigating) {
                rides.incoming = null
                snackbar.showSnackbar(getString(Res.string.err_destination_busy))
            } else if (rides.ride == null && rides.page != Page.MAP) {
                rides.page = Page.MAP
            }
        }
        // The ride report waiting for the end-of-ride question (#344).
        var pendingReport by remember { mutableStateOf<io.github.nanunic9379.rideplan.personal.PendingReport?>(null) }
        LaunchedEffect(rides.navigating) {
            platform?.rideDetection?.navigationChanged(rides.navigating)
            if (!rides.navigating) rides.navDay = null
        }
        LaunchedEffect(ride, rides.plan == null) {
            // The way to the start of a ride (#402) is not a ride of its own: it is not kept.
            if (ride != null && store != null && rides.plan == null && rides.approachTo == null && !rides.quickTrip) {
                val now = store.time()
                store.update(durable = true) { d ->
                    val (fresh, id) = if (rides.isPreview) d.receive(ride, now) else d.save(ride, rides.savedId, now)
                    rides.savedId = id
                    fresh
                }
                // A newer version of a ride you had replaced it (#11): say so on the map.
                updateNotice(store.data.rides.firstOrNull { it.id == rides.savedId }, now)?.let { notices.launch { snackbar.showSnackbar(it) } }
            }
        }
        // The ride day can change on the ride's page (#79): the ride on the map follows it, so the
        // next save or share does not bring back the old day.
        val savedDay = store?.data?.rides?.firstOrNull { it.id == rides.savedId }?.date
        val daySync = remember(rides.savedId) { io.github.nanunic9379.rideplan.ride.SavedDaySync(savedDay) }
        LaunchedEffect(daySync, savedDay) {
            val shown = rides.ride
            if (daySync.follows(shown?.date, savedDay) && rides.savedId != null && shown != null) rides.ride = shown.copy(date = savedDay)
        }
        // Rides recorded in the background on a road already saved become another time done of it, once (#577).
        val recognise = settings?.recogniseRides == true && !settings.outingsRecognised
        LaunchedEffect(recognise) {
            if (recognise && store != null) store.update { d ->
                d.recogniseOutings().let { it.copy(settings = it.settings.copy(outingsRecognised = true)) }
            }
        }
        // A link with a ride group (#197): once the ride is saved (in "Received" or "Your rides"),
        // ask whether to join. Without somewhere to keep groups the invitation is just dropped.
        val groups = platform?.nostr?.groups
        val invite = rides.groupInvite
        val inviteFor = rides.savedId
        if (invite != null && (groups == null || store == null)) {
            LaunchedEffect(invite) { rides.groupInvite = null }
        } else if (invite != null && groups != null && store != null && inviteFor != null) {
            if (groups.isMember(inviteFor, invite)) {
                LaunchedEffect(invite) { rides.groupInvite = null }
            } else {
                JoinGroupDialog(
                    invite,
                    defaultNickname = store.data.profile.name,
                    onJoin = { nickname -> groups.join(inviteFor, invite, nickname); rides.groupInvite = null },
                    onDismiss = { rides.groupInvite = null },
                )
            }
        }
        // Groups made before they existed on their own move to ids of their own, named after their ride, once (#835).
        // A rider who already used ride groups keeps them: the Groups switch starts on for them.
        if (groups != null && store != null) {
            LaunchedEffect(groups) {
                val saved = store.data.rides
                val had = groups.migrateLegacy { id -> saved.firstOrNull { it.id == id }?.name?.takeIf { it.isNotBlank() } }
                if (had && !store.data.settings.groupsOn) store.update { it.copy(settings = it.settings.copy(groupsOn = true)) }
            }
        }
        // An invite to a group without a ride (#835): the card asks whether to join; joining only saves the key.
        val groupInviteLink = rides.groupJoin
        if (groupInviteLink != null && (groups == null || store == null)) {
            LaunchedEffect(groupInviteLink) { rides.groupJoin = null }
        } else if (groupInviteLink != null && groups != null && store != null) {
            if (groups.isMember(groupInviteLink.key)) {
                // Already in: no need to ask again, show the group.
                LaunchedEffect(groupInviteLink) {
                    rides.groupJoin = null
                    groups.withKey(groupInviteLink.key)?.let { rides.tab(Page.YOU); rides.open(Dest.GroupDetail(it.groupId)) }
                }
            } else {
                io.github.nanunic9379.rideplan.live.GroupJoinCard(
                    groupInviteLink,
                    defaultNickname = store.data.profile.name,
                    onJoin = { nickname ->
                        val g = groups.joinStandalone(groupInviteLink.key, groupInviteLink.name, nickname)
                        // Joining is the rider's own choice: the Groups entries appear with it.
                        if (!store.data.settings.groupsOn) store.update { it.copy(settings = it.settings.copy(groupsOn = true)) }
                        rides.groupJoin = null
                        rides.tab(Page.YOU)
                        rides.open(Dest.GroupDetail(g.groupId, joined = true))
                    },
                    onDismiss = { rides.groupJoin = null },
                )
            }
        }
        // Several rides in one link or file (#850): the rider ticks what to keep; those already saved start unticked.
        val bundleReceived = rides.bundleIn
        if (bundleReceived != null && store == null) {
            LaunchedEffect(bundleReceived) { rides.bundleIn = null }
        } else if (bundleReceived != null && store != null && !rides.navigating) {
            // Not while navigating: the list waits until the navigation is over.
            io.github.nanunic9379.rideplan.ride.BundleImportDialog(
                bundleReceived,
                saved = store.data.rides,
                onImport = { picked ->
                    val now = store.time()
                    store.update(durable = true) { d -> picked.fold(d) { acc, ride -> acc.receive(ride, now).first } }
                    rides.bundleIn = null
                },
                onDismiss = { rides.bundleIn = null },
            )
        }
        // Deleting a ride only drops its link to a group: the group stays (#835).
        if (groups != null && store != null) {
            val savedIds = store.data.rides.map { it.id }.toSet()
            LaunchedEffect(savedIds) { groups.keepOnly(savedIds) }
        }
        // The map draws edge to edge: each screen handles the system bars itself.
        // The guided tour (#295) lights up real elements: they report where they are to this registry.
        val tourTargets = remember { TourTargets() }
        val touring = rides.tourOpen && !rides.navigating
        // While a position is shared a 40 dp row under the status bar is kept free for the live pill (never covers a title or the search field).
        val liveRow = liveShare?.status?.room == true && !rides.navigating && !inPictureInPicture
        val liveRowTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + io.github.nanunic9379.rideplan.live.LiveShareIndicator.ROW_DP.dp
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }, contentWindowInsets = WindowInsets(0)) { _ ->
          CompositionLocalProvider(LocalTourTargets provides tourTargets) {
            Box(Modifier.fillMaxSize()) {
              // Under the tour the app is only a picture: TalkBack must not land on what the dim hides.
              Box(
                  (if (touring) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize())
                      .then(if (liveRow) Modifier.background(MaterialTheme.colorScheme.background).padding(top = liveRowTop).consumeWindowInsets(WindowInsets.statusBars) else Modifier),
              ) {
                // "Go there" to a member (#974) is over with the navigation it started, or when planning is left with
                // no ride. Watched here, not in the map screen: planning switches to the ride map, a new screen whose
                // first look would see "not navigating" and drop the sharing before the navigation starts.
                LaunchedEffect(rides.navigating) { if (!rides.navigating) rides.goThere = null }
                LaunchedEffect(rides.ride == null) { if (rides.ride == null) rides.goThere = null }
                // Group members riding to you (#967): a notification and a chip, on any screen (#974). Only the groups
                // already listened to for the map (all with the Groups switch on, else the ride's own), only with the switch on.
                val rideToYouOn = store?.data?.settings?.rideToYouNotify != false && platform?.roomShare != null
                val rideToYouGroups = when {
                    !rideToYouOn || platform?.nostr?.groups == null -> emptyList()
                    settings?.groupsOn == true -> platform.nostr.groups.all().map { it.groupId }
                    // On the way to the start of a ride, or still sharing after one, that group (#990).
                    else -> listOfNotNull(rides.approachTo ?: rides.savedId, platform.roomShare?.hub?.status?.savedId)
                        .mapNotNull { platform.nostr.groups.groupFor(it)?.groupId }.distinct()
                }
                val rideToYou = io.github.nanunic9379.rideplan.live.rememberRidingToYou(
                    io.github.nanunic9379.rideplan.live.rememberGroupMembers(platform?.roomShare?.hub, rideToYouGroups),
                    rideToYouOn, platform?.roomShare?.ridingNotices,
                )
                val screen = when {
                    rides.navigating && navigation != null && ride != null && !ride.straightLines -> AppScreen.NAVIGATION
                    store == null || rides.ride != null -> AppScreen.RIDE_MAP
                    !store.data.profile.welcomed -> AppScreen.WELCOME
                    rides.onMap -> AppScreen.EXPLORE
                    else -> AppScreen.PERSONAL
                }
                // Screen changes fade through (#463); the branches read [shown], the screen they draw
                // while it fades, and check what they need again: the state may have moved on.
                AnimatedContent(screen, Modifier.fillMaxSize(), transitionSpec = { AppScreen.transition(initialState, targetState) }, label = "screen") { shown ->
                when (shown) {
                    AppScreen.NAVIGATION -> if (navigation != null && ride != null) {
                      val dayDone = rides.navDay?.let { d -> io.github.nanunic9379.rideplan.ride.PlanDays.dayDone(ride, d, rides.planTowns, rides.planPace) }
                      NavigationScreen(
                        // "Go day N" (Ride plan): only that day's slice of the ride.
                        rides.navDay?.let { d -> io.github.nanunic9379.rideplan.ride.PlanDays.slice(ride, d, rides.planTowns) } ?: ride,
                        navigation,
                        // A quick trip to a saved place (#170) leaves nothing behind: back to Explore.
                        onExit = { if (rides.quickTrip) { rides.goHome(); rides.page = rides.quickOrigin } else rides.navigating = false },
                        // Arrived at the finish of a saved ride: its road data can go now (#418). An approach to a ride's start is not that.
                        onArrived = {
                            if (rides.approachTo == null && dayDone == null) rides.savedId?.let { rides.arrivedRideId = it }
                            // The end of the last day closes the trip: the days start over (#821).
                            val last = rides.navDay
                            val id = rides.savedId
                            val days = io.github.nanunic9379.rideplan.ride.PlanDays.dayCount(ride, rides.planTowns)
                            // The next time it starts from its beginning (#988); the end of a day in between is not its finish.
                            if (store != null && id != null && dayDone == null) store.update { data -> data.clearBegun(id) }
                            if (rides.approachTo == null && store != null && id != null && last != null && days > 1 && last == days) {
                                store.update { data -> data.markDayDone(id, last, days) }
                            }
                        },
                        // Go day N, not the last: arriving closes the day (mark it done, then the next day), not the ride.
                        daySlice = dayDone,
                        dayByDay = settings?.dayByDay != false,
                        onDayDone = { d ->
                            val id = rides.savedId
                            if (store != null && id != null) store.update { data -> data.markDayDone(id, d, dayDone?.days ?: d) }
                        },
                        onNextDay = { rides.navDay = (rides.navDay ?: 1) + 1 },
                        continueWith = rides.approachTo?.let { id ->
                            store?.data?.rides?.firstOrNull { it.id == id }?.let { target ->
                                (target.name?.takeIf(String::isNotBlank) ?: stringResource(Res.string.ride_default_name)) to {
                                    // The saved ride takes the place of the approach and starts at once.
                                    rides.navigating = false
                                    importActions?.openRide?.invoke(target.toRide())
                                    rides.savedId = id
                                    rides.approachTo = null
                                    rides.navigateWhenRouted = true
                                    rides.sharingFor = id
                                }
                            }
                        },
                        exitAsked = rides.endNavigationAsked,
                        onAskExit = { rides.endNavigationAsked = it },
                        appDark = dark,
                        mapColors = settings?.mapColors ?: MapColors.DAYLIGHT,
                        roadNotes = routeActions?.roadNotes,
                        breakReminderMinutes = settings?.breakReminderMinutes ?: 120,
                        autoRecenter = settings?.autoRecenter ?: true,
                        autoNextStop = settings?.autoNextStop ?: true,
                        nextStopWaitS = settings?.nextStopWait ?: 60,
                        hairpinWarnings = settings?.hairpinWarnings ?: io.github.nanunic9379.rideplan.profile.HairpinWarningMode.SOUND,
                        ztlWarningM = settings?.ztlWarningM ?: 500,
                        ztlVehicle = store?.data?.bikeFor(ride).ztlVehicle,
                        averageSpeedWarnings = settings?.averageSpeedWarnings ?: true,
                        roadConditions = roadConditions,
                        roadConditionReports = settings?.roadConditionReports ?: true,
                        roadConditionVoice = settings?.roadConditionVoice ?: false,
                        maintenanceOnRideDisplay = settings?.maintenanceOnRideDisplay ?: true,
                        sunsetWarnings = settings?.sunsetWarnings ?: true,
                        warningHints = NavWarningHints(
                            cold = settings?.coldWarnings ?: true,
                            banner = settings?.rideHints ?: true,
                            voice = settings?.rideHintsVoice ?: true,
                            coldC = io.github.nanunic9379.rideplan.ride.WarnThresholds.of(settings?.coldThresholdC ?: 5, settings?.darkLeadMinutes ?: 0).coldC,
                            darkLeadMinutes = io.github.nanunic9379.rideplan.ride.WarnThresholds.of(settings?.coldThresholdC ?: 5, settings?.darkLeadMinutes ?: 0).darkLeadMinutes,
                            // The forecast kept with the saved ride, for the cold hint: none when the cold check or the weather is off.
                            forecast = if (settings?.weatherForecast == false) emptyList() else store?.data?.rides?.firstOrNull { it.id == rides.savedId }?.forecast?.stops.orEmpty(),
                            route = if (settings?.weatherForecast == false) emptyList() else store?.data?.rides?.firstOrNull { it.id == rides.savedId }?.forecast?.route.orEmpty(),
                        ),
                        fuelStations = routeActions?.fuelStations,
                        stationPrices = routeActions?.stationPrices,
                        cheapFuel = settings?.cheapFuel == true && settings.autoPrices,
                        elevationPrefetch = platform?.elevation?.takeIf { settings?.elevationDownload != false }?.prefetch,
                        suggestFuelStops = settings?.suggestFuelStops != false,
                        nowPlayingEnabled = settings?.nowPlayingBubble == true,
                        nowPlayingDockPortrait = settings?.nowPlayingDockPortrait.orEmpty(),
                        nowPlayingDockLandscape = settings?.nowPlayingDockLandscape.orEmpty(),
                        onNowPlayingDock = { landscape, dock ->
                            store?.update { it.copy(settings = if (landscape) it.settings.copy(nowPlayingDockLandscape = dock) else it.settings.copy(nowPlayingDockPortrait = dock)) }
                        },
                        voiceEnabled = settings?.voiceCommands == true,
                        voiceButton = settings?.voiceButton ?: io.github.nanunic9379.rideplan.profile.VoiceButton.DOUBLE,
                        onRefuelled = { ridden, now ->
                            store?.update {
                                if (ridden == null) it.markRefuelled(ride.bikeId, now)
                                else it.markRefuelledOnTheWay(ridden.first, ridden.second, ride.bikeId, now)
                            }
                        },
                        savedBike = { store?.data?.bikeFor(ride) },
                        onRefuelledElsewhere = { (began, km) -> store?.update { it.moveRefuelOnTheWay(began, km, ride.bikeId) } },
                        onEndRefuelled = { (began, km) -> store?.update { it.endOdometerLive(began, km) } },
                        bikes = store?.data?.bikes.orEmpty(),
                        defaultBike = store?.data?.bikeFor(ride),
                        recordLean = settings?.leanStats == true,
                        keepRawRide = settings?.leanStats == true && settings.keepRawRide,
                        emergency = settings?.emergency ?: io.github.nanunic9379.rideplan.profile.EmergencySettings(),
                        friendsFeed = friendsFeed,
                        // "Go there" to a member (#974) shares with their group, which then takes the place of the ride's.
                        // "Take me to the start" and a trip started while still sharing with a group keep that group (#990).
                        savedId = remember(rides.goThere, rides.approachTo, rides.savedId) {
                            io.github.nanunic9379.rideplan.live.GoThere.navigationGroup(
                                rides.goThere?.groupId, rides.approachTo, rides.savedId,
                                liveShare?.status?.takeIf { it.room }?.savedId,
                            ) { liveShare?.groupFor(it) != null }
                        },
                        // Only a saved ride has a beginning to go back to (#988): a trip planned "from here" starts where the rider is.
                        notBegun = rides.savedId != null && !rides.quickTrip && rides.goThere == null &&
                            store?.data?.rides?.firstOrNull { it.id == rides.savedId }?.begunRecently(rides.navDay, Clock.System.now().toEpochMilliseconds()) == false,
                        onBegun = {
                            val id = rides.savedId
                            if (store != null && id != null) store.update { it.markBegun(id, rides.navDay, Clock.System.now().toEpochMilliseconds()) }
                        },
                        onGroupRoad = rides.goThere == null && rides.approachTo == null && rides.savedId != null && liveShare?.groupFor(rides.savedId) != null,
                        goThere = rides.goThere,
                        liveShare = liveShare,
                        riderSpeeds = settings?.riderSpeeds ?: true,
                        onRiderSpeeds = { v -> store?.update { it.copy(settings = it.settings.copy(riderSpeeds = v)) } },
                        groupDetours = settings?.groupDetours ?: true,
                        memberDetails = settings?.memberDetails != false,
                        onGroupDetours = { v -> store?.update { it.copy(settings = it.settings.copy(groupDetours = v)) } },
                        groupWarnings = io.github.nanunic9379.rideplan.live.GroupWarningPrefs(
                            shown = settings?.groupWarnings ?: true,
                            spoken = settings?.groupWarningsVoice ?: true,
                            moving = settings?.groupWarningsMoving ?: true,
                        ),
                        onGroupWarnings = { v -> store?.update { it.copy(settings = it.settings.copy(groupWarnings = v.shown, groupWarningsVoice = v.spoken, groupWarningsMoving = v.moving)) } },
                        followLinks = settings?.followLinks ?: false,
                        onFollowLinks = { v -> store?.update { it.copy(settings = it.settings.copy(followLinks = v)) } },
                        shareText = importActions?.shareText,
                        nearby = platform?.nearby,
                        nearbyBluetooth = settings?.nearbyBluetooth ?: false,
                        onNearbyBluetooth = { v -> store?.update { it.copy(settings = it.settings.copy(nearbyBluetooth = v)) } },
                        batterySaver = settings?.batterySaver ?: io.github.nanunic9379.rideplan.profile.BatterySaverMode.AUTO,
                        inPictureInPicture = inPictureInPicture,
                        rideDisplayProfile = io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile.fromId(settings?.rideDisplayProfile),
                        rideDisplayLayouts = settings?.rideDisplayLayouts ?: "",
                        onRideDisplayProfile = { p -> store?.update { it.copy(settings = it.settings.copy(rideDisplayProfile = p.id)) } },
                        onMarkDone = if (store != null) rides.savedId?.let { id -> { bike, note, surface, recorded ->
                            val day = store.time()
                            store.update { data ->
                                val used = bike ?: data.defaultBike
                                // Done, also when it was not ended on the very finish: the next time it starts from its beginning (#988).
                                data.markRidden(id, day, used?.name, note, bikeId = used?.id, surface = surface)
                                    .let { if (rides.navDay == null) it.clearBegun(id) else it }
                            }
                            // The road and the curves follow a moment later: the analysis runs off the main thread.
                            notices.launch {
                                val track = runCatching { recorded.build(day) }.getOrNull() ?: return@launch
                                // Curves and lean stay in the profile only when the rider keeps the summary (#344).
                                val chosen = store.data.settings
                                store.update { data -> data.attachTrack(id, day, io.github.nanunic9379.rideplan.log.RideReport.stored(track, chosen.keepRideSummary)) }
                                if (platform?.rideReport != null && track.lean?.status == io.github.nanunic9379.rideplan.log.LeanStatus.OK &&
                                    chosen.rideReport != io.github.nanunic9379.rideplan.profile.RideReportMode.NEVER
                                ) pendingReport = io.github.nanunic9379.rideplan.personal.PendingReport(id, day, track)
                            }
                        } } else null,
                        // A quick trip or an unsaved route: the background detection rests while navigating, so its recording is kept here (#978).
                        onRecordedUnsaved = if (store != null && rides.savedId == null) { recorded ->
                            val detection = platform?.rideDetection
                            val recordRides = detection?.active == true
                            val odometer = detection?.consented == true && store.data.countsOdometer
                            if (recordRides || odometer) notices.launch {
                                val now = store.time()
                                val track = runCatching { recorded.build(now) }.getOrNull() ?: return@launch
                                val name = getString(Res.string.auto_ride_name, io.github.nanunic9379.rideplan.personal.localRideStamp(track.startedAt))
                                store.update(durable = true) { data ->
                                    data.keepUnsavedNavigation(track, name, recordRides, odometer, data.settings.keepBackgroundRoute, now)
                                }
                            }
                        } else null,
                    )
                    }
                    AppScreen.RIDE_MAP -> MapScreen(rides, roadConditions, settings?.roadConditionReports != false, store, importActions, routeActions, mapViews, navigation, tabs = false, openPhotoUrl = platform?.openUrl, photoSpotPhotos = platform?.photoSpotPhotos, resolveRideName = platform?.resolveRideName, appDark = dark, mapColors = settings?.mapColors ?: MapColors.DAYLIGHT, lastKnownPosition = { navigation?.lastKnownPosition() }, friendsFeed = friendsFeed, rideGroups = platform?.nostr?.groups, shareIdentity = store?.data?.shareIdentity(platform.shareKey(), platform.storedShareKey()), roomShare = platform?.roomShare, rideToYou = rideToYou, prices = prices, online = platform?.online, placeFetch = platform?.placeFetch)
                    AppScreen.WELCOME -> if (store != null) Surface(Modifier.fillMaxSize()) { WelcomeScreen(store) }
                    AppScreen.EXPLORE -> if (store != null) Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) { MapScreen(rides, roadConditions, settings?.roadConditionReports != false, store, importActions, routeActions, mapViews, navigation, tabs = true, openPhotoUrl = platform?.openUrl, photoSpotPhotos = platform?.photoSpotPhotos, resolveRideName = platform?.resolveRideName, appDark = dark, mapColors = settings?.mapColors ?: MapColors.DAYLIGHT, lastKnownPosition = { navigation?.lastKnownPosition() }, rideGroups = platform?.nostr?.groups, shareIdentity = store?.data?.shareIdentity(platform.shareKey(), platform.storedShareKey()), roomShare = platform?.roomShare, rideToYou = rideToYou, prices = prices, online = platform?.online, placeFetch = platform?.placeFetch) }
                        MainNavBar(rides)
                    }
                    AppScreen.PERSONAL -> if (store != null) PersonalArea(store, rides, importActions, backupActions, platform, snackbar, navigation, routeActions?.searchPlaces?.takeIf { store?.data?.settings?.onlinePlaceSearch != false }, roadConditions)
                }
                }
                if (!inPictureInPicture) overlay()
              }
              if (liveShare != null && !rides.navigating && !inPictureInPicture) {
                  io.github.nanunic9379.rideplan.live.LiveShareIndicatorHost(liveShare, Modifier.statusBarsPadding())
              }
                // Quick reports still to complete when a ride is over (#733).
                if (roadConditions != null && settings?.roadConditionReports != false) {
                    io.github.nanunic9379.rideplan.nav.RoadConditionFinishHost(roadConditions, rides.navigating)
                }
                // "Go to" a saved place (#170): the sheet of the quick trip, over any screen.
                QuickTripHost(rides, routeActions, navigation, Modifier.align(Alignment.BottomCenter))
                val reportActions = platform?.rideReport
                val waiting = pendingReport
                if (store != null && reportActions != null && waiting != null && !rides.navigating) {
                    io.github.nanunic9379.rideplan.personal.RideReportHost(store, reportActions, waiting) { pendingReport = null }
                }
                platform?.whatsNew?.let { actions ->
                    if (actions.isOpen && !openingIntro) {
                        WhatsNewDialog(
                            actions.releases,
                            onDismiss = actions::dismiss,
                            onOpenReleases = platform?.openUrl?.let { open -> { open(io.github.nanunic9379.rideplan.personal.Links.RELEASES) } },
                            onTour = if (store != null && store.data.profile.welcomed && !rides.navigating) {
                                {
                                    actions.dismiss()
                                    // Taking the tour from here answers the first-launch offer too.
                                    if (store.data.settings.tourPending) store.update { it.copy(settings = it.settings.copy(tourPending = false)) }
                                    rides.openTour()
                                }
                            } else null,
                        )
                    }
                }
                if (store != null && store.data.profile.welcomed) {
                    val whatsNewOpen = platform?.whatsNew?.isOpen == true
                    val answerTour = { open: Boolean ->
                        store.update { it.copy(settings = it.settings.copy(tourPending = false)) }
                        if (open) rides.openTour() else rides.tourOpen = false
                    }
                    if (!openingIntro && TourCatalog.shouldOffer(store.data.settings.tourPending, whatsNewOpen, rides.navigating, rides.tourOpen)) {
                        TourOfferDialog(onStart = { answerTour(true) }, onLater = { answerTour(false) })
                    }
                }
                if (store != null && store.data.profile.welcomed && platform?.nostr != null) {
                    // Never while riding or over the welcome, What's New and the tour offer.
                    io.github.nanunic9379.rideplan.social.RatingPromptHost(
                        platform.nostr, store,
                        allowed = !openingIntro && !rides.navigating && !rides.tourOpen && platform.whatsNew?.isOpen != true && !store.data.settings.tourPending,
                        snackbar = snackbar,
                    )
                }
                if (touring) TourOverlay(rides, tourTargets, onClose = { rides.tourOpen = false }, features = TourFeatures.of(platform))
                if (openingIntro) io.github.nanunic9379.rideplan.ui.OpeningIntro(onFinished = onOpeningIntroDone)
            }
          }
        }
      }
    }
}

/**
 * Map first: the map fills the screen and the ride lives in a bottom sheet over it.
 * Collapsed ("peek") the sheet shows name, km, time and Share; dragged up it shows
 * route state, preferences and the rest. Its state is [RideScreenState.panelOpen].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapScreen(
    rides: RideScreenState,
    /** The stored road-condition reports and the "Road conditions" switch (#732, #736). */
    roadConditions: io.github.nanunic9379.rideplan.route.RoadConditionReporter?,
    roadConditionReports: Boolean,
    store: ProfileStore?,
    importActions: ImportActions?,
    routeActions: RouteActions?,
    mapViews: MapViewMemory?,
    navigation: NavigationPlatform? = null,
    /** Explore with the bottom bar under the map: it already keeps clear of the system bar. */
    tabs: Boolean,
    openPhotoUrl: ((String) -> Unit)?,
    photoSpotPhotos: io.github.nanunic9379.rideplan.personal.PhotoSpotPhotos?,
    resolveRideName: (suspend (List<LatLon>) -> String?)? = null,
    /** The app theme: the map uses it only when it cannot tell day from night. */
    appDark: Boolean = false,
    /** Map colours: by default they follow daylight where the rider is, not the app theme. */
    mapColors: MapColors = MapColors.DAYLIGHT,
    /** The phone's last known position, without asking for it. */
    lastKnownPosition: () -> LatLon? = { null },
    /** Friends riding with you (#200), shown on the ride. */
    friendsFeed: io.github.nanunic9379.rideplan.live.FriendsFeed? = null,
    /** Ride groups (#197) for "Ride together" in the share dialog. */
    rideGroups: io.github.nanunic9379.rideplan.social.RideGroups?,
    /** The nickname and key that go with a shared ride (#847); null = none. */
    shareIdentity: io.github.nanunic9379.rideplan.ride.ShareIdentity? = null,
    /**
     * Sharing the position with the ride group outside a ride (#617); null = not on this platform. No default on purpose:
     * the Explore map once left it out and so never listened to the groups' members (#856).
     */
    roomShare: io.github.nanunic9379.rideplan.live.RoomShareActions?,
    /** Group members riding to you (#967): held by the app, so it works on every screen (#974). */
    rideToYou: io.github.nanunic9379.rideplan.live.RidingToYouState,
    /** Fuel prices and toll rates for the estimates (#436). */
    prices: io.github.nanunic9379.rideplan.route.PriceBook = io.github.nanunic9379.rideplan.route.PriceBooks.BUILT_IN,
    /** Whether the phone has signal (#99); null = unknown, no notice. */
    online: kotlinx.coroutines.flow.Flow<Boolean>? = null,
    /** Details and photo of a tapped viewpoint (#589); null = the sheet shows only what the map holds. */
    placeFetch: io.github.nanunic9379.rideplan.place.PlaceFetch? = null,
) {
    val ride = rides.ride
    val plan = rides.plan
    // The loop generator (#168): its sheet replaces the plan sheet, the loops found are drawn on the map.
    val loopSetup = rides.loop.takeIf { plan != null }
    val loopStart = plan?.points?.firstOrNull()
    val loopFound = loopSetup?.found(loopStart)
    val plannedRideFallback = stringResource(Res.string.plan_title)
    val roadNotes = if (ride != null && !ride.straightLines) {
        rememberNotesOnRide(ride.line, ride.lengthKm, routeActions?.roadNotes)
    } else null
    var selectedCamera by remember { mutableStateOf<SpeedCamera?>(null) }
    // A place search is running in the planning bar: a map tap must not add a stop under the list about to appear (#944).
    var placeSearching by remember { mutableStateOf(false) }
    // A fuel, charger, viewpoint or camera pin tapped on the map (#401).
    var selectedPin by remember { mutableStateOf<MapPin?>(null) }
    var selectedMember by remember { mutableStateOf<String?>(null) }
    // Every mapped ZTL, ride or not (#287), and the one tapped.
    val roadZones = rememberRoadZones(routeActions?.roadNotes)
    val allZtl = roadZones.ztl
    val allLez = roadZones.lez
    // Reports come from the store of the report button (#732); with its switch off no report is shown, the unpaved stretches stay.
    val conditionsInput = RoadConditionsInput(
        conditions = if (roadConditionReports) roadConditions?.conditions.orEmpty() else emptyList(),
        riderId = store?.data?.profile?.id.orEmpty(),
        update = roadConditions?.let { r -> { id, change -> r.update(id, change) } },
    )
    val conditionItems = rememberRoadConditionItems(ride, conditionsInput, plan != null)
    var selectedCondition by remember { mutableStateOf<String?>(null) }
    var selectedZtl by remember { mutableStateOf<Ztl?>(null) }
    var selectedLez by remember { mutableStateOf<Lez?>(null) }
    // Whose ZTL rules apply: the bike of the ride on screen, else the default one (a 50 cc moped reads the moped rules).
    val ztlVehicle = store?.data?.bikeFor(ride).ztlVehicle
    // The ZTL lines are one layer of the Explore map (#500); a ride on screen always shows its own.
    val showZtl = store?.data?.settings?.ztlOnMap != false || ride != null
    // Low-emission zones are a layer of their own, information only (#287).
    val showLez = store?.data?.settings?.lezOnMap != false && ride == null
    // The map layers sheet (#500) behind the round button on the right.
    var layersOpen by remember { mutableStateOf(false) }
    // Explore opens around the current position when the phone already has a fix, otherwise
    // where you looked last or around your rides. A fresh fix is requested by the locate action.
    // Use an already known fix to centre the map as soon as it opens. The explicit locate
    // action below requests a fresh fix when the phone has no cached position.
    var me by remember { mutableStateOf(lastKnownPosition()) }
    // Unpaved and closed roads over the map (#9), off by default; the switch is kept in the settings (#143).
    val offroad = store?.data?.settings?.offroadOnMap == true
    val roadColors = offroadColors()
    val start = remember { MapStart.of(mapViews?.load(), store?.data?.rides.orEmpty()) }
    val initialMap = me?.let { MapView(it.lat, it.lon, maxOf(start.zoom, 13.0)) } ?: start
    // Friends on the ride (#200): where they are, how old the news is and how far from you; no
    // warnings here. Only for a ride with a group, and only while the switch on the map is on:
    // off, nothing is received.
    val groupRide = ride != null && rides.plan == null &&
        rides.savedId?.let { id -> runCatching { rideGroups?.groupFor(id) }.getOrNull() } != null
    val friendsOnMap = store?.data?.settings?.friendsOnRideMap != false
    // Your position for the distances, refreshed now and then; it never leaves the phone.
    var friendsFrom by remember { mutableStateOf<LatLon?>(null) }
    LaunchedEffect(groupRide && friendsOnMap) {
        while (groupRide && friendsOnMap) {
            friendsFrom = lastKnownPosition() ?: me
            delay(FRIENDS_FROM_REFRESH)
        }
    }
    val friends = io.github.nanunic9379.rideplan.live.rememberLiveFriends(
        friendsFeed?.takeIf { groupRide && friendsOnMap }, ride?.takeIf { rides.plan == null }, rides.savedId,
        me = friendsFrom, myAlongM = null, route = null,
        // The group of the ride can change while this screen is kept (#975): listen to the current one.
        groupKey = rides.savedId?.let { id -> runCatching { rideGroups?.groupFor(id) }.getOrNull() }?.groupId,
    )
    // Members of the groups on their own that are sharing now (#835), one colour per group: only with
    // the Groups switch on, only the groups shown on the map, and never twice the group of the ride on screen.
    val groupsOn = store?.data?.settings?.groupsOn == true
    val rideGroupId = if (groupRide && friendsOnMap) rides.savedId?.let { rideGroups?.groupFor(it)?.groupId } else null
    val mapGroups = if (groupsOn && rideGroups != null) rideGroups.all().filter { it.onMap && it.groupId != rideGroupId } else emptyList()
    val groupMembers = io.github.nanunic9379.rideplan.live.rememberGroupMembers(
        roomShare?.hub, mapGroups.map { it.groupId },
    ) { me ?: lastKnownPosition() }
    // Group members riding to you (#967): a notification and a chip. Only the groups already listened to for the map
    // (all of them with the Groups switch on, else the ride's own), and only with the switch on.
    // Held by the app, so the notice arrives on any screen, not only on the map (#974).
    var ridingFocus by remember { mutableStateOf<String?>(null) }
    var groupsOpen by remember { mutableStateOf(false) }
    // The groups-on-map sheet counts who is sharing in every group, also those switched off on the map: those are
    // listened to only while the sheet is open, or it would say "Nobody sharing" about a group that has members (#966).
    val offMapGroups = if (groupsOn && groupsOpen && rideGroups != null) rideGroups.all().filter { !it.onMap }.map { it.groupId } else emptyList()
    val offMapMembers = io.github.nanunic9379.rideplan.live.rememberGroupMembers(roomShare?.hub, offMapGroups) { me ?: lastKnownPosition() }
    // The map follows daylight where you are, read from the phone, the map centre or the ride.
    var centre by remember { mutableStateOf(MapView(start.lat, start.lon, start.zoom)) }
    val darkMap = rememberDarkMap(mapColors, appDark) {
        MapDaylight.position(
            device = me ?: lastKnownPosition(),
            centre = LatLon(centre.lat, centre.lon),
            centreZoom = centre.zoom,
            rideStart = ride?.line?.firstOrNull(),
        )
    }
    // Fuel stations from further out (#403): the lists on the phone around the map, clustered.
    val showFuel = store?.data?.settings?.fuelStationsOnMap == true
    val offlineFuel = rememberOfflineFuel(if (showFuel) routeActions?.fuelStationsIn else null, centre)
    var fuelClusterTap by remember { mutableStateOf<LatLon?>(null) }
    var friendClusterTap by remember { mutableStateOf<LatLon?>(null) }
    // Petrol prices of the stations of the active route (#743): chips on the map and a detail sheet.
    val cheapSettings = store?.data?.settings
    val cheapView = io.github.nanunic9379.rideplan.ride.rememberCheapFuel(
        ride?.takeIf { plan == null }, store?.data?.bikeFor(ride),
        enabled = cheapSettings?.cheapFuel == true && cheapSettings.autoPrices,
        stations = routeActions?.fuelStations, prices = routeActions?.stationPrices,
    )
    val cheapPricing = (cheapView as? io.github.nanunic9379.rideplan.ride.CheapFuelView.Ready)?.pricing
    val cheapComma = decimalComma()
    // Fuel intelligence: only the stations around the points where the reserve would trigger (the bike's range);
    // without a range every station stays, gated by zoom.
    val cheapBike = store?.data?.bikeFor(ride)
    val cheapWindows = remember(cheapPricing, cheapBike) {
        val fm = io.github.nanunic9379.rideplan.route.FuelModel
        val leg = fm.fullLegKm(cheapBike)
        val first = fm.firstLegKm(cheapBike)
        if (cheapPricing == null || leg == null || first == null) null
        else io.github.nanunic9379.rideplan.route.FuelReservePoints.windows(cheapPricing.priced, ride?.lengthKm ?: 0.0, first, leg)
    }
    var selectedPriceId by remember(ride) { mutableStateOf<Int?>(null) }
    val dayByDay = store?.data?.settings?.dayByDay != false
    val savedDaysDone = store?.data?.rides?.firstOrNull { it.id == rides.savedId }?.daysDone ?: 0
    // The Ride plan (days and fuel stops): what the ride needs, from the same ranges and prices as the rest.
    val planSettings = cheapSettings
    // The inputs of the Ride plan (#829): the rider's pace, the towns along the road, the fuel layer and the kept
    // forecast of this ride, each behind the switch it belongs to.
    val planOutings = remember(store?.data?.rides) { store?.data?.let { io.github.nanunic9379.rideplan.profile.RideStats.outings(it) }.orEmpty() }
    val planPace = remember(planOutings, planSettings?.riderPace) {
        io.github.nanunic9379.rideplan.ride.RiderPace.factor(planSettings?.riderPace != false, planOutings)
    }
    val planTowns by produceState(emptyList<io.github.nanunic9379.rideplan.ride.Town>(), ride?.line, ride?.lengthKm, plan != null, routeActions?.townsAlong) {
        val find = routeActions?.townsAlong
        value = if (ride == null || plan != null || ride.straightLines || find == null) emptyList()
        else try { find(ride) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }
    SideEffect { rides.planTowns = planTowns; rides.planPace = planPace }
    val fuelLoad = routeActions?.fuelStations
    val planFuelView = if (ride != null && plan == null && !ride.straightLines && planSettings?.suggestFuelStops == true && fuelLoad != null) {
        io.github.nanunic9379.rideplan.ride.rememberFuelView(ride, fuelLoad)
    } else io.github.nanunic9379.rideplan.ride.FuelView.Unknown
    val planFuel = remember(planFuelView, cheapBike) {
        val fm = io.github.nanunic9379.rideplan.route.FuelModel
        val first = fm.firstLegKm(cheapBike)
        val full = fm.fullLegKm(cheapBike)
        val report = (planFuelView as? io.github.nanunic9379.rideplan.ride.FuelView.Ready)?.report
        if (report == null || first == null || full == null) null else io.github.nanunic9379.rideplan.ride.FuelLegs(report.stations, first, full)
    }
    val keptForecast = store?.data?.rides?.firstOrNull { it.id == rides.savedId }
        ?.takeIf { s -> ride != null && s.stops.map { it.name } == ride.stops.map { it.name } }?.forecast
        ?.takeIf { planSettings?.coldWarnings == true && planSettings.weatherForecast }
    val planInputs = remember(planPace, planTowns, planFuel, keptForecast, planSettings?.coldThresholdC, planSettings?.darkLeadMinutes, ride?.date) {
        io.github.nanunic9379.rideplan.ride.PlanInputs(
            paceFactor = planPace, towns = planTowns, fuel = planFuel, forecast = keptForecast,
            coldC = planSettings?.coldThresholdC ?: io.github.nanunic9379.rideplan.ride.WarnThresholds.DEFAULT_COLD_C,
            darkLeadMinutes = planSettings?.darkLeadMinutes ?: 0,
            clock = io.github.nanunic9379.rideplan.ride.PlanClock.phone(),
        )
    }
    // The days of the plan (#829), with the shifts of the fuel and cold layers, their reasons and where each end can
    // move. Off the main thread: on a very long road they take a while. A result is only for the ride it was made of.
    val planDaysKey = listOf(ride, planSettings?.suggestSplit, planSettings?.suggestSplitHours, planSettings?.splitKeptRoutes, planInputs, plan != null)
    val planDaysDone by produceState<Pair<List<Any?>, io.github.nanunic9379.rideplan.ride.RideDaysPlan?>?>(null, planDaysKey) {
        value = planDaysKey to if (ride == null || plan != null || ride.straightLines) null else {
            val prefs = planSettings?.let { SplitPrefs(it.suggestSplit, it.suggestSplitHours, it.splitKeptRoutes.toSet()) }
            withContext(Dispatchers.Default) { io.github.nanunic9379.rideplan.ride.rideDaysPlan(ride, prefs, planInputs) }
        }
    }
    val daysPlan = planDaysDone?.second?.takeIf { it.ride == ride && plan == null }
    val planDaysWait = daysPlan == null && ride != null && plan == null && !ride.straightLines
    val planProposal = daysPlan?.proposal
    val planRide = daysPlan?.planRide ?: ride
    val plannedDays = daysPlan?.planned
    var planChosen by remember(cheapPricing) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var planDismissed by remember(cheapPricing) { mutableStateOf<Set<Int>>(emptySet()) }
    var planNotNow by remember(ride?.stops) { mutableStateOf(false) }
    var planSheetOpen by remember { mutableStateOf(false) }
    var planStopSlot by remember { mutableStateOf<Int?>(null) }
    // Stations of the plan: the priced ones and the others of the road, with no price said.
    val planStations = remember(cheapPricing, planFuelView) {
        RidePlanAdvisor.stations(cheapPricing?.priced.orEmpty(), (planFuelView as? io.github.nanunic9379.rideplan.ride.FuelView.Ready)?.report?.stations ?: cheapPricing?.road)
    }
    // The plan is made again when the rider removes or changes a stop: the remaining stops and the days move with it.
    val fuelPlan = remember(ride, planStations, cheapBike, planRide, plannedDays, planChosen, planDismissed, planSettings?.suggestFuelStops, plan != null, planDaysWait) {
        if (ride == null || planRide == null || plan != null || ride.straightLines || planDaysWait) RidePlan.None
        else RidePlanAdvisor.plan(
            stations = planStations,
            days = plannedDays?.spans() ?: RidePlanAdvisor.days(planRide),
            fullLegKm = io.github.nanunic9379.rideplan.route.FuelModel.fullLegKm(cheapBike),
            riderStops = RidePlanAdvisor.riderFuelStops(ride, planStations),
            chosen = planChosen,
            dismissed = planDismissed,
            enabled = planSettings?.suggestFuelStops == true && planStations.isNotEmpty(),
            reserveZoneKm = io.github.nanunic9379.rideplan.route.FuelModel.reserveKm(cheapBike),
        ).lettered(ride.stops)
    }
    // The days and the fuel stops come in one card and one tap: not before the stations of the road are read (#1047).
    val planWaits = planDaysWait || planFuelView == io.github.nanunic9379.rideplan.ride.FuelView.Loading && planStations.isEmpty() &&
        io.github.nanunic9379.rideplan.route.FuelModel.fullLegKm(cheapBike) != null
    val plannedJson = remember(fuelPlan) { plannedStopsJson(fuelPlan.stops) }
    // The planned stops have their own sign with the letter: no price dot over it (#987).
    val cheapJson = remember(cheapPricing, cheapComma, cheapWindows, fuelPlan) {
        val rp = io.github.nanunic9379.rideplan.route.FuelReservePoints
        val planned = fuelPlan.stops.map { it.station.station.station.point }.toSet()
        val priced = cheapPricing?.priced.orEmpty().filter { it.station.station.point !in planned }
        when {
            cheapPricing == null || priced.isEmpty() -> null
            cheapWindows == null -> fuelPriceJson(priced, setOfNotNull(cheapPricing.cheapest?.price?.id), cheapComma)
            cheapWindows.isEmpty() -> null
            else -> {
                val shown = rp.shownIds(cheapWindows)
                fuelPriceJson(priced.filter { it.price.id in shown }, rp.bestIds(cheapWindows), cheapComma)
            }
        }
    }
    // After a route update (#159): the old road in grey and a banner, until hidden.
    val updatedSaved = if (ride != null && plan == null) store?.data?.sameRide(ride) else null
    val oldRouteView = io.github.nanunic9379.rideplan.ride.OldRoute.view(updatedSaved?.update, store?.data?.settings?.showOldRoute != false)
    val state = rememberMapState(
        baseStyle = BaseStyle.Uri(MapDefaults.styleFor(darkMap)),
        initialCameraPosition = CameraPosition(
            center = Position(latitude = initialMap.lat, longitude = initialMap.lon),
            zoom = initialMap.zoom,
        ),
    ) {
        MapPoiMarkerLayers(
            showFuelStations = showFuel,
            showSpeedCameras = store?.data?.settings?.speedCameras != false,
            showViewpoints = store?.data?.settings?.viewpointsOnMap == true,
            offlineFuel = offlineFuel,
            onPinTap = { selectedPin = it },
            onClusterTap = { fuelClusterTap = it },
        )
        if (ride == null && offroad) OffroadLayers(roadColors)
        if (showLez) LezZonesLayer(allLez)
        if (showZtl) ZtlZonesLayer(allZtl, ztlVehicle)
        if (ride != null) {
            io.github.nanunic9379.rideplan.ride.MapSignText {
                RideLayers(ride, oldRouteView?.takeIf { it.showOld }?.oldShape.orEmpty(), if (rides.route == RouteState.Computing) rides.roadSoFar else emptyList()) {
                    if (fuelPlan.stops.isNotEmpty() && !planNotNow) PlannedFuelLayers(plannedJson) { planStopSlot = it }
                }
            }
            RoadNotesLayers(ride, roadNotes)
            RoadConditionLayers(conditionItems)
        }
        // Only the planned stops are drawn; the price chips of every station come back with "Show all stations".
        if (cheapJson != null && planSettings?.showAllStations == true) FuelPriceLayers(cheapJson, darkMap, gated = cheapWindows == null) { selectedPriceId = it }
        loopFound?.let { LoopLayers(it) }
        if (ride == null || plan != null) me?.let { MyPositionLayer(it) }
        if (friends != null || groupMembers.isNotEmpty()) {
            io.github.nanunic9379.rideplan.live.FriendMarkerLayers(
                friends?.friends.orEmpty() + groupMembers.map { it.view }, detailed = friends != null,
                cluster = true, onClusterTap = { friendClusterTap = it },
                onTap = if (store?.data?.settings?.memberDetails != false) ({ id -> selectedMember = id }) else null,
            )
        }
        val focusRider = ridingFocus?.let { rideToYou.points[it] }
        val focusMe = me ?: lastKnownPosition()
        if (focusRider != null && focusMe != null) io.github.nanunic9379.rideplan.live.RidingToYouLine(focusRider, focusMe)
        store?.data?.visiblePhotoSpots()?.takeIf { it.isNotEmpty() }?.let { PhotoSpotLayers(it, photoSpotPhotos, store.data.settings.photoSpotLinkedImages) }
        // Saved places as fixed pins with the icon the rider chose (#501), on the Explore map only.
        if (ride == null) store?.takeIf { it.data.settings.quickPlaces }?.let { SavedPlaceLayers(it.data.places) { pin -> selectedPin = pin } }
    }
    LaunchedEffect(state) {
        snapshotFlow { if (state.isCameraMoving) null else state.cameraPosition }
            .filter { it != null }
            .collect { p -> p?.let { centre = MapView(it.center.latitude, it.center.longitude, it.zoom) } }
    }
    // "Show on map" of the notification, and a tap on the chip: the map shows both riders, the line joins them (#967).
    LaunchedEffect(Unit) {
        io.github.nanunic9379.rideplan.live.RidingToYouBus.show.collect { key ->
            if (key != null) { ridingFocus = key; io.github.nanunic9379.rideplan.live.RidingToYouBus.show.value = null }
        }
    }
    val ridingNobody = rideToYou.snapshot.notices.isEmpty() && rideToYou.snapshot.chip == null
    LaunchedEffect(ridingNobody) { if (ridingNobody) ridingFocus = null }
    val ridingRiderAt = ridingFocus?.let { rideToYou.points[it] }
    LaunchedEffect(ridingFocus, ridingRiderAt != null) {
        val other = ridingRiderAt ?: return@LaunchedEffect
        val mine = me ?: lastKnownPosition() ?: return@LaunchedEffect
        state.animateCamera(
            CameraUpdate(
                center = Position(latitude = (other.lat + mine.lat) / 2, longitude = (other.lon + mine.lon) / 2),
                zoom = io.github.nanunic9379.rideplan.live.RidingToYou.fitZoom(other.lat, other.lon, mine.lat, mine.lon),
                bearing = state.cameraPosition.bearing,
                pitch = state.cameraPosition.pitch,
                padding = state.cameraPosition.padding,
            ),
            CameraAnimation.Ease(CameraAnimation.Ease.Standard) { duration = 800.milliseconds },
        )
    }
    // A tapped fuel bubble opens on its stations, at the zoom where each one has its pin.
    LaunchedEffect(fuelClusterTap) {
        val at = fuelClusterTap ?: return@LaunchedEffect
        state.animateCamera(
            CameraUpdate(
                center = Position(latitude = at.lat, longitude = at.lon),
                zoom = FuelMap.PIN_MIN_ZOOM + 0.5,
                bearing = state.cameraPosition.bearing,
                pitch = state.cameraPosition.pitch,
                padding = state.cameraPosition.padding,
            ),
            CameraAnimation.Ease(CameraAnimation.Ease.Standard) { duration = 600.milliseconds },
        )
        fuelClusterTap = null
    }
    // A tapped bubble of riders opens on them, past the zoom where they stop merging (#861).
    LaunchedEffect(friendClusterTap) {
        val at = friendClusterTap ?: return@LaunchedEffect
        state.animateCamera(
            CameraUpdate(
                center = Position(latitude = at.lat, longitude = at.lon),
                zoom = io.github.nanunic9379.rideplan.live.friendClusterTapZoom(state.cameraPosition.zoom),
                bearing = state.cameraPosition.bearing,
                pitch = state.cameraPosition.pitch,
                padding = state.cameraPosition.padding,
            ),
            CameraAnimation.Ease(CameraAnimation.Ease.Standard) { duration = 600.milliseconds },
        )
        friendClusterTap = null
    }
    // The area on screen is remembered each time the map stops moving (not the world overview).
    LaunchedEffect(state, mapViews) {
        if (mapViews == null) return@LaunchedEffect
        snapshotFlow { if (state.isCameraMoving) null else state.cameraPosition }
            .filter { it != null && it.zoom >= MapStart.RIDE_ZOOM - 4 }
            .collect { p -> p?.let { mapViews.save(MapView(it.center.latitude, it.center.longitude, it.zoom)) } }
    }
    // Lock on to the rider as soon as the map opens, in every mode: the last known fix first, then
    // the first fresh one. Only once, never after the rider moved the map or used the locate
    // action, and never when the map was opened on a ride (saved, shared, imported).
    var exploreLocating by remember { mutableStateOf(false) }
    var userMovedMap by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        snapshotFlow { state.isCameraMoving && state.cameraMoveReason == CameraMoveReason.Gesture }
            .collect { if (it) userMovedMap = true }
    }
    LaunchedEffect(state) {
        if (ride != null && (plan == null || plan.points.size > 1)) return@LaunchedEffect
        suspend fun centre(here: LatLon) {
            me = here
            if (!userMovedMap && !exploreLocating) state.flyTo(here)
        }
        lastKnownPosition()?.let { centre(it) }
        val fresh = navigation?.freshPositionIfAllowed(keepRunning = { exploreLocating }) ?: return@LaunchedEffect
        centre(fresh)
    }
    // Editing the stops on the map (#2): only rides made of stops, and not while data is downloading.
    // A ride being planned (#33) is always editable: the data offer comes after the taps.
    val editable = ride != null && routeActions != null &&
        (plan != null || (ride.stopsEditable && rides.route !is RouteState.Downloading))
    var selected by remember { mutableStateOf<Int?>(null) }
    var selectedPhotoSpot by remember { mutableStateOf<PhotoSpot?>(null) }
    val selectedStop = selected?.takeIf { editable && ride != null && it in ride.stops.indices }
    // Pins stand on their point (bottom anchor): a tap counts on the drawn pin, at any zoom,
    // not only on the ground point beneath it.
    fun <T> pinAtTap(point: LatLon?, items: List<T>, at: (T) -> LatLon, pin: DpSize): T? {
        val viewport = state.viewport ?: return null
        val tapped = point?.let { viewport.screenLocationFromPosition(Position(longitude = it.lon, latitude = it.lat)) } ?: return null
        val slop = 8f
        return items.mapNotNull { item ->
            val p = at(item)
            val screen = viewport.screenLocationFromPosition(Position(longitude = p.lon, latitude = p.lat)) ?: return@mapNotNull null
            val dx = tapped.x.value - screen.x.value
            val dy = tapped.y.value - (screen.y.value - pin.height.value / 2)
            val inside = kotlin.math.abs(dx) <= pin.width.value / 2 + slop && kotlin.math.abs(dy) <= pin.height.value / 2 + slop
            if (inside) (dx * dx + dy * dy) to item else null
        }.minByOrNull { it.first }?.second
    }
    fun cameraAtTap(point: LatLon?): SpeedCamera? =
        pinAtTap(point, roadNotes?.cameras.orEmpty().map { it.camera }, { it.point }, DpSize(36.dp, 44.dp))
    fun conditionAtTap(point: LatLon?): RoadConditionItem.Report? =
        pinAtTap(point, conditionItems.filterIsInstance<RoadConditionItem.Report>(), { LatLon(it.onRide.condition.lat, it.onRide.condition.lon) }, RoadConditionPinSize)
    fun ztlAtTap(point: LatLon): Ztl? {
        val zoom = state.cameraPosition.zoom
        if (!showZtl || allZtl.isEmpty() || zoom < ZtlMap.MIN_ZOOM) return null
        return ZtlMap.at(allZtl, point, ZtlMap.TAP_SLOP_DP * ZtlMap.metresPerPoint(zoom, point.lat))
    }
    // Undo for the stop edits of a saved or imported ride (#104); planning has its own in the draft.
    val stopUndo = remember { StopUndoStack() }
    var editCount by remember { mutableStateOf(0) }
    LaunchedEffect(rides.stopsEdited, plan != null) { if (!rides.stopsEdited || plan != null) stopUndo.clear() }
    fun edit(change: (Ride) -> Ride) {
        val current = rides.ride ?: return
        val fresh = change(current)
        if (fresh === current) return
        stopUndo.record(current.stops, fresh.stops)
        editCount++
        rides.stopsEdited = true
        routeActions?.editStops?.invoke(fresh)
    }
    // Planning (#33): every change goes through the draft (so it can be undone) and is routed again.
    fun replan(change: (PlanDraft) -> PlanDraft) {
        val old = rides.plan ?: return
        val fresh = change(old)
        if (fresh == old) return
        rides.plan = fresh
        if (fresh.stops != old.stops) routeActions?.editStops?.invoke(fresh.ride())
    }
    val addStop: ((LatLon) -> Unit)? = when {
            rides.choosingPhotoSpot -> null
            !editable -> null
            plan != null && rides.loop != null -> ({ point -> selected = null; if (rides.loop?.searching != true) replan { it.withStart(point) } })
            plan != null -> ({ point -> selected = null; if (!placeSearching) replan { it.withTap(point) } })
            else -> ({ point -> selected = null; edit { it.withStopAdded(point) } })
    }
    val interactions = rememberStopInteractions(
        onAdd = addStop,
        onTapMap = { point ->
            val tappedCamera = cameraAtTap(point)
            when {
                rides.choosingPhotoSpot && point != null -> { rides.photoSpotCoordinate = point; rides.choosingPhotoSpot = false; true }
                tappedCamera != null -> { selectedCamera = tappedCamera; selected = null; true }
                conditionAtTap(point) != null -> { selectedCondition = conditionAtTap(point)?.conditionKey; selected = null; true }
                selected != null -> { selected = null; true }
                point != null && rides.plan == null && store != null &&
                    pinAtTap(point, store.data.visiblePhotoSpots(), { it.point }, DpSize(48.dp, 56.dp))
                        .also { selectedPhotoSpot = it } != null -> true
                // A tap inside a ZTL explains the amber line (long press still adds a stop there).
                point != null && rides.plan == null -> {
                    selectedZtl = ztlAtTap(point)
                    // No ZTL here: a low-emission zone under the tap, information only.
                    selectedLez = if (selectedZtl == null && showLez && state.cameraPosition.zoom >= ZtlMap.MIN_ZOOM) ZtlMap.lezAt(allLez, point) else null
                    selectedZtl != null || selectedLez != null
                }
                // Setting up a loop (#168): a tap moves its start.
                rides.plan != null && rides.loop != null && point != null -> { if (rides.loop?.searching != true) replan { it.withStart(point) }; true }
                rides.plan != null && point != null && routeActions != null -> { if (!placeSearching) replan { it.withTap(point) }; true }
                else -> false
            }
        },
    )
    val scope = rememberCoroutineScope()
    var locating by remember { mutableStateOf(false) }
    var locateFailed by remember { mutableStateOf(false) }
    var exploreFailed by remember { mutableStateOf(false) }
    // Location is off or refused for good (#846): the dialog that sends the rider to the right settings.
    var locationGate by remember { mutableStateOf<LocationGate?>(null) }
    var waitingForLocationSettings by remember { mutableStateOf(false) }
    fun locateMe() {
        val nav = navigation ?: return
        exploreLocating = true
        scope.launch {
            // The permission just given may leave the phone's location switch off: say so, no endless search.
            val ask = store?.data?.settings?.askToTurnOnLocation != false
            if (!nav.locationGranted()) {
                // One explicit request only: asking again inside currentPosition() would make a second refusal permanent.
                if (!nav.requestLocation()) {
                    exploreLocating = false
                    if (ask && nav.locationPermissionBlocked()) locationGate = LocationGate.PERMISSION_BLOCKED else exploreFailed = true
                    return@launch
                }
                if (!nav.locationServicesOn() && ask) {
                    exploreLocating = false
                    locationGate = LocationGate.SERVICES_OFF
                    return@launch
                }
            }
            val here = nav.currentPosition()
            exploreLocating = false
            if (here == null) exploreFailed = true else { me = here; state.flyTo(here) }
        }
    }
    // Back from the settings with everything on: centre on the position without another tap.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, navigation) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && waitingForLocationSettings) {
                waitingForLocationSettings = false
                val nav = navigation
                if (nav != null && !exploreLocating && nav.locationGranted() && nav.locationServicesOn()) locateMe()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    locationGate?.let { gate ->
        val nav = navigation
        LocationGateDialog(
            blocked = gate == LocationGate.PERMISSION_BLOCKED,
            onNotNow = { locationGate = null },
            onConfirm = {
                locationGate = null
                // Only a page that really opened is waited for: a later unrelated resume must not move the camera.
                waitingForLocationSettings = (if (gate == LocationGate.PERMISSION_BLOCKED) nav?.openAppSettings() else nav?.openLocationSettings()) == true
            },
        )
    }
    var planSheet by remember { mutableStateOf(0.dp) }
    var loopJob by remember { mutableStateOf<Job?>(null) }
    // Loops answer one start and one riding mode: a change sends the rider back to the form.
    LaunchedEffect(loopStart, rides.options) {
        if (rides.loop?.searching == true) loopJob?.cancel()
        rides.loop = rides.loop?.reset()
    }
    LaunchedEffect(loopFound?.start, loopFound?.loops) {
        val found = loopFound ?: return@LaunchedEffect
        if (found.loops.isNotEmpty()) state.fitLoops(found, PaddingValues(32.dp))
    }
    fun findLoops(setup: LoopSetup) {
        val find = routeActions?.findLoops ?: return
        val from = rides.plan?.points?.firstOrNull() ?: return
        loopJob?.cancel()
        rides.loop = setup.copy(phase = LoopSetup.Phase.Searching())
        loopJob = scope.launch {
            val outcome = find(from, setup.target, setup.turn) { done ->
                scope.launch { rides.loop?.takeIf { it.searching }?.let { rides.loop = it.copy(phase = LoopSetup.Phase.Searching(done)) } }
            }
            rides.loop?.takeIf { it.searching }?.let { rides.loop = it.withOutcome(from, outcome) }
        }
    }

    val sheet = rememberStandardBottomSheetState(
        initialValue = if (rides.panelOpen) SheetValue.Expanded else SheetValue.PartiallyExpanded,
    )
    val scaffold = rememberBottomSheetScaffoldState(sheet)
    fun undoStopEdit() {
        val current = rides.ride ?: return
        val back = stopUndo.undo(current.stops) ?: return
        selected = null
        rides.stopsEdited = true
        routeActions?.editStops?.invoke(current.withStopsRestored(back))
    }
    val stopRemovedMessage = stringResource(Res.string.stop_removed)
    val undoLabel = stringResource(Res.string.snack_undo)
    fun removeStop(index: Int) {
        selected = null
        if (plan != null) { replan { it.withRemoved(index) }; return }
        val before = rides.ride
        edit { it.withStopRemoved(index) }
        if (before == null || !before.stopsEditable || !before.canRemoveStop) return
        val token = editCount
        scope.launch {
            scaffold.snackbarHostState.currentSnackbarData?.dismiss()
            if (scaffold.snackbarHostState.showSnackbar(stopRemovedMessage, undoLabel, withDismissAction = false, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed && editCount == token) undoStopEdit()
        }
    }
    // "Add to the ride": the days and the fuel stops together, as normal stops, with one undo (the snackbar).
    val planAddedMessage = stringResource(Res.string.ride_plan_added)
    val dayEndPlaceholder = stringResource(Res.string.ride_plan_day_end_name, "{day}")
    fun undoPlanAdd(before: io.github.nanunic9379.rideplan.ride.Ride) {
        val current = rides.ride ?: return
        selected = null
        rides.stopsEdited = true
        if (current.stops == before.stops) { rides.ride = current.copy(dayCap = before.dayCap); return }
        val back = stopUndo.undo(current.stops) ?: before.stops
        routeActions?.editStops?.invoke(current.withStopsRestored(back).copy(dayCap = before.dayCap))
    }
    fun addPlan() {
        val before = rides.ride ?: return
        // The days as the plan shows them: the proposed cap and the day ends the fuel and cold layers moved.
        // Days of a proposed split, or kept as a cap while fuel stops are added, are written as overnight stops (#894): they survive the road being routed again.
        val withDays = io.github.nanunic9379.rideplan.ride.PlanDays.forTap(
            before, plannedDays, planProposal?.cap, fuelPlan.suggested.isNotEmpty(), planInputs.towns,
        ) { d -> dayEndPlaceholder.replace("{day}", d.toString()) }
        val fresh = io.github.nanunic9379.rideplan.route.RidePlanApply.apply(before, withDays, fuelPlan.suggested.map { it.station.station })
        if (fresh == before) return
        planSheetOpen = false
        planNotNow = true
        if (fresh.stops == before.stops) rides.ride = fresh
        else edit { fresh }
        scope.launch {
            scaffold.snackbarHostState.currentSnackbarData?.dismiss()
            if (scaffold.snackbarHostState.showSnackbar(planAddedMessage, undoLabel, withDismissAction = false, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) undoPlanAdd(before)
        }
    }
    // "Move the end" of a day: that stop (or a new one in that town) becomes the overnight; one undo, as for "Add to the ride".
    val endMovedMessage = stringResource(Res.string.ride_plan_end_moved)
    fun moveEnd(planned: io.github.nanunic9379.rideplan.ride.PlannedDays, day: Int, to: io.github.nanunic9379.rideplan.ride.DayMoves.Candidate) {
        val before = rides.ride ?: return
        val fresh = io.github.nanunic9379.rideplan.ride.PlanDays.moved(planned, day, to)
        if (fresh == before) return
        planNotNow = true
        if (fresh.stops == before.stops) rides.ride = fresh
        else edit { fresh }
        scope.launch {
            scaffold.snackbarHostState.currentSnackbarData?.dismiss()
            if (scaffold.snackbarHostState.showSnackbar(endMovedMessage, undoLabel, withDismissAction = false, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) undoPlanAdd(before)
        }
    }
    val canAddPlan = ride != null && routeActions != null && plan == null && ride.stopsEditable && rides.route == RouteState.Idle &&
        (fuelPlan.suggested.isNotEmpty() || planProposal != null || (plannedDays != null && plannedDays.ride.stops != ride.stops))
    val density = LocalDensity.current
    val navBar = if (tabs) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // Height of the sheet header, measured: the collapsed sheet shows exactly that.
    var header by remember { mutableStateOf(0.dp) }
    // While planning the ride sheet stays away: the plan has its own sheet (#33).
    val rideSheet = ride != null && plan == null
    val peek = if (!rideSheet) 0.dp else DragHandleHeight + header + navBar

    // Sheet <-> state, both ways: the platform opens a new ride expanded, the user drags it.
    LaunchedEffect(rides.panelOpen, rideSheet) {
        if (!rideSheet) return@LaunchedEffect
        if (rides.panelOpen) sheet.expand() else sheet.partialExpand()
    }
    LaunchedEffect(sheet) {
        snapshotFlow { sheet.currentValue }.collect { if (rides.ride != null && rides.plan == null) rides.panelOpen = it == SheetValue.Expanded }
    }

    // What the road needs without signal is fetched by itself once navigation starts (#521).
    val navigate = { rides.navDay = null; rides.navigating = true }
    // "Take me there" (#401): once the road to the pin is ready, keep it as a ride and navigate.
    LaunchedEffect(ride, rides.route, rides.plan, rides.pendingTripName) {
        val name = rides.pendingTripName ?: return@LaunchedEffect
        val step = io.github.nanunic9379.rideplan.live.PendingTrip.step(
            pending = true,
            hasPlan = rides.plan != null,
            hasRide = rides.ride != null,
            straightLines = rides.ride?.straightLines ?: true,
            route = rides.route,
        )
        when (step) {
            io.github.nanunic9379.rideplan.live.PendingTrip.Step.NAVIGATE -> {
                rides.pendingTripName = null
                rides.finishPlan(name)
                navigate()
            }
            io.github.nanunic9379.rideplan.live.PendingTrip.Step.WAIT, io.github.nanunic9379.rideplan.live.PendingTrip.Step.NONE -> Unit
            else -> {
                rides.pendingTripName = null
                rides.quickTrip = false
                // Done pressed by hand keeps "Go there" sharing for the navigation that follows (#974).
                if (io.github.nanunic9379.rideplan.live.PendingTrip.dropsSharing(step)) rides.goThere = null
            }
        }
    }

    // "Take me to the start" (#402) and its continuation: navigation begins once the road is ready.
    LaunchedEffect(rides.navigateWhenRouted, ride, rides.route) {
        if (rides.navigateWhenRouted && ride != null && !ride.straightLines && rides.route == io.github.nanunic9379.rideplan.route.RouteState.Idle) {
            rides.navigateWhenRouted = false
            rides.navigating = true
        }
    }

    // A place another app opened in RidePlan (#699): the way to it from here, planned like "Take me
    // there" (#401). The rider then taps "Done" and "Navigate" as for any other plan: no new screen.
    val incoming = rides.incoming
    LaunchedEffect(incoming) {
        val destination = incoming ?: return@LaunchedEffect
        rides.incoming = null
        if (routeActions == null) return@LaunchedEffect
        fun fail(error: io.github.nanunic9379.rideplan.ride.ImportError) {
            rides.error = io.github.nanunic9379.rideplan.ride.ImportException(error)
        }
        // A plan with several stops is work in progress: it is never replaced by a link from outside.
        if ((rides.plan?.points?.size ?: 0) > 1) return@LaunchedEffect fail(io.github.nanunic9379.rideplan.ride.ImportError.DESTINATION_BUSY)
        val target: Pair<LatLon, String?> = when (destination) {
            is io.github.nanunic9379.rideplan.ride.ExternalDestination.Place -> destination.point to destination.label
            is io.github.nanunic9379.rideplan.ride.ExternalDestination.Address -> {
                // An address needs the phone's online place search, only when the rider allows it and there is signal.
                val search = routeActions.searchPlaces?.takeIf { store?.data?.settings?.onlinePlaceSearch != false }
                val offline = online?.let { withTimeoutOrNull(500) { it.first() } } == false
                if (search == null || offline) return@LaunchedEffect fail(io.github.nanunic9379.rideplan.ride.ImportError.DESTINATION_NEEDS_NETWORK)
                val results = try {
                    search(destination.query)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    return@LaunchedEffect fail(io.github.nanunic9379.rideplan.ride.ImportError.DESTINATION_NEEDS_NETWORK)
                }
                val found = results.firstOrNull()
                    ?: return@LaunchedEffect fail(io.github.nanunic9379.rideplan.ride.ImportError.DESTINATION_NOT_FOUND)
                found.point to found.name
            }
            // Short links are opened by the phone before they reach the map.
            is io.github.nanunic9379.rideplan.ride.ExternalDestination.ShortLink -> return@LaunchedEffect
        }
        val here = me ?: lastKnownPosition() ?: navigation?.currentPosition()
            ?: return@LaunchedEffect fail(io.github.nanunic9379.rideplan.ride.ImportError.DESTINATION_NO_POSITION)
        me = here
        rides.error = null
        rides.startPlan(here)
        replan { it.withPlace(target.second.orEmpty(), target.first) }
        state.flyTo(target.first)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = maxHeight
        // Frame the ride in the part of the map left visible by the sheet, once the sheet has settled.
        // After an edit on the map the camera stays where the rider is working.
        LaunchedEffect(ride, rides.panelOpen, peek, rides.focusDay) {
            if (ride == null || rides.stopsEdited) return@LaunchedEffect
            val wanted = if (rides.panelOpen) SheetValue.Expanded else SheetValue.PartiallyExpanded
            snapshotFlow { sheet.currentValue == wanted && !sheet.isAnimationRunning }.first { it }
            val sheetTop = runCatching { with(density) { sheet.requireOffset().toDp() } }.getOrDefault(screen - peek)
            val covered = (screen - sheetTop).coerceAtLeast(peek)
            // The map viewport already excludes the top bar and the peek (viewportInsets below):
            // the fit padding only adds what the expanded sheet covers on top of that.
            // A day of the Ride plan looked at (#821): the map frames that day's road until the plan is closed.
            val shown = rides.focusDay?.let { d -> io.github.nanunic9379.rideplan.ride.PlanDays.slice(ride, d, rides.planTowns) } ?: ride
            state.fitRide(shown, PaddingValues(start = 32.dp, end = 32.dp, top = 16.dp, bottom = (covered - peek).coerceAtLeast(0.dp) + 24.dp))
        }
        BottomSheetScaffold(
            scaffoldState = scaffold,
            sheetPeekHeight = peek,
            sheetSwipeEnabled = rideSheet,
            sheetDragHandle = if (rideSheet) ({ BottomSheetDefaults.DragHandle() }) else null,
            sheetContent = {
                if (ride != null && rideSheet) {
                    RideSheet(
                        rides,
                        importActions,
                        routeActions,
                        onNavigate = if (navigation != null) navigate else null,
                        bike = store?.data?.bikeFor(ride),
                        bikes = store?.data?.bikes.orEmpty(),
                        fuelCost = store?.let { st ->
                            val cfg = st.data.settings
                            io.github.nanunic9379.rideplan.ride.FuelCostSettings(cfg.fuelEstimate, cfg.fuelPricePerLitre, prices, cheapFuel = cfg.cheapFuel && cfg.autoPrices) { on, price ->
                                st.update { it.copy(settings = it.settings.copy(fuelEstimate = on, fuelPricePerLitre = price)) }
                            }
                        },
                        maxBodyHeight = screen * 0.5f,
                        onHeaderHeight = { header = it },
                        groups = if (store != null) rideGroups else null,
                        nickname = store?.data?.profile?.name.orEmpty(),
                        identity = shareIdentity,
                        tollEstimate = store?.data?.settings?.tollEstimate != false,
                        onTollEstimate = store?.let { s -> { on: Boolean -> s.update { it.copy(settings = it.settings.copy(tollEstimate = on)) } } },
                        routeDiffWarning = store?.data?.settings?.routeDiffWarning != false,
                        onRouteDiffWarning = store?.let { s -> { on: Boolean -> s.update { it.copy(settings = it.settings.copy(routeDiffWarning = on)) } } },
                        tollRates = prices.tolls,
                        sunsetWarnings = store?.data?.settings?.sunsetWarnings == true,
                        darkLeadMinutes = store?.data?.settings?.darkLeadMinutes ?: 0,
                        onKeep = store?.data?.rides?.firstOrNull { it.id == rides.savedId }?.takeIf { it.received != null }
                            ?.let { saved -> { store.update { d -> d.keep(saved.id) } } },
                        // A ride the phone recorded (#391) is a GPX of two unnamed ends, born with its
                        // outing: its first outing carries the track (#526). savedAt moves on a
                        // rename, so the first outing is the mark, not the save time.
                        roadConditions = conditionsInput,
                        ridePlan = if (planNotNow || planWaits || (!fuelPlan.needed && planProposal == null)) null
                        else RidePlanInput(fuelPlan, planProposal, if (canAddPlan) ({ addPlan() }) else null, { planSheetOpen = true }, { planNotNow = true }),
                        ztl = ZtlPlanning(
                            vehicle = ztlVehicle,
                            warn = store?.data?.settings?.ztlPlanning != false,
                            avoidOffered = store?.data?.settings?.ztlAvoidOffered != false,
                            trustSeen = store?.data?.settings?.ztlTrustSeen != false,
                            onAvoidOffer = { accepted ->
                                store?.update { it.copy(settings = it.settings.copy(ztlAvoidOffered = true)) }
                                // "Always avoid": the switch of the route options, for this ride and the next ones.
                                if (accepted) routeActions?.applyRideSettings(rides.options.copy(avoidZtl = true), ride.bikeId, true)
                            },
                            onTrustSeen = { store?.update { it.copy(settings = it.settings.copy(ztlTrustSeen = true)) } },
                            dataDate = roadZones.date,
                        ),
                        recorded = store?.let { st ->
                            val saved = st.data.rides.firstOrNull { it.id == rides.savedId }
                                ?.takeIf { s -> ride.source == io.github.nanunic9379.rideplan.ride.Ride.Source.GPX && s.stops.size == 2 && s.stops.all { it.name == null } }
                            val track = saved?.ridden?.minOrNull()?.let { first -> st.data.track(saved.id, first) }
                            if (saved == null || track == null) null
                            else io.github.nanunic9379.rideplan.ride.RecordedRide(
                                km = track.summary.km,
                                movingS = track.summary.movingS,
                                averageKmh = track.summary.averageKmh,
                                onStats = {
                                    rides.goHome()
                                    rides.open(Dest.Outing(saved.id, track.day))
                                },
                                onRename = { name -> rides.ride = rides.ride?.copy(name = name.trim().ifEmpty { null }) },
                                onRidden = { day -> st.update { it.markRidden(saved.id, day) } },
                            )
                        },
                        saved = {
                            if (store != null) {
                                SavedRow(store, rides.savedId, rides.ride?.name) { name ->
                                    rides.ride = rides.ride?.copy(name = name.trim().ifEmpty { null })
                                }
                            }
                        },
                        zones = store?.data?.privateZones.orEmpty(),
                        gpxMode = store?.data?.settings?.gpxMode ?: io.github.nanunic9379.rideplan.ride.GpxMode.BOTH,
                        onGpxMode = { mode -> store?.update { it.copy(settings = it.settings.copy(gpxMode = mode)) } },
                        offerExistingGroups = store?.data?.settings?.offerExistingGroups == true,
                        lastGroupId = store?.data?.settings?.lastShareGroupId.orEmpty(),
                        onGroupUsed = { id -> store?.editSettings { copy(lastShareGroupId = id) } },
                    )
                }
            },
        ) { _ ->
            val showFab = ride == null && importActions != null && !rides.busy
            // While a photo spot is being picked, only the map and its hint answer touches (#300).
            val picking = rides.choosingPhotoSpot
            // The Explore top (#500): the "Where to?" pill, and under it the saved places.
            val exploreChrome = showFab && !picking && store != null && routeActions != null
            // The main action of the empty map: plan a ride from where the rider is.
            fun startPlanning() {
                val here = me ?: lastKnownPosition()
                if (here != null) {
                    rides.startPlan(here)
                } else if (navigation != null && !exploreLocating) {
                    exploreLocating = true
                    exploreFailed = false
                    scope.launch {
                        val fix = navigation.currentPosition()
                        exploreLocating = false
                        if (fix == null) {
                            exploreFailed = true
                            rides.startPlan()
                        } else {
                            me = fix
                            state.flyTo(fix)
                            rides.startPlan(fix)
                        }
                    }
                } else {
                    rides.startPlan()
                }
            }
            Box(Modifier.fillMaxSize()) {
                // A long press is not available to TalkBack: the same add is offered as an action at the map centre (#117).
                val addAtCentreLabel = stringResource(Res.string.map_add_stop_centre)
                MaplibreMap(
                    modifier = Modifier.fillMaxSize().then(
                        if (addStop == null) Modifier
                        else Modifier.semantics { customActions = listOf(CustomAccessibilityAction(addAtCentreLabel) { addStop(LatLon(centre.lat, centre.lon)); true }) },
                    ),
                    state = state,
                    interactions = interactions,
                    // Scale bar and attribution stay clear of the back button and of the sheet.
                    viewportInsets = PaddingValues(
                        // While planning the top bar sits above the map: stops stay below it (#300).
                        top = statusBar + when {
                            plan != null -> PlanTopHeight
                            exploreChrome -> ExploreTopHeight
                            else -> TopBarHeight
                        },
                        bottom = when {
                            plan != null -> planSheet
                            ride != null -> peek
                            showFab -> navBar + FabHeight
                            else -> navBar
                        },
                    ),
                ) {
                    include(CompactMapOverlay)
                    if (editable && ride != null) {
                        StopHandles(
                            ride.stops,
                            selectedStop,
                            state,
                            onSelect = { selected = it },
                            onMove = { i, point ->
                                selected = i
                                if (plan != null) replan { it.withMoved(i, point) } else edit { it.withStopMoved(i, point) }
                            },
                        )
                    }
                }
                StatusBarScrim()
                Column(
                    Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (plan != null && !rides.quickTrip) {
                        PlanTopBar(
                            plan,
                            onBack = { if (!rides.askBeforeLeavingPlan()) { routeActions?.cancel?.invoke(); rides.goHome() } },
                            onUndo = { selected = null; replan { it.undone() } },
                            onSearching = { placeSearching = it },
                            // Online only for what the phone cannot find, and only while the rider leaves it on (#90).
                            searchPlaces = routeActions?.searchPlaces?.takeIf { store?.data?.settings?.onlinePlaceSearch != false },
                            onPlaceSelected = { place ->
                                if (rides.loop != null) replan { it.withStart(place.point, place.name) }
                                else replan { it.withPlaceAtBest(place.name, place.point) }
                                scope.launch { state.flyTo(place.point) }
                            },
                            // Nearest to the last stop, or to the middle of the map, first (#90).
                            searchOffline = routeActions?.searchPlacesOffline?.let { offline ->
                                { query: String ->
                                    val near = plan.points.lastOrNull() ?: state.cameraPosition.center.let { runCatching { LatLon(it.latitude, it.longitude) }.getOrNull() }
                                    offline(query, near)
                                }
                            },
                        )
                    } else if (store != null && !tabs) {
                        HomeButton(onClick = { routeActions?.cancel?.invoke(); rides.goHome() })
                    }
                    if (exploreChrome && store != null) {
                        ExploreSearchPill(store.data.profile, onClick = { startPlanning() }, onProfile = { rides.tab(io.github.nanunic9379.rideplan.ride.Page.YOU) })
                        if (store.data.settings.quickPlaces && navigation != null) {
                            // "Go to" a saved place (#170): the fastest road from here, started in one tap.
                            QuickPlacesRow(
                                QuickTrip.row(store.data.places, true),
                                enabled = rides.quickRequest == null,
                                onGo = { place -> rides.goTo(place) },
                                // The whole list, with its icons, is on the Saved places page.
                                onAll = { rides.tab(Page.YOU); rides.open(Dest.Places) },
                            )
                        }
                    }
                    // Without signal the map shows only what the phone already holds (#99).
                    val isOnline by (online ?: remember { kotlinx.coroutines.flow.flowOf<Boolean?>(null) }).collectAsState(null)
                    if ((plan != null || exploreChrome) && OfflineMapNotice.shows(isOnline, store?.data?.settings?.offlineMapNotice != false)) {
                        OfflineMapNoticeChip(Modifier.fillMaxWidth())
                    }
                    if (oldRouteView != null && updatedSaved != null && store != null) {
                        io.github.nanunic9379.rideplan.ride.OldRouteBanner(
                            oldRouteView,
                            onHide = { store.update { it.hideOldRoute(updatedSaved.id) } },
                        )
                    }
                    ImportStatus(rides)
                }
                // The riders of the group on the ride map (#200): their switch, where they appear.
                if (groupRide && selectedStop == null && store != null) {
                    io.github.nanunic9379.rideplan.live.FriendsMapToggle(
                        on = friendsOnMap,
                        riders = friends?.friends?.size ?: 0,
                        onToggle = { store.update { it.copy(settings = it.settings.copy(friendsOnRideMap = !friendsOnMap)) } },
                        modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
                    )
                    // Sharing the position with this group outside a ride (#617), under the riders' switch.
                    val savedRide = store.data.rides.firstOrNull { it.id == rides.savedId }
                    val rideGroup = savedRide?.let { rideGroups?.groupFor(it.id) }
                    if (savedRide != null && rideGroup != null) {
                        io.github.nanunic9379.rideplan.live.RoomShareMapButton(
                            roomShare, store.data.settings, rideGroup.groupId, rideGroup.name.ifBlank { io.github.nanunic9379.rideplan.profile.title(savedRide) },
                            onExplained = { store.update { it.copy(settings = it.settings.copy(roomShareExplained = true)) } },
                            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 12.dp + Touch.Glove + 8.dp, end = 12.dp),
                        )
                    }
                }
                if (ride != null && selectedStop != null) {
                    StopToolbar(
                        ride,
                        selectedStop,
                        onReorder = { from, to ->
                            selected = to
                            if (plan != null) replan { it.withReordered(from, to) } else edit { it.withStopReordered(from, to) }
                        },
                        onRemove = { i -> removeStop(i) },
                        onStopHere = { i, stop ->
                            if (plan != null) replan { it.withStopHere(i, stop) } else edit { it.withStopHere(i, stop) }
                        },
                        onUndo = if (plan == null && stopUndo.canUndo) ({ undoStopEdit() }) else null,
                        onDone = { selected = null },
                        // While planning the toolbar goes under the top bar and the mode chips.
                        modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding()
                            .padding(start = 80.dp, top = if (plan != null) PlanTopHeight else 12.dp, end = 12.dp),
                        canRemove = if (plan != null) true else ride.canRemoveStop,
                    )
                }
                selectedCamera?.let { camera -> SpeedCameraInfoDialog(camera) { selectedCamera = null } }
                conditionItems.firstOrNull { it.conditionKey == selectedCondition }?.let { RoadConditionDetailSheet(it, conditionsInput) { selectedCondition = null } }
                selectedZtl?.let { zone -> ZtlSheet(zone, ztlVehicle, roadZones.date) { selectedZtl = null } }
                selectedLez?.let { zone -> LezSheet(zone, roadZones.date) { selectedLez = null } }
                if (plan != null && ride != null && loopSetup != null) {
                    LoopSheet(
                        loopSetup,
                        start = loopStart,
                        onChange = { rides.loop = it },
                        onFind = { findLoops(loopSetup) },
                        onCancel = { loopJob?.cancel(); rides.loop = rides.loop?.reset() },
                        onOther = { findLoops(loopSetup.turned()) },
                        onUse = { loop ->
                            loopJob?.cancel()
                            selected = null
                            rides.loop = null
                            replan { it.withLoop(loop.points) }
                        },
                        onClose = { loopJob?.cancel(); rides.loop = null },
                        modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { planSheet = with(density) { it.height.toDp() } },
                    )
                } else if (plan != null && ride != null && !rides.quickTrip) {
                    PlanSheet(
                        plan,
                        ride,
                        rides.route,
                        routeActions,
                        canLocate = navigation != null,
                        locating = locating,
                        locateFailed = locateFailed,
                        onName = { name -> rides.plan = rides.plan?.withName(name) },
                        onHere = {
                            val platform = navigation
                            if (platform != null) {
                                locating = true
                                locateFailed = false
                                scope.launch {
                                    val here = platform.currentPosition()
                                    locating = false
                                    if (here == null) {
                                        locateFailed = true
                                    } else {
                                        replan { it.withStartHere(here) }
                                        state.flyTo(here)
                                    }
                                }
                            }
                        },
                        onRoundTrip = { replan { it.withRoundTrip() } },
                        onDone = {
                            selected = null
                            val draft = rides.plan
                            if (draft == null) return@PlanSheet
                            scope.launch {
                                val defaultName = if (draft.name.isBlank()) {
                                    resolveRideName?.invoke(draft.points)?.takeIf(String::isNotBlank) ?: plannedRideFallback
                                } else null
                                rides.finishPlan(defaultName)
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { planSheet = with(density) { it.height.toDp() } },
                        onLoop = if (store?.data?.settings?.loopRides != false && routeActions?.findLoops != null) {
                            { selected = null; rides.loop = LoopSetup() }
                        } else null,
                    )
                }
                if (plan != null && ride != null) {
                    if (rides.planLeaving) {
                        PlanLeaveDialog(
                            onKeep = { rides.planLeaving = false },
                            onDiscard = { routeActions?.cancel?.invoke(); rides.goHome() },
                        )
                    }
                }
                if (showFab && !picking && store != null && routeActions != null) {
                    // Explore (#33): the main action on the empty map is planning a ride.
                    ExtendedFloatingActionButton(
                        onClick = { startPlanning() },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        icon = {
                            if (exploreLocating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(AppIcons.Add, contentDescription = null)
                        },
                        text = { Text(stringResource(if (exploreLocating) Res.string.plan_locating else Res.string.plan_title), style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = navBar).padding(16.dp).tourTarget(TourTarget.PLAN).heightIn(min = Touch.Glove),
                    )
                } else if (showFab && !picking && importActions != null) {
                    ImportFab(importActions, Modifier.align(Alignment.BottomEnd).padding(bottom = navBar).padding(16.dp))
                }
                rideToYou.snapshot.chip?.let { chip ->
                    io.github.nanunic9379.rideplan.live.RidingToYouChip(
                        chip, onTap = { ridingFocus = chip.key }, onHide = { rideToYou.hideChip(); ridingFocus = null },
                        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp, start = 12.dp, end = 12.dp),
                    )
                }
                if (rides.choosingPhotoSpot) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp).fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(Res.string.photo_spots_tap_map), Modifier.weight(1f).padding(start = 16.dp, top = 12.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { rides.choosingPhotoSpot = false }, Modifier.padding(horizontal = 4.dp).heightIn(min = Touch.Glove)) {
                                Text(stringResource(Res.string.route_cancel))
                            }
                        }
                    }
                }
                rides.photoSpotCoordinate?.let { point ->
                    // The point stays visible above the card: the map is padded by the card's height (#300).
                    LaunchedEffect(point) {
                        val c = state.cameraPosition
                        state.setCameraPosition(CameraPosition(
                            center = Position(latitude = point.lat, longitude = point.lon),
                            zoom = maxOf(c.zoom, 14.0), bearing = c.bearing, pitch = c.pitch,
                            padding = DpPadding(bottom = 360.dp),
                        ))
                    }
                    DisposableEffect(Unit) {
                        onDispose { state.setCameraPosition(state.cameraPosition.let { CameraPosition(center = it.center, zoom = it.zoom, bearing = it.bearing, pitch = it.pitch) }) }
                    }
                    NewPhotoSpotSheet(point, photoSpotPhotos, onDismiss = { rides.photoSpotCoordinate = null }, modifier = Modifier.align(Alignment.BottomCenter), onSave = { spot ->
                        store?.update { it.savePhotoSpotAndShow(spot) }
                        rides.photoSpotCoordinate = null
                    })
                }
                if (ride == null && !picking && store != null) {
                    // The map layers (#500): one round button over the locate one, above the main action.
                    MapLayersButton(
                        onClick = { layersOpen = true },
                        modifier = Modifier.align(Alignment.BottomEnd)
                            .padding(bottom = navBar + (if (showFab) FabHeight else 0.dp) + (if (navigation != null) Touch.Glove + 16.dp else 0.dp))
                            .padding(16.dp).tourTarget(TourTarget.LAYERS),
                    )
                }
                if (ride == null && !picking && store != null && groupsOn && rideGroups != null && roomShare != null) {
                    // Groups (#835): one more round button over the layers one; it opens the groups shown on the map.
                    io.github.nanunic9379.rideplan.live.MapGroupsButton(
                        onClick = { groupsOpen = true },
                        modifier = Modifier.align(Alignment.BottomEnd)
                            .padding(bottom = navBar + (if (showFab) FabHeight else 0.dp) + (if (navigation != null) Touch.Glove + 16.dp else 0.dp) + Touch.Glove + 16.dp)
                            .padding(16.dp),
                    )
                }
                if (groupsOpen && ride == null && store != null && rideGroups != null) {
                    val all = rideGroups.all()
                    val sharingBy = (groupMembers + offMapMembers).groupBy { it.groupId }
                    io.github.nanunic9379.rideplan.live.GroupsMapSheet(
                        rows = all.map { g ->
                            io.github.nanunic9379.rideplan.live.MapGroupRow(
                                g.groupId, io.github.nanunic9379.rideplan.live.groupTitle(g),
                                sharingBy[g.groupId]?.size ?: 0, g.onMap,
                            )
                        },
                        onToggle = { id, on -> rideGroups.setOnMap(id, on) },
                        onOpenGroups = { groupsOpen = false; rides.tab(Page.YOU); rides.open(io.github.nanunic9379.rideplan.ride.Dest.Groups) },
                        onDismiss = { groupsOpen = false },
                    )
                }
                if (rides.tankSheet && store != null) {
                    io.github.nanunic9379.rideplan.personal.TankSheet(
                        initial = store.data.defaultBike?.tankLitres,
                        onSave = { litres ->
                            store.update(durable = true) { it.withTankLitres(litres) }
                            rides.tankSheet = false
                        },
                        onDismiss = { rides.tankSheet = false },
                    )
                }
                if (layersOpen && ride == null && store != null) {
                    MapLayersSheet(
                        settings = store.data.settings,
                        onSettings = { change ->
                            val before = store.data.settings
                            val after = change(before)
                            store.update { it.copy(settings = change(it.settings)) }
                            // #844: switching a photo layer on with nothing to draw says so, once, with a way to add or manage.
                            PhotoLayerHint.forChange(before, after, store.data.photoSpots)?.let { hint ->
                                // The sheet is modal: close it, or the snackbar and its Manage action sit behind its scrim.
                                layersOpen = false
                                scope.launch {
                                    val message = getString(
                                        when (hint) {
                                            PhotoLayerHint.EMPTY_PHOTO -> Res.string.photo_layer_empty_photo
                                            PhotoLayerHint.EMPTY_PHOTOGRAPHER -> Res.string.photo_layer_empty_photographer
                                            PhotoLayerHint.ALL_OFF_PHOTO -> Res.string.photo_layer_off_photo
                                            PhotoLayerHint.ALL_OFF_PHOTOGRAPHER -> Res.string.photo_layer_off_photographer
                                        },
                                    )
                                    scaffold.snackbarHostState.currentSnackbarData?.dismiss()
                                    if (scaffold.snackbarHostState.showSnackbar(message, getString(Res.string.photo_layer_manage), duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                                        rides.tab(Page.YOU)
                                        rides.open(Dest.PhotoSpots)
                                    }
                                }
                            }
                        },
                        offroad = offroad,
                        onOffroad = { v -> store.update { it.copy(settings = it.settings.copy(offroadOnMap = v)) } },
                        offroadColors = roadColors,
                        zoom = { state.cameraPosition.zoom },
                        onDismiss = { layersOpen = false },
                    )
                }
                if (ride == null && !picking && navigation != null) {
                    // Explore (#40): back to where you are, above the main action.
                    SmallFloatingActionButton(
                        onClick = {
                            if (!exploreLocating) {
                                exploreFailed = false
                                val gate = LocationGate.decide(
                                    navigation.locationGranted(), navigation.locationServicesOn(), navigation.locationPermissionBlocked(),
                                    store?.data?.settings?.askToTurnOnLocation != false,
                                )
                                if (gate == LocationGate.SERVICES_OFF || gate == LocationGate.PERMISSION_BLOCKED) locationGate = gate
                                else locateMe()
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = navBar + (if (showFab) FabHeight else 0.dp)).padding(16.dp).size(Touch.Glove),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        if (exploreLocating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(AppIcons.MyLocation, contentDescription = stringResource(Res.string.explore_locate))
                    }
                    if (exploreFailed) {
                        LaunchedEffect(Unit) { delay(4.seconds); exploreFailed = false }
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.align(Alignment.BottomStart).padding(bottom = navBar).padding(16.dp).padding(end = Touch.Glove + 16.dp),
                        ) {
                            Text(stringResource(Res.string.explore_locate_failed), Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
    // The day framed on the map belongs to the open plan and to this ride only.
    LaunchedEffect(planSheetOpen, rides.savedId, ride?.stops) { if (!planSheetOpen) rides.focusDay = null }
    if (planSheetOpen) io.github.nanunic9379.rideplan.ride.RidePlanSheet(
        fuelPlan, if (canAddPlan) ({ addPlan() }) else null,
        onOpenStop = { planStopSlot = it },
        onDismiss = { planSheetOpen = false; rides.focusDay = null },
        onNotNow = { planNotNow = true; planSheetOpen = false; rides.focusDay = null },
        // Only for days the ride really has (not the proposal), on a routed ride with navigation.
        days = plannedDays?.let { pd -> io.github.nanunic9379.rideplan.ride.PlanDaysInput(
            pd, daysDone = savedDaysDone, dayByDay = dayByDay, onShowDay = { d -> rides.focusDay = d },
        ) { d, c -> moveEnd(pd, d, c) } },
        onGoDay = if (navigation != null && ride != null && !ride.straightLines && Stages.active(ride) && rides.route == RouteState.Idle) ({ d ->
            planSheetOpen = false
            rides.focusDay = null
            rides.navDay = d
            rides.navigating = true
        }) else null,
    )
    planStopSlot?.let { slot ->
        val stop = fuelPlan.stops.firstOrNull { it.slot == slot }
        if (stop == null) planStopSlot = null else io.github.nanunic9379.rideplan.ride.FuelStopSheet(
            stop, fuelPlan.days.size,
            onUse = { other -> planChosen = planChosen + (stop.slot to other.price.id); planStopSlot = null },
            onRemove = { planDismissed = planDismissed + stop.station.price.id; planStopSlot = null },
            onDismiss = { planStopSlot = null },
        )
    }
    selectedPriceId?.let { id ->
        val priced = cheapPricing?.priced?.firstOrNull { it.price.id == id }
        if (priced == null) selectedPriceId = null else {
            val canAdd = ride != null && routeActions != null && rides.plan == null && ride.stopsEditable && rides.route == RouteState.Idle
            io.github.nanunic9379.rideplan.ride.FuelPriceSheet(
                priced, cheapPricing.average, cheapPricing.cheapest?.price?.id == id,
                onAdd = if (canAdd) ({
                    val fresh = ride.withRefuelStop(priced.station)
                    selectedPriceId = null
                    if (fresh !== ride) {
                        rides.stopsEdited = true
                        routeActions?.editStops?.invoke(fresh)
                    }
                }) else null,
                onDismiss = { selectedPriceId = null },
            )
        }
    }
    selectedPin?.let { pin ->
        val kindName = stringResource(
            when (pin.kind) {
                PinKind.FUEL -> Res.string.pin_fuel
                PinKind.CHARGING -> Res.string.pin_charging
                PinKind.VIEWPOINT -> Res.string.pin_viewpoint
                PinKind.SPEED_CAMERA -> Res.string.speed_camera_marker_title
                PinKind.SAVED_PLACE -> Res.string.pin_saved_place
            },
        )
        val here = me ?: lastKnownPosition()
        val away = MapPinInfo.distanceText(here, pin.point, LocalUnits.current, decimalComma())
        if (pin.kind == PinKind.VIEWPOINT) {
            // A viewpoint opens the place sheet (#589): what OpenStreetMap knows, and a photo when it has one.
            val fromRoute = ride?.line?.takeIf { it.size > 1 }?.let {
                io.github.nanunic9379.rideplan.profile.Measures.shortDistance(
                    io.github.nanunic9379.rideplan.log.OutingFacts.distanceToLineM(pin.point, it), LocalUnits.current, decimalComma(),
                )
            }
            PlaceSheet(
                pin, kindName, MapPinInfo.awayText(here, pin.point, LocalUnits.current, decimalComma()), fromRoute,
                fetch = placeFetch,
                onlineOn = store?.data?.settings?.placeDetailsOnline != false,
                onAddStop = if (plan != null) ({
                    selectedPin = null
                    selected = null
                    replan { it.withTap(pin.point) }
                }) else null,
                onTakeMeThere = if (here != null && routeActions != null && navigation != null && rides.plan == null && rides.ride == null) ({
                    selectedPin = null
                    rides.pendingTripName = pin.title ?: kindName
                    rides.startPlan(here)
                    replan { it.withTap(pin.point) }
                }) else null,
                onDismiss = { selectedPin = null },
            )
        } else androidx.compose.material3.AlertDialog(
            onDismissRequest = { selectedPin = null },
            title = { Text(pin.title ?: kindName) },
            text = {
                Column {
                    if (pin.title != null) Text(kindName, style = MaterialTheme.typography.bodyMedium)
                    if (away != null) Text(stringResource(Res.string.pin_distance_away, away), style = MaterialTheme.typography.bodyLarge)
                }
            },
            confirmButton = {
                // Needs a position to route from, and a router to do it.
                if (here != null && routeActions != null && navigation != null && rides.plan == null && rides.ride == null) {
                    androidx.compose.material3.TextButton(onClick = {
                        selectedPin = null
                        rides.pendingTripName = pin.title ?: kindName
                        rides.startPlan(here)
                        replan { it.withTap(pin.point) }
                    }) { Text(stringResource(Res.string.pin_take_me_there)) }
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { selectedPin = null }) { Text(stringResource(Res.string.stop_edit_done)) } },
        )
    }
    // The card of a member tapped on the map (#863): who, how fresh, how far, "Go there" and "Open group". It sends nothing.
    val memberViews = friends?.friends.orEmpty() + groupMembers.map { it.view }
    val groupNames = rideGroups?.all().orEmpty().associate { it.groupId to io.github.nanunic9379.rideplan.live.groupTitle(it) }
    val memberInfo = io.github.nanunic9379.rideplan.live.MemberCard.find(selectedMember, memberViews) { v ->
        val gid = groupMembers.firstOrNull { it.view.id == v.id }?.groupId ?: rideGroupId.takeIf { friends?.friends?.any { f -> f.id == v.id } == true }
        gid?.takeIf { groupsOn && rideGroups != null }?.let { id -> id to groupNames[id] }
    }
    if (memberInfo != null && store?.data?.settings?.memberDetails != false) {
        val here = me ?: lastKnownPosition()
        val target = io.github.nanunic9379.rideplan.live.MemberCard.routeTarget(memberInfo.view)
        // With the switch on, "Go there" also shares with the member's own group and follows them (#974).
        val goThere = io.github.nanunic9379.rideplan.live.GoThere.targetFor(store?.data?.settings?.goThereSharesWithGroup != false, memberInfo)
        io.github.nanunic9379.rideplan.live.MemberCardSheet(
            info = memberInfo,
            onGoThere = if (here != null && routeActions != null && navigation != null && rides.plan == null && rides.ride == null) ({
                selectedMember = null
                rides.pendingTripName = memberInfo.view.nickname
                rides.startPlan(here)
                rides.goThere = goThere
                replan { it.withTap(target) }
            }) else null,
            sharesOnGoThere = goThere != null,
            onOpenGroup = memberInfo.groupId?.let { id -> { selectedMember = null; rides.tab(Page.YOU); rides.open(Dest.GroupDetail(id)) } },
            onDismiss = { selectedMember = null },
        )
    }
    selectedPhotoSpot?.let { spot ->
        // Photographer spots and photo places have their own sheet (#606, #607).
        val point = LatLon(spot.lat, spot.lon)
        val here = me ?: lastKnownPosition()
        PhotoSpotSheet(
            spot,
            away = MapPinInfo.awayText(here, point, LocalUnits.current, decimalComma()),
            fromRoute = ride?.line?.takeIf { it.size > 1 }?.let {
                io.github.nanunic9379.rideplan.profile.Measures.shortDistance(
                    io.github.nanunic9379.rideplan.log.OutingFacts.distanceToLineM(point, it), LocalUnits.current, decimalComma(),
                )
            },
            photos = photoSpotPhotos,
            linkedImages = store?.data?.settings?.photoSpotLinkedImages != false,
            onOpenUrl = openPhotoUrl,
            onAddStop = if (plan != null) ({
                selectedPhotoSpot = null
                selected = null
                replan { it.withTap(point) }
            }) else null,
            onTakeMeThere = if (here != null && routeActions != null && navigation != null && rides.plan == null && rides.ride == null) ({
                selectedPhotoSpot = null
                rides.pendingTripName = spot.name
                rides.startPlan(here)
                replan { it.withTap(point) }
            }) else null,
            onDismiss = { selectedPhotoSpot = null },
        )
    }
}

/** Room taken by the plan's top bar (#33): the stop toolbar goes under it. The riding mode is chosen once, in the ride sheet (#589). */
private val PlanTopHeight: Dp = 84.dp

/** Zoom when "Use my position" moves the map: a few villages around, enough to tap the next stop. */
private const val PLAN_ZOOM = 11.0

/** How often the ride map reads your position again for the distances to the riders (#200). */
private val FRIENDS_FROM_REFRESH = 30.seconds

/** Moves the map to a position at [PLAN_ZOOM] or closer, keeping the current angle and padding. */
private suspend fun MapState.flyTo(here: LatLon) {
    animateCamera(
        CameraUpdate(
            center = Position(latitude = here.lat, longitude = here.lon),
            zoom = maxOf(cameraPosition.zoom, PLAN_ZOOM),
            bearing = cameraPosition.bearing,
            pitch = cameraPosition.pitch,
            padding = cameraPosition.padding,
        ),
        CameraAnimation.Ease(CameraAnimation.Ease.Standard) { duration = 800.milliseconds },
    )
}

/**
 * The fuel stations on the phone around the map (#403), as GeoJSON for the clustered source; null
 * when [load] is off (the rider hid fuel stations) or no list on the phone covers the area. Loaded
 * again only after the map stopped far enough from the last load ([FuelMap.loadCentre]).
 */
@Composable
private fun rememberOfflineFuel(load: (suspend (FuelMap.Area) -> List<FuelStation>?)?, view: MapView): String? {
    var at by remember { mutableStateOf<LatLon?>(null) }
    var json by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(view, load) { at = if (load == null) null else FuelMap.loadCentre(at, LatLon(view.lat, view.lon), view.zoom) }
    LaunchedEffect(at, load) {
        val centre = at
        if (load == null || centre == null) { json = null; return@LaunchedEffect }
        val area = FuelMap.around(centre)
        val stations = runCatching { load(area) }.getOrNull()
        json = stations?.let { withContext(Dispatchers.Default) { FuelMap.featuresJson(FuelMap.nearest(it, centre, area)) } }
    }
    return json
}

/** Your position on the Explore map (#40): the same blue dot as in navigation. */
@Composable
private fun MyPositionLayer(me: LatLon) {
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(pointsJson(listOf(me))))
    CircleLayer(
        id = "explore-me", source = source, color = const(Color(0xFF1A73E8)), radius = const(9.dp),
        strokeColor = const(Color.White), strokeWidth = const(3.dp),
    )
}

/**
 * Saved photographer spots and photo places (#607): two layers with two different markers. A
 * photographer whose time window is over is drawn paler, so what is live stands out.
 */
@Composable
private fun PhotoSpotLayers(spots: List<PhotoSpot>, photos: io.github.nanunic9379.rideplan.personal.PhotoSpotPhotos?, linkedImages: Boolean) {
    val now = Clock.System.now().toEpochMilliseconds()
    val photographers = spots.filter { it.effectiveKind == PhotoSpotKind.PHOTOGRAPHER }
    val live = photographers.filter { it.windowAt(now) != SpotWindow.ENDED }
    val over = photographers.filter { it.windowAt(now) == SpotWindow.ENDED }
    val places = spots.filter { it.effectiveKind == PhotoSpotKind.PHOTO }
    SpotMarkerLayer("photo-spots", places, AppIcons.PhotoSpotMarker, 1f)
    SpotThumbLayers(places, photos, linkedImages)
    SpotMarkerLayer("photographer-spots", live, AppIcons.PhotographerMarker, 1f)
    SpotMarkerLayer("photographer-spots-over", over, AppIcons.PhotographerMarker, 0.45f)
}

@Composable
private fun SpotMarkerLayer(id: String, spots: List<PhotoSpot>, icon: androidx.compose.ui.graphics.vector.ImageVector, opacity: Float) {
    if (spots.isEmpty()) return
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(pointsJson(spots.map { it.point })))
    SymbolLayer(
        id = id,
        source = source,
        iconImage = image(rememberVectorPainter(icon), size = DpSize(48.dp, 56.dp)),
        iconOpacity = const(opacity),
        iconAnchor = const(SymbolAnchor.Bottom),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
    )
}

/** Material drag handle: a 4 dp bar with 22 dp of padding above and below. */
private val DragHandleHeight: Dp = 48.dp

/** Room taken at the bottom of the empty map by the import FAB (56 dp plus margins). */
private val FabHeight: Dp = 88.dp

/** Room taken at the top of the map by the back button (56 dp plus margins). */
private val TopBarHeight: Dp = 80.dp

/** Room taken at the top of the Explore map (#500) by the search pill and the saved places row. */
private val ExploreTopHeight: Dp = 124.dp

/** Starting values of the map. */
object MapDefaults {
    /** OpenFreeMap: OpenStreetMap data, no key, no account. */
    const val STYLE = "https://tiles.openfreemap.org/styles/liberty"
    const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"

    /** Light or dark map: see [io.github.nanunic9379.rideplan.ui.MapDaylight] for which one. */
    fun styleFor(dark: Boolean): String = if (dark) DARK_STYLE else STYLE

    const val START_LAT = 46.0
    const val START_LON = 10.0
    /** Overview: RidePlan is global, no privileged area. */
    const val START_ZOOM = 3.0
}
