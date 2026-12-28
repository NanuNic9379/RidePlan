package io.github.nanunic9379.rideplan.personal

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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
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
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.profile.NewBikeOdometer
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
import io.github.nanunic9379.rideplan.resources.bike_new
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
import io.github.nanunic9379.rideplan.resources.maintenance_km_interval
import io.github.nanunic9379.rideplan.resources.maintenance_last
import io.github.nanunic9379.rideplan.resources.maintenance_liquid
import io.github.nanunic9379.rideplan.resources.maintenance_log
import io.github.nanunic9379.rideplan.resources.maintenance_month_interval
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
                    val (d, m, _) = civilDate(o.day)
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
    shortcuts: PlaceShortcutActions? = null,
) {
    SubPage(stringResource(Res.string.places_title), onBack = { rides.back() }) {
        SavedPlacesSection(store, locate = navigation?.let { nav -> { nav.currentPosition() } }, searchPlaces = searchPlaces, shortcuts = shortcuts)
    }
}

/** Private zones (#6) on a page of their own. */
@Composable
fun ZonesPage(store: ProfileStore, rides: RideScreenState, navigation: io.github.nanunic9379.rideplan.nav.NavigationPlatform?,
    searchPlaces: (suspend (String) -> List<io.github.nanunic9379.rideplan.ride.PlaceResult>)? = null,
) {
    SubPage(stringResource(Res.string.zones_title), onBack = { rides.back() }) {
        PrivateZonesSection(store, locate = navigation?.let { nav -> { nav.currentPosition() } }, searchPlaces = searchPlaces)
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

/** The garage (#21): the bikes as one group of rows, each with its type or what is due; the details are on its page. */
@Composable
fun GaragePage(store: ProfileStore, rides: RideScreenState) {
    val data = store.data
    SubPage(stringResource(Res.string.garage_title), onBack = { rides.back() }) {
        if (data.bikes.isEmpty()) EmptyState(stringResource(Res.string.garage_empty_title), stringResource(Res.string.garage_empty))
        else data.bikes.forEach { b ->
            BikeCard(
                b,
                isDefault = b.id == data.defaultBike?.id,
                now = store.time(),
                onOpenBike = { rides.open(Dest.BikePage(b.id)) },
                onOpenMaintenance = { rides.open(Dest.MaintenanceList(b.id)) },
            )
        }
        RowGroup {
            SettingRow(stringResource(Res.string.garage_add), icon = AppIcons.Add, onClick = { rides.open(Dest.BikePage(null)) })
        }
        Text(stringResource(Res.string.garage_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * One bike of the garage (#499, #611): its name, at the end "Default" or its type, then what is
 * overdue or coming up in words, and the next services with how far each one is. Reminders off,
 * or nothing to follow: only the header. The header opens the bike, the button its maintenance.
 */
@Composable
private fun BikeCard(bike: Bike, isDefault: Boolean, now: Long, onOpenBike: () -> Unit, onOpenMaintenance: () -> Unit) {
    val counts = bike.reminderCounts(now)
    val next = bike.nextServices(now)
    val units = LocalUnits.current
    val colors = MaterialTheme.colorScheme
    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Glove).clickable(role = Role.Button, onClick = onOpenBike).padding(horizontal = 16.dp, vertical = 8.dp),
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
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Words, not only colour: what is overdue and what is coming up.
                reminderCountsText(counts)?.let {
                    Text(it, style = MaterialTheme.typography.labelLarge, color = if (counts.due > 0) colors.error else colors.onSurfaceVariant)
                }
                Text(stringResource(Res.string.mnt_next_services), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                next.forEach { s ->
                    val tone = when (s.level) {
                        ReminderLevel.DUE -> colors.error
                        ReminderLevel.SOON -> colors.tertiary
                        ReminderLevel.OK -> colors.primary
                    }
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(maintenanceTaskName(s.rule.task), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(reminderLeftText(s, units), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tone)
                        }
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(colors.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth(s.progress.coerceIn(0.02f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(tone))
                        }
                    }
                }
                FilledTonalButton(onClick = onOpenMaintenance, shape = Radius.Control, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = Touch.Glove)) {
                    Text(stringResource(Res.string.mnt_open))
                }
            }
        }
    }
}
/** Why the consent of the background detection is asked on the bike page: the switch, or saving a new bike with the count on. */
private enum class ConsentFor { SWITCH, SAVE }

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
 * One bike (#21), in the look of the settings (#499, #497): grouped one-line rows showing the
 * current value, each choice or number in the sheet it opens. The 150 cc rule is said clearly,
 * the range follows from tank × use.
 */
@Composable
fun BikePage(store: ProfileStore, rides: RideScreenState, id: String?, detection: RideDetectionActions? = null) {
    val data = store.data
    val old = data.bikes.firstOrNull { it.id == id }
    var name by remember(id) { mutableStateOf(old?.name.orEmpty()) }
    var type by remember(id) { mutableStateOf(old?.type ?: BikeType.NAKED) }
    var engine by remember(id) { mutableStateOf(old?.engine ?: Engine.OVER_150) }
    // A 50 cc moped reads the moped rules of restricted zones (#287); only a bike up to 150 cc can be one.
    var moped by remember(id) { mutableStateOf(old?.moped == true) }
    val fuel = LocalFuelUnits.current
    val units = LocalUnits.current
    var finalDrive by remember(id) { mutableStateOf(old?.finalDrive ?: FinalDrive.UNKNOWN) }
    var cooling by remember(id) { mutableStateOf(old?.cooling ?: Cooling.UNKNOWN) }
    var cylinders by remember(id) { mutableStateOf(old?.cylinders) }
    var layout by remember(id) { mutableStateOf(old?.layout ?: EngineLayout.UNKNOWN) }
    var tyres by remember(id) { mutableStateOf(old?.tyres.orEmpty()) }
    var plate by remember(id) { mutableStateOf(old?.plate.orEmpty()) }
    var vin by remember(id) { mutableStateOf(old?.vin.orEmpty()) }
    var registeredIn by remember(id) { mutableStateOf(old?.registeredIn.orEmpty()) }
    // A new bike counts the km of its rides (#611); an existing one keeps its choice. Turning it on asks for the consent.
    var countRides by remember(id) { mutableStateOf(NewBikeOdometer.initial(old)) }
    var consentFor by remember { mutableStateOf<ConsentFor?>(null) }
    var odometer by remember(id) { mutableStateOf(old?.odometerKm?.takeIf { it > 0 }?.let { units.of(it.toDouble()).roundToInt().toString() }.orEmpty()) }
    var odometerStored by remember(id) { mutableStateOf(odometer) }
    // Shown and typed in the units of the settings (#15), stored in litres and km. An unchanged
    // field keeps the stored value, so opening and saving never drifts through the conversion.
    val tank0 = remember(id) { old?.tankLitres?.let { decimalText(fuel.tankFromLitres(it)) }.orEmpty() }
    val use0 = remember(id) { old?.kmPerLitre?.let { decimalText(fuel.economyFromKmPerLitre(it)) }.orEmpty() }
    val electric0 = remember(id) { old?.electricRangeKm?.let { decimalText(units.of(it)) }.orEmpty() }
    var tank by remember(id) { mutableStateOf(tank0) }
    var use by remember(id) { mutableStateOf(use0) }
    var electric by remember(id) { mutableStateOf(electric0) }
    // The fuel left (#878): the switches and the reserve level are saved with the bike; a fill-up is saved at once.
    var fuelEstimate by remember(id) { mutableStateOf(old?.fuelEstimate ?: true) }
    var reserveOnWidget by remember(id) { mutableStateOf(old?.reserveOnWidget ?: true) }
    var reserveNotification by remember(id) { mutableStateOf(old?.reserveNotification == true) }
    val reserve0 = remember(id) { old?.reserveLitres?.let { decimalText(fuel.tankFromLitres(it)) }.orEmpty() }
    var reserveText by remember(id) { mutableStateOf(reserve0) }
    var isDefault by remember(id) { mutableStateOf(old == null && data.bikes.isEmpty() || old != null && data.defaultBike?.id == old.id) }
    var confirmDelete by remember { mutableStateOf(false) }
    val draft = Bike(
        id = old?.id ?: "",
        name = name.trim(),
        type = type,
        engine = engine,
        moped = moped && engine == Engine.UP_TO_150,
        finalDrive = finalDrive,
        cooling = cooling,
        cylinders = cylinders.takeIf { engine != Engine.ELECTRIC },
        layout = if (engine != Engine.ELECTRIC && (cylinders ?: 0) >= 2) layout else EngineLayout.UNKNOWN,
        odometerKm = odometer.toIntOrNull()?.takeIf { it > 0 }?.let { units.toKm(it.toDouble()).roundToInt() } ?: 0,
        // The reminders and their state are edited on the maintenance list (#611): kept as they are.
        maintenance = old?.maintenance.orEmpty().filter { it.task.appliesTo(finalDrive, cooling) },
        maintenanceReminders = old?.maintenanceReminders ?: true,
        maintenanceStopped = old?.maintenanceStopped.orEmpty(),
        maintenanceNotified = old?.maintenanceNotified.orEmpty(),
        maintenanceSnoozedUntilKm = old?.maintenanceSnoozedUntilKm.orEmpty(),
        maintenanceLog = old?.maintenanceLog.orEmpty(),
        tyres = tyres.trim(),
        plate = plate.trim(),
        vin = vin.trim(),
        registeredIn = registeredIn.trim().takeIf { it.length == 2 },
        officialChecks = old?.officialChecks.orEmpty(),
        odometerFromRides = countRides,
        tankLitres = if (tank == tank0) old?.tankLitres else parseDecimal(tank)?.let(fuel::tankToLitres),
        kmPerLitre = if (use == use0) old?.kmPerLitre else parseDecimal(use)?.let(fuel::economyToKmPerLitre),
        electricRangeKm = if (electric == electric0) old?.electricRangeKm else parseDecimal(electric)?.let(units::toKm),
        // The fill-ups are saved by their own buttons (and by the widget): kept as they are.
        lastRefuelKm = old?.lastRefuelKm,
        lastRefuelAt = old?.lastRefuelAt,
        litresAfterRefuel = old?.litresAfterRefuel,
        previousRefuel = old?.previousRefuel,
        lastFillUp = old?.lastFillUp,
        previousFillUp = old?.previousFillUp,
        reserveNotifiedFor = old?.reserveNotifiedFor,
        fuelEstimate = fuelEstimate,
        reserveOnWidget = reserveOnWidget,
        reserveNotification = reserveNotification,
        reserveLitres = if (reserveText == reserve0) old?.reserveLitres else parseDecimal(reserveText)?.let(fuel::tankToLitres)?.takeIf { it > 0 },
    )
    // The logbook and the maintenance list change the odometer from their own pages: take it over.
    LaunchedEffect(old?.odometerKm) {
        old?.odometerKm?.takeIf { it > 0 }?.let {
            val stored = units.of(it.toDouble()).roundToInt().toString()
            // A ride counts its km meanwhile (#1006): a value being typed stays.
            if (odometer == odometerStored) odometer = stored
            odometerStored = stored
        }
    }
    val saveWith: (Boolean) -> Unit = { count ->
        val bike = draft.copy(id = old?.id ?: ProfileData.newId(), odometerFromRides = count)
        store.update { it.saveBike(bike, isDefault) }
        // A new default bike that counts its rides starts the background count (consent was asked before).
        if (count && old == null && isDefault) detection?.odometerChanged(true)
        rides.back()
    }
    SubPage(old?.name ?: stringResource(Res.string.bike_new), onBack = { rides.back() }) {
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
                } else if (finalDrive == FinalDrive.ELECTRIC) {
                    finalDrive = FinalDrive.UNKNOWN
                    cooling = Cooling.UNKNOWN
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
        if (old != null && engine != Engine.ELECTRIC) {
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
        SettingGroup {
            SettingRow(
                stringResource(Res.string.bike_default),
                checked = isDefault,
                onChecked = { isDefault = it },
                explanation = stringResource(Res.string.bike_default_text),
            )
        }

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

        // The logbook is a page of its own and this form is rebuilt when it comes back: what was
        // edited here is saved before leaving, so nothing typed is lost (an existing bike only).
        val commitDraft: () -> Unit = {
            if (old != null && name.isNotBlank()) store.update { it.saveBike(draft.copy(id = old.id), isDefault) }
        }
        MaintenanceGroup(
            historyOn = data.settings.bikeHistory,
            rides = rides,
            commitDraft = commitDraft,
            old = old,
            engine = engine,
            finalDrive = finalDrive,
            cooling = cooling,
            odometer = odometer,
            now = store.time(),
            onFinalDrive = { finalDrive = it },
            onCooling = { cooling = it },
            onOdometer = { odometer = it.filter(Char::isDigit).take(8) },
            countRides = countRides,
            onCountRides = { on ->
                if (on && detection != null && OdometerConsent.needsAsking(turningOn = true, consented = detection.consented)) consentFor = ConsentFor.SWITCH
                else countRides = on
            },
        )

        Button(
            onClick = {
                if (countRides && old == null && detection != null && OdometerConsent.needsAsking(turningOn = true, consented = detection.consented)) consentFor = ConsentFor.SAVE
                else saveWith(countRides)
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) { Text(stringResource(Res.string.save)) }
        if (old != null) {
            OutlinedButton(
                onClick = { confirmDelete = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp).heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) {
                Icon(AppIcons.Delete, contentDescription = null)
                Text(stringResource(Res.string.bike_delete), Modifier.padding(start = 8.dp))
            }
        }
    }
    consentFor?.let { why ->
        OdometerConsentDialog(
            onConfirm = {
                consentFor = null
                if (why == ConsentFor.SWITCH) detection?.odometerChanged(true)
                if (why == ConsentFor.SAVE) saveWith(NewBikeOdometer.saved(wanted = true, consented = false, consentGiven = true)) else countRides = true
            },
            onDismiss = {
                consentFor = null
                if (why == ConsentFor.SAVE) saveWith(NewBikeOdometer.saved(wanted = true, consented = false, consentGiven = false))
            },
        )
    }
    if (confirmDelete && old != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(AppIcons.Delete, contentDescription = null) },
            title = { Text(stringResource(Res.string.bike_delete_title, old.name)) },
            text = { Text(stringResource(Res.string.bike_delete_text), textAlign = TextAlign.Start) },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; store.update { it.deleteBike(old.id) }; rides.back() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    modifier = Modifier.heightIn(min = Touch.Min),
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.zones_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
            },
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
 * Maintenance of a bike (#522, #611): the final drive, the cooling and the odometer, which decide
 * what the list follows, then one row to the list itself and one to the logbook.
 */
@Composable
private fun MaintenanceGroup(
    historyOn: Boolean,
    rides: RideScreenState,
    commitDraft: () -> Unit,
    old: Bike?,
    engine: Engine,
    finalDrive: FinalDrive,
    cooling: Cooling,
    odometer: String,
    now: Long,
    onFinalDrive: (FinalDrive) -> Unit,
    onCooling: (Cooling) -> Unit,
    onOdometer: (String) -> Unit,
    countRides: Boolean,
    onCountRides: (Boolean) -> Unit,
) {
    val units = LocalUnits.current
    SettingGroup(stringResource(Res.string.maintenance_title)) {
        val drives = if (engine == Engine.ELECTRIC) listOf(FinalDrive.ELECTRIC) else listOf(FinalDrive.CHAIN, FinalDrive.SHAFT, FinalDrive.BELT, FinalDrive.UNKNOWN)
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
        FieldSettingRow(
            stringResource(Res.string.maintenance_odometer),
            odometer,
            onChange = onOdometer,
            keyboard = KeyboardType.Number,
            suffix = units.symbol,
        )
        SettingDivider()
        SettingRow(
            stringResource(Res.string.bike_count_rides),
            checked = countRides,
            onChecked = onCountRides,
            explanation = stringResource(Res.string.bike_count_rides_text),
        )
    }
    // The list and the logbook are pages of a saved bike.
    if (old != null) {
        SettingGroup {
            val counts = old.reminderCounts(now)
            SettingRow(
                stringResource(Res.string.mnt_title),
                value = reminderCountsText(counts),
                onClick = {
                    commitDraft()
                    rides.open(Dest.MaintenanceList(old.id))
                },
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.maintenance_log),
                value = old.maintenanceLog.size.toString(),
                onClick = {
                    commitDraft()
                    rides.open(Dest.Logbook(old.id))
                },
            )
            // The bike history (switch in Settings): offered once there is something to tell.
            if (historyOn && old.hasHistory) {
                SettingDivider()
                SettingRow(
                    stringResource(Res.string.bh_title),
                    onClick = {
                        commitDraft()
                        rides.open(Dest.BikeHistory(old.id))
                    },
                )
            }
        }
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
