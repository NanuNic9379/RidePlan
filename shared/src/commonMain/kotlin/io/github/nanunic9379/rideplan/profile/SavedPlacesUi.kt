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
import io.github.nanunic9379.rideplan.ride.PlaceResult
import io.github.nanunic9379.rideplan.route.OfflinePlaces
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.places_add
import io.github.nanunic9379.rideplan.resources.places_empty
import io.github.nanunic9379.rideplan.resources.places_full
import io.github.nanunic9379.rideplan.resources.places_move_up
import io.github.nanunic9379.rideplan.resources.places_text
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.zones_delete
import io.github.nanunic9379.rideplan.resources.zones_name
import io.github.nanunic9379.rideplan.resources.zones_name_default
import io.github.nanunic9379.rideplan.resources.zones_save
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ui.Radius
import org.jetbrains.compose.resources.stringResource

/**
 * Saved places (#170): the list, and adding one with the shared place input (#897): search,
 * the current position or coordinates. [locate] gives the
 * phone's position (null = no "My position" choice). Places stay on the phone.
 */
@Composable
fun SavedPlacesSection(store: ProfileStore, locate: (suspend () -> LatLon?)? = null,
    searchPlaces: (suspend (String) -> List<PlaceResult>)? = null,
    searchOffline: (suspend (String) -> OfflinePlaces)? = null,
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
        AddPlaceDialog(locate, searchPlaces, searchOffline, onDismiss = { adding = false }) { place, name, icon ->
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

@Composable
private fun AddPlaceDialog(
    locate: (suspend () -> LatLon?)?,
    searchPlaces: (suspend (String) -> List<PlaceResult>)?,
    searchOffline: (suspend (String) -> OfflinePlaces)?,
    onDismiss: () -> Unit,
    onSave: (place: LatLon, name: String, icon: PlaceIcon) -> Unit,
) {
    var icon by remember { mutableStateOf(PlaceIcon.PIN) }
    val input = remember { PlaceInputState() }
    val defaultName = stringResource(Res.string.zones_name_default)
    var name by remember { mutableStateOf(defaultName) }
    val place = input.point
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.places_add)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaceInput(input, locate, searchPlaces, savedPlaces = emptyList(), searchOffline = searchOffline) { name = it.take(SavedPlace.MAX_NAME) }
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
