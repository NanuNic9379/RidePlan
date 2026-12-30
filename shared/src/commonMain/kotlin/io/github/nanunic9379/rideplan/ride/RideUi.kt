package io.github.nanunic9379.rideplan.ride

import org.maplibre.compose.sources.GeoJsonSource
import org.maplibre.compose.expressions.value.BooleanValue
import org.maplibre.compose.expressions.dsl.switch
import org.maplibre.compose.expressions.dsl.condition
import org.maplibre.compose.expressions.dsl.and
import org.maplibre.compose.expressions.ast.Expression
import androidx.compose.ui.graphics.painter.Painter
import org.maplibre.compose.expressions.dsl.not
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.dsl.eq
import io.github.nanunic9379.rideplan.personal.TourChapter
import io.github.nanunic9379.rideplan.personal.TourTarget
import io.github.nanunic9379.rideplan.personal.tourTarget
import io.github.nanunic9379.rideplan.social.RideGroups
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.card_collapse
import io.github.nanunic9379.rideplan.resources.card_expand
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.err_file_too_big
import io.github.nanunic9379.rideplan.resources.err_file_unreadable
import io.github.nanunic9379.rideplan.resources.err_gpx_empty
import io.github.nanunic9379.rideplan.resources.err_invalid_coords
import io.github.nanunic9379.rideplan.resources.err_kml_empty
import io.github.nanunic9379.rideplan.resources.err_link_broken
import io.github.nanunic9379.rideplan.resources.err_external_links_off
import io.github.nanunic9379.rideplan.resources.err_destination_needs_network
import io.github.nanunic9379.rideplan.resources.err_destination_not_found
import io.github.nanunic9379.rideplan.resources.err_destination_no_position
import io.github.nanunic9379.rideplan.resources.err_destination_busy
import io.github.nanunic9379.rideplan.resources.err_link_names_without_coords
import io.github.nanunic9379.rideplan.resources.err_link_no_route
import io.github.nanunic9379.rideplan.resources.err_link_too_many_redirects
import io.github.nanunic9379.rideplan.resources.err_network
import io.github.nanunic9379.rideplan.resources.err_no_stops
import io.github.nanunic9379.rideplan.resources.err_not_google_maps
import io.github.nanunic9379.rideplan.resources.err_single_place
import io.github.nanunic9379.rideplan.resources.err_stop_without_coords
import io.github.nanunic9379.rideplan.resources.err_unexpected
import io.github.nanunic9379.rideplan.resources.err_unknown_format
import io.github.nanunic9379.rideplan.resources.err_raw_recording
import io.github.nanunic9379.rideplan.resources.err_zip_without_ride
import io.github.nanunic9379.rideplan.resources.import_another
import io.github.nanunic9379.rideplan.resources.import_button
import io.github.nanunic9379.rideplan.resources.import_loading
import io.github.nanunic9379.rideplan.resources.import_open_file
import io.github.nanunic9379.rideplan.resources.import_paste_link
import io.github.nanunic9379.rideplan.resources.link_dialog_help
import io.github.nanunic9379.rideplan.resources.link_dialog_import
import io.github.nanunic9379.rideplan.resources.link_dialog_label
import io.github.nanunic9379.rideplan.resources.link_dialog_paste
import io.github.nanunic9379.rideplan.resources.link_dialog_title
import io.github.nanunic9379.rideplan.resources.ok
import io.github.nanunic9379.rideplan.resources.qr_hint
import io.github.nanunic9379.rideplan.resources.qr_send_link
import io.github.nanunic9379.rideplan.resources.qr_title
import io.github.nanunic9379.rideplan.resources.ride_default_name
import io.github.nanunic9379.rideplan.resources.ride_again
import io.github.nanunic9379.rideplan.resources.ride_go
import io.github.nanunic9379.rideplan.resources.road_data_download_now
import io.github.nanunic9379.rideplan.resources.road_data_missing_later
import io.github.nanunic9379.rideplan.resources.road_data_missing_text
import io.github.nanunic9379.rideplan.resources.road_data_missing_title
import io.github.nanunic9379.rideplan.resources.stats_title
import io.github.nanunic9379.rideplan.resources.ride_saved
import io.github.nanunic9379.rideplan.resources.save
import io.github.nanunic9379.rideplan.resources.ride_km_straight
import io.github.nanunic9379.rideplan.resources.ride_sheet_label
import io.github.nanunic9379.rideplan.resources.ride_source_google
import io.github.nanunic9379.rideplan.resources.ride_source_gpx
import io.github.nanunic9379.rideplan.resources.ride_source_kml
import io.github.nanunic9379.rideplan.resources.ride_source_link
import io.github.nanunic9379.rideplan.resources.ride_source_planned
import io.github.nanunic9379.rideplan.resources.ride_straight_lines_note
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.share_confirm
import io.github.nanunic9379.rideplan.resources.share_gpx_for
import io.github.nanunic9379.rideplan.resources.gpx_mode_both
import io.github.nanunic9379.rideplan.resources.gpx_mode_both_hint
import io.github.nanunic9379.rideplan.resources.gpx_mode_label
import io.github.nanunic9379.rideplan.resources.gpx_mode_route
import io.github.nanunic9379.rideplan.resources.gpx_mode_route_hint
import io.github.nanunic9379.rideplan.resources.gpx_mode_track
import io.github.nanunic9379.rideplan.resources.gpx_mode_track_hint
import io.github.nanunic9379.rideplan.resources.share_gpx
import io.github.nanunic9379.rideplan.resources.share_privacy_note
import io.github.nanunic9379.rideplan.resources.share_qr
import io.github.nanunic9379.rideplan.resources.group_share_with
import io.github.nanunic9379.rideplan.resources.share_qr_for
import io.github.nanunic9379.rideplan.resources.share_qr_deviation
import io.github.nanunic9379.rideplan.resources.share_qr_deviation_far
import io.github.nanunic9379.rideplan.resources.share_title
import io.github.nanunic9379.rideplan.resources.share_trim_ends
import io.github.nanunic9379.rideplan.route.CurvesLoweredNote
import io.github.nanunic9379.rideplan.route.DetourNote
import io.github.nanunic9379.rideplan.route.RoughLayers
import io.github.nanunic9379.rideplan.route.SurfaceNote
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RoutePreset
import io.github.nanunic9379.rideplan.route.optionsKeeping
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.route.RouteSection
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.route.ownOptions
import io.github.nanunic9379.rideplan.route.routable
import io.github.nanunic9379.rideplan.route.routeDoneNote
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Brand
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.expressions.dsl.span
import org.maplibre.compose.expressions.dsl.format
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.asString
import androidx.compose.ui.unit.sp
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.MapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.util.toDpPadding
import org.maplibre.spatialk.geojson.BoundingBox
import kotlin.math.roundToInt

/** Where the user is in the app (#41, #21): the three tabs. The map is also shown when a ride is open. */
enum class Page { HOME, MAP, YOU }

/**
 * The pages of the settings (#516, #896), in the order the list shows them. [ABOUT] is the page of
 * About and updates: it is listed apart, but its rows are searchable like the others.
 */
enum class SettingsSection { RIDING, PLANNING, MAPS, RIDES, GROUPS, PRIVACY, LOOK, ABOUT }

/** The parts of a saved bike with a page of their own (#1043). */
enum class BikeTopic { FUEL, TYRES, DATA, PAPERS }

