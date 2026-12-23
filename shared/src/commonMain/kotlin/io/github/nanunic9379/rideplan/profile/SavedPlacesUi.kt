package io.github.nanunic9379.rideplan.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.resources.menu_add_home_screen
import io.github.nanunic9379.rideplan.resources.menu_more
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.resources.place_edit
import io.github.nanunic9379.rideplan.resources.place_edit_title
import io.github.nanunic9379.rideplan.resources.place_icon_choose
import androidx.compose.runtime.LaunchedEffect
import io.github.nanunic9379.rideplan.ride.PlaceResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import io.github.nanunic9379.rideplan.resources.places_search
import io.github.nanunic9379.rideplan.resources.places_search_loading
import io.github.nanunic9379.rideplan.resources.places_search_failed
import io.github.nanunic9379.rideplan.resources.plan_search_empty
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.places_add
import io.github.nanunic9379.rideplan.resources.places_empty
import io.github.nanunic9379.rideplan.resources.places_full
import io.github.nanunic9379.rideplan.resources.places_here
import io.github.nanunic9379.rideplan.resources.places_here_failed
import io.github.nanunic9379.rideplan.resources.places_move_up
import io.github.nanunic9379.rideplan.resources.places_text
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.zones_candidate
import io.github.nanunic9379.rideplan.resources.zones_candidate_unnamed
import io.github.nanunic9379.rideplan.resources.zones_coords
import io.github.nanunic9379.rideplan.resources.zones_coords_help
import io.github.nanunic9379.rideplan.resources.zones_coords_invalid
import io.github.nanunic9379.rideplan.resources.zones_delete
import io.github.nanunic9379.rideplan.resources.zones_name
import io.github.nanunic9379.rideplan.resources.zones_name_default
import io.github.nanunic9379.rideplan.resources.zones_other_place
import io.github.nanunic9379.rideplan.resources.zones_save
import io.github.nanunic9379.rideplan.resources.zones_suggested
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZones
import io.github.nanunic9379.rideplan.ui.Radius
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Saved places (#170): the list, and adding one from where the
 * rides start and finish, from the current position or from coordinates. [locate] gives the
 * phone's position (null = no "My position" choice). Places stay on the phone.
 */
@Composable
fun SavedPlacesSection(store: ProfileStore, locate: (suspend () -> LatLon?)? = null,
    searchPlaces: (suspend (String) -> List<PlaceResult>)? = null,
    shortcuts: io.github.nanunic9379.rideplan.personal.PlaceShortcutActions? = null,
) {
    val places = store.data.places
    // "Add to home screen" (#755): only while the rider has launcher shortcuts and Go to on.
    val canPin = shortcuts != null && store.data.settings.launcherShortcuts && store.data.settings.quickPlaces
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavedPlace?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Showing them on the Explore map is switched in the Map layers sheet only (#517).
        Text(stringResource(Res.string.places_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (places.isEmpty()) {
            Text(stringResource(Res.string.places_empty), style = MaterialTheme.typography.bodyMedium)
        }
        places.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(p.pin.vector, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 12.dp))
                Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { editing = p }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.place_edit))
                }
                if (i > 0) {
                    TextButton(onClick = { store.update { it.movePlaceUp(p.id) } }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(Res.string.places_move_up))
                    }
                }
                TextButton(onClick = { store.update { it.deletePlace(p.id) } }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.zones_delete))
                }
                if (canPin && shortcuts != null) {
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                            Icon(AppIcons.More, contentDescription = stringResource(Res.string.menu_more))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            MenuItem(AppIcons.Phone, stringResource(Res.string.menu_add_home_screen)) { menu = false; shortcuts.pin(p.id, p.name) }
                        }
                    }
                }
            }
        }
        if (places.size >= SavedPlace.MAX_PLACES) {
            Text(stringResource(Res.string.places_full), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            FilledTonalButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = Radius.Control) {
                Text(stringResource(Res.string.places_add))
            }
        }
    }
    if (adding) {
        // Ride ends are proposed as for private zones; places already saved are not proposed again.
        val candidates = remember(store.data) {
            PrivateZones.candidates(store.data.rides, emptyList()).filter { c -> places.none { distanceM(it.point, c.point) <= 100 } }.take(5)
        }
        AddPlaceDialog(candidates, locate, searchPlaces, onDismiss = { adding = false }) { place, name, icon ->
            adding = false
            store.update { it.savePlace(SavedPlace.of(ProfileData.newId(), name, place, name, icon)) }
        }
    }
    editing?.let { place ->
        EditPlaceDialog(place, onDismiss = { editing = null }) { name, icon ->
            editing = null
            // Same id: the place keeps its position in the list and on the map.
            store.update { it.savePlace(place.copy(name = name.trim().take(SavedPlace.MAX_NAME).ifBlank { place.name }, icon = icon.key)) }
        }
    }
}

