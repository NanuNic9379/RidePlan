package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.ride.stopTagText
import io.github.nanunic9379.rideplan.ride.stopTags
import io.github.nanunic9379.rideplan.ride.StopTag
import io.github.nanunic9379.rideplan.ride.LetterBadge
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.DayPicker
import io.github.nanunic9379.rideplan.profile.MenuItem
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RenameDialog
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.StopDistances
import io.github.nanunic9379.rideplan.profile.TonalAction
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.compare_page_title
import io.github.nanunic9379.rideplan.resources.detail_discard
import io.github.nanunic9379.rideplan.resources.detail_done_times
import io.github.nanunic9379.rideplan.resources.detail_footer
import io.github.nanunic9379.rideplan.resources.detail_last_done
import io.github.nanunic9379.rideplan.resources.detail_not_done
import io.github.nanunic9379.rideplan.resources.detail_notes
import io.github.nanunic9379.rideplan.resources.detail_notes_help
import io.github.nanunic9379.rideplan.resources.detail_notes_hint
import io.github.nanunic9379.rideplan.resources.detail_open_map
import io.github.nanunic9379.rideplan.resources.detail_received
import io.github.nanunic9379.rideplan.resources.detail_sheet_row_sub
import io.github.nanunic9379.rideplan.resources.detail_stop_finish
import io.github.nanunic9379.rideplan.resources.detail_stop_from_start
import io.github.nanunic9379.rideplan.resources.detail_stop_start
import io.github.nanunic9379.rideplan.resources.detail_take_me_locating
import io.github.nanunic9379.rideplan.resources.detail_take_me_there
import io.github.nanunic9379.rideplan.resources.detail_view_map
import io.github.nanunic9379.rideplan.resources.menu_add_home_screen
import io.github.nanunic9379.rideplan.resources.menu_delete
import io.github.nanunic9379.rideplan.resources.menu_duplicate
import io.github.nanunic9379.rideplan.resources.ride_copy_name
import io.github.nanunic9379.rideplan.resources.menu_done
import io.github.nanunic9379.rideplan.resources.menu_more
import io.github.nanunic9379.rideplan.resources.menu_rename
import io.github.nanunic9379.rideplan.resources.menu_undo_done
import io.github.nanunic9379.rideplan.resources.nostr_section
import io.github.nanunic9379.rideplan.resources.preview_save
import io.github.nanunic9379.rideplan.resources.ride_stops
import io.github.nanunic9379.rideplan.resources.route_stops_title
import io.github.nanunic9379.rideplan.resources.share_gpx
import io.github.nanunic9379.rideplan.resources.sheet_title
import io.github.nanunic9379.rideplan.resources.snack_deleted
import io.github.nanunic9379.rideplan.resources.snack_done
import io.github.nanunic9379.rideplan.resources.snack_ride_removed
import io.github.nanunic9379.rideplan.resources.take_me_failed
import io.github.nanunic9379.rideplan.resources.take_me_ride_name
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.QrDialog
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.OutingSection
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.GroupLinkRenewalHost
import io.github.nanunic9379.rideplan.ride.RideDetails
import io.github.nanunic9379.rideplan.ride.RideGroupCard
import io.github.nanunic9379.rideplan.ride.RideGroupKey
import io.github.nanunic9379.rideplan.ride.RideBundle
import io.github.nanunic9379.rideplan.ride.RideLink
import io.github.nanunic9379.rideplan.ride.ShareIdentity
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.ShareDialog
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.currentPosition
import io.github.nanunic9379.rideplan.ride.groupKeyToShare
import io.github.nanunic9379.rideplan.ride.ChangeGroupSheet
import io.github.nanunic9379.rideplan.ride.groupOptionsOf
import io.github.nanunic9379.rideplan.live.GroupPick
import io.github.nanunic9379.rideplan.live.PickGroupSheet
import io.github.nanunic9379.rideplan.live.RideGroupRow
import io.github.nanunic9379.rideplan.live.UseExistingGroupRow
import io.github.nanunic9379.rideplan.live.groupTitle
import io.github.nanunic9379.rideplan.ride.sourceText
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.route.ownOptions
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Figure
import io.github.nanunic9379.rideplan.ui.Motion
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.TabularFigures
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Opens a saved ride on the map and remembers when (for "last opened"). */
fun openOnMap(store: ProfileStore, rides: RideScreenState, actions: ImportActions?, saved: SavedRide) {
    actions?.openRide?.invoke(saved.toRide())
    rides.savedId = saved.id
    store.update { it.opened(saved.id, store.time()) }
}

