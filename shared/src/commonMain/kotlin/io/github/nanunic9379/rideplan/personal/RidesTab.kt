package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.DayPicker
import io.github.nanunic9379.rideplan.profile.LengthFilter
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RenameDialog
import io.github.nanunic9379.rideplan.profile.RideChip
import io.github.nanunic9379.rideplan.profile.RideFilter
import io.github.nanunic9379.rideplan.profile.RideQuery
import io.github.nanunic9379.rideplan.profile.RideSelection
import io.github.nanunic9379.rideplan.profile.RideSort
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.doneText
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.chip_done
import io.github.nanunic9379.rideplan.resources.chip_favourites
import io.github.nanunic9379.rideplan.resources.chip_received
import io.github.nanunic9379.rideplan.resources.chip_todo
import io.github.nanunic9379.rideplan.resources.fav_add
import io.github.nanunic9379.rideplan.resources.fav_remove
import io.github.nanunic9379.rideplan.resources.filter_any
import io.github.nanunic9379.rideplan.resources.filter_bike
import io.github.nanunic9379.rideplan.resources.filter_favourites_only
import io.github.nanunic9379.rideplan.resources.filter_length
import io.github.nanunic9379.rideplan.resources.filter_reset
import io.github.nanunic9379.rideplan.resources.filter_show
import io.github.nanunic9379.rideplan.resources.home_empty_text
import io.github.nanunic9379.rideplan.resources.home_empty_title
import io.github.nanunic9379.rideplan.resources.home_new_ride
import io.github.nanunic9379.rideplan.resources.home_paste_link
import io.github.nanunic9379.rideplan.resources.import_open_file
import io.github.nanunic9379.rideplan.resources.len_over
import io.github.nanunic9379.rideplan.resources.len_range_chip
import io.github.nanunic9379.rideplan.resources.len_up
import io.github.nanunic9379.rideplan.resources.menu_add_home_screen
import io.github.nanunic9379.rideplan.resources.menu_delete
import io.github.nanunic9379.rideplan.resources.menu_duplicate
import io.github.nanunic9379.rideplan.resources.ride_copy_name
import io.github.nanunic9379.rideplan.resources.menu_done
import io.github.nanunic9379.rideplan.resources.menu_more
import io.github.nanunic9379.rideplan.resources.menu_rename
import io.github.nanunic9379.rideplan.resources.nav_map
import io.github.nanunic9379.rideplan.resources.nav_rides
import io.github.nanunic9379.rideplan.resources.nav_you
import io.github.nanunic9379.rideplan.resources.new_ride_explore
import io.github.nanunic9379.rideplan.resources.plan_on_map
import io.github.nanunic9379.rideplan.resources.ride_stops
import io.github.nanunic9379.rideplan.resources.rides_empty_filter
import io.github.nanunic9379.rideplan.resources.rides_custom_cancel
import io.github.nanunic9379.rideplan.resources.rides_custom_from
import io.github.nanunic9379.rideplan.resources.rides_custom_hint
import io.github.nanunic9379.rideplan.resources.rides_custom_longest
import io.github.nanunic9379.rideplan.resources.rides_custom_title
import io.github.nanunic9379.rideplan.resources.rides_custom_to
import io.github.nanunic9379.rideplan.resources.rides_hidden_by_filter
import io.github.nanunic9379.rideplan.resources.rides_length_custom
import io.github.nanunic9379.rideplan.resources.rides_length_remove
import io.github.nanunic9379.rideplan.resources.rides_delete_selected
import io.github.nanunic9379.rideplan.resources.rides_delete_text
import io.github.nanunic9379.rideplan.resources.rides_delete_title
import io.github.nanunic9379.rideplan.resources.rides_select_exit
import io.github.nanunic9379.rideplan.resources.rides_selected
import io.github.nanunic9379.rideplan.resources.rides_search
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.snack_rides_deleted
import io.github.nanunic9379.rideplan.resources.rides_search_clear
import io.github.nanunic9379.rideplan.resources.rides_sort
import io.github.nanunic9379.rideplan.resources.share_gpx
import io.github.nanunic9379.rideplan.resources.snack_deleted
import io.github.nanunic9379.rideplan.resources.snack_done
import io.github.nanunic9379.rideplan.resources.sort_done
import io.github.nanunic9379.rideplan.resources.sort_last_done
import io.github.nanunic9379.rideplan.resources.sort_last_opened
import io.github.nanunic9379.rideplan.resources.sort_longest
import io.github.nanunic9379.rideplan.resources.sort_name
import io.github.nanunic9379.rideplan.resources.sort_not_done
import io.github.nanunic9379.rideplan.resources.sort_title
import io.github.nanunic9379.rideplan.resources.setting_duplicate_selection
import io.github.nanunic9379.rideplan.resources.setting_duplicate_selection_sub
import io.github.nanunic9379.rideplan.resources.rides_duplicate_selected
import io.github.nanunic9379.rideplan.resources.snack_rides_duplicated
import io.github.nanunic9379.rideplan.resources.ride_copy_name
import io.github.nanunic9379.rideplan.resources.setting_updated_badge
import io.github.nanunic9379.rideplan.resources.setting_updated_badge_sub
import io.github.nanunic9379.rideplan.resources.tag_received
import io.github.nanunic9379.rideplan.resources.tag_updated
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.social.HiddenContent
import io.github.nanunic9379.rideplan.social.ModerationRefresh
import io.github.nanunic9379.rideplan.social.ModerationSubject
import androidx.compose.runtime.mutableStateListOf
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.ImportStatus
import io.github.nanunic9379.rideplan.ride.LinkDialog
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.listItem
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.ui.staggerIn
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Bottom bar of the three tabs (#21): Rides, Map, You. 80 dp, labels always shown. */
@Composable
fun MainNavBar(rides: RideScreenState, modifier: Modifier = Modifier) {
    NavigationBar(modifier) {
        val items = listOf(
            Triple(Page.HOME, AppIcons.Route, Res.string.nav_rides),
            Triple(Page.MAP, AppIcons.Map, Res.string.nav_map),
            Triple(Page.YOU, AppIcons.Person, Res.string.nav_you),
        )
        for ((page, icon, label) in items) {
            NavigationBarItem(
                selected = rides.page == page && rides.ride == null,
                onClick = { rides.tab(page) },
                icon = { Icon(icon, contentDescription = null) },
                label = { Text(stringResource(label)) },
            )
        }
    }
}

/** "New ride" (#21): an extended FAB that opens the ways to start one; planning on the map first (#33). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewRideFab(actions: ImportActions, rides: RideScreenState, modifier: Modifier = Modifier) {
    var sheet by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf(false) }
    if (link) LinkDialog(actions, onDismiss = { link = false })
    ExtendedFloatingActionButton(
        onClick = { sheet = true },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier.tourTarget(TourTarget.NEW_RIDE).heightIn(min = Touch.Glove),
        icon = { Icon(AppIcons.Add, contentDescription = null) },
        text = { Text(stringResource(Res.string.home_new_ride), style = MaterialTheme.typography.labelLarge) },
    )
    if (sheet) {
        ModalBottomSheet(onDismissRequest = { sheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                Text(
                    stringResource(Res.string.home_new_ride),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
                )
                NavRow(AppIcons.Route, stringResource(Res.string.plan_on_map), onClick = { sheet = false; rides.startPlan() }, end = {})
                NavRow(AppIcons.Link, stringResource(Res.string.home_paste_link), onClick = { sheet = false; link = true }, end = {})
                NavRow(AppIcons.File, stringResource(Res.string.import_open_file), onClick = { sheet = false; actions.openFile() }, end = {})
                NavRow(AppIcons.Map, stringResource(Res.string.new_ride_explore), onClick = { sheet = false; rides.tab(Page.MAP) }, end = {})
            }
        }
    }
}

/** From how many rides the list keeps its tools without a ride count or query narrowing it (#526); "Sort and filter" itself is always there (#613). */
private const val RIDES_TOOLS_FROM = 8

/** The magnifier shows from this many rides: finding a ride by name is useful well before the other tools (#615). */
private const val RIDES_SEARCH_FROM = 2

/** The three parts of the list (#526), in this order. */
private enum class RideSection { RECEIVED, TODO, DONE }

private fun sectionOf(saved: SavedRide): RideSection = when {
    saved.received != null -> RideSection.RECEIVED
    saved.ridden.isEmpty() -> RideSection.TODO
    else -> RideSection.DONE
}

/**
 * The Rides tab (#21, #526): your rides in three parts with their counts (received, to do,
 * done). "Sort and filter" is always in the header; search from two rides.
 * A row opens the ride page; its ⋮ opens the ride's actions. A long press starts picking
 * several rides (#614): taps add or remove, the trash deletes them all after one question.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RidesTab(
    store: ProfileStore,
    rides: RideScreenState,
    padding: PaddingValues,
    actions: ImportActions? = null,
    platform: PlatformActions? = null,
    snackbar: SnackbarHostState? = null,
    undoSnackbar: (String, () -> Unit) -> Unit = { _, _ -> },
    /** "Go to" a saved place (#170) from the chips under the title; null = no way to route from here. */
    onGoTo: ((io.github.nanunic9379.rideplan.profile.SavedPlace) -> Unit)? = null,
) {
    val data = store.data
    val q = rides.query
    // Rides received from Nostr follow the moderation rules (#196); "Show anyway" lasts until the list is left.
    val nostr = platform?.nostr
    val shownAnyway = remember { mutableStateListOf<String>() }
    ModerationRefresh(nostr)
    var sortSheet by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(q.text.isNotEmpty()) }
    var actionsFor by remember { mutableStateOf<String?>(null) }
    var shareFor by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val titles = data.rides.associate { it.id to title(it) }
    val shown = RideFilter.apply(data.rides, q, data.bikes) { titles[it.id].orEmpty() }
    // The parts come as "Not done yet" first; "Done" puts the rides you have ridden on top.
    val order = if (q.sort == RideSort.DONE) listOf(RideSection.RECEIVED, RideSection.DONE, RideSection.TODO) else RideSection.entries
    val sections = order.associateWith { s -> shown.filter { sectionOf(it) == s } }.filterValues { it.isNotEmpty() }
    // A ride that went away or that a filter now hides cannot stay picked (#614).
    val selection = rides.selection
    // The copies made from the selection (#849): the first one is shown and framed once.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var firstCopy by remember { mutableStateOf<String?>(null) }
    val copyNames = if (selection.active && data.settings.duplicateInSelection) {
        selection.ids.associateWith { id -> stringResource(Res.string.ride_copy_name, titles[id].orEmpty()) }
    } else emptyMap()
    val duplicatedMessage = pluralStringResource(Res.plurals.snack_rides_duplicated, selection.count, selection.count)
    // Rows before the sections: title, "go to" places, search field, import status. Each section adds its label (#849).
    val goTo = io.github.nanunic9379.rideplan.profile.QuickTrip.row(data.places, data.settings.quickPlaces)
    var position = 2 + (if (onGoTo != null && goTo.isNotEmpty() && !selection.active) 1 else 0) + (if (searching || q.text.isNotEmpty()) 1 else 0)
    val positions = HashMap<String, Int>()
    for ((_, list) in sections) { position += 1; list.forEach { positions[it.id] = position++ } }
    LaunchedEffect(firstCopy) {
        val id = firstCopy ?: return@LaunchedEffect
        positions[id]?.let { listState.animateScrollToItem(it) }
        kotlinx.coroutines.delay(2500)
        firstCopy = null
    }
    // Received rides that moderation hides stay out of the selection: a copy would lose the received mark and escape the check.
    val hiddenIds = shown.mapNotNullTo(HashSet()) { saved ->
        val followed = if (nostr != null && saved.received != null) nostr.data.followedFor(saved.id) else null
        saved.id.takeIf { nostr != null && followed != null && saved.id !in shownAnyway && nostr.moderation.isHidden(followed.address.coordinate, followed.pubkey) != null }
    }
    LaunchedEffect(shown, hiddenIds) { rides.selection = rides.selection.keepOnly(shown.mapNotNullTo(HashSet()) { it.id.takeIf { id -> id !in hiddenIds } }) }
    // A narrowed list always keeps its tools, so the filter can be cleared again.
    val tools = data.rides.size > RIDES_TOOLS_FROM || q != RideQuery()

    if (sortSheet) SortSheet(store, q, longestKm = data.rides.maxOfOrNull { it.km } ?: 0.0, onChange = { rides.query = it }, onDismiss = { sortSheet = false }) { candidate ->
        RideFilter.apply(data.rides, candidate, data.bikes) { titles[it.id].orEmpty() }.size
    }
    actionsFor?.let { id ->
        val saved = data.rides.firstOrNull { it.id == id }
        // The ride went away meanwhile (deleted on another page): the sheet goes with it.
        if (saved == null) LaunchedEffect(id) { actionsFor = null }
        else RideActionsSheet(
            store, rides, platform, undoSnackbar, saved,
            canShare = actions?.shareGpx != null,
            onShare = { shareFor = id },
            onMessage = { message -> snackbar?.let { scope.launch { it.showSnackbar(message) } } },
            onDismiss = { actionsFor = null },
        )
    }
    if (confirmDelete) {
        val n = selection.count
        val message = pluralStringResource(Res.plurals.snack_rides_deleted, n, n)
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(pluralStringResource(Res.plurals.rides_delete_title, n, n)) },
            text = { Text(stringResource(Res.string.rides_delete_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        val ids = selection.ids
                        rides.selection = RideSelection()
                        deleteRides(store, ids, message, undoSnackbar)
                    },
                    modifier = Modifier.heightIn(min = Touch.Min),
                ) { Text(stringResource(Res.string.menu_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(stringResource(Res.string.route_cancel))
                }
            },
        )
    }
    // Here, not in the actions sheet: the QR of a shared link stays up after that sheet is gone.
    RideShareHost(store, rides, actions, platform, shareFor?.let { id -> data.rides.firstOrNull { it.id == id } }, onDismiss = { shareFor = null })

    // The rows rise in one after the other only the first time the list appears.
    val stagger = remember { !listShown }
    LaunchedEffect(Unit) { listShown = true }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
          if (selection.active) {
            SelectionBar(
                selection.count,
                onExit = { rides.selection = RideSelection() },
                onDuplicate = if (data.settings.duplicateInSelection) ({
                    val ids = selection.ids - hiddenIds
                    rides.selection = RideSelection()
                    firstCopy = duplicateRides(store, ids, { copyNames[it.id] ?: it.name.orEmpty() }, duplicatedMessage, undoSnackbar)
                }) else null,
                onDelete = { confirmDelete = true },
            )
          } else {
            Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.nav_rides),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (tools || data.rides.size >= RIDES_SEARCH_FROM) {
                    IconButton(
                        onClick = { searching = true },
                        modifier = Modifier.size(Touch.Glove),
                    ) {
                        Icon(AppIcons.Search, contentDescription = stringResource(Res.string.rides_search), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // The filters are always there once there is a ride (#613).
                if (data.rides.isNotEmpty() || tools) {
                    val filtered = q.bike != null || q.length != LengthFilter.ANY || q.sort != RideSort.LAST_OPENED || q.chip != RideChip.ALL
                    IconButton(onClick = { sortSheet = true }, modifier = Modifier.size(Touch.Glove)) {
                        Box {
                            Icon(AppIcons.Sort, contentDescription = stringResource(Res.string.rides_sort), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (filtered) Box(Modifier.size(8.dp).align(Alignment.TopEnd).background(MaterialTheme.colorScheme.primary, CircleShape))
                        }
                    }
                }
            }
          }
        }
        val goToPlaces = io.github.nanunic9379.rideplan.profile.QuickTrip.row(data.places, data.settings.quickPlaces)
        if (onGoTo != null && goToPlaces.isNotEmpty() && !selection.active) {
            item(key = "go-to") {
                io.github.nanunic9379.rideplan.ride.HomePlacesRow(goToPlaces, onGo = onGoTo, onAdd = { rides.open(Dest.Places) })
            }
        }
        if (searching || q.text.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = q.text,
                    onValueChange = { rides.query = q.copy(text = it.take(60)) },
                    placeholder = { Text(stringResource(Res.string.rides_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { rides.query = q.copy(text = ""); searching = false }, modifier = Modifier.size(Touch.Glove)) {
                            Icon(AppIcons.Close, contentDescription = stringResource(Res.string.rides_search_clear))
                        }
                    },
                    singleLine = true,
                    shape = Radius.Control,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
        }
        item { Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { ImportStatus(rides) } }
        if (data.rides.isEmpty()) {
            item { NoRidesYet(rides, actions) }
        } else if (shown.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(Res.string.rides_empty_filter), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { rides.query = RideQuery(); searching = false }, modifier = Modifier.heightIn(min = Touch.Min)) {
                        Text(stringResource(Res.string.filter_reset))
                    }
                }
            }
        }
        var index = 0
        for ((section, list) in sections) {
            item(key = "section-$section") {
                val label = stringResource(
                    when (section) {
                        RideSection.RECEIVED -> Res.string.chip_received
                        RideSection.TODO -> Res.string.chip_todo
                        RideSection.DONE -> Res.string.chip_done
                    },
                )
                SectionLabel("$label · ${list.size}", listItem(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)))
            }
            val first = index
            itemsIndexed(list, key = { _, it -> it.id }) { i, saved ->
                val followed = if (nostr != null && saved.received != null) nostr.data.followedFor(saved.id) else null
                val hiddenBecause = followed?.takeIf { saved.id !in shownAnyway }
                    ?.let { f -> nostr?.moderation?.isHidden(f.address.coordinate, f.pubkey)?.let { why -> f to why } }
                if (hiddenBecause != null && nostr != null) {
                    val (f, why) = hiddenBecause
                    HiddenContent(
                        ModerationSubject.RIDE, why, nostr.moderation.reportCount(f.address.coordinate, f.pubkey),
                        onShow = { shownAnyway += saved.id },
                        modifier = listItem(Modifier.padding(horizontal = 16.dp).staggerIn(first + i, stagger)),
                    )
                    return@itemsIndexed
                }
                RideRow(
                    saved,
                    titles[saved.id].orEmpty(),
                    updated = RideFilter.showsUpdatedBadge(saved, data.settings.updatedBadge),
                    selecting = selection.active,
                    selected = saved.id in selection,
                    onOpen = { if (selection.active) rides.selection = selection.toggle(saved.id) else rides.open(Dest.RideDetail(saved.id)) },
                    onActions = { actionsFor = saved.id },
                    onSelect = { rides.selection = selection.toggle(saved.id) },
                    modifier = listItem(Modifier.padding(horizontal = 16.dp).staggerIn(first + i, stagger))
                        .then(if (saved.id == firstCopy) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, Radius.Card) else Modifier),
                )
            }
            index += list.size
        }
        // What the quick filter (the chip) leaves out, with the way back (#597).
        val quick = !q.length.isAny || q.chip == RideChip.FAVOURITES
        val hidden = if (quick) RideFilter.apply(data.rides, q.copy(length = LengthFilter.ANY, chip = RideChip.ALL), data.bikes) { titles[it.id].orEmpty() }.size - shown.size else 0
        if (hidden > 0 && shown.isNotEmpty()) {
            item(key = "hidden-by-filter") {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        pluralStringResource(Res.plurals.rides_hidden_by_filter, hidden, hidden) + " · ",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { rides.query = q.copy(length = LengthFilter.ANY, chip = RideChip.ALL) },
                        modifier = Modifier.heightIn(min = Touch.Min),
                    ) { Text(stringResource(Res.string.rides_length_remove)) }
                }
            }
        }
    }
}

