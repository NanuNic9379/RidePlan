package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import io.github.nanunic9379.rideplan.nav.NavigationPlatform
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.loop_from_here
import io.github.nanunic9379.rideplan.resources.plan_done
import io.github.nanunic9379.rideplan.resources.plan_here
import io.github.nanunic9379.rideplan.resources.plan_here_failed
import io.github.nanunic9379.rideplan.resources.plan_hint_next
import io.github.nanunic9379.rideplan.resources.plan_hint_start
import io.github.nanunic9379.rideplan.resources.plan_leave
import io.github.nanunic9379.rideplan.resources.plan_leave_discard
import io.github.nanunic9379.rideplan.resources.plan_leave_keep
import io.github.nanunic9379.rideplan.resources.plan_leave_text
import io.github.nanunic9379.rideplan.resources.plan_leave_title
import io.github.nanunic9379.rideplan.resources.plan_locating
import io.github.nanunic9379.rideplan.resources.plan_name
import io.github.nanunic9379.rideplan.resources.plan_one_more
import io.github.nanunic9379.rideplan.resources.plan_round_trip
import io.github.nanunic9379.rideplan.resources.plan_undo
import io.github.nanunic9379.rideplan.resources.plan_search
import io.github.nanunic9379.rideplan.resources.plan_search_empty
import io.github.nanunic9379.rideplan.resources.plan_search_start
import io.github.nanunic9379.rideplan.resources.plan_search_next
import io.github.nanunic9379.rideplan.resources.plan_search_offline_none
import io.github.nanunic9379.rideplan.resources.plan_search_online_failed
import io.github.nanunic9379.rideplan.resources.places_search_failed
import io.github.nanunic9379.rideplan.resources.plan_searching
import io.github.nanunic9379.rideplan.resources.plan_searching_offline
import io.github.nanunic9379.rideplan.resources.place_kind_castle
import io.github.nanunic9379.rideplan.resources.place_kind_city
import io.github.nanunic9379.rideplan.resources.place_kind_country
import io.github.nanunic9379.rideplan.resources.place_kind_region
import io.github.nanunic9379.rideplan.resources.place_kind_hamlet
import io.github.nanunic9379.rideplan.resources.place_kind_lake
import io.github.nanunic9379.rideplan.resources.place_kind_pass
import io.github.nanunic9379.rideplan.resources.place_kind_peak
import io.github.nanunic9379.rideplan.resources.place_kind_town
import io.github.nanunic9379.rideplan.resources.place_kind_viewpoint
import io.github.nanunic9379.rideplan.resources.place_kind_village
import io.github.nanunic9379.rideplan.route.OfflinePlaces
import io.github.nanunic9379.rideplan.route.PlaceKind
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.profile.Units
import kotlin.math.roundToInt
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.RouteSection
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Reveal
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.github.nanunic9379.rideplan.profile.SEARCH_MIN_CHARS
import kotlin.coroutines.resume

/**
 * Where the rider is, for "Use my position" (#33): asks for the permission if needed, then waits
 * for the first fix, at most [timeoutMs]. Null when refused or not found in time.
 * [keepRunning] is checked at the end so a navigation started meanwhile keeps its own updates.
 */
suspend fun NavigationPlatform.currentPosition(timeoutMs: Long = 20_000, keepRunning: () -> Boolean = { false }): LatLon? {
    if (!requestLocation()) return null
    return try {
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                startLocation { fix -> if (cont.isActive) cont.resume(fix.point) }
            }
        }
    } finally {
        if (!keepRunning()) stopLocation()
    }
}

/**
 * The first fresh fix when location is already allowed, at most [timeoutMs]. Unlike
 * [currentPosition] it never asks for the permission: without it the result is simply null.
 * [keepRunning] is checked at the end so a locate action started meanwhile keeps its own updates.
 */
suspend fun NavigationPlatform.freshPositionIfAllowed(timeoutMs: Long = 15_000, keepRunning: () -> Boolean = { false }): LatLon? {
    return try {
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                startLocation { fix -> if (cont.isActive) cont.resume(fix.point) }
            }
        }
    } finally {
        if (!keepRunning()) stopLocation()
    }
}

