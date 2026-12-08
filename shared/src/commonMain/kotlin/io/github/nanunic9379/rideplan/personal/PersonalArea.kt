package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.snack_undo
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import io.github.nanunic9379.rideplan.profile.BackupActions
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.RideScreenState

/**
 * The personal area (#21): the Rides and You tabs with the bottom bar, and the pages opened
 * on top of them (two levels below a tab; three for the sheet of a curve of an outing). Back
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
) {
    val scope = rememberCoroutineScope()
    val undoSnackbar: (String, () -> Unit) -> Unit = { message, onUndo ->
        scope.launch {
            if (snackbar.showSnackbar(message, getString(Res.string.snack_undo)) == androidx.compose.material3.SnackbarResult.ActionPerformed) onUndo()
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
    val top = rides.stack.lastOrNull()
    if (top != null) {
        Surface(Modifier.fillMaxSize()) {
            when (top) {
                is Dest.RideDetail -> RideDetailPage(store, rides, importActions, top.id, snackbar, platform, undoSnackbar, navigation)
                Dest.EditProfile -> EditProfilePage(store, rides)
                Dest.Stats -> StatsPage(store, rides)
                Dest.Trends -> RidingTrendsPage(store, rides)
                Dest.Garage -> GaragePage(store, rides)
                is Dest.BikePage -> BikePage(store, rides, top.id)
                Dest.Log -> LogPage(store, rides)
                // Its zoom, selection and scroll stay while a curve sheet is open on top of it.
                is Dest.Outing -> outings.SaveableStateProvider(outingKey(top)) {
                    OutingPage(store, rides, importActions, top.rideId, top.day, top.focus, undoSnackbar, platform?.rideReport)
                }
                is Dest.Curve -> CurveSheetPage(store, rides, top.rideId, top.day, top.number)
                Dest.Zones -> ZonesPage(store, rides)
                Dest.PhotoSpots -> PhotoSpotsPage(store, rides, platform?.openUrl, platform?.nostr, importActions?.shareText)
                Dest.Privacy -> PrivacyPage(store, rides, backup, platform)
                Dest.DeleteAll -> DeleteAllPage(store, rides, backup, platform)
                Dest.Settings -> SettingsPage(store, rides, platform)
                Dest.Emergency -> EmergencyPage(store, rides, platform?.emergency)
                Dest.Language -> LanguagePage(rides, platform)
                Dest.MapData -> MapDataPage(rides, platform, store)
                Dest.Info -> InfoPage(store, rides, platform)
                Dest.Licences -> LicencesPage(rides, platform)
                Dest.Nostr -> platform?.nostr?.let { io.github.nanunic9379.rideplan.social.NostrSettingsPage(it, rides, platform.openUrl) }
            }
        }
        return
    }
    Scaffold(
        bottomBar = { MainNavBar(rides) },
        floatingActionButton = {
            if (rides.page == Page.HOME && importActions != null && !rides.busy) NewRideFab(importActions, rides)
        },
    ) { padding ->
        when (rides.page) {
            Page.YOU -> YouTab(store, rides, platform, padding)
            else -> RidesTab(store, rides, padding)
        }
    }
}

private fun outingKey(d: Dest.Outing) = "outing-${d.rideId}-${d.day}"
