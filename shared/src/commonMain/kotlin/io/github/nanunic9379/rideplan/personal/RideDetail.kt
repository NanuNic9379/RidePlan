package io.github.nanunic9379.rideplan.personal

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import io.github.nanunic9379.rideplan.profile.MenuItem
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RenameDialog
import io.github.nanunic9379.rideplan.profile.DayPicker
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.StopDistances
import io.github.nanunic9379.rideplan.profile.TonalAction
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.detail_discard
import io.github.nanunic9379.rideplan.resources.detail_done_times
import io.github.nanunic9379.rideplan.resources.detail_footer
import io.github.nanunic9379.rideplan.resources.detail_not_done
import io.github.nanunic9379.rideplan.resources.detail_notes
import io.github.nanunic9379.rideplan.resources.detail_notes_help
import io.github.nanunic9379.rideplan.resources.detail_notes_hint
import io.github.nanunic9379.rideplan.resources.detail_open_map
import io.github.nanunic9379.rideplan.resources.detail_received
import io.github.nanunic9379.rideplan.resources.detail_stop_finish
import io.github.nanunic9379.rideplan.resources.detail_stop_from_start
import io.github.nanunic9379.rideplan.resources.detail_stop_n
import io.github.nanunic9379.rideplan.resources.detail_stop_start
import io.github.nanunic9379.rideplan.resources.detail_view_map
import io.github.nanunic9379.rideplan.resources.detail_take_me_locating
import io.github.nanunic9379.rideplan.resources.detail_take_me_there
import io.github.nanunic9379.rideplan.resources.take_me_failed
import io.github.nanunic9379.rideplan.resources.take_me_ride_name
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.currentPosition
import io.github.nanunic9379.rideplan.resources.menu_add_home_screen
import io.github.nanunic9379.rideplan.resources.menu_delete
import io.github.nanunic9379.rideplan.resources.menu_done
import io.github.nanunic9379.rideplan.resources.menu_more
import io.github.nanunic9379.rideplan.resources.menu_rename
import io.github.nanunic9379.rideplan.resources.menu_undo_done
import io.github.nanunic9379.rideplan.resources.preview_save
import io.github.nanunic9379.rideplan.resources.ride_stops
import io.github.nanunic9379.rideplan.resources.route_stops_title
import io.github.nanunic9379.rideplan.resources.share_gpx
import io.github.nanunic9379.rideplan.resources.snack_deleted
import io.github.nanunic9379.rideplan.resources.snack_done
import io.github.nanunic9379.rideplan.resources.snack_ride_removed
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.QrDialog
import io.github.nanunic9379.rideplan.ride.RideGroupCard
import io.github.nanunic9379.rideplan.ride.RideLink
import io.github.nanunic9379.rideplan.ride.groupKeyToShare
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.ShareDialog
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