/** A page opened on top of a tab (#21); back closes it. */
sealed interface Dest {
    data class RideDetail(val id: String) : Dest
    data object EditProfile : Dest
    data object Stats : Dest
    /** A detail of the statistics, one tap below them (#519), for the [period] chosen there. */
    data class StatsDetail(val section: StatsSection, val period: io.github.nanunic9379.rideplan.profile.Period) : Dest
    data object Garage : Dest
    /** A step of adding a bike (#1043); what was answered so far is in [RideScreenState.newBike]. */
    data class AddBike(val step: io.github.nanunic9379.rideplan.personal.AddBikeStep = io.github.nanunic9379.rideplan.personal.AddBikeStep.MODEL) : Dest
    /** A bike of the garage. */
    data class BikePage(val id: String, val topic: BikeTopic? = null) : Dest
    /** The service of a bike (#1043): its interval and the jobs done at it. */
    data class Service(val bikeId: String) : Dest
    /** The service logbook of a bike. */
    data class Logbook(val bikeId: String) : Dest
    /**
     * The two-step form of a logbook entry: [entryId] null = a new one, [task] = the reminder whose
     * "Done" opened it, so its job is already chosen.
     */
    data class LogbookForm(val bikeId: String, val entryId: String? = null, val task: io.github.nanunic9379.rideplan.profile.MaintenanceTask? = null) : Dest
    /** The maintenance list of a bike (#611): how far each item is from its next service. */
    data class MaintenanceList(val bikeId: String) : Dest
    /** What can be added to that list. */
    data class MaintenanceAdd(val bikeId: String) : Dest
    /** The intervals of one item of that list. */
    data class MaintenanceEdit(val bikeId: String, val task: io.github.nanunic9379.rideplan.profile.MaintenanceTask) : Dest
    /** The history of a bike: logbook and official checks in one timeline. */
    data class BikeHistory(val bikeId: String) : Dest
    /** What goes in the PDF of a bike's history, and sharing it. */
    data class BikeHistoryExport(val bikeId: String) : Dest
    /** Writing down what the rider read on an official site. */
    data class OfficialCheck(val bikeId: String, val kind: io.github.nanunic9379.rideplan.profile.OfficialCheckKind) : Dest
    /** One entry of a bike's logbook. */
    data class LogbookEntry(val bikeId: String, val entryId: String) : Dest
    data object Log : Dest
    /**
     * One outing of the log (#299): the recorded road, figures and curves. [focus] asks once to
     * show that curve (its number) on the road, from its sheet (#296 B4).
     */
    data class Outing(val rideId: String, val day: Long, val focus: Int? = null) : Dest
    /** A detail of one outing, one tap below its page (#519): all its figures, curves and lean... */
    data class OutingDetail(val rideId: String, val day: Long, val section: OutingSection) : Dest
    /** The sheet of one curve of an outing (#296 C1-C2), by its number in time order. */
    data class Curve(val rideId: String, val day: Long, val number: Int) : Dest
    data object Zones : Dest
    /** Groups on their own, outside any ride (#835): the list. */
    data object Groups : Dest
    /** A new group (#835): its name and the rider's name in it. */
    data object GroupNew : Dest
    /** One group (#835). [joined]: just joined, say so. [invite]: just made, open its invite. */
    data class GroupDetail(val id: String, val joined: Boolean = false, val invite: Boolean = false) : Dest
    /** Saved places to go to from here (#170). */
    data object Places : Dest
    data object PhotoSpots : Dest
    data object Privacy : Dest
    data object DeleteAll : Dest
    data object Settings : Dest
    /** One group of the settings (#516), opened from the list of groups. */
    data class SettingsGroup(val section: SettingsSection) : Dest
    data object Emergency : Dest
    /** The screens of the Ride Display and what each shows (#641). */
    data object RideLayouts : Dest
    /** The editor of one Ride Display screen (#641). */
    data class RideLayoutEdit(val profile: io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile) : Dest
    data object Language : Dest
    data object MapData : Dest
    data object Info : Dest
    data object Licences : Dest
    /** Public sharing on Nostr (#3, #11). */
    data object Nostr : Dest
    /** Report, mute and hide (#196): the switch and the muted people. */
    data object Moderation : Dest
    /** Back up the key kept on this phone with a password (#96). */
    data object KeySave : Dest
    /** Restore the identity from a saved code (#96). */
    data object KeyRestore : Dest
    /** The key without protection, behind a warning (#96). */
    data object KeyAdvanced : Dest
    /** Track mode (#476): circuits and the track session. */
    data object TrackMode : Dest
    /** Export and import of road condition reports (#739). */
    data object RoadReportData : Dest
    /** Ratings and comments of a shared ride (#194, #195); [id] is the saved ride. */
    data class SharedRide(val id: String) : Dest
}

/** The pages one tap below the statistics (#519). */
/** [HOW_YOU_RIDE] opens on its Technique tab, [HOW_YOU_RIDE_LEAN] on its Lean one (#593). */
enum class StatsSection { FAVOURITES, MONTHS, HOW_YOU_RIDE, HOW_YOU_RIDE_LEAN }

/** The pages one tap below an outing (#519). */
enum class OutingSection { FIGURES, LEAN, CURVES, COMPARE, QUALITY }

/** State of the ride on screen. The platform (file, link) changes it and [App] reads it. */
@Stable
class RideScreenState {
    /** The bike being added (#1043), shared by the steps. */
    var newBike by mutableStateOf(io.github.nanunic9379.rideplan.personal.NewBike())
    /** The tank size sheet, opened by the fuel widget when the tank size is missing (#920). */
    var tankSheet by mutableStateOf(false)
    /** The Rides list needed scrolling when last measured with nothing narrowing it (#845): the magnifier shows. */
    var listOverflows by mutableStateOf(false)
    var ride by mutableStateOf<Ride?>(null)
    var busy by mutableStateOf(false)
    /** Last error; [ImportStatus] picks the translated text. */
    var error by mutableStateOf<Throwable?>(null)
    /** Route calculation of the shown ride (#3). */
    var route by mutableStateOf<RouteState>(RouteState.Idle)
    /** The road found so far while [route] is being calculated, leg by leg (#989): only to look at. */
    var roadSoFar by mutableStateOf<List<List<LatLon>>>(emptyList())
    /** Route preferences (#4); they apply to all rides. A new rider starts on the default mode (#30). */
    var options by mutableStateOf(RidingMode.DEFAULT.options)
    /**
     * The rider's global preferences (#64). [options] follow the ride on screen (a saved ride keeps
     * its own); a new plan starts again from these.
     */
    var defaultOptions by mutableStateOf(RidingMode.DEFAULT.options)
    /** Saves new default options from Settings (#287), set by the platform; the rides on screen keep their own. */
    var setDefaultOptions: (RouteOptions) -> Unit = {}
    /** Route settings the rider saved with a name (#30). */
    var presets by mutableStateOf<List<RoutePreset>>(emptyList())
    var page by mutableStateOf(Page.HOME)
    /** The shown ride is in "Your rides" with this id: every change updates it. */
    var savedId by mutableStateOf<String?>(null)
    /** The saved ride whose finish was just reached (#418): its background road data is released. */
    var arrivedRideId by mutableStateOf<String?>(null)
    /** What the background download says about the road data of the saved ride on screen (#418). */
    var roadData by mutableStateOf<io.github.nanunic9379.rideplan.route.RoadDataStatus?>(null)
    /** Ride sheet expanded (settings) or collapsed to name and km, to see the route. */
    var panelOpen by mutableStateOf(true)
    /** The page open over the ride sheet (#498): options, things to know, days, fuel and tolls...; null = none. */
    private var sheetPageState by mutableStateOf<RidePage?>(null)
    var sheetPage: RidePage?
        get() = sheetPageState
        set(value) {
            // Opening a page is the rider at work on this ride: its mode, bike and days are changed from there.
            if (value != null && value != sheetPageState) riderActions++
            sheetPageState = value
        }
    /** The stops were edited on the map (#2): the camera stops re-framing the ride at every change. */
    private var stopsEditedState by mutableStateOf(false)
    var stopsEdited: Boolean
        get() = stopsEditedState
        set(value) {
            // Every edit of the stops writes true again.
            if (value) riderActions++
            stopsEditedState = value
        }
    /**
     * The imported track as it was before "Recompute on roads" (#76): the ride on screen is routed
     * from it and [undoTrackRecompute] puts it back. Kept only while this ride is on screen.
     */
    var trackOriginal by mutableStateOf<Ride?>(null)
        private set

    /**
     * "Recompute on roads" (#76): [ride]'s track becomes stops around the banned [stretches]; the
     * ride to route is returned and the original is kept for [undoTrackRecompute].
     */
    fun recomputeTrack(ride: Ride, stretches: List<io.github.nanunic9379.rideplan.route.BanStretch>): Ride {
        trackOriginal = ride
        return io.github.nanunic9379.rideplan.route.TrackReroute.ride(ride, stretches)
    }

    /** The original track back, after [recomputeTrack]; null when there is none. */
    fun undoTrackRecompute(): Ride? = trackOriginal.also { trackOriginal = null }
    private var navigatingState by mutableStateOf(false)

