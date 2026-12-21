package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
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
import io.github.nanunic9379.rideplan.profile.defaultMaintenanceRules
import io.github.nanunic9379.rideplan.profile.intervalShown
import io.github.nanunic9379.rideplan.profile.isDue
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.parseDecimal
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.profile.toKm
import io.github.nanunic9379.rideplan.profile.tyreFitting
import io.github.nanunic9379.rideplan.profile.tyresValidOn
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
import io.github.nanunic9379.rideplan.resources.maintenance_details
import io.github.nanunic9379.rideplan.resources.maintenance_details_text
import io.github.nanunic9379.rideplan.resources.maintenance_done
import io.github.nanunic9379.rideplan.resources.snack_undo
import io.github.nanunic9379.rideplan.resources.maintenance_done_needs_bike
import io.github.nanunic9379.rideplan.resources.maintenance_done_needs_odometer
import io.github.nanunic9379.rideplan.resources.maintenance_drive
import io.github.nanunic9379.rideplan.resources.maintenance_due
import io.github.nanunic9379.rideplan.resources.maintenance_due_count
import io.github.nanunic9379.rideplan.resources.maintenance_engine_oil
import io.github.nanunic9379.rideplan.resources.maintenance_general
import io.github.nanunic9379.rideplan.resources.maintenance_hint
import io.github.nanunic9379.rideplan.resources.maintenance_km_interval
import io.github.nanunic9379.rideplan.resources.maintenance_last
import io.github.nanunic9379.rideplan.resources.maintenance_liquid
import io.github.nanunic9379.rideplan.resources.maintenance_log
import io.github.nanunic9379.rideplan.resources.maintenance_month_interval
import io.github.nanunic9379.rideplan.profile.OdometerConsent
import io.github.nanunic9379.rideplan.resources.bike_odometer_from_rides
import io.github.nanunic9379.rideplan.resources.odometer_needs_consent
import io.github.nanunic9379.rideplan.resources.bike_odometer_from_rides_text
import io.github.nanunic9379.rideplan.resources.maintenance_odometer
import io.github.nanunic9379.rideplan.resources.maintenance_shaft
import io.github.nanunic9379.rideplan.resources.maintenance_shaft_oil
import io.github.nanunic9379.rideplan.resources.maintenance_tires
import io.github.nanunic9379.rideplan.resources.maintenance_title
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
) {
    SubPage(stringResource(Res.string.places_title), onBack = { rides.back() }) {
        SavedPlacesSection(store, locate = navigation?.let { nav -> { nav.currentPosition() } }, searchPlaces = searchPlaces)
    }
}

