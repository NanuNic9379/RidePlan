package io.github.nanunic9379.rideplan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.personal.RideSketch
import io.github.nanunic9379.rideplan.personal.decimalComma
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.ExploreCamera
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.RideLink
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.explore_filter_bike
import io.github.nanunic9379.rideplan.resources.explore_filter_bike_text
import io.github.nanunic9379.rideplan.resources.explore_filter_duration
import io.github.nanunic9379.rideplan.resources.explore_filter_duration_days
import io.github.nanunic9379.rideplan.resources.explore_filter_duration_full
import io.github.nanunic9379.rideplan.resources.explore_filter_duration_half
import io.github.nanunic9379.rideplan.resources.explore_filter_duration_short
import io.github.nanunic9379.rideplan.resources.explore_filter_length
import io.github.nanunic9379.rideplan.resources.explore_filter_over
import io.github.nanunic9379.rideplan.resources.explore_filter_photos
import io.github.nanunic9379.rideplan.resources.explore_filter_photos_text
import io.github.nanunic9379.rideplan.resources.explore_filter_reset
import io.github.nanunic9379.rideplan.resources.explore_filter_show
import io.github.nanunic9379.rideplan.resources.explore_filter_style
import io.github.nanunic9379.rideplan.resources.explore_filter_style_curves
import io.github.nanunic9379.rideplan.resources.explore_filter_style_dirt
import io.github.nanunic9379.rideplan.resources.explore_filter_style_fast
import io.github.nanunic9379.rideplan.resources.explore_filter_style_quiet
import io.github.nanunic9379.rideplan.resources.explore_filter_title
import io.github.nanunic9379.rideplan.resources.explore_filter_up_to
import io.github.nanunic9379.rideplan.resources.explore_preview_after_ride
import io.github.nanunic9379.rideplan.resources.explore_preview_comments
import io.github.nanunic9379.rideplan.resources.explore_preview_no_votes
import io.github.nanunic9379.rideplan.resources.explore_preview_plan
import io.github.nanunic9379.rideplan.resources.explore_preview_published_days
import io.github.nanunic9379.rideplan.resources.explore_preview_published_today
import io.github.nanunic9379.rideplan.resources.explore_preview_published_yesterday
import io.github.nanunic9379.rideplan.resources.explore_preview_save
import io.github.nanunic9379.rideplan.resources.explore_preview_save_failed
import io.github.nanunic9379.rideplan.resources.explore_preview_saved
import io.github.nanunic9379.rideplan.resources.explore_preview_saving
import io.github.nanunic9379.rideplan.resources.explore_preview_share
import io.github.nanunic9379.rideplan.resources.explore_preview_stat_length
import io.github.nanunic9379.rideplan.resources.explore_preview_stat_stops
import io.github.nanunic9379.rideplan.resources.explore_preview_stat_time
import io.github.nanunic9379.rideplan.resources.explore_preview_view_map
import io.github.nanunic9379.rideplan.resources.explore_preview_votes
import io.github.nanunic9379.rideplan.resources.explore_rides_all
import io.github.nanunic9379.rideplan.resources.explore_rides_answered
import io.github.nanunic9379.rideplan.resources.explore_rides_author_anonymous
import io.github.nanunic9379.rideplan.resources.explore_rides_close
import io.github.nanunic9379.rideplan.resources.explore_rides_count
import io.github.nanunic9379.rideplan.resources.explore_rides_empty_action
import io.github.nanunic9379.rideplan.resources.explore_rides_error
import io.github.nanunic9379.rideplan.resources.explore_rides_empty_text
import io.github.nanunic9379.rideplan.resources.explore_rides_empty_title
import io.github.nanunic9379.rideplan.resources.explore_rides_filters
import io.github.nanunic9379.rideplan.resources.explore_rides_from_relays
import io.github.nanunic9379.rideplan.resources.explore_rides_loading
import io.github.nanunic9379.rideplan.resources.explore_rides_new
import io.github.nanunic9379.rideplan.resources.explore_rides_no_relays
import io.github.nanunic9379.rideplan.resources.explore_rides_offline_action
import io.github.nanunic9379.rideplan.resources.explore_rides_offline_text
import io.github.nanunic9379.rideplan.resources.explore_rides_offline_title
import io.github.nanunic9379.rideplan.resources.explore_rides_saved_header
import io.github.nanunic9379.rideplan.resources.explore_rides_search_here
import io.github.nanunic9379.rideplan.resources.explore_rides_stops
import io.github.nanunic9379.rideplan.resources.explore_rides_title
import io.github.nanunic9379.rideplan.resources.explore_rides_too_wide
import io.github.nanunic9379.rideplan.resources.explore_rides_untitled
import io.github.nanunic9379.rideplan.resources.nav_back
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.social.AuthorProfile
import io.github.nanunic9379.rideplan.social.ExploreContext
import io.github.nanunic9379.rideplan.social.ExploreExtras
import io.github.nanunic9379.rideplan.social.ExploreFilter
import io.github.nanunic9379.rideplan.social.ExploreRide
import io.github.nanunic9379.rideplan.social.ExploreRides
import io.github.nanunic9379.rideplan.social.ExploreSearch
import io.github.nanunic9379.rideplan.social.FollowOutcome
import io.github.nanunic9379.rideplan.social.GeoBounds
import io.github.nanunic9379.rideplan.social.LengthBand
import io.github.nanunic9379.rideplan.social.Nip19
import io.github.nanunic9379.rideplan.social.NostrService
import io.github.nanunic9379.rideplan.social.RatingSummary
import io.github.nanunic9379.rideplan.social.RideDuration
import io.github.nanunic9379.rideplan.social.RideStyle
import io.github.nanunic9379.rideplan.social.exploreExtras
import io.github.nanunic9379.rideplan.social.exploreRidesWithPhotos
import io.github.nanunic9379.rideplan.social.loadFeedback
import io.github.nanunic9379.rideplan.social.searchRides
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.profile.MapColors
import io.github.nanunic9379.rideplan.ui.rememberDarkMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import io.github.nanunic9379.rideplan.social.RelayHintApprovalDialog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

