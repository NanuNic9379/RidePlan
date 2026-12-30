package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import io.github.nanunic9379.rideplan.profile.RideSelection
import io.github.nanunic9379.rideplan.profile.localDate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import io.github.nanunic9379.rideplan.profile.BikeForm
import io.github.nanunic9379.rideplan.profile.ReminderStatus
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.bike_odometer_update
import io.github.nanunic9379.rideplan.resources.bike_topic_data
import io.github.nanunic9379.rideplan.resources.bike_topic_data_sub
import io.github.nanunic9379.rideplan.resources.bike_topic_fuel
import io.github.nanunic9379.rideplan.ride.BikeTopic
import io.github.nanunic9379.rideplan.ui.largeText
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.NBSP
import io.github.nanunic9379.rideplan.profile.canUndoRefuel
import io.github.nanunic9379.rideplan.profile.correctFuel
import io.github.nanunic9379.rideplan.profile.markRefuelled
import io.github.nanunic9379.rideplan.profile.reserveLevel
import io.github.nanunic9379.rideplan.profile.tankEstimate
import io.github.nanunic9379.rideplan.profile.undoRefuel
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.BikeType
import io.github.nanunic9379.rideplan.profile.pickRecord
import io.github.nanunic9379.rideplan.profile.PickRecord
import io.github.nanunic9379.rideplan.profile.Cooling
import io.github.nanunic9379.rideplan.profile.CylinderChoices
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.profile.EngineLayout
import io.github.nanunic9379.rideplan.profile.FinalDrive
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.PrivateZonesSection
import io.github.nanunic9379.rideplan.profile.SavedPlacesSection
import io.github.nanunic9379.rideplan.resources.places_title
import io.github.nanunic9379.rideplan.ride.currentPosition
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.TYRES_MAX_LENGTH
import io.github.nanunic9379.rideplan.profile.TyreFitting
import io.github.nanunic9379.rideplan.profile.RideStats
import io.github.nanunic9379.rideplan.profile.appliesTo
import io.github.nanunic9379.rideplan.profile.OdometerConsent
import io.github.nanunic9379.rideplan.profile.ReminderCounts
import io.github.nanunic9379.rideplan.profile.ReminderLevel
import io.github.nanunic9379.rideplan.profile.nextServices
import io.github.nanunic9379.rideplan.profile.reminderCounts
import io.github.nanunic9379.rideplan.profile.intervalShown
import io.github.nanunic9379.rideplan.profile.isDue
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.parseDecimal
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.profile.toKm
import io.github.nanunic9379.rideplan.profile.tyreFitting
import io.github.nanunic9379.rideplan.profile.tyresValidOn
import io.github.nanunic9379.rideplan.profile.PLATE_MAX_LENGTH
import io.github.nanunic9379.rideplan.profile.VIN_MAX_LENGTH
import io.github.nanunic9379.rideplan.profile.hasHistory
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.bike_adventure
import io.github.nanunic9379.rideplan.resources.bike_boxer_short
import io.github.nanunic9379.rideplan.resources.bike_custom
import io.github.nanunic9379.rideplan.resources.bike_cylinders
import io.github.nanunic9379.rideplan.resources.bike_cylinders_short
import io.github.nanunic9379.rideplan.resources.bike_default
import io.github.nanunic9379.rideplan.resources.bike_default_tag
import io.github.nanunic9379.rideplan.resources.bike_default_text
import io.github.nanunic9379.rideplan.resources.bike_delete
import io.github.nanunic9379.rideplan.resources.bike_delete_text
import io.github.nanunic9379.rideplan.resources.bike_delete_title
import io.github.nanunic9379.rideplan.resources.bike_delete_default
import io.github.nanunic9379.rideplan.resources.bike_delete_goes
import io.github.nanunic9379.rideplan.resources.bike_delete_goes_empty
import io.github.nanunic9379.rideplan.resources.bike_names_and
import io.github.nanunic9379.rideplan.resources.bike_delete_kept_lead
import io.github.nanunic9379.rideplan.resources.bike_official_checks
import io.github.nanunic9379.rideplan.resources.bike_delete_goes_lead
import io.github.nanunic9379.rideplan.resources.bike_jobs
import io.github.nanunic9379.rideplan.resources.bike_no_jobs
import io.github.nanunic9379.rideplan.resources.bike_select_hint
import io.github.nanunic9379.rideplan.resources.bike_select_row
import io.github.nanunic9379.rideplan.resources.bikes_delete_title
import io.github.nanunic9379.rideplan.resources.bikes_selected
import io.github.nanunic9379.rideplan.resources.garage_select_tip
import io.github.nanunic9379.rideplan.resources.rides_select_exit
import io.github.nanunic9379.rideplan.resources.bike_electric_range
import io.github.nanunic9379.rideplan.resources.bike_engine
import io.github.nanunic9379.rideplan.resources.bike_moped
import io.github.nanunic9379.rideplan.resources.bike_moped_sub
import io.github.nanunic9379.rideplan.resources.bike_inline_short
import io.github.nanunic9379.rideplan.resources.bike_layout
import io.github.nanunic9379.rideplan.resources.bike_layout_boxer
import io.github.nanunic9379.rideplan.resources.bike_layout_inline
import io.github.nanunic9379.rideplan.resources.bike_layout_v
import io.github.nanunic9379.rideplan.resources.bike_naked
import io.github.nanunic9379.rideplan.resources.bike_name
import io.github.nanunic9379.rideplan.resources.bike_no_limits
import io.github.nanunic9379.rideplan.resources.bike_no_motorways
import io.github.nanunic9379.rideplan.resources.bike_range
import io.github.nanunic9379.rideplan.resources.bike_range_short
import io.github.nanunic9379.rideplan.resources.bike_range_text
import io.github.nanunic9379.rideplan.resources.bike_scooter
import io.github.nanunic9379.rideplan.resources.bike_small_rule
import io.github.nanunic9379.rideplan.resources.bike_sport
import io.github.nanunic9379.rideplan.resources.bike_tyres
import io.github.nanunic9379.rideplan.resources.bh_title
import io.github.nanunic9379.rideplan.resources.bh_bike_group
import io.github.nanunic9379.rideplan.resources.bh_bike_plate
import io.github.nanunic9379.rideplan.resources.bh_bike_plate_text
import io.github.nanunic9379.rideplan.resources.bh_bike_vin
import io.github.nanunic9379.rideplan.resources.bh_bike_country
import io.github.nanunic9379.rideplan.resources.bh_bike_country_hint
import io.github.nanunic9379.rideplan.resources.bh_bike_country_text
import io.github.nanunic9379.rideplan.resources.bike_tyres_fitted
import io.github.nanunic9379.rideplan.resources.bike_tyres_fitted_km
import io.github.nanunic9379.rideplan.resources.bike_tyres_hint
import io.github.nanunic9379.rideplan.resources.bike_tyres_source
import io.github.nanunic9379.rideplan.resources.bike_tank
import io.github.nanunic9379.rideplan.resources.bike_touring
import io.github.nanunic9379.rideplan.resources.bike_type
import io.github.nanunic9379.rideplan.resources.bike_unknown
import io.github.nanunic9379.rideplan.resources.bike_use
import io.github.nanunic9379.rideplan.resources.bike_v_short
import io.github.nanunic9379.rideplan.resources.engine_big
import io.github.nanunic9379.rideplan.resources.engine_electric
import io.github.nanunic9379.rideplan.resources.engine_small
import io.github.nanunic9379.rideplan.resources.garage_add
import io.github.nanunic9379.rideplan.resources.garage_empty
import io.github.nanunic9379.rideplan.resources.garage_empty_title
import io.github.nanunic9379.rideplan.resources.garage_note
import io.github.nanunic9379.rideplan.resources.garage_title
import io.github.nanunic9379.rideplan.resources.log_empty
import io.github.nanunic9379.rideplan.resources.log_empty_title
import io.github.nanunic9379.rideplan.resources.log_recorded
import io.github.nanunic9379.rideplan.resources.log_title
import io.github.nanunic9379.rideplan.resources.log_total
import io.github.nanunic9379.rideplan.resources.maintenance_air
import io.github.nanunic9379.rideplan.resources.maintenance_belt
import io.github.nanunic9379.rideplan.resources.maintenance_belt_check
import io.github.nanunic9379.rideplan.resources.maintenance_brake_fluid
import io.github.nanunic9379.rideplan.resources.maintenance_brake_pads
import io.github.nanunic9379.rideplan.resources.maintenance_chain
import io.github.nanunic9379.rideplan.resources.maintenance_chain_lube
import io.github.nanunic9379.rideplan.resources.maintenance_chain_tension
import io.github.nanunic9379.rideplan.resources.maintenance_coolant
import io.github.nanunic9379.rideplan.resources.maintenance_cooling
import io.github.nanunic9379.rideplan.resources.snack_undo
import io.github.nanunic9379.rideplan.resources.maintenance_drive
import io.github.nanunic9379.rideplan.resources.maintenance_engine_oil
import io.github.nanunic9379.rideplan.resources.maintenance_general
import io.github.nanunic9379.rideplan.resources.maintenance_spark_plugs
import io.github.nanunic9379.rideplan.resources.maintenance_air_filter
import io.github.nanunic9379.rideplan.resources.maintenance_valves
import io.github.nanunic9379.rideplan.resources.maintenance_fork_oil
import io.github.nanunic9379.rideplan.resources.maintenance_battery
import io.github.nanunic9379.rideplan.resources.maintenance_inspection
import io.github.nanunic9379.rideplan.resources.maintenance_insurance
import io.github.nanunic9379.rideplan.resources.maintenance_road_tax
import io.github.nanunic9379.rideplan.resources.maintenance_hint
import io.github.nanunic9379.rideplan.resources.maintenance_last
import io.github.nanunic9379.rideplan.resources.maintenance_liquid
import io.github.nanunic9379.rideplan.resources.maintenance_log
import io.github.nanunic9379.rideplan.resources.maintenance_odometer
import io.github.nanunic9379.rideplan.resources.maintenance_shaft
import io.github.nanunic9379.rideplan.resources.maintenance_shaft_oil
import io.github.nanunic9379.rideplan.resources.maintenance_tires
import io.github.nanunic9379.rideplan.resources.maintenance_title
import io.github.nanunic9379.rideplan.resources.mnt_garage_due
import io.github.nanunic9379.rideplan.resources.mnt_next_services
import io.github.nanunic9379.rideplan.resources.mnt_open
import io.github.nanunic9379.rideplan.resources.bike_fuel_left
import io.github.nanunic9379.rideplan.resources.bike_fuel_estimate
import io.github.nanunic9379.rideplan.resources.bike_fuel_estimate_text
import io.github.nanunic9379.rideplan.resources.bike_fuel_left_text
import io.github.nanunic9379.rideplan.resources.bike_fuel_needs_odometer
import io.github.nanunic9379.rideplan.resources.bike_fuel_needs_tank
import io.github.nanunic9379.rideplan.resources.bike_fuel_unknown
import io.github.nanunic9379.rideplan.resources.bike_fuel_filled
import io.github.nanunic9379.rideplan.resources.bike_fuel_undo
import io.github.nanunic9379.rideplan.resources.bike_fuel_added
import io.github.nanunic9379.rideplan.resources.bike_fuel_add
import io.github.nanunic9379.rideplan.resources.bike_fuel_set
import io.github.nanunic9379.rideplan.resources.bike_fuel_set_button
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve_text
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve_widget
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve_widget_text
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve_notice
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve_notice_text
import io.github.nanunic9379.rideplan.resources.bike_count_rides
import io.github.nanunic9379.rideplan.resources.bike_count_rides_text
import io.github.nanunic9379.rideplan.resources.mnt_garage_soon
import io.github.nanunic9379.rideplan.resources.mnt_title
import io.github.nanunic9379.rideplan.resources.maintenance_unknown
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.setting_details
import io.github.nanunic9379.rideplan.resources.save
import io.github.nanunic9379.rideplan.resources.zones_delete
import io.github.nanunic9379.rideplan.resources.zones_title
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.scaledByText
import io.github.nanunic9379.rideplan.ui.ChoiceBar
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The ride log (#21): every "I rode it", newest first, grouped by month. */
@Composable
fun LogPage(store: ProfileStore, rides: RideScreenState) {
    val groups = remember(store.data) { RideStats.log(store.data) }
    val all = remember(store.data) { RideStats.outings(store.data) }
    SubPage(stringResource(Res.string.log_title), onBack = { rides.back() }) {
        if (all.isEmpty()) {
            EmptyState(stringResource(Res.string.log_empty_title), stringResource(Res.string.log_empty))
            return@SubPage
        }
        Text(
            pluralStringResource(Res.plurals.log_total, all.size, all.size, distanceText(all.sumOf { it.km })),
            style = MaterialTheme.typography.titleMedium,
        )
        groups.forEach { (key, outings) ->
            SectionLabel("${monthLong(key % 100).replaceFirstChar { it.uppercase() }} ${key / 100}")
            RowGroup {
                outings.forEachIndexed { i, o ->
                    if (i > 0) GroupDivider()
                    val (d, m, _) = localDate(o.day)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable { rides.open(Dest.Outing(o.ride.id, o.day)) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(Modifier.width(40.dp.scaledByText()), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$d", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                            Text(monthShort(m), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(title(o.ride), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(distanceText(o.km), o.bike, o.note).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (o.track != null) {
                            Icon(
                                if (o.track.lean?.status == io.github.nanunic9379.rideplan.log.LeanStatus.OK) AppIcons.Chart else AppIcons.Route,
                                contentDescription = stringResource(Res.string.log_recorded),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Saved places (#170) on a page of their own; "My position" needs the phone's navigation. */
@Composable
fun PlacesPage(store: ProfileStore, rides: RideScreenState, navigation: io.github.nanunic9379.rideplan.nav.NavigationPlatform?,
    searchPlaces: (suspend (String) -> List<io.github.nanunic9379.rideplan.ride.PlaceResult>)? = null,
    searchOffline: (suspend (String) -> io.github.nanunic9379.rideplan.route.OfflinePlaces)? = null,
    shortcuts: PlaceShortcutActions? = null,
) {
    SubPage(stringResource(Res.string.places_title), onBack = { rides.back() }) {
        SavedPlacesSection(store, locate = navigation?.let { nav -> { nav.currentPosition() } }, searchPlaces = searchPlaces, searchOffline = searchOffline, shortcuts = shortcuts)
    }
}

/** Private zones (#6) on a page of their own. */
@Composable
fun ZonesPage(store: ProfileStore, rides: RideScreenState, navigation: io.github.nanunic9379.rideplan.nav.NavigationPlatform?,
    searchPlaces: (suspend (String) -> List<io.github.nanunic9379.rideplan.ride.PlaceResult>)? = null,
    searchOffline: (suspend (String) -> io.github.nanunic9379.rideplan.route.OfflinePlaces)? = null,
) {
    SubPage(stringResource(Res.string.zones_title), onBack = { rides.back() }) {
        PrivateZonesSection(store, locate = navigation?.let { nav -> { nav.currentPosition() } }, searchPlaces = searchPlaces, searchOffline = searchOffline)
    }
}

@Composable
internal fun bikeTypeText(t: BikeType): String = stringResource(
    when (t) {
        BikeType.NAKED -> Res.string.bike_naked
        BikeType.TOURING -> Res.string.bike_touring
        BikeType.ADVENTURE -> Res.string.bike_adventure
        BikeType.SPORT -> Res.string.bike_sport
        BikeType.CUSTOM -> Res.string.bike_custom
        BikeType.SCOOTER -> Res.string.bike_scooter
    },
)

@Composable
internal fun engineText(e: Engine): String = stringResource(
    when (e) {
        Engine.UP_TO_150 -> Res.string.engine_small
        Engine.OVER_150 -> Res.string.engine_big
        Engine.ELECTRIC -> Res.string.engine_electric
    },
)

@Composable
internal fun engineLayoutText(l: EngineLayout): String = stringResource(
    when (l) {
        EngineLayout.INLINE -> Res.string.bike_layout_inline
        EngineLayout.V -> Res.string.bike_layout_v
        EngineLayout.BOXER -> Res.string.bike_layout_boxer
        EngineLayout.UNKNOWN -> Res.string.bike_unknown
    },
)

/** "V2", "Boxer 2", "4 in line", "1 cyl": short, for the garage line; null when not known. */
@Composable
internal fun cylindersText(bike: Bike): String? {
    val n = bike.cylinders?.takeIf { it > 0 && bike.engine != Engine.ELECTRIC } ?: return null
    return stringResource(
        when (bike.layout.takeIf { n >= 2 } ?: EngineLayout.UNKNOWN) {
            EngineLayout.INLINE -> Res.string.bike_inline_short
            EngineLayout.V -> Res.string.bike_v_short
            EngineLayout.BOXER -> Res.string.bike_boxer_short
            EngineLayout.UNKNOWN -> Res.string.bike_cylinders_short
        },
        n,
    )
}

/** The garage (#21): one card per bike, with its type and what is due. A long press picks bikes to delete together (#614 style selection). */
@Composable
fun GaragePage(store: ProfileStore, rides: RideScreenState) {
    val data = store.data
    val selection = rides.bikeSelection
    // A bike that went away meanwhile (a restore, a wipe) cannot stay picked.
    LaunchedEffect(data.bikes.map { it.id }) { rides.bikeSelection = rides.bikeSelection.keepOnly(data.bikes.mapTo(HashSet()) { it.id }) }
    DisposableEffect(Unit) { onDispose { rides.bikeSelection = RideSelection() } }
    val picking = selection.active
    // Picking can end without the dialog (a widget tap, a bike that goes): the question goes with it.
    var confirmDelete by remember(picking) { mutableStateOf(false) }
    val pick: (String) -> Unit = { rides.bikeSelection = rides.bikeSelection.toggle(it) }
    SubPage(
        if (picking) pluralStringResource(Res.plurals.bikes_selected, selection.count, selection.count) else stringResource(Res.string.garage_title),
        onBack = { if (picking) rides.bikeSelection = RideSelection() else rides.back() },
        backIcon = if (picking) AppIcons.Close else AppIcons.Back,
        backLabel = if (picking) stringResource(Res.string.rides_select_exit) else null,
        actions = { if (picking) DeleteBikesAction(onClick = { confirmDelete = true }) },
    ) {
        if (picking) {
            BikePickList(data.bikes, data.defaultBike?.id, selection, onSelect = pick)
            return@SubPage
        }
        if (data.bikes.isEmpty()) EmptyState(stringResource(Res.string.garage_empty_title), stringResource(Res.string.garage_empty))
        else data.bikes.forEach { b ->
            BikeCard(
                b,
                isDefault = b.id == data.defaultBike?.id,
                now = store.time(),
                onOpenBike = { rides.open(Dest.BikePage(b.id)) },
                onOpenMaintenance = { rides.open(Dest.MaintenanceList(b.id)) },
                onSelect = { pick(b.id) },
            )
        }
        RowGroup {
            SettingRow(stringResource(Res.string.garage_add), icon = AppIcons.Add, onClick = { rides.newBike = NewBike(); rides.open(Dest.AddBike()) })
        }
        Text(
            if (data.bikes.isEmpty()) stringResource(Res.string.garage_note)
            else stringResource(Res.string.garage_note) + " " + stringResource(Res.string.garage_select_tip),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (confirmDelete && picking) DeleteBikesDialog(
        data,
        selection.ids,
        onConfirm = {
            confirmDelete = false
            rides.bikeSelection = RideSelection()
            store.update { it.deleteBikes(selection.ids) }
        },
        onDismiss = { confirmDelete = false },
    )
}

/** The bikes while some are picked: one short row each, with what would go with it. */
@Composable
private fun BikePickList(bikes: List<Bike>, defaultId: String?, selection: RideSelection, onSelect: (String) -> Unit) {
    val pickLabel = stringResource(Res.string.bike_select_row)
    RowGroup {
        bikes.forEachIndexed { i, b ->
            if (i > 0) GroupDivider()
            val kind = if (b.id == defaultId) stringResource(Res.string.bike_default_tag) else bikeTypeText(b.type)
            val record = when (b.pickRecord) {
                PickRecord.JOBS -> pluralStringResource(Res.plurals.bike_jobs, b.maintenanceLog.size, b.maintenanceLog.size)
                PickRecord.CHECKS -> pluralStringResource(Res.plurals.bike_official_checks, b.officialChecks.size, b.officialChecks.size)
                PickRecord.NONE -> stringResource(Res.string.bike_no_jobs)
            }
            NavRow(
                null, b.name,
                "$kind · $record",
                onClick = { onSelect(b.id) },
                onLongClick = { onSelect(b.id) },
                onLongClickLabel = pickLabel,
                selected = b.id in selection,
                end = {},
                start = {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Checkbox(checked = b.id in selection, onCheckedChange = null) }
                },
            )
        }
    }
    Text(stringResource(Res.string.bike_select_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Delete, in the top bar while bikes are picked; only the icon at large font, so the title is not cut. */
@Composable
private fun DeleteBikesAction(onClick: () -> Unit) {
    val label = stringResource(Res.string.zones_delete)
    if (LocalDensity.current.fontScale > 1.3f) {
        IconButton(onClick = onClick, modifier = Modifier.size(Touch.Glove)) {
            Icon(AppIcons.Delete, contentDescription = label, tint = MaterialTheme.colorScheme.error)
        }
    } else {
        TextButton(
            onClick = onClick,
            modifier = Modifier.heightIn(min = Touch.Min),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Icon(AppIcons.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(label, Modifier.padding(start = 8.dp))
        }
    }
}

/** The question before deleting the bikes [ids]: what goes with them, what stays, and which bike becomes the default one. */
@Composable
internal fun DeleteBikesDialog(data: ProfileData, ids: Set<String>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val gone = data.bikes.filter { it.id in ids }
    val jobs = gone.sumOf { it.maintenanceLog.size }
    val next = data.deleteBikes(ids).defaultBike?.takeIf { it.id != data.defaultBike?.id }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                gone.singleOrNull()?.let { stringResource(Res.string.bike_delete_title, it.name) }
                    ?: pluralStringResource(Res.plurals.bikes_delete_title, gone.size, gone.size),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (gone.size > 1) Text(stringResource(Res.string.bike_names_and, gone.dropLast(1).joinToString(", ") { it.name }, gone.last().name))
                LeadText(
                    stringResource(Res.string.bike_delete_goes_lead),
                    if (jobs == 0) stringResource(Res.string.bike_delete_goes_empty)
                    else pluralStringResource(Res.plurals.bike_delete_goes, jobs, jobs),
                )
                LeadText(stringResource(Res.string.bike_delete_kept_lead), stringResource(Res.string.bike_delete_text))
                next?.let { Text(stringResource(Res.string.bike_delete_default, it.name)) }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                modifier = Modifier.heightIn(min = Touch.Min),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.zones_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
        },
    )
}

/** A sentence whose first words stand out: what goes, what stays. */
@Composable
private fun LeadText(lead: String, rest: String) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) { append(lead) }
            append(" ")
            append(rest)
        },
    )
}

/**
 * One bike of the garage (#499, #611): its name, at the end "Default" or its type, then what is
 * overdue or coming up in words, and the next services with how far each one is. Reminders off,
 * or nothing to follow: only the header. The header opens the bike, the button its maintenance; a long
 * press anywhere on the card picks it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BikeCard(bike: Bike, isDefault: Boolean, now: Long, onOpenBike: () -> Unit, onOpenMaintenance: () -> Unit, onSelect: () -> Unit) {
    val counts = bike.reminderCounts(now)
    val next = bike.nextServices(now)
    val units = LocalUnits.current
    val colors = MaterialTheme.colorScheme
    val pickLabel = stringResource(Res.string.bike_select_row)
    val latestSelect by rememberUpdatedState(onSelect)
    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
                .combinedClickable(role = Role.Button, onLongClickLabel = pickLabel, onLongClick = onSelect, onClick = onOpenBike).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RowIcon(AppIcons.Moto)
            Text(bike.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (isDefault) Text(stringResource(Res.string.bike_default_tag), style = MaterialTheme.typography.labelLarge, color = colors.primary)
            else Text(bikeTypeText(bike.type), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
            Icon(AppIcons.Chevron, contentDescription = null, tint = colors.onSurfaceVariant)
        }
        if (next.isNotEmpty()) {
            Column(
                Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { latestSelect() }) }.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Words, not only colour: what is overdue and what is coming up.
                reminderCountsText(counts)?.let {
                    Text(it, style = MaterialTheme.typography.labelLarge, color = if (counts.due > 0) colors.error else colors.onSurfaceVariant)
                }
                Text(stringResource(Res.string.mnt_next_services), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                NextServiceBars(next, units)
                FilledTonalButton(onClick = onOpenMaintenance, shape = Radius.Control, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = Touch.Glove)) {
                    Text(stringResource(Res.string.mnt_open))
                }
            }
        }
    }
}

/** The bar of how much of an interval is used. */
@Composable
internal fun ServiceBar(progress: Float, tone: Color, height: Dp) {
    val shape = RoundedCornerShape(height / 2)
    Box(Modifier.fillMaxWidth().height(height).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).height(height).clip(shape).background(tone))
    }
}

/** The closest services of a bike, each with how far it is and a bar: on its Garage card and on its page. */
@Composable
private fun NextServiceBars(next: List<ReminderStatus>, units: Units) {
    val colors = MaterialTheme.colorScheme
    next.forEach { s ->
        val tone = when (s.level) {
            ReminderLevel.DUE -> colors.error
            ReminderLevel.SOON -> colors.tertiary
            ReminderLevel.OK -> colors.primary
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val name = maintenanceTaskName(s.rule.task)
            val left = reminderLeftText(s, units)
            if (largeText()) {
                Text(name, style = MaterialTheme.typography.bodyLarge)
                Text(left, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tone)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(left, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tone)
                }
            }
            ServiceBar(s.progress, tone, 4.dp)
        }
    }
}

/** How many services the page of a bike shows. */
private const val BIKE_PAGE_SERVICES = 2

/**
 * The page of a saved bike (#1043): the odometer, what is next, and one row for each part of it. Nothing is typed
 * here: each part has its own page, so nothing is lost by moving around.
 */
@Composable
private fun BikeHub(store: ProfileStore, rides: RideScreenState, bike: Bike) {
    val units = LocalUnits.current
    val colors = MaterialTheme.colorScheme
    var askKm by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    SubPage(bike.name, onBack = { rides.back() }) {
        RowGroup {
            val reading: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier) {
                    Text(stringResource(Res.string.maintenance_odometer), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Text(if (bike.odometerKm > 0) kmText(bike.odometerKm, units) else "–", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
            val update: @Composable () -> Unit = {
                OutlinedButton(onClick = { askKm = true }, shape = Radius.Control, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(stringResource(Res.string.bike_odometer_update))
                }
            }
            if (largeText()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    reading(Modifier)
                    update()
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    reading(Modifier.weight(1f))
                    update()
                }
            }
        }
        RowGroup {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                NextServiceBars(bike.nextServices(store.time(), BIKE_PAGE_SERVICES), units)
                Button(onClick = { rides.open(Dest.MaintenanceList(bike.id)) }, shape = Radius.Control, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = Touch.Glove)) {
                    Text(stringResource(Res.string.mnt_open))
                }
            }
        }
        RowGroup {
            SettingRow(
                stringResource(Res.string.bike_topic_fuel),
                value = bike.rangeKm?.let { distanceText(it.toDouble()) } ?: "–",
                onClick = { rides.open(Dest.BikePage(bike.id, BikeTopic.FUEL)) },
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.bike_tyres),
                value = bike.tyres.ifBlank { "–" },
                onClick = { rides.open(Dest.BikePage(bike.id, BikeTopic.TYRES)) },
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.bike_topic_data),
                summary = stringResource(Res.string.bike_topic_data_sub),
                onClick = { rides.open(Dest.BikePage(bike.id, BikeTopic.DATA)) },
            )
            SettingDivider()
            SettingRow(stringResource(Res.string.bh_bike_group), onClick = { rides.open(Dest.BikePage(bike.id, BikeTopic.PAPERS)) })
            SettingDivider()
            SettingRow(stringResource(Res.string.maintenance_log), value = bike.maintenanceLog.size.toString(), onClick = { rides.open(Dest.Logbook(bike.id)) })
            // The bike history (switch in Settings): offered once there is something to tell.
            if (store.data.settings.bikeHistory && bike.hasHistory) {
                SettingDivider()
                SettingRow(stringResource(Res.string.bh_title), onClick = { rides.open(Dest.BikeHistory(bike.id)) })
            }
        }
        OutlinedButton(
            onClick = { confirmDelete = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
            border = BorderStroke(1.dp, colors.error),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) {
            Icon(AppIcons.Delete, contentDescription = null)
            Text(stringResource(Res.string.bike_delete), Modifier.padding(start = 8.dp))
        }
    }
    if (confirmDelete) DeleteBikesDialog(
        store.data,
        setOf(bike.id),
        onConfirm = {
            confirmDelete = false
            // Its own pages go with it: the rider lands where they came from.
            rides.stack = rides.stack.filterNot { it is Dest.BikePage && it.id == bike.id }
            store.update { it.deleteBikes(setOf(bike.id)) }
        },
        onDismiss = { confirmDelete = false },
    )
    if (askKm) OdometerDialog(bike, units, onDismiss = { askKm = false }) { km ->
        askKm = false
        store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bike.id) it.copy(odometerKm = km) else it }) }
    }
}

