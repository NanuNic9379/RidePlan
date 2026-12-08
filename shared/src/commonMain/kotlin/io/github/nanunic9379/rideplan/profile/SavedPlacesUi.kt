package io.github.nanunic9379.rideplan.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import io.github.nanunic9379.rideplan.personal.SwitchRow
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.places_add
import io.github.nanunic9379.rideplan.resources.places_empty
import io.github.nanunic9379.rideplan.resources.places_full
import io.github.nanunic9379.rideplan.resources.places_here
import io.github.nanunic9379.rideplan.resources.places_here_failed
import io.github.nanunic9379.rideplan.resources.places_move_up
import io.github.nanunic9379.rideplan.resources.places_switch
import io.github.nanunic9379.rideplan.resources.places_switch_help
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
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Saved places (#170): the list, the switch for the Explore row, and adding one from where the
 * rides start and finish, from the current position or from coordinates. [locate] gives the
 * phone's position (null = no "My position" choice). Places stay on the phone.
 */
@Composable
fun SavedPlacesSection(store: ProfileStore, locate: (suspend () -> LatLon?)? = null) {
    val places = store.data.places
    var adding by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The switch lives with the places: off hides the row on the Explore map.
        SwitchRow(AppIcons.Pin, stringResource(Res.string.places_switch), stringResource(Res.string.places_switch_help), store.data.settings.quickPlaces) { v ->
            store.update { it.copy(settings = it.settings.copy(quickPlaces = v)) }
        }
        Text(stringResource(Res.string.places_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (places.isEmpty()) {
            Text(stringResource(Res.string.places_empty), style = MaterialTheme.typography.bodyMedium)
        }
        places.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (i > 0) {
                    TextButton(onClick = { store.update { it.movePlaceUp(p.id) } }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(Res.string.places_move_up))
                    }
                }
                TextButton(onClick = { store.update { it.deletePlace(p.id) } }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.zones_delete))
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
        AddPlaceDialog(candidates, locate, onDismiss = { adding = false }) { place, name ->
            adding = false
            store.update { it.savePlace(SavedPlace.of(ProfileData.newId(), name, place, name)) }
        }
    }
}

private fun distanceM(a: LatLon, b: LatLon): Double = io.github.nanunic9379.rideplan.ride.distanceKm(a, b) * 1000

@Composable
private fun AddPlaceDialog(
    candidates: List<PrivateZones.Candidate>,
    locate: (suspend () -> LatLon?)?,
    onDismiss: () -> Unit,
    onSave: (place: LatLon, name: String) -> Unit,
) {
    // Index in candidates; HERE = the phone's position; OTHER = coordinates typed by hand.
    var picked by remember { mutableStateOf(if (candidates.isEmpty() && locate == null) OTHER else if (candidates.isEmpty()) HERE else 0) }
    var coords by remember { mutableStateOf("") }
    var here by remember { mutableStateOf<LatLon?>(null) }
    var locating by remember { mutableStateOf(false) }
    var locateFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val defaultName = stringResource(Res.string.zones_name_default)
    var name by remember { mutableStateOf(defaultName) }
    val place = when (picked) {
        HERE -> here
        OTHER -> PrivateZones.parseLatLon(coords)
        else -> candidates.getOrNull(picked)?.point
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.places_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }
        },
        confirmButton = {
            Button(onClick = { place?.let { onSave(it, name.ifBlank { defaultName }) } }, enabled = place != null, shape = Radius.Control) {
                Text(stringResource(Res.string.zones_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

private const val HERE = -2
private const val OTHER = -1