/** The community rides (#98): rides that other riders published on Nostr, on a map of their own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreRidesScreen(
    nostr: NostrService,
    store: ProfileStore,
    rides: RideScreenState,
    online: Flow<Boolean>?,
    appDark: Boolean,
    mapColors: MapColors,
    start: MapView,
    shareText: ((String) -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val isOnline by (online ?: remember { flowOf(true) }).collectAsState(true)
    val units = LocalUnits.current
    val comma = decimalComma()
    // Kept in RideScreenState: "View on the map" disposes this screen and coming back restores all of it.
    val initial = remember { rides.exploreCamera?.let { MapView(it.lat, it.lon, it.zoom) } ?: start.copy(zoom = maxOf(start.zoom, START_ZOOM)) }

    var filter by rides::exploreFilter
    var search by rides::exploreSearch
    var extras by rides::exploreExtras
    var selectedKey by rides::exploreSelectedKey
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var moved by remember { mutableStateOf(false) }
    var filterOpen by remember { mutableStateOf(false) }
    var photoCells by remember { mutableStateOf<Set<String>>(emptySet()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var centre by remember { mutableStateOf(initial) }

    fun openSaved(id: String) {
        rides.exploringRides = false
        rides.tab(Page.HOME)
        rides.open(Dest.RideDetail(id))
    }

    val darkMap = rememberDarkMap(mapColors, appDark) { LatLon(centre.lat, centre.lon) }
    val data = nostr.data
    val savedByNostr = remember(store.data.rides, data.followed) { store.data.rides.filter { r -> data.followedFor(r.id) != null } }
    val range = store.data.defaultBike?.rangeKm?.toDouble()
    val context = ExploreContext(bikeRangeKm = range, photoCells = photoCells)
    val found = search?.rides.orEmpty()
    val shown = remember(found, filter, context) { ExploreRides.filter(found, filter, context) }
    val selected = shown.firstOrNull { it.coordinate == selectedKey } ?: found.firstOrNull { it.coordinate == selectedKey }

    val state = rememberMapState(
        baseStyle = BaseStyle.Uri(MapDefaults.styleFor(darkMap)),
        initialCameraPosition = CameraPosition(center = Position(latitude = initial.lat, longitude = initial.lon), zoom = initial.zoom),
    ) {
        val pins = if (isOnline) shown.map { it.coordinate to it.start } else savedByNostr.mapNotNull { r -> r.stops.firstOrNull()?.let { "$SAVED_PIN_PREFIX${r.id}" to LatLon(it.lat, it.lon) } }
        val marker = rememberVectorPainter(remember { AppIcons.placeMarker("ExploreRide", AppIcons.Route) })
        val others = pins.filter { it.first != selectedKey }
        if (others.isNotEmpty()) {
            SymbolLayer(
                id = "explore-ride-pins",
                source = rememberGeoJsonSource(GeoJsonData.JsonString(explorePinsJson(others))),
                iconImage = image(marker, size = DpSize(40.dp, 48.dp)),
                iconAnchor = const(SymbolAnchor.Bottom),
                iconAllowOverlap = const(true),
                iconIgnorePlacement = const(true),
                hitPadding = 6.dp,
                onClick = { features ->
                    val key = features.firstOrNull()?.properties?.get("key")?.jsonPrimitive?.contentOrNull
                    when {
                        key == null -> ClickResult.Pass
                        // A saved ride (offline) has no preview: it opens as it does from the list.
                        key.startsWith(SAVED_PIN_PREFIX) -> { openSaved(key.removePrefix(SAVED_PIN_PREFIX)); ClickResult.Consume }
                        else -> { selectedKey = key; ClickResult.Consume }
                    }
                },
            )
        }
        pins.firstOrNull { it.first == selectedKey }?.let { sel ->
            SymbolLayer(
                id = "explore-ride-selected",
                source = rememberGeoJsonSource(GeoJsonData.JsonString(explorePinsJson(listOf(sel)))),
                iconImage = image(marker, size = DpSize(52.dp, 62.dp)),
                iconAnchor = const(SymbolAnchor.Bottom),
                iconAllowOverlap = const(true),
                iconIgnorePlacement = const(true),
            )
        }
    }

    fun visibleBounds(): GeoBounds? {
        val box = state.viewport?.visibleBounds?.toBoundingBox() ?: return null
        return runCatching { GeoBounds(box.south, box.west, box.north, box.east) }.getOrNull()
    }

    fun runSearch() {
        val bounds = visibleBounds() ?: return
        job?.cancel()
        moved = false
        loading = true
        failed = false
        // Only the latest search touches the state: a cancelled one finishing late must not clear its flags.
        lateinit var thisJob: Job
        thisJob = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = nostr.searchRides(bounds)
                if (job !== thisJob) return@launch
                search = result
                extras = ExploreExtras()
                loading = false
                val more = nostr.exploreExtras(result.rides)
                if (job === thisJob) extras = more
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A failed search shows its own state, with a way to try again.
                if (job === thisJob && loading) failed = true
            } finally {
                if (job === thisJob) loading = false
            }
        }
        job = thisJob
        thisJob.start()
    }

    // The first search waits for the map and for a connection: it runs when the signal comes back too.
    LaunchedEffect(state, isOnline) {
        if (!isOnline || search != null) return@LaunchedEffect
        snapshotFlow { state.viewport }.filterNotNull().first()
        runSearch()
    }
    LaunchedEffect(state) {
        snapshotFlow { state.isCameraMoving && state.cameraMoveReason == CameraMoveReason.Gesture }
            .collect { if (it) moved = true }
    }
    LaunchedEffect(state) {
        snapshotFlow { if (state.isCameraMoving) null else state.cameraPosition }
            .collect { p ->
                p?.let {
                    centre = MapView(it.center.latitude, it.center.longitude, it.zoom)
                    rides.exploreCamera = ExploreCamera(it.center.latitude, it.center.longitude, it.zoom)
                }
            }
    }
    // Photo spots are only asked for once the rider wants "Only with photos".
    LaunchedEffect(filter.onlyPhotos, found) {
        if (filter.onlyPhotos && found.isNotEmpty()) photoCells = nostr.exploreRidesWithPhotos(found)
    }
    // Back closes the preview, then the filters, then the screen (see RideScreenState.closeExploreRides).
    DisposableEffect(selectedKey, filterOpen) {
        rides.exploreBack = {
            when {
                filterOpen -> { filterOpen = false; true }
                selectedKey != null -> { selectedKey = null; true }
                else -> false
            }
        }
        onDispose { rides.exploreBack = null }
    }

    val sheetState = rememberStandardBottomSheetState(initialValue = SheetValue.PartiallyExpanded)
    val scaffold = rememberBottomSheetScaffoldState(sheetState)
    BottomSheetScaffold(
        scaffoldState = scaffold,
        sheetPeekHeight = 250.dp,
        sheetContent = {
            ResultsSheet(
                online = isOnline,
                search = search,
                loading = loading,
                failed = failed,
                shown = shown,
                extras = extras,
                saved = savedByNostr,
                units = units,
                comma = comma,
                hasRelays = data.relays.isNotEmpty(),
                selectedKey = selectedKey,
                onSelect = { ride ->
                    selectedKey = ride.coordinate
                    scope.launch { state.animateCamera(CameraUpdate(center = Position(latitude = ride.start.lat, longitude = ride.start.lon), zoom = maxOf(state.cameraPosition.zoom, 9.0))) }
                },
                onOpenSaved = { id -> openSaved(id) },
                onRetry = { runSearch() },
                onMyRides = { rides.exploringRides = false; rides.tab(Page.HOME) },
                onWiden = {
                    filter = ExploreFilter()
                    scope.launch {
                        state.animateCamera(CameraUpdate(zoom = maxOf(state.cameraPosition.zoom - 1.5, 2.0)))
                        runSearch()
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        sheetContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            MaplibreMap(
                modifier = Modifier.fillMaxSize(),
                state = state,
                viewportInsets = PaddingValues(top = 150.dp, bottom = 250.dp),
            )
            Column(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(AppIcons.Back, stringResource(Res.string.nav_back)) { rides.exploringRides = false }
                    Surface(
                        Modifier.weight(1f).height(44.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = 3.dp,
                    ) {
                        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                            Text(stringResource(Res.string.explore_rides_title), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    RoundButton(AppIcons.Tune, stringResource(Res.string.explore_rides_filters)) { filterOpen = true }
                }
                QuickChips(filter, units) { filter = it }
            }
            if (isOnline && moved && !loading) {
                Button(
                    onClick = { runSearch() },
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 112.dp).heightIn(min = 36.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                ) {
                    Icon(AppIcons.Refresh, null, Modifier.size(16.dp))
                    Text(stringResource(Res.string.explore_rides_search_here), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (filterOpen) {
        FilterSheet(
            filter = filter,
            units = units,
            count = { f -> ExploreRides.filter(found, f, context).size },
            hasBike = range != null,
            onChange = { filter = it },
            onDismiss = { filterOpen = false },
        )
    }

    if (selected != null) {
        RidePreview(
            ride = selected,
            author = extras.authors[selected.pubkey],
            rating = extras.ratings[selected.coordinate],
            nostr = nostr,
            units = units,
            comma = comma,
            onBack = { selectedKey = null },
            onViewMap = { rides.show(Result.success(selected.ride), fromExplore = true) },
            onPlan = { rides.exploringRides = false; rides.startPlan(selected.start) },
            onShare = shareText?.let { share ->
                {
                    val link = RideLink.encode(selected.ride.copy(creator = null, receivedFrom = null), selected.options)
                    share(link)
                }
            },
        )
    }
}

private const val START_ZOOM = 9.0
private const val SAVED_PIN_PREFIX = "saved:"
private const val AVATAR_COLOR = 0xFF9C4400.toInt()

/** The pins as GeoJSON points carrying their key, for the tap. */
internal fun explorePinsJson(pins: List<Pair<String, LatLon>>): String =
    pins.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { (key, p) ->
        """{"type":"Feature","properties":{"key":${JsonPrimitive(key)}},"geometry":{"type":"Point","coordinates":[${p.lon},${p.lat}]}}"""
    }

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
        modifier = Modifier.size(44.dp),
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) { Icon(icon, contentDescription = label) }
    }
}

