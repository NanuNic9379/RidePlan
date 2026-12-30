package io.github.nanunic9379.rideplan.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.live.PrivateZoneShare
import io.github.nanunic9379.rideplan.personal.ChoiceSettingRow
import io.github.nanunic9379.rideplan.personal.editSettings
import io.github.nanunic9379.rideplan.resources.zone_share_area
import io.github.nanunic9379.rideplan.resources.zone_share_note
import io.github.nanunic9379.rideplan.resources.zone_share_nothing
import io.github.nanunic9379.rideplan.resources.zone_share_title
import io.github.nanunic9379.rideplan.resources.zones_add
import io.github.nanunic9379.rideplan.resources.zones_add_hint
import io.github.nanunic9379.rideplan.resources.zones_delete
import io.github.nanunic9379.rideplan.resources.zones_empty
import io.github.nanunic9379.rideplan.resources.zones_name
import io.github.nanunic9379.rideplan.resources.zones_name_default
import io.github.nanunic9379.rideplan.resources.zones_radius
import io.github.nanunic9379.rideplan.resources.zones_save
import io.github.nanunic9379.rideplan.resources.zones_text
import io.github.nanunic9379.rideplan.resources.zones_title
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.PlaceResult
import io.github.nanunic9379.rideplan.route.OfflinePlaces
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import org.jetbrains.compose.resources.stringResource

/**
 * Private zones in the profile (#6): the list, delete, and adding one with
 * the shared place input (#897).
 */
@Composable
fun PrivateZonesSection(
    store: ProfileStore,
    locate: (suspend () -> LatLon?)? = null,
    searchPlaces: (suspend (String) -> List<PlaceResult>)? = null,
    searchOffline: (suspend (String) -> OfflinePlaces)? = null,
) {
    val zones = store.data.privateZones
    var adding by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.zones_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(Res.string.zones_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (zones.isEmpty()) {
            Text(stringResource(Res.string.zones_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        zones.forEach { z ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    z.name + " · " + stringResource(Res.string.zones_radius, z.radiusM),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { store.update { it.deleteZone(z.id) } }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.zones_delete))
                }
            }
        }
        val share = store.data.settings.inPrivateZone
        ChoiceSettingRow(
            stringResource(Res.string.zone_share_title),
            listOf(stringResource(Res.string.zone_share_area), stringResource(Res.string.zone_share_nothing)),
            PrivateZoneShare.entries.indexOf(share).coerceAtLeast(0),
            note = stringResource(Res.string.zone_share_note),
        ) { i -> store.editSettings { copy(inPrivateZone = PrivateZoneShare.entries[i]) } }
        FilledTonalButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = Radius.Control) {
            Text(stringResource(Res.string.zones_add))
        }
    }
    if (adding) {
        AddZoneDialog(store.data.places, locate, searchPlaces, searchOffline, onDismiss = { adding = false }) { place, name, radius ->
            adding = false
            store.update { it.addZone(PrivateZone.around(place, name, radius, ProfileData.newId())) }
        }
    }
}

@Composable
private fun AddZoneDialog(
    savedPlaces: List<SavedPlace>,
    locate: (suspend () -> LatLon?)?,
    searchPlaces: (suspend (String) -> List<PlaceResult>)?,
    searchOffline: (suspend (String) -> OfflinePlaces)?,
    onDismiss: () -> Unit,
    onSave: (place: LatLon, name: String, radiusM: Int) -> Unit,
) {
    val input = remember { PlaceInputState() }
    val defaultName = stringResource(Res.string.zones_name_default)
    var name by remember { mutableStateOf(defaultName) }
    var radius by remember { mutableStateOf(PrivateZone.DEFAULT_RADIUS_M) }
    val place = input.point
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.zones_add)) },
        text = {
            AddZoneBody(input, savedPlaces, locate, searchPlaces, name, { name = it }, radius, { radius = it }, searchOffline)
        },
        confirmButton = {
            Button(onClick = { place?.let { onSave(it, name.ifBlank { defaultName }, radius) } }, enabled = place != null, shape = Radius.Control) {
                Text(stringResource(Res.string.zones_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

/** What the private zone dialog holds; apart from the dialog window so a screenshot test can draw it. */
@Composable
fun AddZoneBody(
    input: PlaceInputState,
    savedPlaces: List<SavedPlace>,
    locate: (suspend () -> LatLon?)?,
    searchPlaces: (suspend (String) -> List<PlaceResult>)?,
    name: String,
    onName: (String) -> Unit,
    radius: Int,
    onRadius: (Int) -> Unit,
    searchOffline: (suspend (String) -> OfflinePlaces)? = null,
) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.zones_add_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // A private place: what is typed goes online only when the rider asks.
        PlaceInput(input, locate, searchPlaces, savedPlaces, searchOffline, onlineOnAsk = true) { onName(it.take(SavedPlace.MAX_NAME)) }
        OutlinedTextField(
            value = name,
            onValueChange = { onName(it.take(SavedPlace.MAX_NAME)) },
            label = { Text(stringResource(Res.string.zones_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ChoiceGrid(
            PrivateZone.RADII_M.map { stringResource(Res.string.zones_radius, it) },
            PrivateZone.RADII_M.indexOf(radius),
            onSelect = { onRadius(PrivateZone.RADII_M[it]) },
        )
    }
}

@Composable
internal fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