/**
 * The pins a place can wear (#501), one round 48 dp button each: icon on a tinted disc when
 * picked. TalkBack reads the icon's name and whether it is the selected one.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PlaceIconPicker(selected: PlaceIcon, onSelect: (PlaceIcon) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(Res.string.place_icon_choose), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaceIcon.entries.forEach { icon ->
                val on = icon == selected
                val label = stringResource(icon.label)
                Surface(
                    shape = CircleShape,
                    color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Touch.Min).selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(icon) })
                        .semantics { contentDescription = label },
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(icon.vector, contentDescription = null) }
                }
            }
        }
    }
}

/** Renames a saved place and changes its pin (#501). */
@Composable
private fun EditPlaceDialog(place: SavedPlace, onDismiss: () -> Unit, onSave: (name: String, icon: PlaceIcon) -> Unit) {
    var name by remember { mutableStateOf(place.name) }
    var icon by remember { mutableStateOf(place.pin) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.place_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(SavedPlace.MAX_NAME) },
                    label = { Text(stringResource(Res.string.zones_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                PlaceIconPicker(icon, onSelect = { icon = it })
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, icon) }, enabled = name.isNotBlank(), shape = Radius.Control) { Text(stringResource(Res.string.zones_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

private fun distanceM(a: LatLon, b: LatLon): Double = io.github.nanunic9379.rideplan.ride.distanceKm(a, b) * 1000

@Composable
private fun AddPlaceDialog(
    candidates: List<PrivateZones.Candidate>,
    locate: (suspend () -> LatLon?)?,
    searchPlaces: (suspend (String) -> List<PlaceResult>)?,
    onDismiss: () -> Unit,
    onSave: (place: LatLon, name: String, icon: PlaceIcon) -> Unit,
) {
    var icon by remember { mutableStateOf(PlaceIcon.PIN) }
    // Index in candidates; HERE = the phone's position; OTHER = coordinates typed by hand.
    var picked by remember { mutableStateOf(if (candidates.isEmpty() && locate == null && searchPlaces == null) OTHER else if (candidates.isEmpty()) HERE else 0) }
    var coords by remember { mutableStateOf("") }
    var here by remember { mutableStateOf<LatLon?>(null) }
    var locating by remember { mutableStateOf(false) }
    var locateFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val defaultName = stringResource(Res.string.zones_name_default)
    var name by remember { mutableStateOf(defaultName) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var searchPick by remember { mutableStateOf<PlaceResult?>(null) }
    // Same debounce as the planner search: only what the rider typed, only after a pause.
    LaunchedEffect(query, searchPlaces) {
        val search = searchPlaces ?: return@LaunchedEffect
        val q = query.trim()
        if (q.length < 3) return@LaunchedEffect
        delay(1_000)
        if (q != query.trim()) return@LaunchedEffect
        searching = true
        searchFailed = false
        try {
            results = search(q).take(5)
            searched = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            results = emptyList()
            searchFailed = true
            searched = true
        } finally {
            searching = false
        }
    }
    val place = when (picked) {
        SEARCH -> searchPick?.point
        HERE -> here
        OTHER -> PrivateZones.parseLatLon(coords)
        else -> candidates.getOrNull(picked)?.point
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.places_add)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (searchPlaces != null) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            results = emptyList()
                            searched = false
                            searchFailed = false
                        },
                        label = { Text(stringResource(Res.string.places_search)) },
                        singleLine = true,
                        trailingIcon = { if (searching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (searching) {
                        Text(stringResource(Res.string.places_search_loading), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (searchFailed) {
                        Text(stringResource(Res.string.places_search_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    } else if (searched && results.isEmpty()) {
                        Text(stringResource(Res.string.plan_search_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    results.forEach { r ->
                        Choice(r.name, picked == SEARCH && searchPick == r) {
                            picked = SEARCH
                            searchPick = r
                            name = r.name.take(SavedPlace.MAX_NAME)
                        }
                    }
                }
                if (candidates.isNotEmpty()) {
                    Text(stringResource(Res.string.zones_suggested), style = MaterialTheme.typography.bodyMedium)
                    candidates.forEachIndexed { i, c ->
                        val label = c.rideName?.let { stringResource(Res.string.zones_candidate, it, c.rides) }
                            ?: stringResource(Res.string.zones_candidate_unnamed, c.rides)
                        Choice(label, picked == i) { picked = i }
                    }
                }
                if (locate != null) {
                    Choice(stringResource(Res.string.places_here), picked == HERE) {
                        picked = HERE
                        if (here == null && !locating) {
                            locating = true
                            locateFailed = false
                            scope.launch {
                                here = locate()
                                locating = false
                                locateFailed = here == null
                            }
                        }
                    }
                    if (picked == HERE && locateFailed) {
                        Text(stringResource(Res.string.places_here_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
                if (candidates.isNotEmpty() || locate != null) {
                    Choice(stringResource(Res.string.zones_other_place), picked == OTHER) { picked = OTHER }
                }
                if (picked == OTHER) {
                    OutlinedTextField(
                        value = coords,
                        onValueChange = { coords = it },
                        label = { Text(stringResource(Res.string.zones_coords)) },
                        placeholder = { Text("40.6667, 16.6043") },
                        isError = coords.isNotBlank() && place == null,
                        supportingText = {
                            Text(stringResource(if (coords.isNotBlank() && place == null) Res.string.zones_coords_invalid else Res.string.zones_coords_help))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(SavedPlace.MAX_NAME) },
                    label = { Text(stringResource(Res.string.zones_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                PlaceIconPicker(icon, onSelect = { icon = it })
            }
        },
        confirmButton = {
            Button(onClick = { place?.let { onSave(it, name.ifBlank { defaultName }, icon) } }, enabled = place != null, shape = Radius.Control) {
                Text(stringResource(Res.string.zones_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

private const val SEARCH = -3
private const val HERE = -2
private const val OTHER = -1
