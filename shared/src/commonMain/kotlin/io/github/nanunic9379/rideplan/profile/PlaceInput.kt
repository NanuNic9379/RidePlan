package io.github.nanunic9379.rideplan.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.place_input_coords
import io.github.nanunic9379.rideplan.resources.place_input_here
import io.github.nanunic9379.rideplan.resources.place_input_label
import io.github.nanunic9379.rideplan.resources.place_input_saved
import io.github.nanunic9379.rideplan.resources.places_here_failed
import io.github.nanunic9379.rideplan.resources.places_search
import io.github.nanunic9379.rideplan.resources.places_search_failed
import io.github.nanunic9379.rideplan.resources.places_search_loading
import io.github.nanunic9379.rideplan.resources.plan_search
import io.github.nanunic9379.rideplan.resources.plan_search_empty
import io.github.nanunic9379.rideplan.resources.plan_search_offline_none
import io.github.nanunic9379.rideplan.resources.plan_searching_offline
import io.github.nanunic9379.rideplan.resources.zones_coords
import io.github.nanunic9379.rideplan.resources.zones_coords_help
import io.github.nanunic9379.rideplan.resources.zones_coords_invalid
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PlaceResult
import io.github.nanunic9379.rideplan.ride.PrivateZones
import io.github.nanunic9379.rideplan.ride.rememberPlaceSearch
import io.github.nanunic9379.rideplan.route.OfflinePlaces
import io.github.nanunic9379.rideplan.ui.AppIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Where the picked point of a [PlaceInputState] comes from. */
enum class PlaceSource { NONE, SEARCH, HERE, SAVED, COORDS }

/**
 * What the rider picked in the shared place input (#897): one search result, the phone's
 * position, one of the saved places or typed coordinates. Only the last choice counts;
 * [point] is null until it holds a usable point, which is what enables Save.
 */
class PlaceInputState {
    var source by mutableStateOf(PlaceSource.NONE)
        private set
    var searchPick by mutableStateOf<PlaceResult?>(null)
        private set
    var here by mutableStateOf<LatLon?>(null)
    var savedPick by mutableStateOf<SavedPlace?>(null)
        private set
    var coords by mutableStateOf("")
        private set

    val point: LatLon?
        get() = when (source) {
            PlaceSource.NONE -> null
            PlaceSource.SEARCH -> searchPick?.point
            PlaceSource.HERE -> here
            PlaceSource.SAVED -> savedPick?.point
            PlaceSource.COORDS -> PrivateZones.parseLatLon(coords)
        }

    /** Coordinates were typed but are not a point. */
    val coordsInvalid: Boolean get() = source == PlaceSource.COORDS && coords.isNotBlank() && point == null

    fun pickSearch(result: PlaceResult) {
        searchPick = result
        source = PlaceSource.SEARCH
    }

    fun pickHere() {
        source = PlaceSource.HERE
    }

    fun pickSaved(place: SavedPlace) {
        savedPick = place
        source = PlaceSource.SAVED
    }

    /** Opening the coordinates keeps the current choice until something is typed. */
    fun openCoords() {
        if (coords.isNotBlank()) source = PlaceSource.COORDS
    }

    /** Folding the coordinates away drops them as the choice. */
    fun closeCoords() {
        if (source == PlaceSource.COORDS) source = PlaceSource.NONE
    }

    /** The search text changed: a result no longer listed is no longer the choice. */
    fun clearSearch() {
        if (source == PlaceSource.SEARCH) source = PlaceSource.NONE
    }

    fun typeCoords(text: String) {
        coords = text
        source = PlaceSource.COORDS
    }
}

/**
 * The place input of "Add a saved place" and "Add a private zone" (#897): place search, "Where I am
 * now", the rider's saved places (only when [savedPlaces] is not empty) and, folded away, coordinates.
 * [onNamed] gets the name of a picked search result or saved place, to fill the Name field.
 *
 * The search is the planner's ([PlaceSearchState]): the phone first ([searchOffline]), then online
 * ([searchPlaces], null while the rider has it off). With [onlineOnAsk] the text is sent only when the
 * rider taps the search button or the keyboard's Search key.
 */