/** "Up to 50 km", "50–100 km", "Over 100 km", or the typed range "30–80 km", in the unit of the settings (#597). */
@Composable
private fun lengthLabel(len: LengthFilter): String {
    val unit = LocalUnits.current.symbol
    return when {
        len.maxKm == Double.MAX_VALUE && len.minKm > 0 -> stringResource(Res.string.len_over, distanceText(len.minKm))
        len.maxKm == Double.MAX_VALUE -> stringResource(Res.string.filter_any)
        len.minKm == 0.0 && !len.custom -> stringResource(Res.string.len_up, distanceText(len.maxKm))
        else -> stringResource(Res.string.len_range_chip, distanceNumber(len.minKm), distanceNumber(len.maxKm), unit)
    }
}

/**
 * "Custom…" (#597): from and to in the unit of the settings, a range slider up to the longest ride,
 * and a button that says how many rides that shows. An empty "To" means no upper limit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomLengthSheet(
    current: LengthFilter,
    longestKm: Double,
    count: (LengthFilter) -> Int,
    onApply: (LengthFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    val units = LocalUnits.current
    val perKm = units.of(1.0)
    val top = max(10, ceil(units.of(longestKm)).toInt())
    var from by remember { mutableStateOf(if (current.custom) units.of(current.minKm).roundToInt().toString() else "") }
    var to by remember {
        mutableStateOf(if (current.custom && current.maxKm != Double.MAX_VALUE) units.of(current.maxKm).roundToInt().toString() else "")
    }
    val low = (from.toIntOrNull() ?: 0).coerceIn(0, top)
    val high = (to.toIntOrNull() ?: top).coerceIn(low, top)
    val candidate = LengthFilter.custom((from.toIntOrNull() ?: 0) / perKm, to.toIntOrNull()?.let { it / perKm })
    val n = candidate?.let(count) ?: 0
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(Res.string.rides_custom_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(stringResource(Res.string.rides_custom_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = from,
                    onValueChange = { from = it.filter(Char::isDigit).take(5) },
                    label = { Text(stringResource(Res.string.rides_custom_from)) },
                    suffix = { Text(units.symbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = Radius.Control,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = to,
                    onValueChange = { to = it.filter(Char::isDigit).take(5) },
                    label = { Text(stringResource(Res.string.rides_custom_to)) },
                    suffix = { Text(units.symbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = Radius.Control,
                    modifier = Modifier.weight(1f),
                )
            }
            RangeSlider(
                value = low.toFloat()..high.toFloat(),
                onValueChange = { r ->
                    from = r.start.roundToInt().toString()
                    to = if (r.endInclusive >= top) "" else r.endInclusive.roundToInt().toString()
                },
                valueRange = 0f..top.toFloat(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(Res.string.rides_custom_longest, distanceText(longestKm)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
            }
            Button(
                onClick = { candidate?.let { onApply(it); onDismiss() } },
                enabled = candidate != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) { Text(pluralStringResource(Res.plurals.filter_show, n, n), style = MaterialTheme.typography.titleMedium) }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.rides_custom_cancel))
            }
        }
    }
}

/**
 * No rides yet (#526): no search, no filters, just the ways to start one, the same as the
 * "New ride" sheet. Planning on the map comes first.
 */
