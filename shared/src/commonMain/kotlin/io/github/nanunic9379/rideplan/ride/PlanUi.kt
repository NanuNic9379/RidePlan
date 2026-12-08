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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.RouteSection
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Reveal
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import kotlin.coroutines.resume

/**
 * Where the rider is, for "Use my position" (#33): asks for the permission if needed, then waits
 * for the first fix, at most [timeoutMs]. Null when refused or not found in time.
 */
suspend fun NavigationPlatform.currentPosition(timeoutMs: Long = 20_000): LatLon? {
    if (!requestLocation()) return null
    return try {
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                startLocation { fix -> if (cont.isActive) cont.resume(fix.point) }
            }
        }
    } finally {
        stopLocation()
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
 */
@Composable
fun PlanTopBar(
    draft: PlanDraft,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    searchPlaces: (suspend (String) -> List<PlaceResult>)? = null,
    onPlaceSelected: (PlaceResult) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var placeQuery by remember { mutableStateOf("") }
    var places by remember { mutableStateOf<List<PlaceResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var lastSearchedQuery by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(placeQuery, searchPlaces) {
        val query = placeQuery.trim()
        val placeSearch = searchPlaces ?: return@LaunchedEffect
        if (query.isBlank() || query == lastSearchedQuery) return@LaunchedEffect

        delay(1_000)
        if (query != placeQuery.trim() || query == lastSearchedQuery) return@LaunchedEffect

        lastSearchedQuery = query
        searching = true
        searched = true
        try {
            places = placeSearch(query)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            places = emptyList()
        } finally {
            searching = false
        }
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
            if (searchPlaces != null) {
                OutlinedTextField(
                    value = placeQuery,
                    onValueChange = {
                        placeQuery = it
                        places = emptyList()
                        searched = false
                        lastSearchedQuery = null
                    },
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
                        IconButton(
                            onClick = {
                                val query = placeQuery.trim()
                                if (query.isNotEmpty() && !searching) scope.launch {
                                    lastSearchedQuery = query
                                    searching = true
                                    searched = true
                                    try {
                                        places = searchPlaces(query)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        places = emptyList()
                                    } finally {
                                        searching = false
                                    }
                                }
                            },
                            enabled = placeQuery.isNotBlank() && !searching,
                        ) {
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
        Reveal(places.isNotEmpty() || (searched && places.isEmpty() && !searching)) {
            Surface(
                shape = Radius.Card,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    places.take(5).forEach { place ->
                        TextButton(
                            onClick = {
                                onPlaceSelected(place)
                                places = emptyList()
                                placeQuery = ""
                                searched = false
                                lastSearchedQuery = null
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
                        ) { Text(place.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (searched && places.isEmpty() && !searching) {
                        Text(
                            stringResource(Res.string.plan_search_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        )
                    }
                }
            }
        }
    }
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
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    onClick = onRoundTrip,
                    enabled = draft.canRoundTrip,
                    modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                    shape = Radius.Control,
                ) {
                    Icon(AppIcons.Loop, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                    Text(stringResource(Res.string.plan_round_trip), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onDone,
                    enabled = draft.canFinish,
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