/** A setting that is typed: the row shows the value, the sheet has the field. */
@Composable
private fun FieldSettingRow(
    title: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardType,
    suffix: String? = null,
    hint: String? = null,
    explanation: String? = null,
) {
    SettingRow(
        title,
        value = value.takeIf { it.isNotBlank() }?.let { if (suffix.isNullOrBlank()) it else "$it $suffix" } ?: "–",
        explanation = explanation,
        options = {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                label = if (hint != null) ({ Text(hint) }) else null,
                suffix = if (suffix != null) ({ Text(suffix) }) else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
        },
    )
}

/**
 * One bike of the garage (#21): a page of parts (#1043), and [topic] opens the form of one of them. A new bike is
 * added step by step, see [AddBikePage]. The form is in the look of the settings (#499, #497): grouped one-line rows showing the current value,
 * each choice or number in the sheet it opens. The 150 cc rule is said clearly, the range follows from tank × use.
 */
@Composable
fun BikePage(store: ProfileStore, rides: RideScreenState, id: String, detection: RideDetectionActions? = null, topic: BikeTopic? = null) {
    val data = store.data
    val old = data.bikes.firstOrNull { it.id == id }
    if (old == null) {
        // Gone, with a restore for one: leave, but only when this page is the one on top. A page on its way out after
        // the delete must not close the one below it.
        LaunchedEffect(Unit) { if ((rides.stack.lastOrNull() as? Dest.BikePage)?.id == id) rides.back() }
        return
    }
    if (topic == null) {
        BikeHub(store, rides, old)
        return
    }
    var name by remember(id) { mutableStateOf(old.name) }
    var type by remember(id) { mutableStateOf(old.type) }
    var engine by remember(id) { mutableStateOf(old.engine) }
    // A 50 cc moped reads the moped rules of restricted zones (#287); only a bike up to 150 cc can be one.
    var moped by remember(id) { mutableStateOf(old.moped) }
    val fuel = LocalFuelUnits.current
    val units = LocalUnits.current
    var finalDrive by remember(id) { mutableStateOf(old.finalDrive) }
    var cooling by remember(id) { mutableStateOf(old.cooling) }
    var cylinders by remember(id) { mutableStateOf(old.cylinders) }
    var layout by remember(id) { mutableStateOf(old.layout) }
    var tyres by remember(id) { mutableStateOf(old.tyres) }
    var plate by remember(id) { mutableStateOf(old.plate) }
    var vin by remember(id) { mutableStateOf(old.vin) }
    var registeredIn by remember(id) { mutableStateOf(old.registeredIn.orEmpty()) }
    // Turning it on asks for the consent.
    var countRides by remember(id) { mutableStateOf(old.odometerFromRides) }
    var askConsent by remember { mutableStateOf(false) }
    // Shown and typed in the units of the settings (#15), stored in litres and km. An unchanged
    // field keeps the stored value, so opening and saving never drifts through the conversion.
    val tank0 = remember(id) { old.tankLitres?.let { decimalText(fuel.tankFromLitres(it)) }.orEmpty() }
    val use0 = remember(id) { old.kmPerLitre?.let { decimalText(fuel.economyFromKmPerLitre(it)) }.orEmpty() }
    val electric0 = remember(id) { old.electricRangeKm?.let { decimalText(units.of(it)) }.orEmpty() }
    var tank by remember(id) { mutableStateOf(tank0) }
    var use by remember(id) { mutableStateOf(use0) }
    var electric by remember(id) { mutableStateOf(electric0) }
    // The fuel left (#878): the switches and the reserve level are saved with the bike; a fill-up is saved at once.
    var fuelEstimate by remember(id) { mutableStateOf(old.fuelEstimate) }
    var reserveOnWidget by remember(id) { mutableStateOf(old.reserveOnWidget) }
    var reserveNotification by remember(id) { mutableStateOf(old.reserveNotification) }
    val reserve0 = remember(id) { old.reserveLitres?.let { decimalText(fuel.tankFromLitres(it)) }.orEmpty() }
    var reserveText by remember(id) { mutableStateOf(reserve0) }
    var isDefault by remember(id) { mutableStateOf(data.defaultBike?.id == old.id) }
    val draft = BikeForm(
        name = name,
        type = type,
        engine = engine,
        moped = moped,
        finalDrive = finalDrive,
        cooling = cooling,
        cylinders = cylinders,
        layout = layout,
        // It has its own "Update" on the page of the bike.
        odometerKm = null,
        tyres = tyres,
        plate = plate,
        vin = vin,
        registeredIn = registeredIn,
        odometerFromRides = countRides,
        tankLitres = if (tank == tank0) old.tankLitres else parseDecimal(tank)?.let(fuel::tankToLitres),
        kmPerLitre = if (use == use0) old.kmPerLitre else parseDecimal(use)?.let(fuel::economyToKmPerLitre),
        electricRangeKm = if (electric == electric0) old.electricRangeKm else parseDecimal(electric)?.let(units::toKm),
        fuelEstimate = fuelEstimate,
        reserveOnWidget = reserveOnWidget,
        reserveNotification = reserveNotification,
        reserveLitres = if (reserveText == reserve0) old.reserveLitres else parseDecimal(reserveText)?.let(fuel::tankToLitres)?.takeIf { it > 0 },
    ).applyTo(old)
    fun shows(part: BikeTopic) = topic == part
    val title = when (topic) {
        BikeTopic.FUEL -> stringResource(Res.string.bike_topic_fuel)
        BikeTopic.TYRES -> stringResource(Res.string.bike_tyres)
        BikeTopic.DATA -> stringResource(Res.string.bike_topic_data)
        BikeTopic.PAPERS -> stringResource(Res.string.bh_bike_group)
    }
    SubPage(title, onBack = { rides.back() }) {
        if (shows(BikeTopic.DATA)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text(stringResource(Res.string.bike_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val smallRule = stringResource(Res.string.bike_small_rule)
            SettingGroup(stringResource(Res.string.setting_details)) {
                ChoiceSettingRow(
                    stringResource(Res.string.bike_type),
                    BikeType.entries.map { bikeTypeText(it) },
                    BikeType.entries.indexOf(type),
                ) { type = BikeType.entries[it] }
                SettingDivider()
                ChoiceSettingRow(
                    stringResource(Res.string.bike_engine),
                    Engine.entries.map { engineText(it) },
                    Engine.entries.indexOf(engine),
                    note = if (engine == Engine.UP_TO_150) smallRule else null,
                ) { index ->
                    engine = Engine.entries[index]
                    if (engine == Engine.ELECTRIC) {
                        finalDrive = FinalDrive.ELECTRIC
                        cooling = Cooling.ELECTRIC
                    } else {
                        if (finalDrive == FinalDrive.ELECTRIC) finalDrive = FinalDrive.UNKNOWN
                        if (cooling == Cooling.ELECTRIC) cooling = Cooling.UNKNOWN
                    }
                }
                if (engine == Engine.UP_TO_150) {
                    SettingDivider()
                    SettingRow(
                        stringResource(Res.string.bike_moped),
                        checked = moped,
                        onChecked = { moped = it },
                        explanation = stringResource(Res.string.bike_moped_sub),
                    )
                }
                if (engine != Engine.ELECTRIC) {
                    SettingDivider()
                    val unknown = stringResource(Res.string.bike_unknown)
                    ChoiceSettingRow(
                        stringResource(Res.string.bike_cylinders),
                        CylinderChoices.map { it?.toString() ?: unknown },
                        CylinderChoices.indexOf(cylinders),
                    ) { i ->
                        cylinders = CylinderChoices[i]
                        if ((cylinders ?: 0) < 2) layout = EngineLayout.UNKNOWN
                    }
                    if ((cylinders ?: 0) >= 2) {
                        SettingDivider()
                        ChoiceSettingRow(
                            stringResource(Res.string.bike_layout),
                            EngineLayout.entries.map { engineLayoutText(it) },
                            EngineLayout.entries.indexOf(layout),
                        ) { layout = EngineLayout.entries[it] }
                    }
                }
            }
            if (engine == Engine.UP_TO_150) {
                NoteCard(
                    AppIcons.Block,
                    smallRule,
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                    title = stringResource(Res.string.bike_no_motorways),
                )
            }
        }
        if (shows(BikeTopic.FUEL)) {
            SettingGroup(stringResource(Res.string.bike_range)) {
                if (engine == Engine.ELECTRIC) {
                    FieldSettingRow(
                        stringResource(Res.string.bike_electric_range),
                        electric,
                        onChange = { electric = it.take(8) },
                        keyboard = KeyboardType.Decimal,
                        suffix = units.symbol,
                    )
                } else {
                    FieldSettingRow(
                        stringResource(Res.string.bike_tank),
                        tank,
                        onChange = { tank = it.take(6) },
                        keyboard = KeyboardType.Decimal,
                        suffix = fuel.tankSymbol,
                    )
                    SettingDivider()
                    FieldSettingRow(
                        stringResource(Res.string.bike_use),
                        use,
                        onChange = { use = it.take(6) },
                        keyboard = KeyboardType.Decimal,
                        suffix = fuel.economySymbol,
                    )
                }
            }
            draft.rangeKm?.let { r ->
                NoteCard(
                    AppIcons.Fuel,
                    stringResource(Res.string.bike_range_text, distanceText(r.toDouble())),
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            if (engine != Engine.ELECTRIC) {
                FuelLeftGroup(
                    store = store,
                    bike = old,
                    draft = draft,
                    fuelEstimate = fuelEstimate,
                    onFuelEstimate = { fuelEstimate = it },
                    reserve = reserveText,
                    onReserve = { reserveText = it.take(6) },
                    reserveOnWidget = reserveOnWidget,
                    onReserveOnWidget = { reserveOnWidget = it },
                    reserveNotification = reserveNotification,
                    onReserveNotification = { reserveNotification = it },
                )
            }
        }
        if (shows(BikeTopic.DATA)) {
            SettingGroup {
                SettingRow(
                    stringResource(Res.string.bike_default),
                    checked = isDefault,
                    onChecked = { isDefault = it },
                    explanation = stringResource(Res.string.bike_default_text),
                )
            }

            DriveGroup(
                engine = engine,
                finalDrive = finalDrive,
                cooling = cooling,
                onFinalDrive = { finalDrive = it },
                onCooling = { cooling = it },
                countRides = countRides,
                onCountRides = { on ->
                    if (on && detection != null && OdometerConsent.needsAsking(turningOn = true, consented = detection.consented)) askConsent = true
                    else countRides = on
                },
            )
        }
        if (shows(BikeTopic.TYRES)) {
            // Tyres (#296): what the rider writes, and when they went on from the maintenance log.
            SettingGroup(stringResource(Res.string.bike_tyres)) {
                val fitting = draft.tyreFitting()
                FieldSettingRow(
                    stringResource(Res.string.bike_tyres),
                    tyres,
                    onChange = { tyres = it.take(TYRES_MAX_LENGTH) },
                    keyboard = KeyboardType.Text,
                    hint = stringResource(Res.string.bike_tyres_hint),
                    explanation = if (fitting != null) tyreFittingText(fitting, withKm = true) else stringResource(Res.string.bike_tyres_source),
                )
            }
        }
        if (shows(BikeTopic.PAPERS)) {
            // Plate, frame number and country of registration (bike history): phone and backup only.
            SettingGroup(stringResource(Res.string.bh_bike_group)) {
                FieldSettingRow(
                    stringResource(Res.string.bh_bike_plate),
                    plate,
                    onChange = { plate = it.take(PLATE_MAX_LENGTH).uppercase() },
                    keyboard = KeyboardType.Text,
                    explanation = stringResource(Res.string.bh_bike_plate_text),
                )
                SettingDivider()
                FieldSettingRow(
                    stringResource(Res.string.bh_bike_vin),
                    vin,
                    onChange = { vin = it.take(VIN_MAX_LENGTH).uppercase() },
                    keyboard = KeyboardType.Text,
                )
                SettingDivider()
                FieldSettingRow(
                    stringResource(Res.string.bh_bike_country),
                    registeredIn,
                    onChange = { registeredIn = it.filter(Char::isLetter).take(2).uppercase() },
                    keyboard = KeyboardType.Text,
                    hint = stringResource(Res.string.bh_bike_country_hint),
                    explanation = stringResource(Res.string.bh_bike_country_text),
                )
            }
        }
        Button(
            onClick = {
                store.update { it.saveBike(draft, isDefault) }
                rides.back()
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) { Text(stringResource(Res.string.save)) }
    }
    if (askConsent) {
        OdometerConsentDialog(
            onConfirm = {
                askConsent = false
                detection?.odometerChanged(true)
                countRides = true
            },
            onDismiss = { askConsent = false },
        )
    }
}

/**
 * The fuel left of a bike (#878): the estimate and what it is counted from, the fill-up buttons (a full tank, litres
 * added, litres in the tank now, undo for 2 minutes), the reserve level and the three switches: the estimate, the
 * reserve on the widget, and the notice. Partial fills and fixing the estimate are done here only, never on the widget.
 */
@Composable
private fun FuelLeftGroup(
    store: ProfileStore,
    bike: Bike,
    draft: Bike,
    fuelEstimate: Boolean,
    onFuelEstimate: (Boolean) -> Unit,
    reserve: String,
    onReserve: (String) -> Unit,
    reserveOnWidget: Boolean,
    onReserveOnWidget: (Boolean) -> Unit,
    reserveNotification: Boolean,
    onReserveNotification: (Boolean) -> Unit,
) {
    val fuel = LocalFuelUnits.current
    val comma = decimalComma()
    fun litresText(litres: Double) = "${Measures.number(fuel.tankFromLitres(litres), 1, comma)}$NBSP${fuel.tankSymbol}"
    var added by remember(bike.id) { mutableStateOf("") }
    var now by remember(bike.id) { mutableStateOf("") }
    val estimate = bike.tankEstimate
    val canUndo = bike.canUndoRefuel(store.time())
    SettingGroup(stringResource(Res.string.bike_fuel_left)) {
        SettingRow(
            stringResource(Res.string.bike_fuel_estimate),
            checked = fuelEstimate,
            onChecked = onFuelEstimate,
            explanation = stringResource(Res.string.bike_fuel_estimate_text),
        )
        if (fuelEstimate) {
            SettingDivider()
            val status = when {
                estimate != null -> stringResource(Res.string.bike_fuel_left_text, litresText(estimate.litresLeft), distanceText(estimate.kmLeft.toDouble()))
                !bike.odometerFromRides -> stringResource(Res.string.bike_fuel_needs_odometer)
                bike.tankLitres == null || bike.kmPerLitre == null -> stringResource(Res.string.bike_fuel_needs_tank)
                else -> stringResource(Res.string.bike_fuel_unknown)
            }
            Text(status, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { store.update(durable = true) { it.markRefuelled(bike.id, store.time()) } },
                    enabled = bike.tankLitres != null,
                    modifier = Modifier.heightIn(min = Touch.Min),
                ) { Text(stringResource(Res.string.bike_fuel_filled)) }
                if (canUndo) {
                    TextButton(onClick = { store.update(durable = true) { it.undoRefuel(bike.id, store.time()) } }, modifier = Modifier.heightIn(min = Touch.Min)) {
                        Text(stringResource(Res.string.bike_fuel_undo))
                    }
                }
            }
            SettingDivider()
            FieldSettingRow(stringResource(Res.string.bike_fuel_added), added, onChange = { added = it.take(6) }, keyboard = KeyboardType.Decimal, suffix = fuel.tankSymbol)
            val addedLitres = parseDecimal(added)?.let(fuel::tankToLitres)?.takeIf { it > 0 }
            TextButton(
                onClick = { store.update(durable = true) { it.markRefuelled(bike.id, store.time(), addedLitres) }; added = "" },
                enabled = addedLitres != null && estimate != null,
                modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = Touch.Min),
            ) { Text(stringResource(Res.string.bike_fuel_add)) }
            SettingDivider()
            FieldSettingRow(stringResource(Res.string.bike_fuel_set), now, onChange = { now = it.take(6) }, keyboard = KeyboardType.Decimal, suffix = fuel.tankSymbol)
            val nowLitres = parseDecimal(now)?.let(fuel::tankToLitres)
            TextButton(
                onClick = { nowLitres?.let { l -> store.update(durable = true) { it.correctFuel(bike.id, store.time(), l) } }; now = "" },
                enabled = nowLitres != null && bike.tankLitres != null,
                modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = Touch.Min),
            ) { Text(stringResource(Res.string.bike_fuel_set_button)) }
            SettingDivider()
            FieldSettingRow(
                stringResource(Res.string.bike_fuel_reserve),
                reserve,
                onChange = onReserve,
                keyboard = KeyboardType.Decimal,
                suffix = fuel.tankSymbol,
                hint = draft.reserveLevel?.let { litresText(it) },
                explanation = stringResource(Res.string.bike_fuel_reserve_text),
            )
            SettingDivider()
            SettingRow(stringResource(Res.string.bike_fuel_reserve_widget), checked = reserveOnWidget, onChecked = onReserveOnWidget, explanation = stringResource(Res.string.bike_fuel_reserve_widget_text))
            SettingDivider()
            SettingRow(stringResource(Res.string.bike_fuel_reserve_notice), checked = reserveNotification, onChecked = onReserveNotification, explanation = stringResource(Res.string.bike_fuel_reserve_notice_text))
        }
    }
}

/**
 * What decides which reminders a bike has (#522, #611): the final drive and the cooling, and how its km count.
 * [odometer] is typed here for a new bike only (null otherwise).
 */
@Composable
private fun DriveGroup(
    engine: Engine,
    finalDrive: FinalDrive,
    cooling: Cooling,
    onFinalDrive: (FinalDrive) -> Unit,
    onCooling: (Cooling) -> Unit,
    countRides: Boolean,
    onCountRides: (Boolean) -> Unit,
) {
    val units = LocalUnits.current
    SettingGroup(stringResource(Res.string.maintenance_title)) {
        val drives = if (engine == Engine.ELECTRIC) listOf(FinalDrive.BELT, FinalDrive.CHAIN, FinalDrive.ELECTRIC) else listOf(FinalDrive.CHAIN, FinalDrive.SHAFT, FinalDrive.BELT, FinalDrive.UNKNOWN)
        ChoiceSettingRow(
            stringResource(Res.string.maintenance_drive),
            drives.map { stringResource(when (it) { FinalDrive.CHAIN -> Res.string.maintenance_chain; FinalDrive.SHAFT -> Res.string.maintenance_shaft; FinalDrive.BELT -> Res.string.maintenance_belt; else -> Res.string.maintenance_unknown }) },
            drives.indexOf(finalDrive),
            note = stringResource(Res.string.maintenance_hint),
        ) { onFinalDrive(drives[it]) }
        SettingDivider()
        val systems = if (engine == Engine.ELECTRIC) listOf(Cooling.ELECTRIC) else listOf(Cooling.AIR, Cooling.LIQUID, Cooling.UNKNOWN)
        ChoiceSettingRow(
            stringResource(Res.string.maintenance_cooling),
            systems.map { stringResource(when (it) { Cooling.AIR -> Res.string.maintenance_air; Cooling.LIQUID -> Res.string.maintenance_liquid; else -> Res.string.maintenance_unknown }) },
            systems.indexOf(cooling),
            note = stringResource(Res.string.maintenance_hint),
        ) { onCooling(systems[it]) }
        SettingDivider()
        SettingRow(
            stringResource(Res.string.bike_count_rides),
            checked = countRides,
            onChecked = onCountRides,
            explanation = stringResource(Res.string.bike_count_rides_text),
        )
    }
}

/** "1 overdue · 2 coming up", or nothing when there is nothing to say. */
@Composable
internal fun reminderCountsText(counts: ReminderCounts): String? =
    listOfNotNull(
        counts.due.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.mnt_garage_due, it, it) },
        counts.soon.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.mnt_garage_soon, it, it) },
    ).joinToString(" · ").ifEmpty { null }

