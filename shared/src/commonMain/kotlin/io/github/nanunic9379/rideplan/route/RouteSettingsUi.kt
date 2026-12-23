package io.github.nanunic9379.rideplan.route

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.RowIcon
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.forBike
import io.github.nanunic9379.rideplan.resources.route_avoid_ztl_sub
import io.github.nanunic9379.rideplan.resources.route_avoid_ztl
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.menu_delete
import io.github.nanunic9379.rideplan.resources.route_apply
import io.github.nanunic9379.rideplan.resources.route_avoid
import io.github.nanunic9379.rideplan.resources.route_avoid_ferries
import io.github.nanunic9379.rideplan.resources.route_avoid_motorways
import io.github.nanunic9379.rideplan.resources.route_avoid_tolls
import io.github.nanunic9379.rideplan.resources.route_avoid_towns
import io.github.nanunic9379.rideplan.resources.route_by_date
import io.github.nanunic9379.rideplan.resources.route_by_date_sub
import io.github.nanunic9379.rideplan.resources.route_avoid_towns_sub
import io.github.nanunic9379.rideplan.resources.route_bike
import io.github.nanunic9379.rideplan.resources.route_bike_default
import io.github.nanunic9379.rideplan.resources.route_bike_none
import io.github.nanunic9379.rideplan.resources.route_bike_small
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.route_custom
import io.github.nanunic9379.rideplan.resources.route_fine_title
import io.github.nanunic9379.rideplan.resources.route_make_default
import io.github.nanunic9379.rideplan.resources.route_make_default_sub
import io.github.nanunic9379.rideplan.resources.route_mode_balanced_desc
import io.github.nanunic9379.rideplan.resources.route_mode_balanced_does
import io.github.nanunic9379.rideplan.resources.route_mode_curvy_desc
import io.github.nanunic9379.rideplan.resources.route_mode_curvy_does
import io.github.nanunic9379.rideplan.resources.route_mode_touring_desc
import io.github.nanunic9379.rideplan.resources.route_mode_touring_does
import io.github.nanunic9379.rideplan.resources.route_mode_fast_desc
import io.github.nanunic9379.rideplan.resources.route_mode_fast_does
import io.github.nanunic9379.rideplan.resources.route_motorroads
import io.github.nanunic9379.rideplan.resources.route_motorroads_sub
import io.github.nanunic9379.rideplan.resources.route_motorways_by_country
import io.github.nanunic9379.rideplan.resources.route_motorways_by_country_sub
import io.github.nanunic9379.rideplan.resources.route_opt_curves
import io.github.nanunic9379.rideplan.resources.route_preset_delete_title
import io.github.nanunic9379.rideplan.resources.route_preset_hint
import io.github.nanunic9379.rideplan.resources.route_preset_name
import io.github.nanunic9379.rideplan.resources.route_preset_save
import io.github.nanunic9379.rideplan.resources.route_preset_title
import io.github.nanunic9379.rideplan.resources.route_presets
import io.github.nanunic9379.rideplan.resources.route_preview_fastest
import io.github.nanunic9379.rideplan.resources.route_preview_pending
import io.github.nanunic9379.rideplan.resources.route_preview_vs_fast
import io.github.nanunic9379.rideplan.resources.route_reset
import io.github.nanunic9379.rideplan.resources.ride_how_to_ride
import io.github.nanunic9379.rideplan.resources.ride_options_title
import io.github.nanunic9379.rideplan.resources.save
import io.github.nanunic9379.rideplan.ride.LinkRow
import io.github.nanunic9379.rideplan.ride.ModeTile
import io.github.nanunic9379.rideplan.ride.ModeTiles
import io.github.nanunic9379.rideplan.ride.OptionSwitch
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideModeTile
import io.github.nanunic9379.rideplan.ride.SectionTitle
import io.github.nanunic9379.rideplan.ride.modeName
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.TabularFigures
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
private fun CustomBadge() {
    Surface(shape = Radius.Tag, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Text(
            stringResource(Res.string.route_custom),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/**
 * Route settings (#30): a near full-height sheet. The rider picks a mode or tunes the switches
 * on a draft; nothing changes until "Apply and recalculate". The line on top shows the ride
 * as it is now (km, time, difference against the fastest route). Laid out like the options page
 * of the ride sheet (#497): picture tiles, then "Avoid" switches, then the rest in the same rows.
 * [bike]: the default bike; under 150 cc it locks "avoid motorways" on (#8).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteSettingsSheet(
    ride: Ride,
    title: String,
    applied: RouteOptions,
    presets: List<RoutePreset>,
    bike: Bike?,
    bikes: List<Bike> = emptyList(),
    onApply: (RouteOptions, String?, Boolean) -> Unit,
    onSavePreset: (String, RouteOptions) -> Unit,
    onDeletePreset: (String) -> Unit,
    onDismiss: () -> Unit,
    /**
     * Only the fine tuning, presets and bike (#498): the riding mode is chosen on the tiles of the
     * ride sheet's options, so the mode tiles are left out.
     */
    fineTuning: Boolean = false,
) {
    var draft by remember(applied) { mutableStateOf(applied.withInferredMode()) }
    var selectedBikeId by remember(ride, bikes) { mutableStateOf(ride.bikeId) }
    var makeDefault by remember(ride) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<RoutePreset?>(null) }
    val selectedBike = bikes.firstOrNull { it.id == selectedBikeId } ?: bike
    val locked = selectedBike?.avoidsMotorways == true
    val fineSection = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight().navigationBarsPadding()) {
            Row(Modifier.padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                    Text(stringResource(Res.string.ride_options_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(Touch.Min)) {
                    Icon(AppIcons.Close, contentDescription = stringResource(Res.string.close))
                }
            }
            Preview(ride, applied, selectedBike, pending = draft != applied, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (!fineTuning) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle(stringResource(Res.string.ride_how_to_ride))
                        // "Custom" is where the switches below are: it takes the rider there.
                        ModeTiles(draft, enabled = true, onPick = { draft = it.optionsKeeping(draft) }, onCustom = { scope.launch { fineSection.bringIntoView() } })
                        if (!draft.custom) draft.mode?.let { ModeDescription(it) }
                    }
                }

                Column {
                    SectionTitle(stringResource(Res.string.route_avoid))
                    OptionSwitch(
                        stringResource(Res.string.route_avoid_motorways),
                        checked = draft.avoidHighways || locked,
                        enabled = !locked,
                        // Under 150 cc the law keeps the rider off motorways: the switch is where the rule is.
                        note = if (locked) stringResource(Res.string.route_bike_small) else null,
                        last = false,
                    ) { draft = draft.copy(avoidHighways = it) }
                    // Only a bike under 150 cc has motorroads to keep off (#77).
                    if (locked) {
                        // Only the countries that forbid the bike close motorways to it (#148).
                        OptionSwitch(
                            stringResource(Res.string.route_motorways_by_country),
                            draft.motorwaysByCountry,
                            enabled = true,
                            note = stringResource(Res.string.route_motorways_by_country_sub),
                            last = false,
                        ) { draft = draft.copy(motorwaysByCountry = it) }
                        OptionSwitch(
                            stringResource(Res.string.route_motorroads),
                            draft.avoidMotorroads,
                            enabled = true,
                            note = stringResource(Res.string.route_motorroads_sub),
                            last = false,
                        ) { draft = draft.copy(avoidMotorroads = it) }
                    }
                    OptionSwitch(stringResource(Res.string.route_avoid_tolls), draft.avoidTolls, enabled = true, last = false) { draft = draft.copy(avoidTolls = it) }
                    OptionSwitch(
                        stringResource(Res.string.route_avoid_ztl),
                        draft.avoidZtl,
                        enabled = true,
                        note = stringResource(Res.string.route_avoid_ztl_sub),
                        last = false,
                    ) { draft = draft.copy(avoidZtl = it) }
                    OptionSwitch(stringResource(Res.string.route_avoid_ferries), draft.avoidFerries, enabled = true, last = false) { draft = draft.copy(avoidFerries = it) }
                    OptionSwitch(
                        stringResource(Res.string.route_avoid_towns),
                        draft.avoidTowns,
                        enabled = true,
                        note = stringResource(Res.string.route_avoid_towns_sub),
                        last = true,
                    ) { draft = draft.copy(avoidTowns = it) }
                }

                // Timed zones and closures of the ride day (#150): only matters once the ride has a date.
                Column {
                    OptionSwitch(
                        stringResource(Res.string.route_by_date),
                        draft.byRideDate,
                        enabled = true,
                        note = stringResource(Res.string.route_by_date_sub),
                        last = true,
                    ) { draft = draft.copy(byRideDate = it) }
                }

                Column(Modifier.bringIntoViewRequester(fineSection), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle(stringResource(Res.string.route_fine_title))
                        if (draft.custom) CustomBadge()
                    }
                    Text(stringResource(Res.string.route_opt_curves), style = MaterialTheme.typography.bodyLarge)
                    ChoiceGrid(Curves.entries.map { curvesLabel(it) }, Curves.entries.indexOf(draft.curves), onSelect = { draft = draft.copy(curves = Curves.entries[it]) })
                    UnpavedChoice(draft.unpaved) { draft = draft.copy(unpaved = it) }
                }

                Column {
                    SectionTitle(stringResource(Res.string.route_bike))
                    if (bikes.isEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RowIcon(AppIcons.Moto)
                            Text(
                                bike?.name ?: stringResource(Res.string.route_bike_none),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (bike != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        PickRow(stringResource(Res.string.route_bike_default), selectedBikeId == null, last = false, AppIcons.Moto) { selectedBikeId = null }
                        bikes.forEachIndexed { i, b ->
                            PickRow(b.name, selectedBikeId == b.id, last = i == bikes.lastIndex, AppIcons.Moto) { selectedBikeId = b.id }
                        }
                    }
                }

                Column {
                    SectionTitle(stringResource(Res.string.route_presets))
                    presets.forEach { p ->
                        PickRow(p.name, p.options == draft, last = false, AppIcons.Bookmark, onLongClick = { deleting = p }) { draft = p.options.withInferredMode() }
                    }
                    LinkRow(stringResource(Res.string.route_preset_save), null, last = true) { saving = true }
                    if (presets.isNotEmpty()) {
                        Text(
                            stringResource(Res.string.route_preset_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                OptionSwitch(
                    stringResource(Res.string.route_make_default),
                    makeDefault,
                    enabled = true,
                    note = stringResource(Res.string.route_make_default_sub),
                    last = true,
                ) { makeDefault = it }
            }
            HorizontalDivider()
            // Sticky: the main action never needs scrolling.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = { draft = (draft.mode ?: RidingMode.DEFAULT).optionsKeeping(draft) },
                    enabled = draft.custom,
                    modifier = Modifier.heightIn(min = Touch.Glove),
                ) { Text(stringResource(Res.string.route_reset)) }
                Button(onClick = { onApply(draft, selectedBikeId, makeDefault) }, modifier = Modifier.weight(1f).heightIn(min = Touch.Glove), shape = Radius.Control) {
                    Text(stringResource(Res.string.route_apply))
                }
            }
        }
    }

    if (saving) SavePresetDialog(onDismiss = { saving = false }) { name ->
        saving = false
        onSavePreset(name, draft)
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(Res.string.route_preset_delete_title, p.name)) },
            confirmButton = {
                TextButton(onClick = { deleting = null; onDeletePreset(p.id) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(stringResource(Res.string.menu_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
            },
        )
    }
}

/**
 * One choice among several (a bike, a preset) as a plain row like the options page's: a check at
 * the end when it is the chosen one. [onLongClick] is the preset's delete.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PickRow(label: String, selected: Boolean, last: Boolean, icon: ImageVector, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
                .semantics { this.selected = selected }
                .combinedClickable(role = Role.RadioButton, onLongClick = onLongClick, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RowIcon(icon)
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            if (selected) Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** The ride as it is now: what Apply will change is measured against this. Nothing while there is no route yet. */
@Composable
private fun Preview(ride: Ride, applied: RouteOptions, bike: Bike?, pending: Boolean, modifier: Modifier) {
    val info = ride.route
    if (info == null && !pending) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (info != null) {
            Text(
                "${io.github.nanunic9379.rideplan.personal.distanceText(info.km)} · ${durationText(info.seconds)}",
                style = MaterialTheme.typography.headlineSmall.merge(TabularFigures),
            )
            // Less than a kilometre and a minute apart: the same road, said in words.
            val base = info.baseline?.takeIf { kotlin.math.abs(info.km - it.km) >= 1 || info.seconds - it.seconds >= 60 }
            val fastest = applied.forBike(bike) == RidingMode.FAST.options.forBike(bike) || info.baseline != null
            when {
                base != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = Radius.Tag, color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            deltaText(info.km - base.km, info.seconds - base.seconds),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Text(stringResource(Res.string.route_preview_vs_fast), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                fastest -> Text(stringResource(Res.string.route_preview_fastest), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (pending) {
            Text(stringResource(Res.string.route_preview_pending), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun deltaText(km: Double, seconds: Double): String {
    val k = km.roundToInt()
    val sign = if (k < 0) "−" else "+"
    return "$sign${kotlin.math.abs(k)} km · +${durationText(seconds.coerceAtLeast(0.0))}"
}

/** In plain words, what the chosen mode does: plain text under the tiles. */
@Composable
private fun ModeDescription(mode: RidingMode) {
    val (desc, does) = when (mode) {
        RidingMode.FAST -> Res.string.route_mode_fast_desc to Res.string.route_mode_fast_does
        RidingMode.BALANCED -> Res.string.route_mode_balanced_desc to Res.string.route_mode_balanced_does
        RidingMode.CURVY -> Res.string.route_mode_curvy_desc to Res.string.route_mode_curvy_does
        RidingMode.TOURING -> Res.string.route_mode_touring_desc to Res.string.route_mode_touring_does
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(desc), style = MaterialTheme.typography.bodyMedium)
        stringResource(does).split(" · ").forEach { line ->
            Text("• $line", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SavePresetDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Bookmark, contentDescription = null) },
        title = { Text(stringResource(Res.string.route_preset_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(RouteSettings.MAX_NAME) },
                label = { Text(stringResource(Res.string.route_preset_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank(), modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
        },
    )
}