/**
 * Deletes [saved] with its recorded tracks; the snackbar's Undo puts both back where they were.
 * Shared by the ride page and the actions sheet of the list (#526).
 */
/** Makes a copy of [saved] named [copyName] (#632) and opens it, so it can be edited at once. */
internal fun duplicateRide(store: ProfileStore, rides: RideScreenState, saved: SavedRide, copyName: String) {
    val (fresh, newId) = store.data.duplicate(saved.id, copyName, store.time()) ?: return
    store.update { fresh }
    rides.open(Dest.RideDetail(newId))
}

internal fun deleteRide(store: ProfileStore, saved: SavedRide, message: String, undoSnackbar: (String, () -> Unit) -> Unit) {
    val index = store.data.rides.indexOfFirst { it.id == saved.id }
    val tracks = store.data.tracks.filter { it.rideId == saved.id }
    store.update { it.delete(saved.id) }
    undoSnackbar(message) {
        store.update { d -> d.restoreDeletedRide(saved, index, tracks) }
    }
}

/**
 * Duplicates the [selected] rides of the list in one save (#849); the snackbar's Undo removes the
 * copies again in one save. Returns the id of the first copy, or null if nothing was copied.
 */
internal fun duplicateRides(
    store: ProfileStore,
    selected: Set<String>,
    copyName: (SavedRide) -> String,
    message: String,
    undoSnackbar: (String, () -> Unit) -> Unit,
): String? {
    val (fresh, newIds) = store.data.duplicateRides(selected, copyName, store.time()) ?: return null
    store.update { fresh }
    undoSnackbar(message) { store.update { it.deleteRides(newIds.toSet()) } }
    return newIds.first()
}

/**
 * Deletes the [selected] rides of the list with their recorded tracks in one step (#614); the
 * snackbar's Undo puts all of them back where they were. [message] says how many went.
 */
internal fun deleteRides(store: ProfileStore, selected: Set<String>, message: String, undoSnackbar: (String, () -> Unit) -> Unit) {
    val gone = store.data.rides.withIndex().filter { it.value.id in selected }
    if (gone.isEmpty()) return
    val tracks = store.data.tracks.filter { it.rideId in selected }
    store.update { it.deleteRides(selected) }
    undoSnackbar(message) {
        store.update { d ->
            gone.fold(d) { acc, (index, ride) -> acc.restoreDeletedRide(ride, index, tracks.filter { it.rideId == ride.id }) }
        }
    }
}

/**
 * The share dialog of a saved ride (GPX, link or QR), for the ride page and the rides list.
 * [saved] null = nothing to share now; the QR stays up after the dialog closes.
 */
@Composable
internal fun RideShareHost(
    store: ProfileStore,
    rides: RideScreenState,
    actions: ImportActions?,
    platform: PlatformActions?,
    saved: SavedRide?,
    onDismiss: () -> Unit,
) {
    var qr by remember { mutableStateOf<String?>(null) }
    val share = actions?.shareGpx
    val groups = platform?.nostr?.groups
    val identity = store.data.shareIdentity(platform.shareKey(), platform.storedShareKey())
    if (saved != null && share != null) {
        val id = saved.id
        val ride = remember(saved) { saved.toRide() }
        val name = title(saved)
        ShareDialog(
            ride, store.data.privateZones, onDismiss = onDismiss,
            canRideTogether = groups != null,
            inGroup = groups?.groupFor(id) != null,
            gpxMode = store.data.settings.gpxMode,
            identity = identity,
            groupOptions = groupOptionsOf(groups, store.data.settings.offerExistingGroups),
            attachedGroupId = groups?.groupFor(id)?.groupId,
            lastGroupId = store.data.settings.lastShareGroupId.ifEmpty { null },
        ) { shown, asLink, together, mode, choice ->
            onDismiss()
            val out = identity.stamp(shown)
            if (asLink) {
                val key = groupKeyToShare(groups, id, together, store.data.profile.name, name, choice)
                if (key != null) groups?.groupFor(id)?.let { g -> store.editSettings { copy(lastShareGroupId = g.groupId) } }
                qr = savedRideLink(store, rides, saved, out, key)
            }
            else {
                store.update { it.copy(settings = it.settings.copy(gpxMode = mode)) }
                share(out, name, mode)
            }
        }
    }
    qr?.let { QrDialog(it, actions?.shareText, onDismiss = { qr = null }) }
}