/** The few filters worth a tap from the map: All, one short length, half a day, curves. */
@Composable
private fun QuickChips(filter: ExploreFilter, units: Units, onChange: (ExploreFilter) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickChip(stringResource(Res.string.explore_rides_all), !filter.active) { onChange(ExploreFilter()) }
        QuickChip(stringResource(Res.string.explore_filter_up_to, lengthLabel(LengthBand.UP_TO_80.toKm, units)), filter.length == LengthBand.UP_TO_80) {
            onChange(filter.copy(length = if (filter.length == LengthBand.UP_TO_80) null else LengthBand.UP_TO_80))
        }
        QuickChip(stringResource(Res.string.explore_filter_duration_half), filter.duration == RideDuration.HALF_DAY) {
            onChange(filter.copy(duration = if (filter.duration == RideDuration.HALF_DAY) null else RideDuration.HALF_DAY))
        }
        QuickChip(stringResource(Res.string.explore_filter_style_curves), filter.style == RideStyle.CURVES) {
            onChange(filter.copy(style = if (filter.style == RideStyle.CURVES) null else RideStyle.CURVES))
        }
    }
}


@Composable
private fun QuickChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label, maxLines = 1) }, modifier = Modifier.height(36.dp))
}


private fun lengthLabel(km: Double, units: Units): String = Measures.roundDistance(km, units)