    /** "Go day N" of the Ride plan: navigation rides only that day's slice of the ride; null = the whole ride. */
    var navDay by mutableStateOf<Int?>(null)
    /** The day of the Ride plan the rider looks at on the map (#821); null = the whole ride. */
    var focusDay by mutableStateOf<Int?>(null)
    /**
     * What the Ride plan knew about the days of the ride on screen (#829), for "Go day N" in navigation: the towns the
     * day ends were named for ([io.github.nanunic9379.rideplan.ride.DayTowns]) and the rider's pace. Set by the map
     * screen, read where the day's slice of the ride is made, so the plan and the navigation cut the same days.
     */
    var planTowns by mutableStateOf<List<Town>>(emptyList())
    var planPace by mutableStateOf(1.0)
    /**
     * Turn-by-turn navigation of the ride on screen (#5). Starting it ends a track session first
     * (#476), before navigation takes over the GPS and the sensors.
     */
    var navigating: Boolean
        get() = navigatingState
        set(value) {
            if (value && circuitSession?.active == true) circuitSession?.finish()
            if (value && !navigatingState) riderActions++
            navigatingState = value
        }
    /** The track session running or just ended (#476); null when there is none. */
    var circuitSession by mutableStateOf<io.github.nanunic9379.rideplan.track.CircuitSessionRunner?>(null)
    /**
     * "Take me to the start" (#402): the ride on screen is the way from the rider to the first
     * stop of this saved ride. It is not kept in "Your rides"; on arrival the rider is offered the ride.
     */
    var approachTo by mutableStateOf<String?>(null)
    /**
     * "Go there" on a member's card on the map (#974) with sharing on: the navigation that follows
     * shares with this group only and goes to the member like "Go to this rider" (#407). Dropped when navigation ends.
     */
    var goThere by mutableStateOf<io.github.nanunic9379.rideplan.live.GoThereTarget?>(null)
    /** The saved ride that follows the way to its start (#990): once its navigation runs it takes the sharing over. */
    var sharingFor by mutableStateOf<String?>(null)
    /** Navigation starts by itself as soon as the ride on screen has its road. */
    var navigateWhenRouted by mutableStateOf(false)
    /**
     * "Take me there" on a pin (#401), "Go there" on a member (#974) or a photo spot: the name of the trip that
     * starts navigating once its road is ready. Kept here, not in the map screen, because planning switches
     * from the Explore map to the ride map, a new screen that would forget it.
     */
    var pendingTripName by mutableStateOf<String?>(null)
    /** A place another app opened in RidePlan (#699), waiting for the map to plan the way to it. */
    var incoming by mutableStateOf<ExternalDestination?>(null)
    /**
     * Counts what the rider did: a ride or a plan on screen, a tab, a page, navigation, a photo spot.
     * What the app writes by itself (the road arriving, the automatic save) does not count.
     */
    var riderActions = 0
        private set
    /**
     * "Go to" a saved place (#170): the ride on screen is the quick way from the rider to it. It is
     * not kept in "Your rides" and is dropped when navigation ends.
     */
    var quickTrip by mutableStateOf(false)
    /** A saved place the rider asked to go to (#170), waiting for [QuickTripHost] to take it. */
    var quickRequest by mutableStateOf<io.github.nanunic9379.rideplan.profile.SavedPlace?>(null)
    /** [quickRequest] came from outside the app (#755): a widget tile or a launcher shortcut. The trip then waits a few seconds behind a Cancel strip. */
    var quickFromOutside by mutableStateOf(false)
    /** The page a quick trip was asked from: the rider comes back to it when the trip ends. */
    var quickOrigin by mutableStateOf(Page.MAP)
    /** The guided tour (#295) is on screen: from the first-launch offer or from About and updates. */
    var tourOpen by mutableStateOf(false)
    /** The chapter the tour on screen starts at: the basics, or "More features" from About and updates. */
    var tourChapter by mutableStateOf(TourChapter.BASICS)
        private set

    /** Opens the guided tour at [chapter]. */
    fun openTour(chapter: TourChapter = TourChapter.BASICS) {
        tourChapter = chapter
        tourOpen = true
    }
    /** "End navigation?" is on screen (#66): Exit and Back ask before ending. */
    var endNavigationAsked by mutableStateOf(false)
    /**
     * The ride group the opened link invites to (#197): [App] asks whether to join once the ride
     * has its [savedId], then clears it. It is taken off [ride], so it is never saved with it.
     */
    var groupInvite by mutableStateOf<RideGroupKey?>(null)

    /** An invite to a group without a ride was opened or scanned (#835): the card asks whether to join. */
    var groupJoin by mutableStateOf<GroupLink.Invite?>(null)

    /** Several rides arrived in one link or file (#850): the dialog lists them and imports the ticked ones. */
    var bundleIn by mutableStateOf<RideBundle.Received?>(null)
    /**
     * A new ride being planned on the map (#33). [ride] is then the draft's ride, routed after
     * every change, and is not saved until "Done".
     */
    private var planState by mutableStateOf<PlanDraft?>(null)
    var plan: PlanDraft?
        get() = planState
        set(value) {
            if (value != planState) riderActions++
            planState = value
        }
    /** Leaving the plan was asked (back) while it has points: the map asks whether to discard them. */
    var planLeaving by mutableStateOf(false)
    /** The loop generator (#168) is open over the plan: its sheet replaces the plan's one. */
    private var loopState by mutableStateOf<LoopSetup?>(null)
    var loop: LoopSetup?
        get() = loopState
        set(value) {
            // The progress and the outcome of a running search are the app's writes.
            val fromSearch = loopState?.searching == true && value != null && value.phase != LoopSetup.Phase.Setup
            if (value != loopState && !fromSearch) riderActions++
            loopState = value
        }
    /** The map is waiting for one tap to choose a photographer spot. */
    private var choosingPhotoSpotState by mutableStateOf(false)
    var choosingPhotoSpot: Boolean
        get() = choosingPhotoSpotState
        set(value) {
            if (value && !choosingPhotoSpotState) riderActions++
            choosingPhotoSpotState = value
        }
    /** A point selected on the map, ready for its details to be edited. */
    private var photoSpotState by mutableStateOf<LatLon?>(null)
    var photoSpotCoordinate: LatLon?
        get() = photoSpotState
        set(value) {
            if (value != null && value != photoSpotState) riderActions++
            photoSpotState = value
        }

    /** Search, chip, order and filters of the ride list (#21): they stay while you look at a ride. */
    var query by mutableStateOf(io.github.nanunic9379.rideplan.profile.RideQuery())

    /** The rides picked in the Rides list (#614); Back and the tabs end it. */
    var selection by mutableStateOf(io.github.nanunic9379.rideplan.profile.RideSelection())

    /** The groups picked in the Groups list, to leave them together; Back and the tabs end it. */
    var groupSelection by mutableStateOf(io.github.nanunic9379.rideplan.profile.RideSelection())

    /** The bikes picked in the Garage, to delete them together; Back and the tabs end it. */
    var bikeSelection by mutableStateOf(io.github.nanunic9379.rideplan.profile.RideSelection())

    /** Bike and road surface of Month by month and How you ride (#593): one filter for both pages. */
    var statsFilter by mutableStateOf(io.github.nanunic9379.rideplan.profile.HistoryFilter())

    /** Pages opened on top of the current tab, last = on screen (#21). */
    var stack by mutableStateOf<List<Dest>>(emptyList())

    fun open(dest: Dest) { riderActions++; stack = stack + dest }

    /** What is typed in the settings search (#559): only in memory, cleared when Settings closes. */
    var settingsQuery by mutableStateOf("")

    /** The row the search sends the rider to: its settings page scrolls to it and flashes it, once. */
    var settingFocus by mutableStateOf<String?>(null)

    /** Closes the page on top; false when there is none. */
    fun back(): Boolean {
        // Picking groups: Back puts the list back as it was first.
        if (groupSelection.active && stack.lastOrNull() == Dest.Groups) {
            groupSelection = io.github.nanunic9379.rideplan.profile.RideSelection()
            return true
        }
        if (bikeSelection.active && stack.lastOrNull() == Dest.Garage) {
            bikeSelection = io.github.nanunic9379.rideplan.profile.RideSelection()
            return true
        }
        // Picking rides in the list: Back puts the list back as it was first (#614).
        if (selection.active && stack.isEmpty()) {
            selection = io.github.nanunic9379.rideplan.profile.RideSelection()
            return true
        }
        if (stack.isEmpty()) return false
        if (stack.last() == Dest.Settings) settingsQuery = ""
        stack = stack.dropLast(1)
        return true
    }