/** "Fitted on 12 Mar 2026 (1,200 km ago)"; the km only when asked and known. */
@Composable
internal fun tyreFittingText(fitting: TyreFitting, withKm: Boolean): String {
    val km = fitting.kmSince?.takeIf { withKm && it > 0 }
    return if (km != null) stringResource(Res.string.bike_tyres_fitted_km, dateText(fitting.at), distanceText(km.toDouble()))
    else stringResource(Res.string.bike_tyres_fitted, dateText(fitting.at))
}

/**
 * The tyres of the bike ridden on [day] (#296), on the outing page: by name, as outings keep
 * it. Nothing when the bike is gone, has no tyres written, or changed them after that day.
 */
@Composable
internal fun OutingTyres(bikes: List<Bike>, bikeName: String?, day: Long) {
    val name = bikeName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return
    val bike = bikes.firstOrNull { it.name.trim().lowercase() == name }?.takeIf { it.tyresValidOn(day) } ?: return
    // The km since fitting are counted to today's odometer, not to the day of the outing.
    val fitted = bike.tyreFitting(day)?.let { tyreFittingText(it, withKm = false) }
    Text(
        listOfNotNull("${stringResource(Res.string.bike_tyres)}: ${bike.tyres}", fitted).joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 7.5 → "7.5", 35.0 → "35": what was typed, read back. */
internal fun decimalText(v: Double): String = if (v == v.roundToInt().toDouble()) "${v.roundToInt()}" else "${(v * 100).roundToInt() / 100.0}"

@Composable
internal fun maintenanceTaskName(task: MaintenanceTask): String = stringResource(when (task) {
    MaintenanceTask.CHAIN_LUBE -> Res.string.maintenance_chain_lube
    MaintenanceTask.CHAIN_TENSION -> Res.string.maintenance_chain_tension
    MaintenanceTask.SHAFT_OIL -> Res.string.maintenance_shaft_oil
    MaintenanceTask.BELT_CHECK -> Res.string.maintenance_belt_check
    MaintenanceTask.ENGINE_OIL -> Res.string.maintenance_engine_oil
    MaintenanceTask.TIRES -> Res.string.maintenance_tires
    MaintenanceTask.BRAKE_PADS -> Res.string.maintenance_brake_pads
    MaintenanceTask.BRAKE_FLUID -> Res.string.maintenance_brake_fluid
    MaintenanceTask.COOLANT -> Res.string.maintenance_coolant
    MaintenanceTask.GENERAL_SERVICE -> Res.string.maintenance_general
    MaintenanceTask.SPARK_PLUGS -> Res.string.maintenance_spark_plugs
    MaintenanceTask.AIR_FILTER -> Res.string.maintenance_air_filter
    MaintenanceTask.VALVES -> Res.string.maintenance_valves
    MaintenanceTask.FORK_OIL -> Res.string.maintenance_fork_oil
    MaintenanceTask.BATTERY -> Res.string.maintenance_battery
    MaintenanceTask.INSPECTION -> Res.string.maintenance_inspection
    MaintenanceTask.INSURANCE -> Res.string.maintenance_insurance
    MaintenanceTask.ROAD_TAX -> Res.string.maintenance_road_tax
})
