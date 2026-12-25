package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.resources.ride_summary_no_ztl
import io.github.nanunic9379.rideplan.resources.route_avoid_ztl_note
import io.github.nanunic9379.rideplan.resources.route_avoid_ztl_sub
import io.github.nanunic9379.rideplan.resources.route_avoid_ztl
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.card_collapse
import io.github.nanunic9379.rideplan.resources.card_expand
import io.github.nanunic9379.rideplan.resources.card_saved
import io.github.nanunic9379.rideplan.resources.know_clear
import io.github.nanunic9379.rideplan.resources.know_none
import io.github.nanunic9379.rideplan.resources.know_title
import io.github.nanunic9379.rideplan.resources.nav_back
import io.github.nanunic9379.rideplan.resources.ride_days_count
import io.github.nanunic9379.rideplan.resources.ride_days_stops
import io.github.nanunic9379.rideplan.resources.ride_fuel_tolls
import io.github.nanunic9379.rideplan.resources.ride_how_to_ride
import io.github.nanunic9379.rideplan.resources.ride_long_rides
import io.github.nanunic9379.rideplan.resources.ride_options_done
import io.github.nanunic9379.rideplan.resources.ride_options_none
import io.github.nanunic9379.rideplan.resources.ride_options_row
import io.github.nanunic9379.rideplan.resources.know_row
import io.github.nanunic9379.rideplan.resources.know_row_none
import io.github.nanunic9379.rideplan.resources.ride_options_title
import io.github.nanunic9379.rideplan.resources.ride_cost_about
import io.github.nanunic9379.rideplan.resources.ride_summary_no_ferries
import io.github.nanunic9379.rideplan.resources.ride_summary_no_motorways
import io.github.nanunic9379.rideplan.resources.ride_summary_no_tolls
import io.github.nanunic9379.rideplan.resources.ride_summary_no_towns
import io.github.nanunic9379.rideplan.resources.ride_summary_no_unpaved
import io.github.nanunic9379.rideplan.resources.ride_summary_unpaved_remains
import io.github.nanunic9379.rideplan.resources.route_avoid
import io.github.nanunic9379.rideplan.resources.route_avoid_ferries
import io.github.nanunic9379.rideplan.resources.route_avoid_motorways
import io.github.nanunic9379.rideplan.resources.route_avoid_tolls
import io.github.nanunic9379.rideplan.resources.route_avoid_unpaved
import io.github.nanunic9379.rideplan.resources.route_bike_small
import io.github.nanunic9379.rideplan.resources.route_custom
import io.github.nanunic9379.rideplan.resources.route_mode_balanced
import io.github.nanunic9379.rideplan.resources.route_mode_curvy
import io.github.nanunic9379.rideplan.resources.route_mode_fast
import io.github.nanunic9379.rideplan.resources.route_mode_touring
import io.github.nanunic9379.rideplan.resources.stop_edit_hint
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.RouteSettingsSheet
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.StopKindsRow
import io.github.nanunic9379.rideplan.route.TollRates
import io.github.nanunic9379.rideplan.route.Unpaved
import io.github.nanunic9379.rideplan.route.custom
import io.github.nanunic9379.rideplan.route.moneyText
import io.github.nanunic9379.rideplan.route.optionsKeeping
import io.github.nanunic9379.rideplan.route.rememberTollEstimate
import io.github.nanunic9379.rideplan.route.routable
import io.github.nanunic9379.rideplan.ui.largeText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Reveal
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.min

/**
 * The pages behind the two rows of the ride sheet (#498). "Options" opens [OPTIONS]; "Things to
 * know" opens [KNOW]; the rest are reached from those two, one tap deeper, in the same sheet.
 */
enum class RidePage { OPTIONS, KNOW, DAYS, FUEL_TOLLS, SAVED }

private val RidePage.parent: RidePage?
    get() = when (this) {
        RidePage.DAYS, RidePage.FUEL_TOLLS -> RidePage.OPTIONS
        else -> null
    }

