package io.github.nanunic9379.rideplan.personal

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.snack_undo
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import org.jetbrains.compose.resources.getString
import io.github.nanunic9379.rideplan.profile.BackupActions
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.goTo
import io.github.nanunic9379.rideplan.ui.Motion

private val UNDO_GRACE = 1.seconds

/**
 * The personal area (#21): the Rides and You tabs with the bottom bar, and the pages opened
 * on top of them (two levels below a tab; up to four under an outing, its details and the sheet
 * of one of its curves). Back
 * always goes one level up.
 */
@Composable
fun PersonalArea(
    store: ProfileStore,
    rides: RideScreenState,
    importActions: ImportActions?,
    backup: BackupActions?,
    platform: PlatformActions?,
    snackbar: SnackbarHostState,
    navigation: io.github.nanunic9379.rideplan.nav.NavigationPlatform? = null,
    searchPlaces: (suspend (String) -> List<io.github.nanunic9379.rideplan.ride.PlaceResult>)? = null,
    roadConditions: io.github.nanunic9379.rideplan.route.RoadConditionReporter? = null,
    searchOffline: (suspend (String) -> io.github.nanunic9379.rideplan.route.OfflinePlaces)? = null,
) {
    val scope = rememberCoroutineScope()
    // A snackbar with an action never leaves by itself unless it is given a duration (#506).
    var undoShownAt by remember { mutableStateOf<TimeMark?>(null) }
    val undoSnackbar: (String, () -> Unit) -> Unit = { message, onUndo ->
        undoShownAt = TimeSource.Monotonic.markNow()
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, getString(Res.string.snack_undo), duration = SnackbarDuration.Long)
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) onUndo()
        }
    }
    val outings = rememberSaveableStateHolder()
    val kept = remember { mutableSetOf<String>() }
    LaunchedEffect(rides.stack) {
        val open = rides.stack.filterIsInstance<Dest.Outing>().map(::outingKey).toSet()
        (kept - open).forEach(outings::removeState)
        kept.retainAll(open)
        kept += open
    }
    // A page opened on top comes from the right, back goes the other way; tabs fade through (#463).
    // The content draws [shown], the page it stands for while it moves, not the live stack.
    val shown = Shown(rides.stack.size, rides.stack.lastOrNull(), rides.page)
    // Going to another page or tab takes the undo with it; the page the delete itself closes does
    // not (that happens in the first moments after the snackbar appears).
    LaunchedEffect(shown) {
        val at = undoShownAt
        if (at != null && at.elapsedNow() > UNDO_GRACE) snackbar.currentSnackbarData?.dismiss()
    }
    AnimatedContent(
        shown,
        Modifier.fillMaxSize(),
        transitionSpec = {
            when {
                targetState.depth > initialState.depth -> Motion.page(forward = true)
                targetState.depth < initialState.depth -> Motion.page(forward = false)
                else -> Motion.screen
            }
        },
        contentKey = { it.key },
        label = "personal",
    ) { at ->
        val top = at.top
        if (top != null) {
            Surface(Modifier.fillMaxSize()) {
                when (top) {
                    is Dest.RideDetail -> RideDetailPage(store, rides, importActions, top.id, snackbar, platform, undoSnackbar, navigation)
                    Dest.EditProfile -> EditProfilePage(store, rides, platform?.pickPicture)
                    Dest.Stats -> StatsPage(store, rides)
                    is Dest.StatsDetail -> StatsDetailPage(store, rides, top.section, top.period)
                    Dest.Garage -> GaragePage(store, rides)
                    is Dest.AddBike -> AddBikePage(store, rides, top.step, platform?.rideDetection, platform?.bikeModels)
                    is Dest.BikePage -> BikePage(store, rides, top.id, platform?.rideDetection, top.topic)
                    is Dest.Service -> ServicePage(store, rides, top.bikeId)
                    is Dest.Logbook -> LogbookPage(store, rides, top.bikeId)
                    is Dest.MaintenanceList -> MaintenanceListPage(store, rides, top.bikeId, undoSnackbar)
                    is Dest.MaintenanceAdd -> MaintenanceAddPage(store, rides, top.bikeId)
                    is Dest.MaintenanceEdit -> MaintenanceEditPage(store, rides, top.bikeId, top.task)
                    is Dest.LogbookForm -> LogbookFormPage(store, rides, top.bikeId, top.entryId, top.task)
                    is Dest.BikeHistory -> BikeHistoryPage(store, rides, top.bikeId, platform?.region, platform?.openUrl, canExport = platform?.bikeHistoryPdf != null)
                    is Dest.BikeHistoryExport -> BikeHistoryExportPage(store, rides, top.bikeId, platform?.region, platform?.bikeHistoryPdf)
                    is Dest.OfficialCheck -> OfficialCheckPage(store, rides, top.bikeId, top.kind, platform?.region, platform?.openUrl)
                    is Dest.LogbookEntry -> LogbookEntryPage(store, rides, top.bikeId, top.entryId, undoSnackbar)
                    Dest.Log -> LogPage(store, rides)
                    // Its zoom, selection and scroll stay while a curve sheet is open on top of it.
                    is Dest.Outing -> outings.SaveableStateProvider(outingKey(top)) {
                        OutingPage(store, rides, importActions, top.rideId, top.day, top.focus, undoSnackbar, platform?.rideReport)
                    }
                    is Dest.OutingDetail -> OutingDetailPage(store, rides, top.rideId, top.day, top.section, platform?.rideReport)
                    is Dest.Curve ->CurveSheetPage(store, rides, top.rideId, top.day, top.number)
                    Dest.Zones -> ZonesPage(store, rides, navigation, searchPlaces, searchOffline)
                    Dest.Groups -> GroupsPage(store, rides, platform, importActions, undoSnackbar)
                    Dest.GroupNew -> GroupNewPage(store, rides, platform)
                    is Dest.GroupDetail -> GroupDetailPage(store, rides, platform, importActions, top.id, top.joined, top.invite)
                    Dest.Places -> PlacesPage(store, rides, navigation, searchPlaces, searchOffline, platform?.placeShortcuts)
                    Dest.PhotoSpots -> PhotoSpotsPage(store, rides, platform?.openUrl, platform?.nostr, importActions?.shareText, platform?.photoSpotPhotos)
                    Dest.Privacy -> PrivacyPage(store, rides, backup, platform)
                    Dest.DeleteAll -> DeleteAllPage(store, rides, backup, platform)
                    Dest.Settings -> SettingsPage(store, rides, platform)
                    is Dest.SettingsGroup -> SettingsGroupPage(top.section, store, rides, platform, roadConditions)
                    Dest.RideLayouts -> RideLayoutsPage(store, rides, platform)
                    is Dest.RideLayoutEdit -> RideLayoutEditPage(store, rides, platform, top.profile)
                    Dest.Emergency -> EmergencyPage(store, rides, platform?.emergency, platform?.rideDetection)
                    Dest.Language -> LanguagePage(rides, platform)
                    Dest.MapData -> MapDataPage(rides, platform, store)
                    Dest.Info -> InfoPage(store, rides, platform, snackbar)
                    Dest.Licences -> LicencesPage(rides, platform)
                    Dest.Nostr -> platform?.nostr?.let { io.github.nanunic9379.rideplan.social.NostrSettingsPage(it, rides, platform.openUrl) }
                    Dest.Moderation -> platform?.nostr?.let { io.github.nanunic9379.rideplan.social.ModerationSettingsPage(it, rides) }
                    Dest.KeySave -> platform?.nostr?.let { io.github.nanunic9379.rideplan.social.KeySavePage(it, rides, platform.keyBackup) }
                    Dest.KeyRestore -> platform?.nostr?.let { io.github.nanunic9379.rideplan.social.KeyRestorePage(it, rides, platform.keyBackup) }
                    Dest.KeyAdvanced -> platform?.nostr?.let { io.github.nanunic9379.rideplan.social.KeyAdvancedPage(it, rides, platform.keyBackup) }
                    Dest.RoadReportData -> roadConditions?.let { RoadReportDataPage(it, rides, platform?.roadReportFiles, importActions?.shareFiles, snackbar, undoSnackbar) }
                    Dest.TrackMode -> io.github.nanunic9379.rideplan.track.TrackModePage(store, rides, navigation, platform?.fetchCircuit)
                    is Dest.SharedRide -> platform?.nostr?.let { io.github.nanunic9379.rideplan.social.SharedRidePage(it, store, rides, top.id, snackbar) }
                }
            }
        } else {
            Scaffold(
                bottomBar = { MainNavBar(rides) },
                floatingActionButton = {
                    // With no rides yet the empty state offers the same ways to start one (#526).
                    if (at.page == Page.HOME && importActions != null && !rides.busy && store.data.rides.isNotEmpty()) NewRideFab(importActions, rides)
                },
            ) { padding ->
                // The bar stays; only the body of the tab fades through.
                AnimatedContent(at.page, Modifier.fillMaxSize(), transitionSpec = { Motion.fadeThrough }, label = "tab") { page ->
                    when (page) {
                        Page.YOU -> YouTab(store, rides, platform, padding)
                        else -> RidesTab(store, rides, padding, importActions, platform, snackbar, undoSnackbar, onGoTo = if (navigation != null) ({ place -> rides.goTo(place) }) else null)
                    }
                }
            }
        }
    }
}

/** What the personal area shows: [depth] pages on top of the [page] tab, [top] the last one. */
private data class Shown(val depth: Int, val top: Dest?, val page: Page) {
    /**
     * The tabs are one page (they switch inside it, under a bar that stays), and the same outing
     * stays the same page when only its one-off focus request changes.
     */
    val key: Any get() = when (top) {
        null -> "tabs"
        is Dest.Outing -> outingKey(top)
        else -> top
    }
}

private fun outingKey(d: Dest.Outing) = "outing-${d.rideId}-${d.day}"