    /** A tab of the bottom bar: it opens on its first page. */
    fun tab(to: Page) {
        riderActions++
        stack = emptyList()
        selection = io.github.nanunic9379.rideplan.profile.RideSelection()
        groupSelection = io.github.nanunic9379.rideplan.profile.RideSelection()
        bikeSelection = io.github.nanunic9379.rideplan.profile.RideSelection()
        settingsQuery = ""
        choosingPhotoSpot = false
        photoSpotCoordinate = null
        page = to
    }

    val onMap: Boolean get() = ride != null || page == Page.MAP

    /** Ride received by link and not saved yet (#48): no automatic saving. */
    val isPreview: Boolean get() = ride?.source == Ride.Source.RIDEPLAN_LINK && savedId == null

    /**
     * A ride opened while navigating (a link or file from the group chat, #399): it waits here until
     * navigation ends. Showing it at once would end the navigation and throw away what was
     * recorded so far, with no outing.
     */
    var held by mutableStateOf<Result<Ride>?>(null)
        private set

    /** The broken link or file that came after the ride in [held]: told when that ride is shown. */
    private var heldFailure: Throwable? = null

    /**
     * Keeps [result] for when navigation ends. A broken link or file never replaces a ride already
     * waiting; a ride forgets the failures that came before it.
     */
    fun hold(result: Result<Ride>) {
        busy = false
        if (result.isFailure && held?.isSuccess == true) {
            heldFailure = result.exceptionOrNull()
        } else {
            held = result
            heldFailure = null
        }
    }

    /**
     * Once navigation is over, hands what [hold] kept to [open], once. Nothing while navigating,
     * while the navigation that goes on from it waits for its road ([navigateWhenRouted]), or over
     * a plan the rider has begun.
     */
    fun openHeld(open: (Result<Ride>) -> Unit) {
        if (navigating || navigateWhenRouted || hasPlanInProgress) return
        val result = held ?: return
        val failure = heldFailure
        held = null
        heldFailure = null
        open(result)
        // After the ride: showing it clears [error].
        failure?.let { error = it }
    }

    /** The end of a quick trip (#170): it leaves nothing behind. */
    fun endQuickTrip() {
        keepingHeld(::goHome)
        page = quickOrigin
    }

    /** The end of an approach (#402) that goes on with the saved ride [open] shows: it starts once its road is ready. */
    fun continueFromApproach(open: () -> Unit) {
        navigating = false
        keepingHeld(open)
        navigateWhenRouted = true
    }

    /** Runs [change], which goes through [show] or [goHome], without losing what [hold] kept. */
    private fun keepingHeld(change: () -> Unit) {
        val result = held
        val failure = heldFailure
        change()
        held = result
        heldFailure = failure
    }

    /** "Delete all data" (#21): nothing that was waiting comes back. */
    fun dropHeld() {
        held = null
        heldFailure = null
    }

    /**
     * A ride from outside is opened. [cancelRoute] stops the route calculation of the ride on screen,
     * only when another ride replaces it: a broken link or file shows its error and nothing else.
     */
    fun openIncoming(result: Result<Ride>, cancelRoute: () -> Unit) {
        if (result.isSuccess) cancelRoute()
        show(result)
    }

    /** Shows the ride or the error. A new ride is not among the saved ones yet. */
    fun show(result: Result<Ride>) {
        // A broken link or file puts nothing on screen: it is not counted.
        if (result.isSuccess) riderActions++
        busy = false
        // A broken link or file replaces nothing, a waiting ride neither.
        if (result.isSuccess) {
            held = null
            heldFailure = null
        }
        result.onSuccess { groupInvite = it.invite; ride = it.copy(invite = null); trackOriginal = null; sheetPage = null; error = null; route = RouteState.Idle; savedId = null; panelOpen = true; stopsEdited = false; navigating = false; plan = null; planLeaving = false; loop = null; approachTo = null; navigateWhenRouted = false; quickTrip = false }.onFailure { error = it }
    }

    /**
     * "Plan a ride" (#33): an empty map ready for taps. Leaving it goes back to where it was
     * opened from (Rides or the map).
     */
    fun startPlan(start: LatLon? = null) {
        riderActions++
        // When the rider starts from their current position, the next selected point is the
        // destination. With no available fix, keep the original first-tap-sets-start flow.
        val draft = start?.let { PlanDraft().withStartHere(it) } ?: PlanDraft()
        plan = draft
        options = defaultOptions
        planLeaving = false
        loop = null
        ride = draft.ride()
        error = null
        route = RouteState.Idle
        savedId = null
        sheetPage = null
        panelOpen = false
        // The camera stays where the rider taps: no re-framing after every stop.
        stopsEdited = true
        navigating = false
        quickTrip = false
        // Left by a way to a ride's start: a new plan never begins to navigate by itself.
        approachTo = null
        navigateWhenRouted = false
    }

    /**
     * "Go to" a saved place (#170): a plan from [here] to [place] in Fast mode, with the bike rules
     * of the garage. The caller routes the returned draft; the trip is not saved to "Your rides".
     */
    fun startQuickTrip(here: LatLon, place: io.github.nanunic9379.rideplan.profile.SavedPlace): PlanDraft {
        startPlan()
        options = io.github.nanunic9379.rideplan.route.RidingMode.FAST.options
        quickTrip = true
        val draft = io.github.nanunic9379.rideplan.profile.QuickTrip.draft(here, place)
        plan = draft
        ride = draft.ride()
        return draft
    }

    /**
     * "Done" (#33): the planned ride becomes a ride like the others. Clearing [plan] lets [App]
     * save it to "Your rides"; the sheet opens on it and the camera frames it.
     */
    fun finishPlan(defaultName: String? = null): Ride? {
        val draft = plan ?: return null
        val current = ride ?: return null
        if (!draft.canFinish) return null
        val done = draft.finished(current, defaultName)
        plan = null
        planLeaving = false
        loop = null
        ride = done
        savedId = null
        panelOpen = true
        stopsEdited = false
        return done
    }

    /** A plan with at least one stop is unsaved work: a ride from outside must not replace it. */
    val hasPlanInProgress: Boolean get() = plan?.points?.isNotEmpty() == true

    /**
     * Back while planning: with nothing tapped it just leaves, otherwise it asks first. True when
     * the question was raised: the caller leaves only on false.
     */
    fun askBeforeLeavingPlan(): Boolean {
        val draft = plan ?: return false
        if (draft.points.isEmpty() || planLeaving) return false
        planLeaving = true
        return true
    }

    /**
     * Off the map, back to the page it was opened from (the ride is already saved);
     * from Explore back to the rides.
     */
    fun goHome() {
        riderActions++
        // A plan started from the map goes back to the map, any other ride back to the rides.
        val fromPlan = plan != null
        // Leaving a plan, or before the next navigation started: what waits opens now.
        if (!navigateWhenRouted && !fromPlan) dropHeld()
        groupInvite = null
        plan = null
        planLeaving = false
        loop = null
        choosingPhotoSpot = false
        photoSpotCoordinate = null
        ride = null
        route = RouteState.Idle
        savedId = null
        sheetPage = null
        if (page == Page.MAP && !fromPlan) page = Page.HOME
        stopsEdited = false
        navigating = false
        approachTo = null
        navigateWhenRouted = false
        quickTrip = false
    }
}

/**
 * Ways of importing offered by the platform.
 * [readClipboard]: clipboard text, to prefill the link field.
 * [importText]: imports a Google Maps route link (or text containing it).
 * [openRide]: opens a ready ride (from "Your rides") and calculates its route if needed.
 */
class ImportActions(
    val openFile: () -> Unit,
    val readClipboard: () -> String?,
    val importText: (String) -> Unit,
    val openRide: (Ride) -> Unit = {},
    /** Sends the ride as a GPX file (#5), with route, track or both (#93). The name is used when the ride has none. */
    val shareGpx: ((ride: Ride, fallbackName: String, mode: GpxMode) -> Unit)? = null,
    /** Sends a text (the ride link, #6) with the system share sheet. */
    val shareText: ((String) -> Unit)? = null,
    /** Sends several GPX files at once (name, content): the days of a trip, #12. */
    val shareFiles: ((List<Pair<String, String>>) -> Unit)? = null,
)

private val RouteColor = Brand.Orange
internal val OldRouteGrey = Color(0xFF9CA3AF)
private val RouteCasing = Color(0xFF7A3300)
private val StopFill = Color(0xFFFFFFFF)
private val StopStroke = Brand.Ink

/**
 * Track and stops on the map. Only a real road or recorded track is drawn: while the route is
 * being calculated (or cannot be) the stops are shown alone, never joined by straight lines.
 */