/**
 * The page of a ride (#21): its shape, numbers, the map button, stops, your private notes and
 * when you rode it. A ride received by link first asks whether to keep it.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var pickDay by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf<String?>(null) }
    if (rename) RenameDialog(saved.name.orEmpty(), onDismiss = { rename = false }, onSave = { n -> rename = false; store.update { it.rename(id, n) } })
    if (pickDay) DayPicker(onDismiss = { pickDay = false }, onPick = { day ->
        pickDay = false
        store.update { it.markRidden(id, day) }
        scope.launch { snackbar.showSnackbar(getString(Res.string.snack_done)) }
    })
    val share = actions?.shareGpx
    val groups = platform?.nostr?.groups
    if (sharing && share != null) {
        val ride = saved.toRide()
        ShareDialog(
            ride, store.data.privateZones, onDismiss = { sharing = false },
            canRideTogether = groups != null,
            inGroup = groups?.groupFor(id) != null,
            gpxMode = store.data.settings.gpxMode,
        ) { out, asLink, together, mode ->
            sharing = false
            // The saved km of a computed road go with the stops (#105), unless the ends were cut.
            val sender = if (saved.routeShape != null && out.stops == ride.stops && out.straightLines) {
                RideLink.SenderRoute(saved.km, noMotorways = store.data.bikeFor(saved)?.avoidsMotorways == true)
            } else null
            if (asLink) qr = RideLink.encode(out, ride.ownOptions ?: rides.options, groupKeyToShare(groups, id, together, store.data.profile.name), sender)
            else {
                store.update { it.copy(settings = it.settings.copy(gpxMode = mode)) }
                share(out, name, mode)
            }
        }
    }
    qr?.let { QrDialog(it, actions?.shareText, onDismiss = { qr = null }) }

    fun delete() {
        val index = store.data.rides.indexOf(saved)
        store.update { it.delete(id) }
        rides.back()
        undoSnackbar(deletedMessage) {
            store.update { d -> d.restoreDeletedRide(saved, index) }
        }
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
                    platform?.rideShortcut?.takeIf { saved.received == null }?.let { shortcut ->
                        MenuItem(AppIcons.Phone, stringResource(Res.string.menu_add_home_screen)) { menu = false; shortcut.pin(id, name) }
                    }
                    MenuItem(AppIcons.Delete, stringResource(Res.string.menu_delete)) { menu = false; delete() }
                }
            }
        },
    ) {
        val received = saved.received
        if (received != null) {
            NoteCard(
                AppIcons.Inbox,
                stringResource(Res.string.detail_received, dateText(received.at)),
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
        RideUpdateCard(store, saved)
        groups?.groupFor(id)?.let { group -> RideGroupCard(group, onLeave = { groups.leave(id) }) }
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
                TonalAction(
                    AppIcons.MyLocation,
                    stringResource(if (locating) Res.string.detail_take_me_locating else Res.string.detail_take_me_there),
                    {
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
                    Modifier.fillMaxWidth(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TonalAction(AppIcons.Check, stringResource(Res.string.menu_done), { pickDay = true }, Modifier.weight(1f))
                TonalAction(AppIcons.Edit, stringResource(Res.string.menu_rename), { rename = true }, Modifier.weight(1f))
            }
        }
        if (saved.stops.isNotEmpty()) {
            SectionLabel(stringResource(Res.string.route_stops_title))
            // Distance from the start only along a real road: the track or the calculated shape.
            val alongKm = remember(saved.id, saved.track, saved.routeShape, saved.stops) {
                if (saved.track.size >= 4 || saved.routeShape != null) StopDistances.along(saved.shape, saved.stops.map { LatLon(it.lat, it.lon) })
                else saved.stops.map { null }
            }
            Column {
                saved.stops.forEachIndexed { i, stop -> StopRow(i, saved.stops.size, stop.name, stop.lat, stop.lon, alongKm[i]) }
            }
        }
        if (saved.stops.size >= 2) RideSheetSection(store, saved, actions?.shareText, platform?.fetchWeather)
        platform?.nostr?.let { io.github.nanunic9379.rideplan.social.NostrRideSection(it, store, saved, saved.toRide().ownOptions ?: rides.options, actions?.shareText) }
        if (received == null) {
            Notes(store, saved)
            History(saved, store.data.bikes, onUndo = ::removeLastOuting)
        }
        Text(
            stringResource(Res.string.detail_footer, sourceText(saved.toRide()), dateText(saved.savedAt)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
    }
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

/**
 * One stop: what it is in the ride (start, stop n, finish), its name when the ride has one,
 * then how far from the start and the coordinates, small. No place name is made up.
 */
@Composable
private fun StopRow(index: Int, count: Int, name: String?, lat: Double, lon: Double, alongKm: Double?) {
    val role = when {
        index == 0 -> stringResource(Res.string.detail_stop_start)
        index == count - 1 -> stringResource(Res.string.detail_stop_finish)
        else -> stringResource(Res.string.detail_stop_n, index + 1)
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Min).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // As on the map: white with a dark ring, the finish all dark.
        val ink = MaterialTheme.colorScheme.onSurface
        val finish = index == count - 1 && count > 1
        Box(Modifier.padding(top = 4.dp).size(24.dp), contentAlignment = Alignment.Center) {
            Box(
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
private fun History(saved: SavedRide, bikes: List<Bike>, onUndo: () -> Unit) {
    val n = saved.ridden.size
    SectionLabel(if (n == 0) stringResource(Res.string.detail_not_done) else pluralStringResource(Res.plurals.detail_done_times, n, n))
    for (day in saved.ridden.sortedDescending()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.heightIn(min = 40.dp)) {
            Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(
                listOfNotNull(dateText(day), saved.bikeName(day, bikes), saved.riddenNotes[day]).joinToString(" · "),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
    if (n > 0) {
        TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.menu_undo_done)) }
    }
}