@Composable
fun PlaceInput(
    state: PlaceInputState,
    locate: (suspend () -> LatLon?)?,
    searchPlaces: (suspend (String) -> List<PlaceResult>)?,
    savedPlaces: List<SavedPlace>,
    searchOffline: (suspend (String) -> OfflinePlaces)? = null,
    onlineOnAsk: Boolean = false,
    onNamed: (String) -> Unit,
) {
    val search = rememberPlaceSearch(searchPlaces, searchOffline, onlineOnAsk)
    var locating by remember { mutableStateOf(false) }
    var locateFailed by remember { mutableStateOf(false) }
    var savedOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun searchNow() {
        search.search()
        // Room is made for the online results: a row no longer listed is no longer the choice.
        if (state.searchPick !in search.places) state.clearSearch()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.place_input_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (searchPlaces != null || searchOffline != null) {
            OutlinedTextField(
                value = search.text,
                onValueChange = {
                    if (it.trim() != search.query) state.clearSearch()
                    search.type(it)
                },
                label = { Text(stringResource(Res.string.places_search)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { searchNow() }),
                trailingIcon = {
                    IconButton(onClick = { searchNow() }, enabled = search.text.isNotBlank()) {
                        if (search.searching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(AppIcons.Search, contentDescription = stringResource(Res.string.plan_search))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            search.places.forEach { r ->
                Choice(r.name, state.source == PlaceSource.SEARCH && state.searchPick == r) {
                    state.pickSearch(r)
                    onNamed(r.name)
                }
            }
            // Below the rows, so none moves under the rider's finger.
            if (search.searching) {
                SearchStatus(if (search.offlineRunning) Res.string.plan_searching_offline else Res.string.places_search_loading)
            } else if (search.onlineFailed) {
                SearchStatus(Res.string.places_search_failed, MaterialTheme.colorScheme.error)
            } else if (search.searched && search.places.isEmpty()) {
                SearchStatus(if (search.offlineFound?.indexed == false && search.onlineFound == null) Res.string.plan_search_offline_none else Res.string.plan_search_empty)
            }
        }
        if (locate != null) {
            Choice(stringResource(Res.string.place_input_here), state.source == PlaceSource.HERE) {
                state.pickHere()
                if (state.here == null && !locating) {
                    locating = true
                    locateFailed = false
                    scope.launch {
                        try {
                            state.here = locate()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            state.here = null
                        } finally {
                            locating = false
                        }
                        locateFailed = state.here == null
                    }
                }
            }
            if (state.source == PlaceSource.HERE && locateFailed) {
                Text(stringResource(Res.string.places_here_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
        if (savedPlaces.isNotEmpty()) {
            TextButton(onClick = { savedOpen = !savedOpen }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(Res.string.place_input_saved), Modifier.fillMaxWidth())
            }
            if (savedOpen || state.source == PlaceSource.SAVED) {
                savedPlaces.forEach { p ->
                    Choice(p.name, state.source == PlaceSource.SAVED && state.savedPick?.id == p.id) {
                        state.pickSaved(p)
                        onNamed(p.name)
                    }
                }
            }
        }
        var coordsOpen by remember { mutableStateOf(state.source == PlaceSource.COORDS) }
        TextButton(onClick = { coordsOpen = !coordsOpen; if (coordsOpen) state.openCoords() else state.closeCoords() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(Res.string.place_input_coords), Modifier.fillMaxWidth())
        }
        if (coordsOpen) {
            OutlinedTextField(
                value = state.coords,
                onValueChange = { state.typeCoords(it) },
                label = { Text(stringResource(Res.string.zones_coords)) },
                placeholder = { Text("45.4642, 9.1900") },
                isError = state.coordsInvalid,
                supportingText = { Text(stringResource(if (state.coordsInvalid) Res.string.zones_coords_invalid else Res.string.zones_coords_help)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SearchStatus(text: StringResource, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = color)
}