/**
 * The link or QR text of [saved] as it may leave the phone ([out], after the private zones), with [group]'s
 * key when it is a group ride. The saved km of a computed road go with the stops (#105), unless the ends were cut.
 */
internal fun savedRideLink(store: ProfileStore, rides: RideScreenState, saved: SavedRide, out: Ride, group: RideGroupKey?): String {
    val ride = saved.toRide()
    val sender = if (saved.routeShape != null && out.stops == ride.stops && out.straightLines) {
        RideLink.SenderRoute(saved.km, noMotorways = store.data.bikeFor(saved)?.avoidsMotorways == true)
    } else null
    return RideLink.encode(out, ride.ownOptions ?: rides.options, group, sender)
}

/** [saved] as an entry of a bundle (#850): [out] is the ride after the private zones, with the same options and check value as a single link. */
internal fun savedRideEntry(store: ProfileStore, rides: RideScreenState, saved: SavedRide, out: Ride): RideBundle.Entry {
    val ride = saved.toRide()
    val sender = if (saved.routeShape != null && out.stops == ride.stops && out.straightLines) {
        RideLink.SenderRoute(saved.km, noMotorways = store.data.bikeFor(saved)?.avoidsMotorways == true)
    } else null
    return RideBundle.Entry(out, ride.ownOptions ?: rides.options, sender)
}

/**
 * "Take me to the start" (#402): a two-stop ride from [here] to the first stop of [saved] is opened
 * and routed with the rider's settings; navigation starts as soon as its road is ready.
 */
private fun takeMeToStart(rides: RideScreenState, actions: ImportActions, saved: SavedRide, here: LatLon, approachName: String) {
    val first = saved.stops.first()
    val approach = Ride(
        approachName,
        emptyList(),
        listOf(Stop(null, here), Stop(first.name, LatLon(first.lat, first.lon))),
        Ride.Source.PLANNED,
    )
    actions.openRide(approach)
    // After openRide: showing a ride clears these.
    rides.savedId = null
    rides.approachTo = saved.id
    rides.navigateWhenRouted = true
}

/** What a row of the ride page opens in a sheet (#526). */
private enum class DetailSheet { STOPS, RIDE_SHEET, NOTES, HISTORY, NOSTR }