@Composable
private fun ResultsSheet(
    online: Boolean,
    search: ExploreSearch?,
    loading: Boolean,
    failed: Boolean,
    shown: List<ExploreRide>,
    extras: ExploreExtras,
    saved: List<SavedRide>,
    units: Units,
    comma: Boolean,
    hasRelays: Boolean,
    selectedKey: String?,
    onSelect: (ExploreRide) -> Unit,
    onOpenSaved: (String) -> Unit,
    onRetry: () -> Unit,
    onMyRides: () -> Unit,
    onWiden: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).navigationBarsPadding().padding(horizontal = 16.dp)) {
        when {
            !online -> {
                MessageCard(AppIcons.Wifi, stringResource(Res.string.explore_rides_offline_title), stringResource(Res.string.explore_rides_offline_text), stringResource(Res.string.explore_rides_offline_action), onMyRides)
                if (saved.isNotEmpty()) {
                    Text(stringResource(Res.string.explore_rides_saved_header), Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
                    LazyColumn { items(saved, key = { it.id }) { r -> SavedRow(r, units, comma) { onOpenSaved(r.id) } } }
                }
            }
            !hasRelays -> MessageCard(AppIcons.Info, stringResource(Res.string.explore_rides_empty_title), stringResource(Res.string.explore_rides_no_relays), null, {})
            search?.tooWide == true -> MessageCard(AppIcons.Search, stringResource(Res.string.explore_rides_empty_title), stringResource(Res.string.explore_rides_too_wide), null, {})
            failed && !loading -> MessageCard(AppIcons.Info, stringResource(Res.string.explore_rides_empty_title), stringResource(Res.string.explore_rides_error), stringResource(Res.string.explore_rides_search_here), onRetry)
            loading || search == null -> Loading()
            shown.isEmpty() -> {
                MessageCard(AppIcons.Search, stringResource(Res.string.explore_rides_empty_title), stringResource(Res.string.explore_rides_empty_text), stringResource(Res.string.explore_rides_empty_action), onWiden)
                Text(
                    stringResource(Res.string.explore_rides_answered, search.answered, search.asked),
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Text(pluralStringResource(Res.plurals.explore_rides_count, shown.size, shown.size), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(Res.string.explore_rides_from_relays), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LazyColumn {
                    items(shown, key = { it.coordinate }) { ride ->
                        RideRow(ride, extras.authors[ride.pubkey], extras.ratings[ride.coordinate], units, comma, ride.coordinate == selectedKey) { onSelect(ride) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String, action: String?, onAction: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text(title, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(text, Modifier.padding(top = 6.dp, bottom = if (action != null) 14.dp else 0.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (action != null) Button(onClick = onAction, modifier = Modifier.heightIn(min = 44.dp)) { Text(action) }
        }
    }
}

@Composable
private fun Loading() {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.width(180.dp).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
                    Box(Modifier.width(110.dp).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
                }
            }
        }
        Text(stringResource(Res.string.explore_rides_loading), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun rideLines(ride: ExploreRide): List<List<LatLon>> = remember(ride.coordinate) { listOf(ride.ride.line.ifEmpty { ride.ride.stops.map { it.point } }) }

@Composable
private fun authorLine(author: AuthorProfile?): String {
    val nick = author?.nickname?.takeIf { it.isNotBlank() }
    val bike = author?.bike?.takeIf { it.isNotBlank() }
    return listOfNotNull(nick, bike).joinToString(" · ").ifEmpty { stringResource(Res.string.explore_rides_author_anonymous) }
}

@Composable
private fun metaLine(ride: ExploreRide, units: Units, comma: Boolean): String {
    val km = Measures.distance(ride.km, units, comma)
    val time = durationText(ExploreRides.hoursOf(ride.km, ride.options) * 3600.0)
    val stops = pluralStringResource(Res.plurals.explore_rides_stops, ride.ride.stops.size, ride.ride.stops.size)
    return "$km · $time · $stops"
}

@Composable
private fun ratingText(rating: RatingSummary?, comma: Boolean): String =
    if (rating == null || rating.count == 0 || rating.average == null) stringResource(Res.string.explore_rides_new)
    else "★ ${Measures.number(rating.average, 1, comma)} (${rating.count})"

@Composable
private fun RideRow(ride: ExploreRide, author: AuthorProfile?, rating: RatingSummary?, units: Units, comma: Boolean, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RideSketch(rideLines(ride), Modifier.size(64.dp), strokeWidth = 3.dp)
        Column(Modifier.weight(1f)) {
            Text(ride.title.ifBlank { stringResource(Res.string.explore_rides_untitled) }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(metaLine(ride, units, comma), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                authorLine(author) + " · " + ratingText(rating, comma),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SavedRow(ride: SavedRide, units: Units, comma: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(io.github.nanunic9379.rideplan.profile.title(ride), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(Measures.distance(ride.km, units, comma), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(
    filter: ExploreFilter,
    units: Units,
    count: (ExploreFilter) -> Int,
    hasBike: Boolean,
    onChange: (ExploreFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(stringResource(Res.string.explore_filter_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 16.dp))
            FilterGroup(stringResource(Res.string.explore_filter_length)) {
                LengthBand.entries.forEach { band ->
                    val label = when (band) {
                        LengthBand.UP_TO_80 -> stringResource(Res.string.explore_filter_up_to, lengthLabel(band.toKm, units))
                        LengthBand.FROM_80_TO_150 -> lengthLabel(band.fromKm, units) + "–" + lengthLabel(band.toKm, units)
                        LengthBand.FROM_150_TO_300 -> lengthLabel(band.fromKm, units) + "–" + lengthLabel(band.toKm, units)
                        LengthBand.OVER_300 -> stringResource(Res.string.explore_filter_over, lengthLabel(band.fromKm, units))
                    }
                    QuickChip(label, filter.length == band) { onChange(filter.copy(length = if (filter.length == band) null else band)) }
                }
            }
            FilterGroup(stringResource(Res.string.explore_filter_duration)) {
                RideDuration.entries.forEach { d ->
                    val label = when (d) {
                        RideDuration.COUPLE_OF_HOURS -> stringResource(Res.string.explore_filter_duration_short)
                        RideDuration.HALF_DAY -> stringResource(Res.string.explore_filter_duration_half)
                        RideDuration.FULL_DAY -> stringResource(Res.string.explore_filter_duration_full)
                        RideDuration.SEVERAL_DAYS -> stringResource(Res.string.explore_filter_duration_days)
                    }
                    QuickChip(label, filter.duration == d) { onChange(filter.copy(duration = if (filter.duration == d) null else d)) }
                }
            }
            FilterGroup(stringResource(Res.string.explore_filter_style)) {
                RideStyle.entries.forEach { s ->
                    val label = when (s) {
                        RideStyle.CURVES -> stringResource(Res.string.explore_filter_style_curves)
                        RideStyle.QUIET -> stringResource(Res.string.explore_filter_style_quiet)
                        RideStyle.FAST -> stringResource(Res.string.explore_filter_style_fast)
                        RideStyle.DIRT -> stringResource(Res.string.explore_filter_style_dirt)
                    }
                    QuickChip(label, filter.style == s) { onChange(filter.copy(style = if (filter.style == s) null else s)) }
                }
            }
            io.github.nanunic9379.rideplan.personal.SwitchRow(null, stringResource(Res.string.explore_filter_photos), stringResource(Res.string.explore_filter_photos_text), filter.onlyPhotos) { onChange(filter.copy(onlyPhotos = it)) }
            io.github.nanunic9379.rideplan.personal.SwitchRow(null, stringResource(Res.string.explore_filter_bike), stringResource(Res.string.explore_filter_bike_text), filter.suitsMyBike, enabled = hasBike) { onChange(filter.copy(suitsMyBike = it)) }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onChange(ExploreFilter()) }, modifier = Modifier.heightIn(min = 44.dp)) { Text(stringResource(Res.string.explore_filter_reset)) }
                val n = count(filter)
                Button(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 44.dp)) { Text(pluralStringResource(Res.plurals.explore_filter_show, n, n)) }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(label: String, chips: @Composable () -> Unit) {
    Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 10.dp))
    androidx.compose.foundation.layout.FlowRow(
        Modifier.padding(bottom = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { chips() }
}

/** The page of a published ride, built from its event: the same preview a link gives, with Save and Plan from here. */
@Composable
private fun RidePreview(
    ride: ExploreRide,
    author: AuthorProfile?,
    rating: RatingSummary?,
    nostr: NostrService,
    units: Units,
    comma: Boolean,
    onBack: () -> Unit,
    onViewMap: () -> Unit,
    onPlan: () -> Unit,
    onShare: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    var comments by remember(ride.coordinate) { mutableStateOf<Int?>(null) }
    var saving by remember(ride.coordinate) { mutableStateOf(false) }
    var saved by remember(ride.coordinate) { mutableStateOf(nostr.data.followed.any { it.address.coordinate == ride.coordinate }) }
    var failed by remember(ride.coordinate) { mutableStateOf(false) }
    var pendingRelay by remember(ride.coordinate) { mutableStateOf<String?>(null) }

    fun save() {
        if (saved || saving) return
        saving = true
        failed = false
        scope.launch {
            val outcome = try {
                nostr.follow(Nip19.naddr(ride.address))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                FollowOutcome.NoAnswer
            }
            saving = false
            when (outcome) {
                is FollowOutcome.Updated, is FollowOutcome.UpToDate -> saved = true
                is FollowOutcome.NeedsRelayApproval -> pendingRelay = outcome.relay
                FollowOutcome.NoAnswer, FollowOutcome.NotFound, FollowOutcome.BadAddress -> failed = true
            }
        }
    }
    pendingRelay?.let { relay ->
        RelayHintApprovalDialog(
            relay = relay,
            onApprove = { nostr.approveRelayHint(relay); pendingRelay = null; save() },
            onDecline = { pendingRelay = null },
        )
    }
    LaunchedEffect(ride.coordinate) { comments = nostr.loadFeedback(ride.address)?.comments?.size }
    val days = ExploreRides.ageDays(ride.createdAt, Clock.System.now().epochSeconds)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth().height(260.dp)) {
                    RideSketch(rideLines(ride), Modifier.fillMaxSize(), strokeWidth = 5.dp)
                    Box(Modifier.statusBarsPadding().padding(16.dp)) { RoundButton(AppIcons.Back, stringResource(Res.string.explore_rides_close), onBack) }
                }
                Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(ride.title.ifBlank { stringResource(Res.string.explore_rides_untitled) }, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        when (days) {
                            0L -> stringResource(Res.string.explore_preview_published_today)
                            1L -> stringResource(Res.string.explore_preview_published_yesterday)
                            else -> stringResource(Res.string.explore_preview_published_days, days.toInt())
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat(Measures.distance(ride.km, units, comma), stringResource(Res.string.explore_preview_stat_length), Modifier.weight(1f))
                        Stat(durationText(ExploreRides.hoursOf(ride.km, ride.options) * 3600.0), stringResource(Res.string.explore_preview_stat_time), Modifier.weight(1f))
                        Stat(ride.ride.stops.size.toString(), stringResource(Res.string.explore_preview_stat_stops), Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val name = authorLine(author)
                        io.github.nanunic9379.rideplan.personal.Avatar(name, AVATAR_COLOR, 40.dp)
                        Column(Modifier.weight(1f)) {
                            Text(author?.nickname?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.explore_rides_author_anonymous), style = MaterialTheme.typography.titleSmall)
                            author?.bike?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (rating == null || rating.count == 0 || rating.average == null) {
                                Text(stringResource(Res.string.explore_preview_no_votes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text(stringResource(Res.string.explore_preview_votes, "★ " + Measures.number(rating.average, 1, comma), rating.count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            comments?.takeIf { it > 0 }?.let { Text(stringResource(Res.string.explore_preview_comments, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    if (ride.summary.isNotBlank()) Text(ride.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(Res.string.explore_preview_after_ride), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onViewMap, modifier = Modifier.heightIn(min = 44.dp)) { Text(stringResource(Res.string.explore_preview_view_map)) }
                    if (failed) Text(stringResource(Res.string.explore_preview_save_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onShare != null) {
                    OutlinedButton(onClick = onShare, modifier = Modifier.height(44.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
                        Icon(AppIcons.Share, contentDescription = stringResource(Res.string.explore_preview_share), modifier = Modifier.size(20.dp))
                    }
                }
                OutlinedButton(onClick = onPlan, modifier = Modifier.height(44.dp)) { Text(stringResource(Res.string.explore_preview_plan)) }
                Button(
                    onClick = { save() },
                    modifier = Modifier.weight(1f).height(44.dp),
                ) {
                    Icon(if (saved) AppIcons.Check else AppIcons.Bookmark, null, Modifier.size(18.dp))
                    Text(
                        stringResource(if (saved) Res.string.explore_preview_saved else if (saving) Res.string.explore_preview_saving else Res.string.explore_preview_save),
                        Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