@Composable
fun RideLayers(
    ride: Ride,
    oldRoute: List<LatLon> = emptyList(),
    /** The road found so far while it is being calculated (#989). */
    soFar: List<List<LatLon>> = emptyList(),
    /** Signs that belong among the stops (the proposed fuel stops): over the road, giving way to the signs of the ride. */
    amongStops: @Composable () -> Unit = {},
) {
    // The other route choices, drawn quietly under the chosen one (#300).
    // Built once per track, not on every recomposition: for a long ride the JSON is megabytes (#173).
    // The road before an update, grey under everything else (#159).
    val oldJson = remember(oldRoute) { if (oldRoute.size >= 2) lineJson(oldRoute) else EMPTY_FEATURES }
    val old = rememberGeoJsonSource(GeoJsonData.JsonString(oldJson))
    LineLayer(id = "ride-old-casing", source = old, color = const(Color.White), width = const(6.dp))
    LineLayer(id = "ride-old", source = old, color = const(OldRouteGrey), width = const(4.dp))
    val othersJson = remember(ride.routeAlternatives) { alternativesJson(ride) }
    val others = rememberGeoJsonSource(GeoJsonData.JsonString(othersJson))
    LineLayer(id = "ride-alt-casing", source = others, color = const(Color.White), width = const(6.dp))
    LineLayer(id = "ride-alt", source = others, color = const(Color(0xFF6B7280)), width = const(3.dp))
    // While the road is being calculated, the legs found so far (#989).
    val found = soFar.takeIf { ride.straightLines }.orEmpty()
    val roadGeoJson = remember(ride.track, ride.straightLines, found) { if (found.isEmpty()) roadJson(ride) else linesJson(found) }
    val line = rememberGeoJsonSource(GeoJsonData.JsonString(roadGeoJson))
    val stopsJson = remember(ride.stops) { stopsJson(ride.stops) }
    val stops = rememberGeoJsonSource(GeoJsonData.JsonString(stopsJson))
    LineLayer(id = "ride-casing", source = line, color = const(RouteCasing), width = const(7.dp))
    LineLayer(id = "ride-line", source = line, color = const(RouteColor), width = const(4.dp))
    RoughLayers(ride)
    // Seen from afar the signs would cover each other: each point always has a small dot, and its sign only where there
    // is room (#987). The map gives the room from the last layer to the first: start and finish, stops, days, fuel.
    val isFuel = feature["f"] eq const("1")
    val isEnd = feature["e"] eq const("1")
    val days = rememberDayEnds(ride)
    // Under the dot of a stop: a day that ends at one shows the stop, with the moon beside it.
    DayEndDots(days)
    CircleLayer(
        id = "ride-stop-dots",
        source = stops,
        color = switch(condition(isFuel, const(FuelLetterColor)), fallback = const(StopFill)),
        radius = const(4.dp),
        strokeColor = const(StopStroke),
        strokeWidth = const(1.5.dp),
    )
    amongStops()
    // A fuel stop is a square with a letter, as in the plan that suggested it.
    StopSigns("ride-stops-fuel", stops, isFuel, FuelSignPainter)
    DayEndSigns(days)
    // The other stops have their number (#300), as in the stop list and the toolbar.
    val isWide = feature["w"] eq const("1")
    val wideSize = remember(ride.stops) { sharedSignSize(StopTags.signs(ride.stops.map { it.point }, stopTags(ride.stops))) }
    StopSigns("ride-stops", stops, !isFuel and !isEnd and !isWide, StopSignPainter)
    StopSigns("ride-stops-ends", stops, isEnd and !isWide, StopSignPainter)
    StopSigns("ride-stops-shared", stops, isWide, StopSignPainter, wideSize)
}

/** The signs of the stops that [filter] lets through: [sign] with the number or letter over it. */
@Composable
private fun StopSigns(
    id: String,
    stops: GeoJsonSource,
    filter: Expression<BooleanValue>,
    sign: Painter,
    size: DpSize = StopSignSize,
) {
    SymbolLayer(
        id = id,
        source = stops,
        filter = filter,
        iconImage = image(sign, size = size),
        iconPadding = const(SignPadding),
        textField = format(span(feature["n"].asString())),
        // A font of the map style: it is in the saved offline map too.
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(STOP_TEXT_SP.sp),
        textColor = const(StopStroke),
        textPadding = const(0.dp),
    )
}

/**
 * Frames the whole ride in the part of the map not covered by the controls:
 * [padding] is the room taken by the back button (top) and by the sheet (bottom).
 */
suspend fun MapState.fitRide(ride: Ride, padding: PaddingValues) {
    val (sw, ne) = ride.bounds()
    animateCameraToBounds(
        BoundingBox(sw.lon, sw.lat, ne.lon, ne.lat),
        CameraFit(fitPadding = padding.toDpPadding(LayoutDirection.Ltr)),
    )
}

/** On the empty map: the button that imports a ride (file or link). */
@Composable
fun ImportFab(actions: ImportActions, modifier: Modifier = Modifier) {
    var linkDialog by remember { mutableStateOf(false) }
    if (linkDialog) LinkDialog(actions, onDismiss = { linkDialog = false })
    Box(modifier) {
        ImportMenu(actions, onLink = { linkDialog = true }) { open ->
            ExtendedFloatingActionButton(
                onClick = open,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(AppIcons.Add, contentDescription = null) },
                text = { Text(stringResource(Res.string.import_button)) },
            )
        }
    }
}

/** Import progress and errors: on the map and on the home screen. */
@Composable
internal fun ImportStatus(state: RideScreenState) {
    state.error?.let { e ->
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
            Row(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(AppIcons.Warning, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text(errorText(e), style = MaterialTheme.typography.bodyLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { state.error = null }, modifier = Modifier.heightIn(min = Touch.Min)) {
                            Text(stringResource(Res.string.ok))
                        }
                    }
                }
            }
        }
    }
    if (state.busy) {
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.import_loading), style = MaterialTheme.typography.bodyLarge)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

/** "File or link" menu attached to the button that opens it. */
@Composable
private fun ImportMenu(actions: ImportActions, onLink: () -> Unit, anchor: @Composable (open: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        anchor { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.import_paste_link)) },
                leadingIcon = { Icon(AppIcons.Link, contentDescription = null) },
                onClick = { open = false; onLink() },
                modifier = Modifier.heightIn(min = Touch.Glove),
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.import_open_file)) },
                leadingIcon = { Icon(AppIcons.File, contentDescription = null) },
                onClick = { open = false; actions.openFile() },
                modifier = Modifier.heightIn(min = Touch.Glove),
            )
        }
    }
}