/**
 * Top of the map while planning (#33): back, place search and "Undo last". The placeholder
 * also explains that a map tap can set the start or add another stop.
 *
 * Place search (#90): typing searches the place indexes on the phone ([searchOffline]: the
 * downloaded areas, then the world file). [searchPlaces], the phone's online geocoder (null: not
 * allowed or none), runs too, with no button of its own, when [searchesOnline] says so: after a
 * longer pause, or at once on the search button or the keyboard's Search key.
 */
@Composable
fun PlanTopBar(
    draft: PlanDraft,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    searchPlaces: (suspend (String) -> List<PlaceResult>)? = null,
    onPlaceSelected: (PlaceResult) -> Unit = {},
    modifier: Modifier = Modifier,
    searchOffline: (suspend (String) -> OfflinePlaces)? = null,
    /** Tells the caller while a search runs, so a map tap does not add a stop meanwhile (#944). */
    onSearching: (Boolean) -> Unit = {},
) {
    var placeQuery by remember { mutableStateOf("") }
    /** The text the rider asked to search, and how many times: a new tap searches again. */
    var asked by remember { mutableStateOf<String?>(null) }
    var taps by remember { mutableStateOf(0) }
    // The callers build these lambdas anew at each recomposition: the running search uses the latest.
    val offlineNow by rememberUpdatedState(searchOffline)
    val onlineNow by rememberUpdatedState(searchPlaces)
    val query = placeQuery.trim()
    val canSearchOffline = searchOffline != null
    // Results and rows for this text only: a late answer about an older one lands nowhere. Null = not searched.
    var offlineFound by remember(query) { mutableStateOf<OfflinePlaces?>(null) }
    var offlineThrew by remember(query) { mutableStateOf(false) }
    var onlineFound by remember(query) { mutableStateOf<List<PlaceResult>?>(null) }
    var onlineFailed by remember(query) { mutableStateOf(false) }
    var places by remember(query) { mutableStateOf<List<PlaceResult>>(emptyList()) }
    // State of this run of the search: one that was cancelled writes to its own, not to the next one's.
    var offlineRunning by remember(query, canSearchOffline, taps) { mutableStateOf(false) }
    var onlineRunning by remember(query, canSearchOffline, taps) { mutableStateOf(false) }
    var onlineDone by remember(query, canSearchOffline, taps) { mutableStateOf(false) }
    var holdOver by remember(query, canSearchOffline, taps) { mutableStateOf(false) }

    fun onlinePending(): Boolean {
        if (searchPlaces == null || query.isEmpty() || onlineDone) return false
        val explicit = asked == query
        val offline = offlineFound ?: return explicit || (query.length >= SEARCH_MIN_CHARS && looksLikeAddress(query))
        return searchesOnline(query, offline.places, explicit)
    }
    fun holdsOffline() = looksLikeAddress(query) && !holdOver && onlinePending()
    fun showResults() {
        places = addRows(places, offlineFound?.places.orEmpty(), onlineFound.orEmpty(), onlinePending(), holdsOffline())
    }

    // Typing on restarts this, which cancels the search of the old text.
    LaunchedEffect(query, canSearchOffline, taps) {
        if (query.isEmpty()) return@LaunchedEffect
        val explicit = asked == query
        coroutineScope {
            val idle = launch { if (!explicit) delay(ONLINE_SEARCH_IDLE_MS) }
            val again = explicit && (offlineThrew || offlineFound?.indexed == false)
            val offlineJob = if (!canSearchOffline || (offlineFound != null && !again)) null else launch {
                if (!explicit) delay(OFFLINE_SEARCH_IDLE_MS)
                offlineRunning = true
                var threw = false
                val found = try {
                    offlineNow?.invoke(query)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    threw = true
                    OfflinePlaces(emptyList(), indexed = true)
                }
                offlineThrew = threw
                offlineFound = found
                offlineRunning = false
                showResults()
            }
            // Also when the offline rows were already there, held by the run this one replaced.
            launch {
                offlineJob?.join()
                if (holdsOffline()) {
                    delay(ADDRESS_HOLD_MS)
                    holdOver = true
                    showResults()
                }
            }
            val online = onlineNow
            if (online == null || (onlineFound != null && !explicit)) {
                onlineDone = true
                idle.cancel()
                showResults()
                return@coroutineScope
            }
            // An address or an explicit search does not wait for the phone, which may be downloading its index.
            if (!explicit && !looksLikeAddress(query)) offlineJob?.join()
            if (!searchesOnline(query, offlineFound?.places.orEmpty(), explicit)) {
                idle.cancel()
                return@coroutineScope
            }
            idle.join()
            onlineRunning = true
            onlineFailed = false
            try {
                onlineFound = online(query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The answer of an earlier search of this text stays.
                onlineFailed = true
                onlineFound = onlineFound.orEmpty()
            }
            onlineRunning = false
            onlineDone = true
            showResults()
        }
    }

    val searching = offlineRunning || onlineRunning || (offlineFound != null && onlinePending())
    // A map tap adds no stop while the first results are about to appear (#944). Once the phone has
    // answered with nothing to show, the online search alone does not block the map.
    val holding = holdsOffline() && offlineFound?.places?.isNotEmpty() == true
    val blocksMap = places.isEmpty() && (offlineRunning || holding)
    val searchingNow by rememberUpdatedState(onSearching)
    LaunchedEffect(blocksMap) { searchingNow(blocksMap) }
    DisposableEffect(Unit) { onDispose { searchingNow(false) } }

    val search = {
        if (query.isNotEmpty() && !(searching && asked == query)) {
            // Over a full offline list the online results would have no room.
            if (searchPlaces != null && onlineFound.isNullOrEmpty()) places = rowsKeptForSearch(places)
            asked = query
            taps++
        }
    }
    val clear = {
        placeQuery = ""
        asked = null
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 3.dp,
                modifier = Modifier.size(Touch.Glove),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Back, contentDescription = stringResource(Res.string.plan_leave))
                }
            }
            if (searchPlaces != null || searchOffline != null) {
                OutlinedTextField(
                    value = placeQuery,
                    onValueChange = {
                        if (it.trim() != query) asked = null
                        placeQuery = it
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    placeholder = {
                        Text(
                            stringResource(if (draft.points.isEmpty()) Res.string.plan_search_start else Res.string.plan_search_next),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    trailingIcon = {
                        IconButton(onClick = { search() }, enabled = placeQuery.isNotBlank()) {
                            if (searching) CircularProgressIndicator(Modifier.size(ButtonDefaults.IconSize), strokeWidth = 2.dp)
                            else Icon(AppIcons.Search, contentDescription = stringResource(Res.string.plan_search))
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Text(
                    stringResource(if (draft.points.isEmpty()) Res.string.plan_hint_start else Res.string.plan_hint_next),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Surface(
                onClick = onUndo,
                enabled = draft.canUndo,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 3.dp,
                modifier = Modifier.size(Touch.Glove),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        AppIcons.Undo,
                        contentDescription = stringResource(Res.string.plan_undo),
                        tint = if (draft.canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val searched = offlineFound != null || onlineFound != null
        val failedText = if (canSearchOffline) Res.string.plan_search_online_failed else Res.string.places_search_failed
        Reveal(places.isNotEmpty() || searching || searched) {
            Surface(
                shape = Radius.Card,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    places.forEach { place ->
                        TextButton(
                            onClick = {
                                onPlaceSelected(place)
                                clear()
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(place.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                placeDetail(place)?.let { detail ->
                                    Text(
                                        detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    if (searching) {
                        // The first results take seconds, longer offline: say so, and the row catches a tap meant for the list (#944).
                        SearchNote(if (offlineRunning) Res.string.plan_searching_offline else Res.string.plan_searching)
                    } else if (places.isEmpty() && searched) {
                        SearchNote(
                            when {
                                // Offline search finds any place of the world file: not ready means no file yet.
                                offlineFound?.indexed == false && (onlineFound == null || onlineFailed) -> Res.string.plan_search_offline_none
                                onlineFailed -> failedText
                                else -> Res.string.plan_search_empty
                            },
                        )
                    }
                    if (onlineFailed && places.isNotEmpty()) SearchNote(failedText)
                }
            }
        }
    }
}

@Composable
private fun SearchNote(text: StringResource) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    )
}

/** "Pass · 2621 m" for a place of the offline index; null for a geocoder result. */
@Composable
private fun placeDetail(place: PlaceResult): String? {
    val kind = place.kind ?: return null
    val label = stringResource(
        when (kind) {
            PlaceKind.CITY -> Res.string.place_kind_city
            PlaceKind.COUNTRY -> Res.string.place_kind_country
            PlaceKind.REGION -> Res.string.place_kind_region
            PlaceKind.TOWN -> Res.string.place_kind_town
            PlaceKind.VILLAGE -> Res.string.place_kind_village
            PlaceKind.HAMLET -> Res.string.place_kind_hamlet
            PlaceKind.PEAK -> Res.string.place_kind_peak
            PlaceKind.PASS -> Res.string.place_kind_pass
            PlaceKind.VIEWPOINT -> Res.string.place_kind_viewpoint
            PlaceKind.CASTLE -> Res.string.place_kind_castle
            PlaceKind.LAKE -> Res.string.place_kind_lake
        },
    )
    val ele = place.ele ?: return label
    val height = if (LocalUnits.current == Units.MILES) "${(ele / 0.3048).roundToInt()} ft" else "$ele m"
    return "$label · $height"
}

/**
 * The sheet under the map while planning (#33): name, km, time and stops of the ride so far,
 * the route state (data to download, calculating), "Round trip" and "Done".
 */
@Composable
fun PlanSheet(
    draft: PlanDraft,
    ride: Ride,
    route: RouteState,
    routeActions: RouteActions?,
    /** "Use my position" offered: the platform can locate the phone. */
    canLocate: Boolean,
    locating: Boolean,
    locateFailed: Boolean,
    onName: (String) -> Unit,
    onHere: () -> Unit,
    onRoundTrip: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    /** "Loop from here" (#168), offered once the start is set; null when the loop rides are off. */
    onLoop: (() -> Unit)? = null,
) {
    Surface(
        shape = Radius.Sheet,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = draft.name,
                onValueChange = onName,
                label = { Text(stringResource(Res.string.plan_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                if (draft.canFinish) stats(ride) else stringResource(Res.string.plan_one_more),
                style = MaterialTheme.typography.titleMedium,
                color = if (draft.canFinish) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (draft.canFinish) RouteSection(route, routeActions, ride)
            PlanCameraSummary(ride, routeActions?.roadNotes)
            if (canLocate && draft.points.isEmpty()) {
                FilledTonalButton(
                    onClick = onHere,
                    enabled = !locating,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                    shape = Radius.Control,
                ) {
                    if (locating) CircularProgressIndicator(Modifier.size(ButtonDefaults.IconSize), strokeWidth = 2.dp)
                    else Icon(AppIcons.MyLocation, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                    Text(stringResource(if (locating) Res.string.plan_locating else Res.string.plan_here))
                }
                if (locateFailed) {
                    Text(stringResource(Res.string.plan_here_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            if (onLoop != null && draft.points.size == 1) {
                FilledTonalButton(
                    onClick = onLoop,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                    shape = Radius.Control,
                ) {
                    Icon(AppIcons.Loop, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                    Text(stringResource(Res.string.loop_from_here), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // One loop action and nothing disabled in view (#589): "Loop from here" with a single
            // point, "Round trip" once there is a way back to close, "Done" when the ride can be done.
            if (draft.canRoundTrip || draft.canFinish) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (draft.canRoundTrip) {
                        FilledTonalButton(
                            onClick = onRoundTrip,
                            modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                            shape = Radius.Control,
                        ) {
                            Icon(AppIcons.Loop, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(stringResource(Res.string.plan_round_trip), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (draft.canFinish) {
                        Button(
                            onClick = onDone,
                            modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                            shape = Radius.Control,
                        ) {
                            Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(stringResource(Res.string.plan_done), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Back while planning with points on the map: nothing is lost by mistake. */
@Composable
fun PlanLeaveDialog(onKeep: () -> Unit, onDiscard: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(Res.string.plan_leave_title)) },
        text = { Text(stringResource(Res.string.plan_leave_text)) },
        confirmButton = {
            TextButton(onClick = onDiscard, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.plan_leave_discard), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onKeep, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.plan_leave_keep)) }
        },
    )
}