@Composable
private fun NoRidesYet(rides: RideScreenState, actions: ImportActions?) {
    var link by remember { mutableStateOf(false) }
    if (link && actions != null) LinkDialog(actions, onDismiss = { link = false })
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EmptyState(stringResource(Res.string.home_empty_title), stringResource(Res.string.home_empty_text))
        Button(
            onClick = { rides.startPlan() },
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove).tourTarget(TourTarget.NEW_RIDE),
            shape = Radius.Control,
        ) {
            Icon(AppIcons.Route, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.plan_on_map), style = MaterialTheme.typography.titleMedium)
        }
        if (actions != null) {
            TextButton(onClick = { link = true }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Icon(AppIcons.Link, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.home_paste_link))
            }
            TextButton(onClick = { actions.openFile() }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Icon(AppIcons.File, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.import_open_file))
            }
        }
    }
}

@Composable
fun EmptyState(title: String, text: String) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(AppIcons.Route, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** km · time (· stops) of a ride, the line under its name. */
@Composable
private fun rideLine(saved: SavedRide, withStops: Boolean): String = buildList {
    add(distanceText(saved.km))
    saved.seconds?.let { add(durationText(it.toDouble())) }
    if (withStops && saved.stops.isNotEmpty()) add(pluralStringResource(Res.plurals.ride_stops, saved.stops.size, saved.stops.size))
}.joinToString(" · ")

/**
 * One ride of the list (#526): its shape, the name with a small star for a favourite,
 * km · time · stops, when you did it (done rides only), the received tag, and a ⋮.
 * A long press opens the same actions as the ⋮.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RideRow(
    saved: SavedRide,
    title: String,
    updated: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onActions: () -> Unit,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier.fillMaxWidth().clip(Radius.Card)
            .combinedClickable(role = if (selecting) Role.Checkbox else Role.Button, onLongClick = onSelect, onClick = onOpen)
            .semantics { if (selecting) this.selected = selected },
        shape = Radius.Card,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Card corner 16 minus the 8 of padding: the thumbnail corner follows the card's.
            RideSketch(
                listOf(saved.shape),
                Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                strokeWidth = 2.dp,
                background = MaterialTheme.colorScheme.surfaceContainer,
                grid = 14.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Both tags share one line, so the badge never makes the row taller than a received ride.
                if (saved.received != null || updated) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (saved.received != null) {
                            Text(
                                stringResource(Res.string.tag_received),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.background(MaterialTheme.colorScheme.tertiaryContainer, Radius.Tag).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        if (updated) {
                            Text(
                                stringResource(Res.string.tag_updated),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer, Radius.Tag).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (saved.favourite) {
                        Icon(
                            AppIcons.Star,
                            contentDescription = stringResource(Res.string.chip_favourites),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                saved.placesLabel?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text(rideLine(saved, withStops = true), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (saved.ridden.isNotEmpty()) {
                    Text(doneText(saved), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (selecting) {
                Box(Modifier.size(Touch.Min), contentAlignment = Alignment.Center) {
                    if (selected) Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                IconButton(onClick = onActions, modifier = Modifier.size(Touch.Min)) {
                    Icon(AppIcons.More, contentDescription = stringResource(Res.string.menu_more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * What you can do with a ride of the list (#526), from its ⋮ or a long press: share, rename,
 * I rode it, favourite, home screen, delete (with undo). A received ride is not yours yet:
 * only share, favourite and delete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RideActionsSheet(
    store: ProfileStore,
    rides: RideScreenState,
    platform: PlatformActions?,
    undoSnackbar: (String, () -> Unit) -> Unit,
    saved: SavedRide,
    canShare: Boolean,
    onShare: () -> Unit,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val id = saved.id
    val name = title(saved)
    val copyName = stringResource(Res.string.ride_copy_name, name)
    val deletedMessage = stringResource(Res.string.snack_deleted)
    val doneMessage = stringResource(Res.string.snack_done)
    var rename by remember { mutableStateOf(false) }
    var pickDay by remember { mutableStateOf(false) }
    // The dialogs outlive the sheet: it closes first, they close it for good.
    if (rename) RenameDialog(saved.name.orEmpty(), onDismiss = { rename = false; onDismiss() }, onSave = { n ->
        rename = false
        store.update { it.rename(id, n) }
        onDismiss()
    })
    if (pickDay) DayPicker(onDismiss = { pickDay = false; onDismiss() }, onPick = { day ->
        pickDay = false
        store.update { it.markRidden(id, day) }
        onMessage(doneMessage)
        onDismiss()
    })
    if (rename || pickDay) return

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                RideSketch(
                    listOf(saved.shape),
                    Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                    strokeWidth = 2.dp,
                    background = MaterialTheme.colorScheme.surfaceContainer,
                    grid = 12.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(rideLine(saved, withStops = false), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            // The switch is here too, next to the badge it turns off, for lists too short to have "Sort and filter".
            if (saved.update != null) UpdatedBadgeSwitch(store)
            if (canShare) {
                NavRow(AppIcons.Share, stringResource(Res.string.share_gpx), onClick = { onShare(); onDismiss() }, end = {})
            }
            if (saved.received == null) {
                NavRow(AppIcons.Edit, stringResource(Res.string.menu_rename), onClick = { rename = true }, end = {})
                NavRow(AppIcons.Check, stringResource(Res.string.menu_done), onClick = { pickDay = true }, end = {})
            }
            NavRow(
                if (saved.favourite) AppIcons.Star else AppIcons.StarOutline,
                stringResource(if (saved.favourite) Res.string.fav_remove else Res.string.fav_add),
                onClick = { store.update { it.setFavourite(id, !saved.favourite) }; onDismiss() },
                end = {},
            )
            platform?.rideShortcut?.takeIf { saved.received == null }?.let { shortcut ->
                NavRow(AppIcons.Phone, stringResource(Res.string.menu_add_home_screen), onClick = { shortcut.pin(id, name); onDismiss() }, end = {})
            }
            NavRow(AppIcons.Copy, stringResource(Res.string.menu_duplicate), onClick = { onDismiss(); duplicateRide(store, rides, saved, copyName) }, end = {})
            DeleteRow {
                onDismiss()
                deleteRide(store, saved, deletedMessage, undoSnackbar)
            }
        }
    }
}

/** The switch of the "Updated" badge (#87). */
@Composable
private fun UpdatedBadgeSwitch(store: ProfileStore) {
    SwitchRow(
        AppIcons.Refresh,
        stringResource(Res.string.setting_updated_badge),
        subtitle = stringResource(Res.string.setting_updated_badge_sub),
        checked = store.data.settings.updatedBadge,
    ) { on -> store.update { it.copy(settings = it.settings.copy(updatedBadge = on)) } }
}

/** The switch of the Duplicate button in the selection bar (#849). */
@Composable
private fun DuplicateInSelectionSwitch(store: ProfileStore) {
    SwitchRow(
        AppIcons.Copy,
        stringResource(Res.string.setting_duplicate_selection),
        subtitle = stringResource(Res.string.setting_duplicate_selection_sub),
        checked = store.data.settings.duplicateInSelection,
    ) { on -> store.update { it.copy(settings = it.settings.copy(duplicateInSelection = on)) } }
}

/** "Delete" as a sheet row: in the error colour, last, apart from the rest. */
@Composable
private fun DeleteRow(onClick: () -> Unit) {
    val error = MaterialTheme.colorScheme.error
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(AppIcons.Delete, contentDescription = null, tint = error, modifier = Modifier.size(24.dp))
        Text(stringResource(Res.string.menu_delete), style = MaterialTheme.typography.bodyLarge, color = error)
    }
}