private val RidePage.title: StringResource
    get() = when (this) {
        RidePage.OPTIONS -> Res.string.ride_options_title
        RidePage.KNOW -> Res.string.know_title
        RidePage.DAYS -> Res.string.ride_days_stops
        RidePage.FUEL_TOLLS -> Res.string.ride_fuel_tolls
        RidePage.SAVED -> Res.string.card_saved
    }

/** Everything the pages of the ride sheet need from the screen. */
internal class RideSheetEnv(
    val state: RideScreenState,
    val ride: Ride,
    val title: String,
    val busy: Boolean,
    val routeActions: RouteActions?,
    val bike: Bike?,
    val bikes: List<Bike>,
    val know: KnowReport,
    val fuelCost: FuelCostSettings?,
    val tollEstimate: Boolean,
    val onTollEstimate: ((Boolean) -> Unit)?,
    val tollRates: Map<String, TollRates.Rate>,
    val fallbackName: String,
    val shareFiles: ((List<Pair<String, String>>) -> Unit)?,
    val saved: @Composable () -> Unit,
    val zones: List<PrivateZone> = emptyList(),
    val identity: ShareIdentity? = null,
)

// ---- what the ride sheet itself shows -------------------------------------------------------

/** What a ride avoids, in the order the one-line summary names it. */
internal enum class AvoidKind { MOTORWAYS, TOLLS, UNPAVED, UNPAVED_REMAINS, FERRIES, TOWNS, ZTL }

/**
 * The "avoid" choices that are on in [options]: a bike under 150 cc has motorways off by law. The engine cannot exclude unpaved
 * roads yet (#151): with [unpavedRemains] (the route still has unpaved stretches) "unpaved" says so instead of claiming none (#941).
 */
internal fun avoidedKinds(options: RouteOptions, unpavedRemains: Boolean = false): List<AvoidKind> = buildList {
    if (options.avoidHighways || options.noMotorways) add(AvoidKind.MOTORWAYS)
    if (options.avoidTolls) add(AvoidKind.TOLLS)
    if (options.unpaved == Unpaved.AVOID) add(if (unpavedRemains) AvoidKind.UNPAVED_REMAINS else AvoidKind.UNPAVED)
    if (options.avoidFerries) add(AvoidKind.FERRIES)
    if (options.avoidTowns) add(AvoidKind.TOWNS)
    if (options.avoidZtl) add(AvoidKind.ZTL)
}

/** "No motorways · no unpaved": the active avoid choices on one line. */
@Composable
internal fun optionsSummary(options: RouteOptions, unpavedRemains: Boolean = false): String {
    val kinds = avoidedKinds(options, unpavedRemains)
    if (kinds.isEmpty()) return stringResource(Res.string.ride_options_none)
    val parts = kinds.map { kind ->
        stringResource(
            when (kind) {
                AvoidKind.MOTORWAYS -> Res.string.ride_summary_no_motorways
                AvoidKind.TOLLS -> Res.string.ride_summary_no_tolls
                AvoidKind.UNPAVED -> Res.string.ride_summary_no_unpaved
                AvoidKind.UNPAVED_REMAINS -> Res.string.ride_summary_unpaved_remains
                AvoidKind.FERRIES -> Res.string.ride_summary_no_ferries
                AvoidKind.TOWNS -> Res.string.ride_summary_no_towns
                AvoidKind.ZTL -> Res.string.ride_summary_no_ztl
            },
        )
    }
    return parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
}

/** The three riding modes as chips; none is on while the switches were changed by hand ("Custom"). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RideModeChips(options: RouteOptions, enabled: Boolean, onPick: (RidingMode) -> Unit, onCustom: () -> Unit) {
    val modes = listOf(RidingMode.CURVY, RidingMode.FAST, RidingMode.BALANCED, RidingMode.TOURING)
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        modes.forEach { mode ->
            val label = stringResource(modeName(mode))
            Chip(label, selected = options.mode == mode && !options.custom, enabled = enabled) { onPick(mode) }
        }
        if (options.custom) Chip(stringResource(Res.string.route_custom), selected = true, enabled = enabled, onClick = onCustom)
    }
}

internal fun modeName(mode: RidingMode): StringResource = when (mode) {
    RidingMode.CURVY -> Res.string.route_mode_curvy
    RidingMode.FAST -> Res.string.route_mode_fast
    RidingMode.BALANCED -> Res.string.route_mode_balanced
    RidingMode.TOURING -> Res.string.route_mode_touring
}

@Composable
private fun Chip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (selected) colors.primary else Color.Transparent,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.heightIn(min = Touch.Min).selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
    ) {
        Box(Modifier.heightIn(min = Touch.Min).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The two rows under the chips: "Options" with what is avoided, "Things to know" with its count. */