/** Private zones (#6) on a page of their own. */
@Composable
fun ZonesPage(store: ProfileStore, rides: RideScreenState) {
    SubPage(stringResource(Res.string.zones_title), onBack = { rides.back() }) {
        PrivateZonesSection(store)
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
        else RowGroup {
            data.bikes.forEachIndexed { i, b ->
                if (i > 0) SettingDivider()
                BikeRow(b, isDefault = b.id == data.defaultBike?.id, now = store.time()) { rides.open(Dest.BikePage(b.id)) }
            }
        }
        RowGroup {
            SettingRow(stringResource(Res.string.garage_add), icon = AppIcons.Add, onClick = { rides.open(Dest.BikePage(null)) })
        }
        Text(stringResource(Res.string.garage_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * One bike of the garage, in the look of a settings row (#499): its name, at the end "Default" or
 * its type; a line under the name only when maintenance is due.
 */
@Composable
private fun BikeRow(bike: Bike, isDefault: Boolean, now: Long, onClick: () -> Unit) {
    val rules = bike.maintenance.ifEmpty { defaultMaintenanceRules(bike.finalDrive, bike.cooling) }
    val dueCount = rules.count { it.isDue(bike.odometerKm, now) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Glove).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowIcon(AppIcons.Moto)
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(bike.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (dueCount > 0) Text(stringResource(Res.string.maintenance_due_count, dueCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (isDefault) Text(stringResource(Res.string.bike_default_tag), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        else Text(bikeTypeText(bike.type), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
        Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val fuel = LocalFuelUnits.current
    val units = LocalUnits.current
    var finalDrive by remember(id) { mutableStateOf(old?.finalDrive ?: FinalDrive.UNKNOWN) }
    var cooling by remember(id) { mutableStateOf(old?.cooling ?: Cooling.UNKNOWN) }
    var cylinders by remember(id) { mutableStateOf(old?.cylinders) }
    var layout by remember(id) { mutableStateOf(old?.layout ?: EngineLayout.UNKNOWN) }
    var tyres by remember(id) { mutableStateOf(old?.tyres.orEmpty()) }
    var odometerFromRides by remember(id) { mutableStateOf(old?.odometerFromRides ?: false) }
    var odometer by remember(id) { mutableStateOf(old?.odometerKm?.takeIf { it > 0 }?.let { units.of(it.toDouble()).roundToInt().toString() }.orEmpty()) }
    val initialRules = remember(id) {
        val defaults = defaultMaintenanceRules(old?.finalDrive ?: FinalDrive.UNKNOWN, old?.cooling ?: Cooling.UNKNOWN)
        val saved = old?.maintenance.orEmpty().associateBy { it.task }
        defaults.map { saved[it.task] ?: it }
    }
    var maintenanceRules by remember(id) { mutableStateOf(initialRules) }
    // Shown and typed in the units of the settings (#15), stored in litres and km. An unchanged
    // field keeps the stored value, so opening and saving never drifts through the conversion.
    val tank0 = remember(id) { old?.tankLitres?.let { decimalText(fuel.tankFromLitres(it)) }.orEmpty() }
    val use0 = remember(id) { old?.kmPerLitre?.let { decimalText(fuel.economyFromKmPerLitre(it)) }.orEmpty() }
    val electric0 = remember(id) { old?.electricRangeKm?.let { decimalText(units.of(it)) }.orEmpty() }
    var tank by remember(id) { mutableStateOf(tank0) }
    var use by remember(id) { mutableStateOf(use0) }
    var electric by remember(id) { mutableStateOf(electric0) }
    var isDefault by remember(id) { mutableStateOf(old == null && data.bikes.isEmpty() || old != null && data.defaultBike?.id == old.id) }
    var confirmDelete by remember { mutableStateOf(false) }
    var lastDone by remember(id) { mutableStateOf<DoneUndo?>(null) }
    val draft = Bike(
        id = old?.id ?: "",
        name = name.trim(),
        type = type,
        engine = engine,
        finalDrive = finalDrive,
        cooling = cooling,
        cylinders = cylinders.takeIf { engine != Engine.ELECTRIC },
        layout = if (engine != Engine.ELECTRIC && (cylinders ?: 0) >= 2) layout else EngineLayout.UNKNOWN,
        odometerKm = odometer.toIntOrNull()?.takeIf { it > 0 }?.let { units.toKm(it.toDouble()).roundToInt() } ?: 0,
        maintenance = maintenanceRules.filter { it.task.appliesTo(finalDrive, cooling) },
        maintenanceLog = old?.maintenanceLog.orEmpty(),
        tyres = tyres.trim(),
        odometerFromRides = odometerFromRides,
        tankLitres = if (tank == tank0) old?.tankLitres else parseDecimal(tank)?.let(fuel::tankToLitres),
        kmPerLitre = if (use == use0) old?.kmPerLitre else parseDecimal(use)?.let(fuel::economyToKmPerLitre),
        electricRangeKm = if (electric == electric0) old?.electricRangeKm else parseDecimal(electric)?.let(units::toKm),
    )
    // The logbook changes the reminders and the odometer from its own pages: take them over without
    // touching the intervals typed here.
    LaunchedEffect(old?.maintenance, old?.odometerKm) {
        val saved = old?.maintenance.orEmpty().associateBy { it.task }
        maintenanceRules = maintenanceRules.map { r -> saved[r.task]?.let { r.copy(lastKm = it.lastKm, lastAt = it.lastAt) } ?: r }
        old?.odometerKm?.takeIf { it > 0 }?.let { odometer = units.of(it.toDouble()).roundToInt().toString() }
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

        // The logbook is a page of its own and this form is rebuilt when it comes back: what was
        // edited here is saved before leaving, so nothing typed is lost (an existing bike only).
        val commitDraft: () -> Unit = {
            if (old != null && name.isNotBlank()) store.update { it.saveBike(draft.copy(id = old.id), isDefault) }
        }
        MaintenanceGroup(
            store = store,
            rides = rides,
            commitDraft = commitDraft,
            id = id,
            old = old,
            draft = draft,
            engine = engine,
            finalDrive = finalDrive,
            cooling = cooling,
            odometer = odometer,
            rules = maintenanceRules,
            lastDone = lastDone,
            onFinalDrive = { drive ->
                finalDrive = drive
                maintenanceRules = defaultMaintenanceRules(drive, cooling).map { n -> maintenanceRules.firstOrNull { it.task == n.task } ?: n }
            },
            onCooling = { system ->
                cooling = system
                maintenanceRules = defaultMaintenanceRules(finalDrive, system).map { n -> maintenanceRules.firstOrNull { it.task == n.task } ?: n }
            },
            onOdometer = { odometer = it.filter(Char::isDigit).take(8) },
            odometerFromRides = odometerFromRides,
            onOdometerFromRides = { odometerFromRides = it },
            detection = detection,
            onRules = { maintenanceRules = it },
            onLastDone = { lastDone = it },
        )

        Button(
            onClick = {
                val bike = draft.copy(id = old?.id ?: ProfileData.newId())
                store.update { it.saveBike(bike, isDefault) }
                rides.back()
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
 * Maintenance of a bike (#522): the final drive, the cooling and the odometer, then one row per
 * reminder showing when it is due or was last done; its intervals and "Done" are in its sheet.
 */
@Composable
private fun MaintenanceGroup(
    store: ProfileStore,
    rides: RideScreenState,
    commitDraft: () -> Unit,
    id: String?,
    old: Bike?,
    draft: Bike,
    engine: Engine,
    finalDrive: FinalDrive,
    cooling: Cooling,
    odometer: String,
    rules: List<MaintenanceRule>,
    lastDone: DoneUndo?,
    onFinalDrive: (FinalDrive) -> Unit,
    onCooling: (Cooling) -> Unit,
    onOdometer: (String) -> Unit,
    odometerFromRides: Boolean,
    onOdometerFromRides: (Boolean) -> Unit,
    detection: RideDetectionActions?,
    onRules: (List<MaintenanceRule>) -> Unit,
    onLastDone: (DoneUndo?) -> Unit,
) {
    val units = LocalUnits.current
    val now = store.time()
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
            // Why "Done" cannot be pressed yet (#300): it records the service at the current odometer.
            explanation = when {
                old == null -> Res.string.maintenance_done_needs_bike
                draft.odometerKm <= 0 -> Res.string.maintenance_done_needs_odometer
                else -> null
            }?.let { stringResource(it) },
        )
        SettingDivider()
        // The km of the rides recorded for this bike are added to its odometer (#573); saved at once.
        var askConsent by remember { mutableStateOf(false) }
        var declined by remember { mutableStateOf(false) }
        val applyOdometer: (Boolean) -> Unit = { on ->
            onOdometerFromRides(on)
            if (old != null) store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == old.id) it.copy(odometerFromRides = on) else it }) }
            // The background detection follows at once, with its permissions (#610).
            detection?.odometerChanged(on)
        }
        SettingRow(
            stringResource(Res.string.bike_odometer_from_rides),
            checked = odometerFromRides,
            onChecked = { on ->
                declined = false
                if (detection != null && OdometerConsent.needsAsking(on, detection.consented)) askConsent = true else applyOdometer(on)
            },
            explanation = stringResource(if (declined) Res.string.odometer_needs_consent else Res.string.bike_odometer_from_rides_text),
        )
        if (askConsent) {
            OdometerConsentDialog(
                onConfirm = { askConsent = false; applyOdometer(true) },
                onDismiss = { askConsent = false; declined = true },
            )
        }
        SettingDivider()
        // Off: "Done" records the reminder at once, as before the logbook.
        SettingRow(
            stringResource(Res.string.maintenance_details),
            checked = store.data.settings.maintenanceDetails,
            onChecked = { on -> store.editSettings { copy(maintenanceDetails = on) } },
            explanation = stringResource(Res.string.maintenance_details_text),
        )
    }
    val applicableRules = rules.filter { it.task.appliesTo(finalDrive, cooling) }
    SettingGroup {
        applicableRules.forEachIndexed { index, rule ->
            if (index > 0) SettingDivider()
            val due = rule.isDue(draft.odometerKm, now)
            val last = rule.lastKm?.let { km -> stringResource(Res.string.maintenance_last, "${units.of(km.toDouble()).roundToInt()} ${units.symbol}") }
            SettingRow(
                maintenanceTaskName(rule.task),
                value = if (due) stringResource(Res.string.maintenance_due) else last,
                options = {
                    MaintenanceRuleSheet(store, rides, commitDraft, id, old, draft, rule, rules, lastDone, now, onRules, onLastDone)
                },
            )
        }
    }
    // The service logbook: one page with every entry, newest first.
    if (old != null) {
        SettingGroup {
            SettingRow(
                stringResource(Res.string.maintenance_log),
                value = old.maintenanceLog.size.toString(),
                onClick = {
                    commitDraft()
                    rides.open(Dest.Logbook(old.id))
                },
            )
        }
    }
}

/** The sheet of one reminder: when it was last done, "Done", its intervals in km and months. */
@Composable
private fun MaintenanceRuleSheet(
    store: ProfileStore,
    rides: RideScreenState,
    commitDraft: () -> Unit,
    id: String?,
    old: Bike?,
    draft: Bike,
    rule: MaintenanceRule,
    rules: List<MaintenanceRule>,
    lastDone: DoneUndo?,
    now: Long,
    onRules: (List<MaintenanceRule>) -> Unit,
    onLastDone: (DoneUndo?) -> Unit,
) {
    val units = LocalUnits.current
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                // The feedback of "Done": the last time it was recorded.
                rule.lastKm?.let { km ->
                    Text(
                        stringResource(Res.string.maintenance_last, "${units.of(km.toDouble()).roundToInt()} ${units.symbol}"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                // Undo for a mis-tap on "Done": puts the rule, the odometer and the log back.
                lastDone?.takeIf { it.rule.task == rule.task && old != null && it.bikeId == old.id }?.let { undo ->
                    TextButton(
                        onClick = {
                            store.update { data ->
                                data.copy(bikes = data.bikes.map { b -> if (b.id != undo.bikeId) b else b.copy(
                                    odometerKm = undo.odometerKm,
                                    maintenance = if (undo.hadRule) b.maintenance.map { r -> if (r.task == undo.rule.task) undo.rule else r }
                                    else b.maintenance.filterNot { it.task == undo.rule.task },
                                    maintenanceLog = if (b.maintenanceLog.lastOrNull()?.task == undo.rule.task) b.maintenanceLog.dropLast(1) else b.maintenanceLog,
                                ) })
                            }
                            onRules(rules.map { if (it.task == undo.rule.task) undo.rule else it })
                            onLastDone(null)
                        },
                        modifier = Modifier.heightIn(min = Touch.Min),
                    ) { Text(stringResource(Res.string.snack_undo)) }
                }
            }
            // Tonal, not outlined: still readable while disabled (no odometer yet), and
            // with the corners of the other buttons.
            FilledTonalButton(
                onClick = {
                    if (old != null && store.data.settings.maintenanceDetails) {
                        // The logbook form records it, with what was done, when and by whom.
                        commitDraft()
                        rides.open(Dest.LogbookForm(old.id, null, rule.task))
                        return@FilledTonalButton
                    }
                    // Records only this service and the odometer: other edits in the form stay unsaved
                    // until "Save", as everywhere else.
                    if (draft.odometerKm > 0 && old != null) store.update { data ->
                        val before = data.bikes.firstOrNull { it.id == old.id }
                        if (before != null) onLastDone(DoneUndo(old.id, rule, before.odometerKm, before.maintenance.any { it.task == rule.task }))
                        val done = rule.copy(lastKm = draft.odometerKm, lastAt = now)
                        data.copy(bikes = data.bikes.map { b -> if (b.id != old.id) b else b.copy(
                            odometerKm = draft.odometerKm,
                            maintenance = if (b.maintenance.any { it.task == rule.task }) {
                                b.maintenance.map { r -> if (r.task == rule.task) r.copy(lastKm = done.lastKm, lastAt = done.lastAt) else r }
                            } else b.maintenance + done,
                            maintenanceLog = b.maintenanceLog + io.github.nanunic9379.rideplan.profile.MaintenanceRecord(ProfileData.newId(), rule.task, draft.odometerKm, now),
                        ) })
                    }
                    onRules(rules.map { if (it.task == rule.task) it.copy(lastKm = draft.odometerKm, lastAt = now) else it })
                },
                enabled = old != null && draft.odometerKm > 0,
                shape = Radius.Control,
                modifier = Modifier.heightIn(min = Touch.Min),
            ) { Text(stringResource(Res.string.maintenance_done)) }
        }
        // Interval in km (or rounded miles) and in months side by side.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            var kmText by remember(id, rule.task, units) { mutableStateOf(rule.everyKm?.let { intervalShown(it, units).toString() }.orEmpty()) }
            OutlinedTextField(
                value = kmText,
                onValueChange = { input ->
                    kmText = input.filter(Char::isDigit).take(6)
                    val km = kmText.toIntOrNull()?.takeIf { n -> n > 0 }?.let { units.toKm(it.toDouble()).roundToInt() }
                    onRules(rules.map { if (it.task == rule.task) it.copy(everyKm = km) else it })
                },
                label = { Text(stringResource(Res.string.maintenance_km_interval)) }, suffix = { Text(units.symbol) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
            )
            if (rule.everyMonths != null || rule.task in setOf(MaintenanceTask.ENGINE_OIL, MaintenanceTask.BRAKE_FLUID, MaintenanceTask.COOLANT, MaintenanceTask.GENERAL_SERVICE)) {
                OutlinedTextField(
                    value = rule.everyMonths?.toString().orEmpty(),
                    onValueChange = { input -> onRules(rules.map { if (it.task == rule.task) it.copy(everyMonths = input.toIntOrNull()?.takeIf { n -> n > 0 }) else it }) },
                    label = { Text(stringResource(Res.string.maintenance_month_interval)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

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
})


/** What "Done" overwrote, so the rider can take back a mis-tap (#300). */
private class DoneUndo(val bikeId: String, val rule: MaintenanceRule, val odometerKm: Int, val hadRule: Boolean)