@Composable
fun StarButton(on: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = Modifier.size(Touch.Min)) {
        Icon(
            if (on) AppIcons.Star else AppIcons.StarOutline,
            contentDescription = stringResource(if (on) Res.string.fav_remove else Res.string.fav_add),
            tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Sort & filter (#21, #526): order, favourites only, bike and length; the button says how many rides you will see. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SortSheet(store: ProfileStore, current: RideQuery, longestKm: Double, onChange: (RideQuery) -> Unit, onDismiss: () -> Unit, count: (RideQuery) -> Int) {
    var q by remember { mutableStateOf(current) }
    var customSheet by remember { mutableStateOf(false) }
    if (customSheet) CustomLengthSheet(
        current = q.length,
        longestKm = longestKm,
        count = { len -> count(q.copy(length = len)) },
        onApply = { len -> q = q.copy(length = len) },
        onDismiss = { customSheet = false },
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(Res.string.sort_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            for (sort in RideSort.entries) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Touch.Min)
                        .selectable(selected = q.sort == sort, role = Role.RadioButton) { q = q.copy(sort = sort) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = q.sort == sort, onClick = null)
                    Text(
                        stringResource(
                            when (sort) {
                                RideSort.LAST_OPENED -> Res.string.sort_last_opened
                                RideSort.LAST_DONE -> Res.string.sort_last_done
                                RideSort.DONE -> Res.string.sort_done
                                RideSort.NOT_DONE -> Res.string.sort_not_done
                                RideSort.LONGEST -> Res.string.sort_longest
                                RideSort.NAME -> Res.string.sort_name
                            },
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            // The favourites were a chip above the list; now they are one switch here (#526).
            SwitchRow(
                AppIcons.Star,
                stringResource(Res.string.filter_favourites_only),
                subtitle = null,
                checked = q.chip == RideChip.FAVOURITES,
            ) { on -> q = q.copy(chip = if (on) RideChip.FAVOURITES else RideChip.ALL) }
            UpdatedBadgeSwitch(store)
            DuplicateInSelectionSwitch(store)
            val bikes = RideFilter.bikes(store.data)
            if (bikes.isNotEmpty()) {
                SectionLabel(stringResource(Res.string.filter_bike))
                val choices = listOf(null) + bikes
                ChoiceGrid(
                    choices.map { it ?: stringResource(Res.string.filter_any) },
                    choices.indexOfFirst { if (it == null) q.bike == null else q.bike.equals(it, ignoreCase = true) },
                ) { q = q.copy(bike = choices[it]) }
            }
            SectionLabel(stringResource(Res.string.filter_length))
            val lengths = listOf(LengthFilter.ANY) + LengthFilter.bands
            val customIndex = lengths.size
            ChoiceGrid(
                lengths.map { len -> if (len.isAny) stringResource(Res.string.filter_any) else lengthLabel(len) } +
                    (if (q.length.custom) lengthLabel(q.length) else stringResource(Res.string.rides_length_custom)),
                if (q.length.custom) customIndex else lengths.indexOf(q.length),
            ) { if (it == customIndex) customSheet = true else q = q.copy(length = lengths[it]) }
            Spacer(Modifier.size(8.dp))
            val n = count(q)
            Button(onClick = { onChange(q); onDismiss() }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                Text(pluralStringResource(Res.plurals.filter_show, n, n), style = MaterialTheme.typography.titleMedium)
            }
            TextButton(
                onClick = { q = q.copy(chip = RideChip.ALL, sort = RideSort.LAST_OPENED, bike = null, length = LengthFilter.ANY) },
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
            ) { Text(stringResource(Res.string.filter_reset)) }
        }
    }
}

/** True once the Rides list has been shown in this run of the app: its stagger plays once. */
private var listShown = false

/** The top bar of the selection mode: close, how many are picked, Duplicate (#849) and Delete. */
@Composable
private fun SelectionBar(count: Int, onExit: () -> Unit, onDuplicate: (() -> Unit)?, onDelete: () -> Unit) {
    Row(Modifier.padding(start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onExit, modifier = Modifier.size(Touch.Glove)) {
            Icon(AppIcons.Close, contentDescription = stringResource(Res.string.rides_select_exit))
        }
        Text(
            pluralStringResource(Res.plurals.rides_selected, count, count),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (onDuplicate != null) {
            IconButton(onClick = onDuplicate, modifier = Modifier.size(Touch.Glove)) {
                Icon(AppIcons.Copy, contentDescription = stringResource(Res.string.rides_duplicate_selected))
            }
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(Touch.Glove)) {
            Icon(AppIcons.Delete, contentDescription = stringResource(Res.string.rides_delete_selected), tint = MaterialTheme.colorScheme.error)
        }
    }
}

/** The selection bar over three rides, two picked. For the screenshot tests (#849). */
@Composable
fun RidesSelectingPreview() {
    val rows = listOf(
        SavedRide(id = "a", name = "Monza circuit loop", savedAt = 1, km = 58.0, source = "GPX", stops = listOf(io.github.nanunic9379.rideplan.profile.SavedStop("Start", 45.0, 9.0), io.github.nanunic9379.rideplan.profile.SavedStop("End", 45.1, 9.1))),
        SavedRide(id = "b", name = "Stelvio Pass day", savedAt = 2, km = 142.0, source = "GPX", stops = listOf(io.github.nanunic9379.rideplan.profile.SavedStop("Start", 45.0, 9.0), io.github.nanunic9379.rideplan.profile.SavedStop("End", 45.1, 9.1))),
        SavedRide(id = "c", name = "Sunday coast ride", savedAt = 3, km = 96.0, source = "GPX", stops = listOf(io.github.nanunic9379.rideplan.profile.SavedStop("Start", 45.0, 9.0), io.github.nanunic9379.rideplan.profile.SavedStop("End", 45.1, 9.1))),
    )
    val selection = RideSelection(setOf("a", "b"))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectionBar(selection.count, onExit = {}, onDuplicate = {}, onDelete = {})
        for (r in rows) {
            RideRow(
                r, r.name.orEmpty(), updated = false, selecting = true, selected = r.id in selection,
                onOpen = {}, onActions = {}, onSelect = {}, modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