@Composable
internal fun RideSummaryCard(optionsLine: String?, knowCount: Int, onOptions: () -> Unit, onKnow: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = Radius.Card, color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column {
            SummaryRow(AppIcons.Tune, colors.onSurfaceVariant, stringResource(Res.string.ride_options_row), optionsLine, null, onOptions)
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
            KnowRow(knowCount, onKnow)
        }
    }
}

/** The card of a recorded ride (#526): only "Things to know", its count as a badge. */
@Composable
internal fun KnowCard(knowCount: Int, onKnow: () -> Unit) {
    Surface(shape = Radius.Card, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        KnowRow(knowCount, onKnow)
    }
}

/** "Things to know": the count as a badge, or a calm line and no badge when there is nothing (#589). */
@Composable
private fun KnowRow(knowCount: Int, onKnow: () -> Unit) {
    SummaryRow(
        AppIcons.Warning,
        MaterialTheme.colorScheme.primary,
        stringResource(Res.string.know_row),
        if (knowCount == 0) stringResource(Res.string.know_row_none) else null,
        knowCount.takeIf { it > 0 },
        onKnow,
    )
}

@Composable
private fun SummaryRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, line: String?, badge: Int?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Glove).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (line != null) Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (badge != null) {
            Surface(shape = RoundedCornerShape(13.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                Text(
                    badge.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 26.dp).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Icon(AppIcons.Chevron, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

// ---- the sheet that holds the pages ---------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideSheetPages(env: RideSheetEnv) {
    val state = env.state
    val ride = env.ride
    var fineOpen by remember { mutableStateOf(false) }
    val page = state.sheetPage
    if (page != null) {
        ModalBottomSheet(onDismissRequest = { state.sheetPage = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                val parent = page.parent
                Row(
                    Modifier.fillMaxWidth().padding(start = if (parent != null) 8.dp else 24.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (parent != null) {
                        IconButton(onClick = { state.sheetPage = parent }, modifier = Modifier.size(Touch.Min)) {
                            Icon(AppIcons.Back, contentDescription = stringResource(Res.string.nav_back))
                        }
                    }
                    Text(
                        stringResource(page.title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).padding(horizontal = if (parent != null) 8.dp else 0.dp).semantics { heading() },
                    )
                    TextButton(onClick = { state.sheetPage = null }, modifier = Modifier.heightIn(min = Touch.Min)) {
                        Text(stringResource(Res.string.ride_options_done), style = MaterialTheme.typography.titleMedium)
                    }
                }
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    when (page) {
                        RidePage.OPTIONS -> OptionsPage(env) { fineOpen = true }
                        RidePage.KNOW -> KnowPage(env)
                        RidePage.DAYS -> DaysPage(env)
                        RidePage.FUEL_TOLLS -> {
                            FuelSection(state, env.routeActions, env.bike, env.fuelCost)
                            io.github.nanunic9379.rideplan.route.TollEstimateSection(ride, env.tollEstimate, env.onTollEstimate, env.tollRates)
                        }
                        RidePage.SAVED -> env.saved()
                    }
                }
            }
        }
    }
    val actions = env.routeActions
    if (fineOpen && actions != null) {
        RouteSettingsSheet(
            ride = ride,
            title = env.title,
            applied = state.options,
            presets = state.presets,
            bike = env.bike,
            bikes = env.bikes,
            onApply = { options, bikeId, makeDefault ->
                fineOpen = false
                actions.applyRideSettings(options, bikeId, makeDefault)
            },
            onSavePreset = actions.savePreset,
            onDeletePreset = actions.deletePreset,
            onDismiss = { fineOpen = false },
            fineTuning = true,
        )
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
}

// ---- options --------------------------------------------------------------------------------

@Composable
private fun OptionsPage(env: RideSheetEnv, onCustom: () -> Unit) {
    val state = env.state
    val ride = env.ride
    val actions = env.routeActions
    val options = state.options
    val canRoute = actions != null && ride.routable && state.route !is RouteState.NotCovered
    if (actions != null && canRoute) {
        fun applyOptions(next: RouteOptions) = actions.applyRideSettings(next, ride.bikeId, false)
        val locked = env.bike?.avoidsMotorways == true
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle(stringResource(Res.string.ride_how_to_ride))
            ModeTiles(options, enabled = !env.busy, onPick = { mode -> applyOptions(mode.optionsKeeping(options)) }, onCustom = onCustom)
        }
        Column {
            SectionTitle(stringResource(Res.string.route_avoid))
            // Towns stay in the fine tuning: it is a best-effort preference, not a plain "avoid".
            listOf(AvoidKind.MOTORWAYS, AvoidKind.TOLLS, AvoidKind.UNPAVED, AvoidKind.ZTL, AvoidKind.FERRIES).forEach { kind ->
                val isLast = kind == AvoidKind.FERRIES
                when (kind) {
                    AvoidKind.MOTORWAYS -> OptionSwitch(
                        stringResource(Res.string.route_avoid_motorways),
                        checked = options.avoidHighways || locked || options.noMotorways,
                        enabled = !locked && !env.busy,
                        note = if (locked) stringResource(Res.string.route_bike_small) else null,
                        last = isLast,
                    ) { applyOptions(options.copy(avoidHighways = it)) }
                    AvoidKind.TOLLS -> OptionSwitch(stringResource(Res.string.route_avoid_tolls), options.avoidTolls, !env.busy, last = isLast) { applyOptions(options.copy(avoidTolls = it)) }
                    AvoidKind.UNPAVED -> OptionSwitch(stringResource(Res.string.route_avoid_unpaved), options.unpaved == Unpaved.AVOID, !env.busy, last = isLast) {
                        applyOptions(options.copy(unpaved = if (it) Unpaved.AVOID else Unpaved.ALLOW))
                    }
                    AvoidKind.FERRIES -> OptionSwitch(stringResource(Res.string.route_avoid_ferries), options.avoidFerries, !env.busy, last = isLast) { applyOptions(options.copy(avoidFerries = it)) }
                    AvoidKind.ZTL -> OptionSwitch(
                        stringResource(Res.string.route_avoid_ztl),
                        options.avoidZtl,
                        !env.busy,
                        note = stringResource(Res.string.route_avoid_ztl_sub),
                        last = isLast,
                    ) { applyOptions(options.copy(avoidZtl = it)) }
                    AvoidKind.TOWNS, AvoidKind.UNPAVED_REMAINS -> Unit
                }
            }
            Text(
                stringResource(Res.string.route_avoid_ztl_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
    val days = remember(ride) { if (Stages.active(ride)) Stages.split(ride).size.coerceAtLeast(1) else 1 }
    val toll = rememberTollEstimate(ride, env.tollRates)
    val showDays = ride.line.size >= 2
    val showFuel = actions != null && !ride.straightLines
    if (showDays || showFuel) {
        Column {
            SectionTitle(stringResource(Res.string.ride_long_rides))
            if (showDays) LinkRow(
                stringResource(Res.string.ride_days_stops),
                pluralStringResource(Res.plurals.ride_days_count, days, days),
                last = !showFuel,
            ) { state.sheetPage = RidePage.DAYS }
            if (showFuel) LinkRow(
                stringResource(Res.string.ride_fuel_tolls),
                toll?.takeIf { env.tollEstimate }?.let { stringResource(Res.string.ride_cost_about, moneyText(it.roundedCost, it.currency)) },
                last = true,
            ) { state.sheetPage = RidePage.FUEL_TOLLS }
        }
    }
}

@Composable
internal fun OptionSwitch(label: String, checked: Boolean, enabled: Boolean, note: String? = null, last: Boolean, onChange: (Boolean) -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Glove).toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
        if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun LinkRow(label: String, value: String?, last: Boolean, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Glove).clickable(role = Role.Button, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            if (value != null) {
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.7f, fill = false),
                )
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun DaysPage(env: RideSheetEnv) {
    val state = env.state
    val ride = env.ride
    val actions = env.routeActions
    RideDayRow(state)
    if (actions != null && ride.routable && state.route !is RouteState.NotCovered) {
        StopKindsRow(ride.stops, enabled = !env.busy, onToggle = actions.toggleStop)
        if (ride.stopsEditable) {
            Text(stringResource(Res.string.stop_edit_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    DaysSection(
        ride,
        enabled = !env.busy,
        fallbackName = env.fallbackName,
        onChange = { state.ride = it },
        share = env.shareFiles,
        zones = env.zones,
        identity = env.identity,
    )
}

// ---- the mode tiles -------------------------------------------------------------------------

/** 2x2 large tiles with a drawn road each: curves, fast, balanced, and "custom" for the fine tuning. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ModeTiles(options: RouteOptions, enabled: Boolean, onPick: (RidingMode) -> Unit, onCustom: () -> Unit) {
    val tiles = listOf(RideModeTile.CURVES, RideModeTile.FAST, RideModeTile.BALANCED, RideModeTile.TOURING, RideModeTile.CUSTOM)
    // At large text a tile is as wide as the sheet: a word like "Ausgewogen" never breaks.
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(if (largeText()) 1 else 2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile ->
                    val mode = tile.mode
                    val selected = if (mode != null) options.mode == mode && !options.custom else options.custom
                    ModeTile(
                        tile,
                        label = stringResource(if (mode != null) modeName(mode) else Res.string.route_custom),
                        selected = selected,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                    ) { if (mode != null) onPick(mode) else onCustom() }
                }
            }
        }
    }
}

/**
 * One tile: the drawn road of [tile] with its [label] on it, a 3 dp accent ring when [selected].
 * [compact]: the one-row version of the planner (56 dp), the same drawing cropped to fit.
 */
@Composable
internal fun ModeTile(
    tile: RideModeTile,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    compact: Boolean = false,
    role: Role = Role.RadioButton,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val look = tile.look(colors, dark)
    val shape = RoundedCornerShape(if (compact) 12.dp else 16.dp)
    Box(
        modifier
            .heightIn(min = if (compact) 56.dp else 92.dp)
            .clip(shape)
            .selectable(selected = selected, enabled = enabled, role = role, onClick = onClick),
    ) {
        Canvas(Modifier.matchParentSize()) { drawModeTileArt(tile, look, compact) }
        val align = Modifier.align(if (tile == RideModeTile.BALANCED) Alignment.TopStart else Alignment.BottomStart)
        ShrinkingLabel(
            label, look.label, selected,
            align.padding(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 6.dp else 8.dp),
            baseSize = if (compact) 13f else 16f,
        )
        // The selection ring is drawn over the art: a 3 dp border in the accent colour.
        Box(Modifier.matchParentSize().border(if (selected) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant), shape))
    }
}

/**
 * The picture of [tile] on the whole canvas: background and drawn road. Shared with the tour
 * mock-ups, which draw the same tiles in miniature.
 */
internal fun DrawScope.drawModeTileArt(tile: RideModeTile, look: TileLook, compact: Boolean) {
    drawRect(look.background)
    if (tile == RideModeTile.CUSTOM) {
        // The sliders sit on the right and are drawn whole: a wide tile cropped them (they stay fully in view at any shape).
        fitted(170f, 92f) { tile.draw(this, look) }
    } else {
        sliced(170f, 92f) { tile.draw(this, look) }
    }
}

/** One line that gets smaller (down to 9 sp) instead of being cut when the tile is narrow. */
@Composable
private fun ShrinkingLabel(label: String, color: Color, selected: Boolean, modifier: Modifier, baseSize: Float = 13f) {
    var size by remember(label, baseSize) { mutableStateOf(baseSize) }
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        fontSize = size.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && size > 9f) size -= 0.5f },
        modifier = modifier,
    )
}

/** Scales a [w] x [h] drawing to fit whole inside the canvas, on its right edge. */
private fun DrawScope.fitted(w: Float, h: Float, block: DrawScope.() -> Unit) {
    val factor = min(size.width / w, size.height / h)
    withTransform({
        translate(size.width - w * factor, (size.height - h * factor) / 2f)
        scale(factor, factor, pivot = Offset.Zero)
    }) { block() }
}

/** Scales a [w] x [h] drawing to cover the canvas, centred (or at [anchorX]), like an SVG `slice`. */
private fun DrawScope.sliced(w: Float, h: Float, anchorX: Float = 0.5f, block: DrawScope.() -> Unit) {
    val factor = max(size.width / w, size.height / h)
    val dx = (size.width - w * factor) * anchorX
    val dy = (size.height - h * factor) / 2f
    withTransform({
        translate(dx, dy)
        scale(factor, factor, pivot = Offset.Zero)
    }) { block() }
}

/** The four tiles of "How do you want to ride": a mode each, and the fine tuning. */
internal enum class RideModeTile(val mode: RidingMode?) {
    CURVES(RidingMode.CURVY),
    FAST(RidingMode.FAST),
    BALANCED(RidingMode.BALANCED),
    TOURING(RidingMode.TOURING),
    CUSTOM(null),
}

internal class TileLook(val background: Color, val road: Color, val mark: Color, val accent: Color, val label: Color)

internal fun RideModeTile.look(colors: androidx.compose.material3.ColorScheme, dark: Boolean): TileLook = when (this) {
    RideModeTile.CURVES -> TileLook(colors.primaryContainer, if (dark) Color(0xFF6B4A33) else Color.White, if (dark) Color(0xFFB07A55) else Color(0xFFE2A57A), colors.primary, colors.onPrimaryContainer)
    RideModeTile.FAST -> TileLook(colors.tertiaryContainer, if (dark) Color(0xFF3B4D56) else Color.White, if (dark) Color(0xFF6E8794) else Color(0xFFB9C7CF), colors.tertiary, colors.onTertiaryContainer)
    RideModeTile.BALANCED -> TileLook(if (dark) Color(0xFF2B3224) else Color(0xFFE6EBDF), if (dark) Color(0xFF4A5640) else Color.White, if (dark) Color(0xFF8FA578) else Color(0xFFA9BE92), if (dark) Color(0xFF3A4630) else Color(0xFFCFDABF), if (dark) Color(0xFFDDE8CF) else Color(0xFF1F2A14))
    RideModeTile.TOURING -> TileLook(if (dark) Color(0xFF332C22) else Color(0xFFF1E9DA), if (dark) Color(0xFF5A4E3C) else Color.White, if (dark) Color(0xFFA8916A) else Color(0xFFD2BE97), if (dark) Color(0xFF45392A) else Color(0xFFE3D5B8), if (dark) Color(0xFFEBDDC2) else Color(0xFF2B2013))
    RideModeTile.CUSTOM -> TileLook(colors.surfaceContainer, colors.outlineVariant, colors.outline, colors.surface, colors.onSurface)
}

private fun RideModeTile.draw(scope: DrawScope, look: TileLook) = with(scope) {
    when (this@draw) {
        // A winding road with a dashed centre line.
        RideModeTile.CURVES -> {
            val road = Path().apply {
                moveTo(-10f, 80f)
                cubicTo(30f, 80f, 20f, 52f, 55f, 50f)
                cubicTo(90f, 48f, 85f, 22f, 110f, 30f)
                cubicTo(135f, 38f, 140f, 60f, 180f, 14f)
            }
            drawPath(road, look.road, style = Stroke(14f, cap = StrokeCap.Round))
            drawPath(road, look.mark, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
        }
        // A straight road running to the horizon, with speed lines.
        RideModeTile.FAST -> {
            val road = Path().apply {
                moveTo(40f, 92f); lineTo(95f, 0f); lineTo(120f, 0f); lineTo(140f, 92f); close()
            }
            drawPath(road, look.road, style = Fill)
            drawLine(look.mark, Offset(90f, 92f), Offset(107f, 0f), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f)))
            for ((y, from, to) in listOf(Triple(30f, 10f, 36f), Triple(44f, 18f, 48f), Triple(58f, 6f, 28f))) {
                drawLine(look.mark, Offset(from, y), Offset(to, y), strokeWidth = 3f, cap = StrokeCap.Round)
            }
        }
        // Gentle hills with a quiet road in front and a tree.
        RideModeTile.BALANCED -> {
            val hills = Path().apply {
                moveTo(0f, 62f)
                cubicTo(40f, 40f, 70f, 46f, 100f, 56f)
                cubicTo(130f, 66f, 150f, 44f, 170f, 50f)
                lineTo(170f, 92f); lineTo(0f, 92f); close()
            }
            drawPath(hills, look.accent, style = Fill)
            val road = Path().apply {
                moveTo(0f, 76f)
                cubicTo(50f, 66f, 90f, 80f, 170f, 68f)
            }
            drawPath(road, look.road, style = Stroke(8f))
            drawCircle(look.mark, 6f, Offset(130f, 38f))
            drawLine(Color(0xFF8FA578), Offset(130f, 44f), Offset(130f, 52f), strokeWidth = 2f)
        }
        // A wide, gentle road with a dashed centre line and a luggage box.
        RideModeTile.TOURING -> {
            val road = Path().apply {
                moveTo(-10f, 70f)
                cubicTo(40f, 70f, 70f, 40f, 110f, 44f)
                cubicTo(140f, 47f, 160f, 30f, 180f, 26f)
            }
            drawPath(road, look.road, style = Stroke(16f, cap = StrokeCap.Round))
            drawPath(road, look.mark, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
            drawRoundRect(look.mark, Offset(118f, 14f), Size(28f, 18f), CornerRadius(4f, 4f))
        }
        // Three sliders.
        RideModeTile.CUSTOM -> {
            for ((y, x) in listOf(26f to 130f, 46f to 96f, 66f to 146f)) {
                drawLine(look.road, Offset(70f, y), Offset(158f, y), strokeWidth = 4f, cap = StrokeCap.Round)
                drawCircle(Color.White, 7f, Offset(x, y))
                drawCircle(look.mark, 7f, Offset(x, y), style = Stroke(2f))
            }
        }
    }
}

// ---- things to know -------------------------------------------------------------------------

@Composable
private fun KnowPage(env: RideSheetEnv) {
    val know = env.know
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (know.items.isEmpty()) {
            Text(stringResource(Res.string.know_none), style = MaterialTheme.typography.bodyLarge)
        }
        know.items.forEach { item -> KnowCard(item) }
    }
    if (know.clear.isNotEmpty()) {
        Text(
            stringResource(Res.string.know_clear, know.clear.joinToString(", ")),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // Where the road data came from, the detour the options cost, the surface: facts, not warnings.
    RideNotes(env.ride, env.state.route)
}

/** One warning: icon, one bold line, one muted line; a tap opens the full section under it. */
@Composable
internal fun KnowCard(item: KnowItem) {
    val colors = MaterialTheme.colorScheme
    var open by remember(item.key) { mutableStateOf(item.startsOpen) }
    val detail = item.detail
    Surface(shape = Radius.Card, color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
                    .then(
                        if (detail != null) Modifier.clickable(
                            onClickLabel = stringResource(if (open) Res.string.card_collapse else Res.string.card_expand),
                            role = Role.Button,
                        ) { open = !open } else Modifier,
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(item.icon, contentDescription = null, tint = item.tint, modifier = Modifier.padding(top = 2.dp).size(24.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (item.line != null) Text(item.line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
                if (detail != null) {
                    Icon(AppIcons.Chevron, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp).size(18.dp).rotate(if (open) 90f else 0f))
                }
            }
            if (detail != null) Reveal(open) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { detail() }
            }
        }
    }
}