/**
 * The page of a ride (#21, #526): its shape and numbers, one button for the map, then one card
 * of rows (stops, ride sheet, notes, history, Nostr) that open in a sheet. Rename, I rode it,
 * home screen and delete live in the ⋮. A ride received by link first asks whether to keep it.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun RideDetailPage(
    store: ProfileStore,
    rides: RideScreenState,
    actions: ImportActions?,
    id: String,
    snackbar: SnackbarHostState,
    platform: PlatformActions? = null,
    undoSnackbar: (String, () -> Unit) -> Unit,
    /** Where the rider is, for "Take me to the start" (#402); null = not offered. */
    navigation: io.github.nanunic9379.rideplan.nav.NavigationPlatform? = null,
) {
    val saved = store.data.rides.firstOrNull { it.id == id }
    if (saved == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val scope = rememberCoroutineScope()
    val deletedMessage = stringResource(Res.string.snack_deleted)
    val removedOutingMessage = stringResource(Res.string.snack_ride_removed)
    val name = title(saved)
    val copyName = stringResource(Res.string.ride_copy_name, name)
    val received = saved.received
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var pickDay by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var renewing by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<DetailSheet?>(null) }
    val elevation = rememberRideElevation(store.data.settings, saved, platform)
    if (rename) RenameDialog(saved.name.orEmpty(), onDismiss = { rename = false }, onSave = { n -> rename = false; store.update { it.rename(id, n) } })
    if (pickDay) DayPicker(onDismiss = { pickDay = false }, onPick = { day ->
        pickDay = false
        store.update { it.markRidden(id, day) }
        scope.launch { snackbar.showSnackbar(getString(Res.string.snack_done)) }
    })
    val share = actions?.shareGpx
    val groups = platform?.nostr?.groups
    RideShareHost(store, rides, actions, platform, saved.takeIf { sharing }, onDismiss = { sharing = false })
    GroupLinkRenewalHost(store, rides, actions, platform, saved.takeIf { renewing }, onClose = { renewing = false })

    val nostr = platform?.nostr?.takeIf { it.data.enabled }
    // A followed ride still looks for a newer version once when its page opens, as before the
    // Nostr section moved into its own sheet: a newer one shows up in the update card.
    if (nostr != null && nostr.data.followedFor(id) != null) {
        LaunchedEffect(id) { nostr.checkUpdate(id) }
    }

    fun delete() {
        rides.back()
        deleteRide(store, saved, deletedMessage, undoSnackbar)
    }

    fun removeLastOuting() {
        val day = saved.ridden.lastOrNull() ?: return
        val bike = saved.riddenWith[day]
        val note = saved.riddenNotes[day]
        val bikeId = saved.riddenBikeIds[day]
        val surface = saved.surface(day)
        store.update { it.undoRidden(id) }
        undoSnackbar(removedOutingMessage) {
            store.update { it.restoreRidden(id, day, bike, note, bikeId = bikeId, surface = surface) }
        }
    }

    sheet?.let { open ->
        ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(
                Modifier.navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (open) {
                    DetailSheet.STOPS -> Stops(saved)
                    DetailSheet.RIDE_SHEET -> RideSheetSection(store, saved, actions?.shareText, platform?.fetchWeather, elevation = elevation, onStopsReplaced = {
                        // The ride open on the map takes the new stops, or its next save would bring the old ones back.
                        if (rides.savedId == saved.id) store.data.rides.firstOrNull { it.id == saved.id }?.let { actions?.openRide?.invoke(it.toRide()) }
                    })
                    DetailSheet.NOTES -> Notes(store, saved)
                    DetailSheet.HISTORY -> {
                        val recorded = store.data.recordedDays(id)
                        History(
                            saved, store.data.bikes, recorded,
                            onOpen = { day -> sheet = null; rides.open(Dest.Outing(id, day)) },
                            onCompare = recorded.firstOrNull()?.takeIf { recorded.size >= 2 }?.let { day ->
                                { sheet = null; rides.open(Dest.OutingDetail(id, day, OutingSection.COMPARE)) }
                            },
                            onUndo = ::removeLastOuting,
                        )
                    }
                    DetailSheet.NOSTR -> nostr?.let {
                        io.github.nanunic9379.rideplan.social.NostrRideSection(it, store, saved, saved.toRide().ownOptions ?: rides.options, actions?.shareText, platform?.openUrl)
                    }
                }
            }
        }
    }

    SubPage(
        title = name,
        onBack = { rides.back() },
        actions = {
            StarButton(saved.favourite) { store.update { it.setFavourite(id, !saved.favourite) } }
            if (share != null) {
                IconButton(onClick = { sharing = true }, modifier = Modifier.size(Touch.Min)) {
                    Icon(AppIcons.Share, contentDescription = stringResource(Res.string.share_gpx))
                }
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(Touch.Min)) {
                    Icon(AppIcons.More, contentDescription = stringResource(Res.string.menu_more))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (received == null) {
                        MenuItem(AppIcons.Edit, stringResource(Res.string.menu_rename)) { menu = false; rename = true }
                        MenuItem(AppIcons.Check, stringResource(Res.string.menu_done)) { menu = false; pickDay = true }
                        platform?.rideShortcut?.let { shortcut ->
                            MenuItem(AppIcons.Phone, stringResource(Res.string.menu_add_home_screen)) { menu = false; shortcut.pin(id, name) }
                        }
                    }
                    MenuItem(AppIcons.Copy, stringResource(Res.string.menu_duplicate)) { menu = false; duplicateRide(store, rides, saved, copyName) }
                    DeleteMenuItem { menu = false; delete() }
                }
            }
        },
    ) {
        if (received != null) {
            NoteCard(
                AppIcons.Inbox,
                stringResource(Res.string.detail_received, dateText(received.at)),
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
        RideUpdateCard(store, saved)
        val attached = groups?.groupFor(id)
        var changing by remember { mutableStateOf(false) }
        val groupsOn = store.data.settings.groupsOn
        if (attached != null && groupsOn && groups != null) {
            // A group of its own is attached (#835): the sharing card names it, and Detach only drops the link.
            val groupName = groupTitle(attached)
            io.github.nanunic9379.rideplan.live.RoomShareCard(
                platform?.roomShare, store.data.settings, attached.groupId, groupName,
                onExplained = { store.editSettings { copy(roomShareExplained = true) } },
                allowed = store.data.settings.roomShare || groupsOn,
            )
            RideGroupRow(
                attached.groupId, groupName, peopleIn(groups, attached.groupId),
                onOpen = { rides.open(Dest.GroupDetail(attached.groupId)) },
                onDetach = { groups.detach(id) },
                onChange = if (store.data.settings.offerExistingGroups && groups.all().size > 1) ({ changing = true }) else null,
            )
            if (changing) ChangeGroupSheet(
                groupOptionsOf(groups, true), attached.groupId,
                onUse = { gid -> groups.attach(id, gid); changing = false },
                onDismiss = { changing = false },
            )
        } else if (attached != null && groups != null) {
            RideGroupCard(
                attached,
                onLeave = { groups.leave(id) },
                // Only the organiser, and only with the switch in Settings on.
                onRenew = if (attached.organizer && store.data.settings.groupLinkRenewal) ({ renewing = true }) else null,
            )
            // Sharing the position outside a ride (#617): only with its switch on, and where the phone can.
            io.github.nanunic9379.rideplan.live.RoomShareCard(
                platform?.roomShare, store.data.settings, attached.groupId, groupTitle(attached),
                onExplained = { store.editSettings { copy(roomShareExplained = true) } },
            )
        } else if (groupsOn && groups != null && groups.all().isNotEmpty()) {
            // "Ride together" keeps working; one more line offers a group the rider already has.
            val all = groups.all()
            var picking by remember { mutableStateOf(false) }
            val names = all.map { groupTitle(it) }
            UseExistingGroupRow(names.joinToString(", ")) { picking = true }
            if (picking) PickGroupSheet(
                all.zip(names) { g, n -> GroupPick(g.groupId, n) },
                onPick = { gid -> groups.attach(id, gid); picking = false },
                onDismiss = { picking = false },
            )
        }
        // The route draws itself once when the page opens (the system "remove animations" setting skips it).
        val drawn = remember(saved.id) { Animatable(0f) }
        LaunchedEffect(saved.id) { drawn.animateTo(1f, Motion.draw()) }
        RideSketch(
            listOf(saved.shape),
            Modifier.fillMaxWidth().aspectRatio(16f / 10f),
            background = MaterialTheme.colorScheme.surfaceContainer,
            grid = 24.dp,
            progress = { drawn.value },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.Bottom,
        ) {
            RideFigure(distanceNumber(saved.km), distanceUnit())
            saved.seconds?.let { RideFigure(durationText(it.toDouble()), null) }
            if (saved.stops.isNotEmpty()) {
                Text(
                    pluralStringResource(Res.plurals.ride_stops, saved.stops.size, saved.stops.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
        // Gain and highest point (#84): only where the terrain data of the whole route is on the phone.
        elevation?.let { ElevationTiles(it) }
        if (received != null) {
            Button(
                onClick = { store.update { it.keep(id) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) {
                Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.preview_save), style = MaterialTheme.typography.titleMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TonalAction(AppIcons.Map, stringResource(Res.string.detail_view_map), { openOnMap(store, rides, actions, saved) }, Modifier.weight(1f))
                OutlinedButton(
                    onClick = { delete() },
                    modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.detail_discard)) }
            }
        } else {
            Button(
                onClick = { openOnMap(store, rides, actions, saved) },
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) {
                Icon(AppIcons.Map, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.detail_open_map), style = MaterialTheme.typography.titleMedium)
            }
            val start = saved.stops.firstOrNull()
            if (navigation != null && start != null && actions != null) {
                val failed = stringResource(Res.string.take_me_failed)
                val approachName = stringResource(Res.string.take_me_ride_name, name)
                var locating by remember { mutableStateOf(false) }
                TextButton(
                    onClick = {
                        if (!locating) {
                            locating = true
                            scope.launch {
                                // Asks for the permission when needed; null when refused or no fix in time.
                                val here = navigation.currentPosition()
                                locating = false
                                if (here == null) {
                                    snackbar.showSnackbar(failed)
                                } else {
                                    takeMeToStart(rides, actions, saved, here, approachName)
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
                ) {
                    Icon(AppIcons.MyLocation, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                    Text(stringResource(if (locating) Res.string.detail_take_me_locating else Res.string.detail_take_me_there))
                }
            }
        }
        // Who made the ride and who sent it (#847); the outings count only for a ride that is kept.
        RideDetailsCard(
            RideDetails.of(saved.toRide(), if (received == null) saved.ridden.size else 0),
            onTimes = { sheet = DetailSheet.HISTORY },
        )
        val rows = buildList {
            if (saved.stops.isNotEmpty()) add(DetailSheet.STOPS)
            if (saved.stops.size >= 2) add(DetailSheet.RIDE_SHEET)
            if (received == null) {
                add(DetailSheet.NOTES)
                add(DetailSheet.HISTORY)
            }
            if (nostr != null) add(DetailSheet.NOSTR)
        }
        if (rows.isNotEmpty()) {
            RowGroup {
                rows.forEachIndexed { i, row ->
                    if (i > 0) GroupDivider()
                    when (row) {
                        DetailSheet.STOPS -> {
                            val names = saved.stops.mapNotNull { it.name }
                            NavRow(
                                AppIcons.Pin,
                                stringResource(Res.string.route_stops_title),
                                subtitle = if (names.size >= 2) names.joinToString(" → ")
                                else pluralStringResource(Res.plurals.ride_stops, saved.stops.size, saved.stops.size),
                                onClick = { sheet = row },
                            )
                        }
                        DetailSheet.RIDE_SHEET -> NavRow(
                            AppIcons.Document,
                            stringResource(Res.string.sheet_title),
                            subtitle = stringResource(Res.string.detail_sheet_row_sub),
                            onClick = { sheet = row },
                        )
                        DetailSheet.NOTES -> NavRow(
                            AppIcons.Notes,
                            stringResource(Res.string.detail_notes),
                            subtitle = saved.notes.lineSequence().firstOrNull { it.isNotBlank() }?.take(80)
                                ?: stringResource(Res.string.detail_notes_hint),
                            onClick = { sheet = row },
                        )
                        DetailSheet.HISTORY -> {
                            val n = saved.ridden.size
                            val last = saved.ridden.maxOrNull()
                            NavRow(
                                AppIcons.History,
                                if (n == 0) stringResource(Res.string.detail_not_done) else pluralStringResource(Res.plurals.detail_done_times, n, n),
                                subtitle = last?.let { stringResource(Res.string.detail_last_done, dateText(it)) },
                                // Nothing to list yet: the row says so, and "I rode it" is in the ⋮.
                                onClick = if (n > 0) ({ sheet = row }) else null,
                            )
                        }
                        DetailSheet.NOSTR -> NavRow(
                            AppIcons.Group,
                            stringResource(Res.string.nostr_section),
                            onClick = { sheet = row },
                        )
                    }
                }
            }
        }
        // Stars and comments of a ride that lives on Nostr (#194, #195): its own page, each part with a switch.
        if (nostr != null && received == null) io.github.nanunic9379.rideplan.social.RideFeedbackRow(nostr, saved, rides)
        Text(
            stringResource(Res.string.detail_footer, sourceText(saved.toRide()), dateText(saved.savedAt)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
    }
}

/** "Delete" in a ⋮ menu: in the error colour, so it is never tapped by mistake for another item. */
@Composable
internal fun DeleteMenuItem(onClick: () -> Unit) {
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(stringResource(Res.string.menu_delete), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error) },
        onClick = onClick,
        leadingIcon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        modifier = Modifier.heightIn(min = Touch.Glove),
    )
}

private fun fmt(v: Double): String = ((v * 10_000).toLong() / 10_000.0).toString()

/** A ride figure set like a dashboard: big tabular number, small unit. */
@Composable
private fun RideFigure(value: String, unit: String?) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Figure(value, style = MaterialTheme.typography.headlineMedium.merge(TabularFigures), color = MaterialTheme.colorScheme.primary)
        if (unit != null) {
            Text(unit, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

/** The stops of the ride, with how far each one is from the start along the road. */
@Composable
private fun Stops(saved: SavedRide) {
    SectionLabel(stringResource(Res.string.route_stops_title))
    // Distance from the start only along a real road: the track or the calculated shape.
    val alongKm = remember(saved.id, saved.track, saved.routeShape, saved.stops) {
        if (saved.track.size >= 4 || saved.routeShape != null) StopDistances.along(saved.shape, saved.stops.map { LatLon(it.lat, it.lon) })
        else saved.stops.map { null }
    }
    val tags = remember(saved.stops) { stopTags(saved.stops.map { it.toStop() }) }
    Column {
        saved.stops.forEachIndexed { i, stop -> StopRow(i, tags, stop.name, stop.lat, stop.lon, alongKm[i]) }
    }
}

/**
 * One stop: what it is in the ride (start, stop n, finish), its name when the ride has one,
 * then how far from the start and the coordinates, small. No place name is made up.
 */
@Composable
private fun StopRow(index: Int, tags: List<StopTag>, name: String?, lat: Double, lon: Double, alongKm: Double?) {
    val role = when {
        index == 0 -> stringResource(Res.string.detail_stop_start)
        index == tags.lastIndex -> stringResource(Res.string.detail_stop_finish)
        else -> stopTagText(tags[index])
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Min).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // As on the map: white with a dark ring, the finish all dark.
        val ink = MaterialTheme.colorScheme.onSurface
        val finish = index == tags.lastIndex && index > 0
        Box(Modifier.padding(top = 4.dp).size(24.dp), contentAlignment = Alignment.Center) {
            val letter = tags[index].letter
            if (letter != null) LetterBadge(letter) else Box(
                Modifier.size(12.dp)
                    .background(if (finish) ink else MaterialTheme.colorScheme.surface, CircleShape)
                    .border(2.5.dp, ink, CircleShape),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(role, style = MaterialTheme.typography.titleMedium)
            if (name != null) Text(name, style = MaterialTheme.typography.bodyMedium)
            // The start is where the distances count from: no "0 km" there.
            val distance = alongKm?.takeIf { index > 0 }?.let { stringResource(Res.string.detail_stop_from_start, distanceText(it)) }
            // Raw coordinates only for a stop with no name (#300).
            val where = if (name == null) "${fmt(lat)}, ${fmt(lon)}" else null
            val line = listOfNotNull(distance, where).joinToString(" · ")
            if (line.isNotEmpty()) Text(
                line,
                style = MaterialTheme.typography.bodySmall.merge(TabularFigures),
                color = muted,
            )
        }
    }
}

/** Private notes: saved as you type, never in the GPX or the link. */
@Composable
private fun Notes(store: ProfileStore, saved: SavedRide) {
    var text by remember(saved.id) { mutableStateOf(saved.notes) }
    LaunchedEffect(text) {
        if (text == saved.notes) return@LaunchedEffect
        delay(400)
        store.update { it.setNotes(saved.id, text) }
    }
    SectionLabel(stringResource(Res.string.detail_notes))
    OutlinedTextField(
        value = text,
        onValueChange = { text = it.take(2000) },
        placeholder = { Text(stringResource(Res.string.detail_notes_hint)) },
        leadingIcon = { Icon(AppIcons.Notes, contentDescription = null) },
        supportingText = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(AppIcons.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                Text(stringResource(Res.string.detail_notes_help))
            }
        },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun History(
    saved: SavedRide,
    bikes: List<Bike>,
    recorded: List<Long>,
    onOpen: (Long) -> Unit,
    onCompare: (() -> Unit)?,
    onUndo: () -> Unit,
) {
    val n = saved.ridden.size
    SectionLabel(if (n == 0) stringResource(Res.string.detail_not_done) else pluralStringResource(Res.plurals.detail_done_times, n, n))
    for (day in saved.ridden.sortedDescending()) {
        val open = day in recorded
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = if (open) Touch.Min else 40.dp)
                .then(if (open) Modifier.clickable { onOpen(day) } else Modifier),
        ) {
            Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(
                listOfNotNull(dateText(day), saved.bikeName(day, bikes), saved.riddenNotes[day]).joinToString(" · "),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            if (open) Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (onCompare != null) {
        RowGroup { NavRow(AppIcons.Loop, stringResource(Res.string.compare_page_title), onClick = onCompare) }
    }
    if (n > 0) {
        TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.menu_undo_done)) }
    }
}