/**
 * Content of the bottom sheet over the map (#498): the ride at a glance and nothing else.
 * Header (always visible, also collapsed): where, how long, how far, Share. Body: the route state
 * (it blocks the ride), the riding mode chips and one card with two rows, "Options" (what the route
 * avoids) and "Things to know" (how many warnings). Below, Save and Go. Everything else, the days,
 * fuel and tolls, offline map, every warning and its switch, is one tap deeper in [RideSheetPages].
 * [onHeaderHeight] reports the header height: the collapsed sheet shows exactly the header.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RideSheet(
    state: RideScreenState,
    actions: ImportActions?,
    routeActions: RouteActions?,
    maxBodyHeight: Dp,
    onHeaderHeight: (Dp) -> Unit,
    saved: @Composable () -> Unit = {},
    zones: List<PrivateZone> = emptyList(),
    /** Starts turn-by-turn navigation (#5); null = not available on this platform. */
    onNavigate: (() -> Unit)? = null,
    /** The default bike: under 150 cc it locks "avoid motorways" in the route settings (#8). */
    bike: Bike? = null,
    /** All garage bikes, for choosing a bike specific to this ride (#102). */
    bikes: List<Bike> = emptyList(),
    /** Fuel estimate switch and price (#405); null = not offered. */
    fuelCost: FuelCostSettings? = null,
    /** Ride groups (#197); null = "Ride together" is not offered. */
    groups: RideGroups? = null,
    /** The rider's name in a group they create: the profile name. */
    nickname: String = "",
    /** The nickname and key that go with a shared ride (#847); null = none. */
    identity: ShareIdentity? = null,
    /** Show the estimated toll cost (#404); [onTollEstimate] null = no switch on the sheet. */
    tollEstimate: Boolean = true,
    onTollEstimate: ((Boolean) -> Unit)? = null,
    /** Toll rates by country: downloaded or built in (#436). */
    tollRates: Map<String, io.github.nanunic9379.rideplan.route.TollRates.Rate> = io.github.nanunic9379.rideplan.route.TollRates.rates,
    /** What the GPX file carries (#93), and where the choice is remembered. */
    gpxMode: GpxMode = GpxMode.BOTH,
    onGpxMode: (GpxMode) -> Unit = {},
    /** "Offer existing groups" (#973): "Ride together" lists the rider's groups; [lastGroupId] is the one shared with last. */
    offerExistingGroups: Boolean = false,
    lastGroupId: String = "",
    onGroupUsed: (String) -> Unit = {},
    /** Warn when a ride received by link computes differently from the sender's (#105); [onRouteDiffWarning] null = no "Don't warn again". */
    routeDiffWarning: Boolean = true,
    onRouteDiffWarning: ((Boolean) -> Unit)? = null,
    /** "Arrives after sunset" (#231) is one of the things to know. */
    sunsetWarnings: Boolean = false,
    /** "Count as dark" lead before sunset, in minutes (#231). */
    darkLeadMinutes: Int = 0,
    /** Keeps a ride received by link in "Your rides" (#48); null = nothing to keep. */
    onKeep: (() -> Unit)? = null,
    /** A ride the phone recorded (#526): its outing figures, Statistics and Ride it again; null = a planned ride. */
    recorded: RecordedRide? = null,
    /** Reported road conditions and what the rider can do on them (#736, #737). */
    roadConditions: RoadConditionsInput = RoadConditionsInput.NONE,
    /** Restricted zones in planning (#287). */
    ztl: ZtlPlanning = ZtlPlanning(),
    /** The Ride plan card: days and fuel stops the ride needs; null = nothing to suggest. */
    ridePlan: RidePlanInput? = null,
) {
    val ride = state.ride ?: return
    val route = state.route
    val title = ride.name ?: defaultName(ride) ?: stringResource(Res.string.ride_default_name)
    val density = LocalDensity.current
    val busy = route == RouteState.Checking || route == RouteState.Computing || route is RouteState.Downloading
    val know = rememberKnow(
        KnowInputs(
            state, routeActions, bike, busy, tollEstimate, onTollEstimate, tollRates,
            routeDiffWarning, onRouteDiffWarning, actions?.openFile, sunsetWarnings, fuelCost, roadConditions, darkLeadMinutes, ztl,
        ),
    )
    var linkDialog by remember { mutableStateOf(false) }
    if (linkDialog && actions != null) LinkDialog(actions, onDismiss = { linkDialog = false })
    RideSheetPages(
        RideSheetEnv(
            state, ride, title, busy, routeActions, bike, bikes, know, fuelCost, tollEstimate, onTollEstimate, tollRates,
            title, actions?.shareFiles, saved, zones, identity,
        ),
    )
    val sheetLabel = stringResource(Res.string.ride_sheet_label)
    // Data still missing (#418): Go is not disabled, it asks to download first.
    val dataMissing = route is RouteState.NeedsData || route is RouteState.Downloading
    val canGo = onNavigate != null && !ride.straightLines && (route == RouteState.Idle || dataMissing)
    var askData by remember { mutableStateOf(false) }
    val go: (() -> Unit)? = onNavigate?.let { navigate -> { if (dataMissing) askData = true else navigate() } }
    if (askData) {
        val needs = route as? RouteState.NeedsData
        AlertDialog(
            onDismissRequest = { askData = false },
            title = { Text(stringResource(Res.string.road_data_missing_title)) },
            text = { Text(stringResource(Res.string.road_data_missing_text)) },
            confirmButton = {
                TextButton(onClick = {
                    askData = false
                    // The route is calculated when the data is there, and navigation starts by itself (#418).
                    state.navigateWhenRouted = true
                    if (needs != null) routeActions?.downloadOnMobile?.invoke(needs.download)
                }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.road_data_download_now)) }
            },
            dismissButton = {
                TextButton(onClick = { askData = false }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.road_data_missing_later)) }
            },
        )
    }
    val canRoute = routeActions != null && ride.routable && route !is RouteState.NotCovered
    val keeping = onKeep != null
    val canSave = keeping || state.savedId != null

    Column(Modifier.fillMaxWidth().navigationBarsPadding().semantics { paneTitle = sheetLabel }) {
        Column(Modifier.onSizeChanged { onHeaderHeight(with(density) { it.height.toDp() }) }) {
            Row(
                Modifier.padding(start = 24.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    Modifier.weight(1f).clickable(
                        onClickLabel = stringResource(if (state.panelOpen) Res.string.card_collapse else Res.string.card_expand),
                        role = Role.Button,
                    ) { state.panelOpen = !state.panelOpen }.semantics(mergeDescendants = true) { heading() },
                ) {
                    if (recorded != null) {
                        // A recorded ride: its name, then what the outing was.
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        RecordedFigures(recorded, Modifier.padding(top = 6.dp))
                    } else {
                        // Where: the name the rider gave the ride, else its stops in order.
                        val stopNames = ride.stops.mapNotNull { it.name }
                        val where = ride.name ?: stopNames.joinToString(" → ").ifEmpty { null } ?: title
                        Text(where, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        RideFigures(ride)
                    }
                }
                actions?.shareGpx?.let { share ->
                    var asking by remember { mutableStateOf(false) }
                    var qr by remember { mutableStateOf<String?>(null) }
                    FilledTonalIconButton(onClick = { asking = true }, modifier = Modifier.tourTarget(TourTarget.SHARE).size(Touch.Glove)) {
                        Icon(AppIcons.Share, contentDescription = stringResource(Res.string.share_gpx))
                    }
                    val savedId = state.savedId
                    if (asking) ShareDialog(
                        ride, zones, onDismiss = { asking = false },
                        canRideTogether = groups != null && savedId != null,
                        inGroup = savedId != null && groups?.groupFor(savedId) != null,
                        gpxMode = gpxMode,
                        identity = identity,
                        groupOptions = groupOptionsOf(groups, offerExistingGroups),
                        attachedGroupId = savedId?.let { groups?.groupFor(it)?.groupId },
                        lastGroupId = lastGroupId.ifEmpty { null },
                    ) { shown, asLink, together, mode, choice ->
                        asking = false
                        val out = shown.stampedFor(identity)
                        if (asLink) {
                            val key = groupKeyToShare(groups, savedId, together, nickname, title, choice)
                            if (key != null && savedId != null) groups?.groupFor(savedId)?.let { onGroupUsed(it.groupId) }
                            qr = RideLink.encode(out, ride.ownOptions ?: state.options, key)
                        }
                        else { onGpxMode(mode); share(out, title, mode) }
                    }
                    qr?.let { QrDialog(it, actions.shareText, onDismiss = { qr = null }) }
                }
                if (recorded != null) {
                    RecordedMenu(ride.name, recorded, onOptions = if (canRoute) ({ state.sheetPage = RidePage.OPTIONS }) else null)
                }
                // With the sheet collapsed Go stays in reach: the main action, never behind a swipe (#5).
                if (canGo && !state.panelOpen) {
                    Button(onClick = go!!, modifier = Modifier.heightIn(min = Touch.Glove), shape = RoundedCornerShape(28.dp)) {
                        Text(stringResource(if (recorded != null) Res.string.ride_again else Res.string.ride_go), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
        Column(
            Modifier.heightIn(max = maxBodyHeight).verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // The state of the road comes first: a download, a failure or the alternatives block the ride.
            RouteSection(route, routeActions, ride, state.roadData)
            if (ride.straightLines && route == RouteState.Idle) {
                Text(stringResource(Res.string.ride_straight_lines_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (recorded != null) {
                // A recorded ride is about what happened: no riding modes, no options card, no import.
                KnowCard(know.count, onKnow = { state.sheetPage = RidePage.KNOW })
            }
            if (recorded == null && ridePlan != null && route == RouteState.Idle) {
                RidePlanCard(ridePlan.plan, ridePlan.onAdd, ridePlan.onSee, ridePlan.onNotNow, proposal = ridePlan.proposal)
            }
            if (recorded == null && canRoute && routeActions != null) {
                RideModeChips(
                    state.options,
                    enabled = !busy,
                    onPick = { mode -> routeActions.applyRideSettings(mode.optionsKeeping(state.options), ride.bikeId, false) },
                    onCustom = { state.sheetPage = RidePage.OPTIONS },
                )
            }
            if (recorded == null) {
                RideSummaryCard(
                    optionsLine = if (canRoute) optionsSummary(state.options, unpavedRemains = state.ride?.surfaces?.stretches?.isNotEmpty() == true) else null,
                    knowCount = know.count,
                    onOptions = { state.sheetPage = RidePage.OPTIONS },
                    onKnow = { state.sheetPage = RidePage.KNOW },
                )
            }
            // "Import another" belongs to imported rides, not to one planned on the map (#300), nor to a recorded one.
            if (recorded == null && actions != null && ride.source != Ride.Source.PLANNED) {
                ImportMenu(actions, onLink = { linkDialog = true }) { open ->
                    TextButton(onClick = open, modifier = Modifier.heightIn(min = Touch.Min)) {
                        Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(Res.string.import_another))
                    }
                }
            }
        }
        if (recorded != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = recorded.onStats,
                    modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Icon(AppIcons.Chart, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                    Text(stringResource(Res.string.stats_title), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (onNavigate != null) {
                    Button(
                        onClick = go!!,
                        enabled = canGo,
                        modifier = Modifier.weight(1f).heightIn(min = Touch.Glove).tourTarget(TourTarget.NAVIGATE),
                        shape = RoundedCornerShape(28.dp),
                    ) { Text(stringResource(Res.string.ride_again), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        } else if (canSave || canGo) {
            // Large text (#118): the two buttons stack instead of breaking their labels.
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (io.github.nanunic9379.rideplan.ui.largeText()) 1 else 2,
            ) {
                if (canSave) {
                    OutlinedButton(
                        onClick = { if (onKeep != null) onKeep() else state.sheetPage = RidePage.SAVED },
                        modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        if (!keeping) {
                            Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        }
                        Text(stringResource(if (keeping) Res.string.save else Res.string.ride_saved), style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (canGo) {
                    Button(
                        onClick = go!!,
                        modifier = Modifier.weight(1f).heightIn(min = Touch.Glove).tourTarget(TourTarget.NAVIGATE),
                        shape = RoundedCornerShape(28.dp),
                    ) { Text(stringResource(Res.string.ride_go), style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }
}

/** How long and how far, big: the two numbers the rider looks at first; the stops when there are some in between. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RideFigures(ride: Ride) {
    val km = io.github.nanunic9379.rideplan.personal.distanceText(ride.lengthKm)
    val distance = if (ride.straightLines) stringResource(Res.string.ride_km_straight, km) else km
    val time = ride.route?.let { durationText(it.seconds) }
    val stops = if (ride.stops.size > 2) stopCountText(ride.stops) else null
    FlowRow(itemVerticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(time ?: distance, style = MaterialTheme.typography.headlineMedium.merge(io.github.nanunic9379.rideplan.ui.TabularFigures), fontWeight = FontWeight.Bold)
        Text(
            listOfNotNull(distance.takeIf { time != null }, stops).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 3.dp),
        )
    }
}

/** Where an imported ride comes from, which data the road used, and what its line on the map means. */
@Composable
internal fun RideNotes(ride: Ride, route: RouteState) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Where an imported ride comes from; a ride planned here needs no such line (#300).
        if (ride.source != Ride.Source.PLANNED) Text(sourceText(ride), style = MaterialTheme.typography.labelLarge, color = muted)
        val note = when {
            ride.route != null -> routeDoneNote(ride.route)
            ride.straightLines && route == RouteState.Idle -> stringResource(Res.string.ride_straight_lines_note)
            else -> null
        }
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = muted)
        ride.route?.let { DetourNote(it); CurvesLoweredNote(it) }
        SurfaceNote(ride.surfaces)
    }
}

/**
 * Before sharing: start and finish are often home or the garage (#12), and the private zones
 * (#6) are cut out. [onShare] receives only what may leave the phone ([SharePreview]).
 */
@Composable
internal fun ShareDialog(
    ride: Ride,
    zones: List<PrivateZone>,
    onDismiss: () -> Unit,
    /** "Ride together" (#197) is offered: a saved ride on a phone that keeps ride groups. */
    canRideTogether: Boolean = false,
    /** The rider is already in this ride's group: the switch starts on. */
    inGroup: Boolean = false,
    /** The GPX content chosen last time (#93). */
    gpxMode: GpxMode = GpxMode.BOTH,
    /** The nickname that goes with the ride (#847), told before anything leaves; null = nothing to say. */
    identity: ShareIdentity? = null,
    /** The groups the rider already has, to pick in "Ride together" (#973); empty = only a new group is made. */
    groupOptions: List<GroupOption> = emptyList(),
    /** The ride's own group, if any, and the group shared with last: where the choice starts. */
    attachedGroupId: String? = null,
    lastGroupId: String? = null,
    onShare: (out: Ride, asLink: Boolean, together: Boolean, mode: GpxMode, choice: GroupChoice?) -> Unit,
) {
    var trim by remember { mutableStateOf(true) }
    var mode by remember { mutableStateOf(gpxMode) }
    var hideZones by remember { mutableStateOf(true) }
    var together by remember { mutableStateOf(inGroup) }
    val offered = canRideTogether && groupOptions.isNotEmpty()
    var choice by remember { mutableStateOf(preselectedGroup(groupOptions.map { it.id }, attachedGroupId, lastGroupId)) }
    val preview = remember(ride, zones, trim, hideZones) { SharePreview.of(ride, zones, trim, hideZones) }
    // A long GPX track is squeezed into the QR (#92): say how far it can stray, and when it is
    // far, the GPX file becomes the main action.
    val deviation = remember(preview.ride) { RideLink.trackDeviationM(preview.ride) }
    val gpxFirst = deviation > RideLink.FAR_DEVIATION_M
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Share, contentDescription = null) },
        title = { Text(stringResource(Res.string.share_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.share_privacy_note), style = MaterialTheme.typography.bodyMedium)
                HideZonesOption(zones, hideZones) { hideZones = it }
                identity?.let { NicknameNote(it) }
                ShareOption(stringResource(Res.string.share_trim_ends), trim) { trim = it }
                if (canRideTogether) RideTogetherOption(together) { together = it }
                if (offered && together) {
                    ExistingGroupChoice(groupOptions, choice, attachedGroupId, groupOptions.firstOrNull { it.id == attachedGroupId }?.name) { choice = it }
                }
                SharePreviewText(preview)
                if (deviation >= SHOWN_DEVIATION_M && !preview.empty) {
                    Text(
                        stringResource(Res.string.share_qr_deviation, io.github.nanunic9379.rideplan.nav.distanceText(deviation)) +
                            if (gpxFirst) " " + stringResource(Res.string.share_qr_deviation_far) else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (gpxFirst) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // The QR and link for those who have RidePlan (#6); the GPX file for navigators and other apps.
                val qr: @Composable () -> Unit = {
                    ShareButton(primary = !gpxFirst, enabled = !preview.empty, onClick = { onShare(preview.ride, true, canRideTogether && together, mode, if (offered) choice else null) }) {
                        Icon(AppIcons.Qr, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        val withGroup = if (offered && together) chosenGroupName(groupOptions, choice) else null
                        Text(if (withGroup != null) stringResource(Res.string.group_share_with, withGroup) else stringResource(Res.string.share_qr))
                    }
                }
                val gpx: @Composable () -> Unit = {
                    GpxModeChoice(mode, hasTrack = !preview.ride.straightLines) { mode = it }
                    ShareButton(primary = gpxFirst, enabled = !preview.empty, onClick = { onShare(preview.ride, false, false, mode, null) }) {
                        Icon(AppIcons.File, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(Res.string.share_confirm))
                    }
                }
                if (gpxFirst) {
                    gpx()
                    Text(stringResource(Res.string.share_gpx_for), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    qr()
                    Text(stringResource(Res.string.share_qr_for), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    qr()
                    Text(stringResource(Res.string.share_qr_for), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    gpx()
                    Text(stringResource(Res.string.share_gpx_for), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

/**
 * Satnav route, track only or both (#93), right above the GPX button. Without a road there is
 * only the route to send: the choice is shown but off.
 */
@Composable
private fun GpxModeChoice(mode: GpxMode, hasTrack: Boolean, onMode: (GpxMode) -> Unit) {
    val modes = listOf(GpxMode.ROUTE, GpxMode.TRACK, GpxMode.BOTH)
    Text(stringResource(Res.string.gpx_mode_label), style = MaterialTheme.typography.labelLarge)
    io.github.nanunic9379.rideplan.ui.ChoiceGrid(
        listOf(
            stringResource(Res.string.gpx_mode_route),
            stringResource(Res.string.gpx_mode_track),
            stringResource(Res.string.gpx_mode_both),
        ),
        modes.indexOf(mode),
        enabled = hasTrack,
    ) { onMode(modes[it]) }
    if (hasTrack) Text(
        stringResource(
            when (mode) {
                GpxMode.ROUTE -> Res.string.gpx_mode_route_hint
                GpxMode.TRACK -> Res.string.gpx_mode_track_hint
                GpxMode.BOTH -> Res.string.gpx_mode_both_hint
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Below this the simplified QR track is as good as the real one: nothing to say. */
private const val SHOWN_DEVIATION_M = 10.0

/** A full-width share action: filled when it is the main one, outlined otherwise. */
@Composable
private fun ShareButton(primary: Boolean, enabled: Boolean, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
    if (primary) Button(onClick = onClick, enabled = enabled, modifier = modifier, shape = Radius.Control, content = content)
    else OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier, shape = Radius.Control, content = content)
}

/** The ride in a QR to scan at the bar, plus the link to send in a chat (#6). */
@Composable
internal fun QrDialog(link: String, send: ((String) -> Unit)?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.qr_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Always black on white, even with the dark theme: cameras read it better.
                Box(Modifier.background(Color.White, MaterialTheme.shapes.medium).padding(16.dp)) {
                    Image(rememberQrCodePainter(link), contentDescription = stringResource(Res.string.qr_title), modifier = Modifier.size(240.dp))
                }
                Text(stringResource(Res.string.qr_hint), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            if (send != null) Button(onClick = { send(link) }, shape = Radius.Control) { Text(stringResource(Res.string.qr_send_link)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } },
    )
}

/** Field to paste the link of a route created with Google Maps. */
@Composable
internal fun LinkDialog(actions: ImportActions, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(actions.readClipboard()?.let(RideImport::findUrl) ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Link, contentDescription = null) },
        title = { Text(stringResource(Res.string.link_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.link_dialog_help), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(Res.string.link_dialog_label)) },
                    placeholder = { Text("https://maps.app.goo.gl/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(enabled = text.isNotBlank(), onClick = { onDismiss(); actions.importText(text) }, shape = Radius.Control) {
                Text(stringResource(Res.string.link_dialog_import))
            }
        },
        dismissButton = {
            TextButton(onClick = { actions.readClipboard()?.let { text = RideImport.findUrl(it) ?: it } }) {
                Text(stringResource(Res.string.link_dialog_paste))
            }
        },
    )
}

/** "Start → Finish" if the stops have names. */
internal fun defaultName(ride: Ride): String? {
    val first = ride.stops.firstOrNull()?.name
    val last = ride.stops.lastOrNull()?.name
    return if (first != null && last != null && ride.stops.size >= 2) "$first → $last" else null
}

/** The numbers you look for at a glance: km, time, stops. */
@Composable
internal fun stats(ride: Ride): String {
    val km = io.github.nanunic9379.rideplan.personal.distanceText(ride.lengthKm)
    val parts = buildList {
        add(if (ride.straightLines) stringResource(Res.string.ride_km_straight, km) else km)
        ride.route?.let { add(durationText(it.seconds)) }
        if (ride.stops.isNotEmpty()) add(stopCountText(ride.stops))
    }
    return parts.joinToString(" · ")
}

@Composable
internal fun sourceText(ride: Ride): String = stringResource(
    when (ride.source) {
        Ride.Source.GPX -> Res.string.ride_source_gpx
        Ride.Source.KML -> Res.string.ride_source_kml
        Ride.Source.GOOGLE_LINK -> Res.string.ride_source_google
        Ride.Source.RIDEPLAN_LINK -> Res.string.ride_source_link
        Ride.Source.PLANNED -> Res.string.ride_source_planned
    },
)

/** One decimal below 10 km, whole number above. */
internal fun formatKm(km: Double): String =
    if (km < 10) "${(km * 10).roundToInt() / 10.0}" else "${km.roundToInt()}"

@Composable
private fun errorText(e: Throwable): String {
    if (e !is ImportException) return stringResource(Res.string.err_unexpected, e.message ?: e::class.simpleName ?: "?")
    val text = stringResource(importErrorText(e.error))
    return if (e.detail != null && e.error == ImportError.LINK_NO_ROUTE) "$text (${e.detail})" else text
}

internal fun importErrorText(error: ImportError): StringResource = when (error) {
    ImportError.UNKNOWN_FORMAT -> Res.string.err_unknown_format
    ImportError.RAW_RECORDING -> Res.string.err_raw_recording
    ImportError.GPX_EMPTY -> Res.string.err_gpx_empty
    ImportError.KML_EMPTY -> Res.string.err_kml_empty
    ImportError.NOT_GOOGLE_MAPS -> Res.string.err_not_google_maps
    ImportError.NO_STOPS -> Res.string.err_no_stops
    ImportError.SINGLE_PLACE -> Res.string.err_single_place
    ImportError.STOP_WITHOUT_COORDS -> Res.string.err_stop_without_coords
    ImportError.LINK_NAMES_WITHOUT_COORDS -> Res.string.err_link_names_without_coords
    ImportError.INVALID_COORDS -> Res.string.err_invalid_coords
    ImportError.FILE_TOO_BIG -> Res.string.err_file_too_big
    ImportError.FILE_UNREADABLE -> Res.string.err_file_unreadable
    ImportError.ZIP_WITHOUT_RIDE -> Res.string.err_zip_without_ride
    ImportError.LINK_NO_ROUTE -> Res.string.err_link_no_route
    ImportError.LINK_TOO_MANY_REDIRECTS -> Res.string.err_link_too_many_redirects
    ImportError.NETWORK -> Res.string.err_network
    ImportError.LINK_BROKEN -> Res.string.err_link_broken
    ImportError.EXTERNAL_LINKS_OFF -> Res.string.err_external_links_off
    ImportError.DESTINATION_NEEDS_NETWORK -> Res.string.err_destination_needs_network
    ImportError.DESTINATION_NOT_FOUND -> Res.string.err_destination_not_found
    ImportError.DESTINATION_NO_POSITION -> Res.string.err_destination_no_position
    ImportError.DESTINATION_BUSY -> Res.string.err_destination_busy
}

/** Hand-made GeoJSON: numbers only, no text to escape. */
/** The ride's road as GeoJSON; an empty collection while only straight lines between stops are known. */
internal fun roadJson(ride: Ride): String =
    if (ride.straightLines) EMPTY_FEATURES else lineJson(simplifyLine(ride.track, DRAW_TOLERANCE_M))

/** The unchosen route alternatives as one collection of lines; empty when there are none. */
internal fun alternativesJson(ride: Ride): String {
    val lines = ride.routeAlternatives.filter { !it.straightLines && it.track.size >= 2 }
    if (lines.isEmpty()) return EMPTY_FEATURES
    return lines.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { lineJson(simplifyLine(it.track, DRAW_TOLERANCE_M)) }
}

internal const val EMPTY_FEATURES = """{"type":"FeatureCollection","features":[]}"""

internal fun lineJson(points: List<LatLon>): String = buildString(points.size * 24 + 100) {
    append("""{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[""")
    points.forEachIndexed { i, p ->
        append(if (i == 0) "[" else ",[")
        coord6(p.lon)
        append(',')
        coord6(p.lat)
        append(']')
    }
    append("]}}")
}

/** Several [lineJson] in one source. */
internal fun linesJson(lines: List<List<LatLon>>): String =
    lines.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { lineJson(it) }

/** Like [pointsJson], with the [StopTag] of each stop as the "n" property and "f" = "1" for a fuel stop, "e" = "1" for start and finish. */
internal fun stopsJson(stops: List<Stop>): String {
    val tags = stopTags(stops)
    val signs = StopTags.signs(stops.map { it.point }, tags)
    return tags.withIndex().joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { (i, tag) ->
        val p = stops[i].point
        val end = i == 0 || i == stops.lastIndex
        // A sign shared by stops at the same place is wider.
        val wide = if (signs[i] != tag.text) ""","w":"1"""" else ""
        """{"type":"Feature","properties":{"n":"${signs[i]}","f":"${if (tag.letter != null) 1 else 0}","e":"${if (end) 1 else 0}"$wide},"geometry":{"type":"Point","coordinates":[${p.lon},${p.lat}]}}"""
    }
}

internal fun pointsJson(points: List<LatLon>): String =
    points.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") {
        """{"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[${it.lon},${it.lat}]}}"""
    }
