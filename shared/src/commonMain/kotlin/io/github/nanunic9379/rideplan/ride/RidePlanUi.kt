package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.personal.distanceNumber
import io.github.nanunic9379.rideplan.personal.is24HourClock
import io.github.nanunic9379.rideplan.personal.temperatureText
import io.github.nanunic9379.rideplan.route.hasPrice
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.TabularFigures
import kotlin.math.abs
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.personal.distanceUnit
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.day_on_road
import io.github.nanunic9379.rideplan.resources.ride_plan_add
import io.github.nanunic9379.rideplan.resources.ride_plan_move_none
import io.github.nanunic9379.rideplan.resources.ride_plan_move_title
import io.github.nanunic9379.rideplan.resources.ride_plan_day_arrive
import io.github.nanunic9379.rideplan.resources.ride_plan_day_sunset
import io.github.nanunic9379.rideplan.resources.ride_plan_day_why_title
import io.github.nanunic9379.rideplan.resources.ride_plan_reason_balanced
import io.github.nanunic9379.rideplan.resources.ride_plan_reason_cold
import io.github.nanunic9379.rideplan.resources.ride_plan_reason_daylight
import io.github.nanunic9379.rideplan.resources.ride_plan_reason_fuel
import io.github.nanunic9379.rideplan.resources.ride_plan_reason_fuel_next
import io.github.nanunic9379.rideplan.resources.ride_plan_reason_fuel_station
import io.github.nanunic9379.rideplan.resources.ride_plan_reason_pace_faster
import io.github.nanunic9379.rideplan.resources.ride_plan_reason_pace_slower
import io.github.nanunic9379.rideplan.resources.ride_plan_shift_cold_end
import io.github.nanunic9379.rideplan.resources.ride_plan_shift_cold_kept
import io.github.nanunic9379.rideplan.resources.ride_plan_shift_cold_later
import io.github.nanunic9379.rideplan.resources.ride_plan_shift_fuel_earlier
import io.github.nanunic9379.rideplan.resources.ride_plan_stop_row_free
import io.github.nanunic9379.rideplan.resources.ride_plan_stop_meta_free
import io.github.nanunic9379.rideplan.resources.ride_plan_stop_meta_day_free
import io.github.nanunic9379.rideplan.resources.ride_plan_why_price_none
import io.github.nanunic9379.rideplan.resources.ride_plan_why_price_some
import io.github.nanunic9379.rideplan.resources.ride_plan_why_price_unknown
import io.github.nanunic9379.rideplan.resources.ride_plan_day_header
import io.github.nanunic9379.rideplan.resources.ride_plan_days_body
import io.github.nanunic9379.rideplan.resources.ride_plan_days_body_plain
import io.github.nanunic9379.rideplan.resources.ride_plan_days_title
import io.github.nanunic9379.rideplan.resources.ride_plan_day_no_fuel
import io.github.nanunic9379.rideplan.resources.ride_plan_footer_days
import io.github.nanunic9379.rideplan.resources.ride_plan_go_day
import io.github.nanunic9379.rideplan.resources.ride_plan_day_done
import io.github.nanunic9379.rideplan.resources.ride_plan_day_after
import io.github.nanunic9379.rideplan.resources.ride_plan_footer_one
import io.github.nanunic9379.rideplan.resources.ride_plan_fuel_body
import io.github.nanunic9379.rideplan.resources.ride_plan_fuel_title
import io.github.nanunic9379.rideplan.resources.ride_plan_gap
import io.github.nanunic9379.rideplan.resources.ride_plan_no_station
import io.github.nanunic9379.rideplan.resources.ride_plan_not_now
import io.github.nanunic9379.rideplan.resources.ride_plan_nothing_added
import io.github.nanunic9379.rideplan.resources.ride_plan_other_name
import io.github.nanunic9379.rideplan.resources.ride_plan_price_unit
import io.github.nanunic9379.rideplan.resources.ride_plan_others
import io.github.nanunic9379.rideplan.resources.ride_plan_remove
import io.github.nanunic9379.rideplan.resources.ride_plan_reserve_at
import io.github.nanunic9379.rideplan.resources.ride_plan_see
import io.github.nanunic9379.rideplan.resources.ride_plan_stop_meta
import io.github.nanunic9379.rideplan.resources.ride_plan_stop_meta_day
import io.github.nanunic9379.rideplan.resources.ride_plan_stop_own
import io.github.nanunic9379.rideplan.resources.ride_plan_stop_row
import io.github.nanunic9379.rideplan.resources.ride_plan_stop_title
import io.github.nanunic9379.rideplan.resources.ride_plan_summary
import io.github.nanunic9379.rideplan.resources.ride_plan_title
import io.github.nanunic9379.rideplan.resources.ride_plan_use
import io.github.nanunic9379.rideplan.resources.ride_plan_why_price_earlier
import io.github.nanunic9379.rideplan.resources.ride_plan_why_price_many
import io.github.nanunic9379.rideplan.resources.ride_plan_why_price_one
import io.github.nanunic9379.rideplan.resources.ride_plan_why_reserve
import io.github.nanunic9379.rideplan.resources.ride_plan_why_route_off
import io.github.nanunic9379.rideplan.resources.ride_plan_why_route_on
import io.github.nanunic9379.rideplan.resources.ride_plan_why_title
import io.github.nanunic9379.rideplan.route.FuelStopPlan
import io.github.nanunic9379.rideplan.route.FuelStopWhy
import io.github.nanunic9379.rideplan.route.PricedStation
import io.github.nanunic9379.rideplan.route.RidePlan
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the route preview needs for the Ride plan card: the plan, the days line, and what the three buttons do. */
class RidePlanInput(
    val plan: RidePlan,
    val proposal: SplitProposal?,
    /** Null when there is nothing to add or the stops cannot be edited. */
    val onAdd: (() -> Unit)?,
    val onSee: () -> Unit,
    val onNotNow: () -> Unit,
)

/** The amber of the fuel stop letters: the same on the map, in the card and in the sheets. */
internal val FuelLetterColor = Color(0xFFFFD27A)
internal val FuelLetterInk = Color(0xFF241A12)

/** "km 238": the kilometre as the day sees it (counted from the start of the day), with the unit of the app. */
@Composable
internal fun planKm(km: Double): String = distanceUnit() + "\u00A0" + distanceNumber(km.coerceAtLeast(0.0))

/** The day's riding time in whole half hours, as the card says it ("about 5 h"). */
@Composable
private fun roundedHours(seconds: Double): String = durationText(((seconds / 1800.0).roundToInt().coerceAtLeast(1)) * 1800.0)

/** A stop's km from the start of its day. */
private fun FuelStopPlan.dayKm(km: Double = this.km): Double = km - dayStartKm

@Composable
private fun priceLine(p: PricedStation): String = stringResource(Res.string.ride_plan_price_unit, priceText(p.price.perLitre))

/** The rounded amber letter of a fuel stop: A, B, C. */
@Composable
internal fun LetterBadge(letter: Char, size: Dp = 24.dp) {
    Box(Modifier.size(size).background(FuelLetterColor, Radius.Tag), contentAlignment = Alignment.Center) {
        Text(letter.toString(), color = FuelLetterInk, fontWeight = FontWeight.Bold, fontSize = (size.value / 2).sp)
    }
}

/**
 * The "No station between km 230 and 280: fill up at km 214, Lucera." lines: a stop that had to move earlier, and the
 * windows with no station at all; only of [day] when given. Empty when the plan has none.
 */
@Composable
private fun noStationLines(plan: RidePlan, day: Int? = null): List<String> {
    val moved = plan.stops.filter { it.why == FuelStopWhy.MOVED_EARLIER && (day == null || it.day == day) }.map { s ->
        stringResource(Res.string.ride_plan_no_station, planKm(s.dayKm(s.windowFromKm)), distanceNumber(s.dayKm(s.reserveKm)), planKm(s.dayKm()), stationName(s.station))
    }
    val gaps = plan.gaps.filter { day == null || it.day == day }.map { g ->
        val start = plan.days.firstOrNull { it.day == g.day }?.startKm ?: 0.0
        stringResource(Res.string.ride_plan_gap, planKm(g.fromKm - start), distanceNumber(g.toKm - start))
    }
    return moved + gaps
}

/**
 * The Ride plan card of the route preview: what the ride needs and what is suggested for it. One item for each part
 * ([days] first when the ride is long for one day, then the fuel line); never two cards. Nothing is added until the
 * rider taps "Add to the ride" ([onAdd], null when the stops cannot be edited).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RidePlanCard(
    plan: RidePlan,
    onAdd: (() -> Unit)?,
    onSee: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
    /** "Long for one day": the days line, above the fuel line. Null when the ride fits one day. */
    proposal: SplitProposal? = null,
) {
    if (!plan.needed && proposal == null) return
    val fuelLine = plan.needed
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.surfaceContainerHigh, shape = Radius.Card, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(Res.string.ride_plan_title), style = MaterialTheme.typography.titleSmall, color = scheme.primary, modifier = Modifier.semantics { heading() })
            if (proposal != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    Icon(AppIcons.Calendar, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(Res.string.ride_plan_days_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            pluralStringResource(if (proposal.endsInLight) Res.plurals.ride_plan_days_body else Res.plurals.ride_plan_days_body_plain, proposal.days, durationText(proposal.ridingSeconds), proposal.days, roundedHours(proposal.daySeconds)),
                            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (fuelLine) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Icon(AppIcons.Fuel, contentDescription = null, tint = scheme.tertiary, modifier = Modifier.size(22.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(Res.string.ride_plan_fuel_title), style = MaterialTheme.typography.titleSmall)
                    val count = plan.suggested.size
                    if (count > 0) {
                        Text(
                            pluralStringResource(Res.plurals.ride_plan_fuel_body, count, distanceText(plan.legKm), count),
                            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                        )
                    }
                    noStationLines(plan).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onAdd != null) {
                    Button(onClick = onAdd, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.ride_plan_add)) }
                }
                if (plan.stops.isNotEmpty() || proposal != null) {
                    FilledTonalButton(onClick = onSee, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.ride_plan_see)) }
                }
                TextButton(onClick = onNotNow, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.ride_plan_not_now)) }
            }
            Text(stringResource(Res.string.ride_plan_nothing_added), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

/** "See the plan": the days with their fuel stops. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RidePlanSheet(
    plan: RidePlan,
    onAdd: (() -> Unit)?,
    onOpenStop: (Int) -> Unit,
    onDismiss: () -> Unit,
    onNotNow: () -> Unit,
    onGoDay: ((Int) -> Unit)? = null,
    days: PlanDaysInput? = null,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        RidePlanSheetBody(plan, onAdd, onOpenStop, onNotNow, onGoDay, days)
    }
}

@Composable
internal fun RidePlanSheetBody(plan: RidePlan, onAdd: (() -> Unit)?, onOpenStop: (Int) -> Unit, onNotNow: () -> Unit, onGoDay: ((Int) -> Unit)? = null, days: PlanDaysInput? = null, initiallyOpen: Int? = null) {
    val scheme = MaterialTheme.colorScheme
    var openDay by remember { mutableStateOf(initiallyOpen) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(Res.string.ride_plan_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
            Text(pluralStringResource(Res.plurals.ride_plan_summary, plan.stops.size, plan.stops.size), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val several = plan.days.size > 1
            for (day in plan.days) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val planned = days?.planned?.days?.firstOrNull { it.day == day.day }
                    val state = if (days != null && days.dayByDay) DayProgress.stateOf(day.day, days.daysDone, days.planned.days.size) else null
                    if (planned != null && several) {
                        PlanDayRow(planned, open = openDay == day.day, state = state, onClick = {
                            openDay = if (openDay == day.day) null else day.day
                            days?.onShowDay?.invoke(day.day)
                        })
                        if (openDay == day.day && !planned.last) PlanDayDetail(planned, days.planned, days.onMove)
                    } else if (several) {
                        Text(
                            stringResource(Res.string.ride_plan_day_header, day.day, distanceText(day.endKm - day.startKm), durationText(day.seconds)),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    val stops = plan.stopsOfDay(day.day)
                    val missing = if (several) noStationLines(plan, day.day) else emptyList()
                    if (stops.isEmpty() && missing.isEmpty() && several) {
                        Text(stringResource(Res.string.ride_plan_day_no_fuel), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                    stops.forEach { s -> StopRow(s) { onOpenStop(s.slot) } }
                    // Under its day: the km are counted from its start (#1008).
                    missing.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
                    if (onGoDay != null && (state == null || state == DayProgress.State.NEXT)) {
                        FilledTonalButton(onClick = { onGoDay(day.day) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                            Text(stringResource(Res.string.ride_plan_go_day, day.day))
                        }
                    }
                }
            }
            if (!several) noStationLines(plan).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
        }
        Text(
            stringResource(if (plan.days.size > 1) Res.string.ride_plan_footer_days else Res.string.ride_plan_footer_one),
            style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onAdd != null) {
                Button(onClick = onAdd, modifier = Modifier.weight(1f).heightIn(min = Touch.Min)) { Text(stringResource(Res.string.ride_plan_add)) }
            }
            OutlinedButton(onClick = onNotNow, modifier = Modifier.weight(1f).heightIn(min = Touch.Min)) { Text(stringResource(Res.string.ride_plan_not_now)) }
        }
    }
}

@Composable
private fun StopRow(s: FuelStopPlan, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, color = scheme.surfaceContainerLowest, shape = Radius.Card,
        border = BorderStroke(1.dp, scheme.outlineVariant), modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            LetterBadge(s.letter)
            Column(Modifier.weight(1f)) {
                Text(
                    if (s.station.hasPrice) stringResource(Res.string.ride_plan_stop_row, stationName(s.station), planKm(s.dayKm()), priceText(s.station.price.perLitre))
                    else stringResource(Res.string.ride_plan_stop_row_free, stationName(s.station), planKm(s.dayKm())),
                    style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (s.kept) stringResource(Res.string.ride_plan_stop_own) else stringResource(Res.string.ride_plan_reserve_at, planKm(s.dayKm(s.reserveKm))),
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Tap a fuel stop: why here, the other stations of the window with "Use", and "Remove this stop". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FuelStopSheet(
    stop: FuelStopPlan,
    days: Int,
    onUse: (PricedStation) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        FuelStopDetail(stop, days, onUse, onRemove)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FuelStopDetail(stop: FuelStopPlan, days: Int, onUse: (PricedStation) -> Unit, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val s = stop.station
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(Res.string.ride_plan_stop_title, stop.letter.toString(), stationName(s)),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() },
        )
        Text(
            when {
                !s.hasPrice && days > 1 -> stringResource(Res.string.ride_plan_stop_meta_day_free, stop.day, planKm(stop.dayKm()))
                !s.hasPrice -> stringResource(Res.string.ride_plan_stop_meta_free, planKm(stop.dayKm()))
                days > 1 -> stringResource(Res.string.ride_plan_stop_meta_day, stop.day, planKm(stop.dayKm()), priceText(s.price.perLitre))
                else -> stringResource(Res.string.ride_plan_stop_meta, planKm(stop.dayKm()), priceText(s.price.perLitre))
            },
            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
        )
        Text(stringResource(Res.string.ride_plan_why_title), style = MaterialTheme.typography.titleSmall, color = scheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (stop.kept) {
                Text(stringResource(Res.string.ride_plan_stop_own), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    stringResource(Res.string.ride_plan_why_reserve, planKm(stop.dayKm(stop.reserveKm)), distanceText(stop.beforeReserveKm)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val from = planKm(stop.dayKm(stop.windowFromKm))
                val to = distanceNumber(stop.dayKm(stop.reserveKm))
                Text(
                    when {
                        stop.why == FuelStopWhy.MOVED_EARLIER -> stringResource(Res.string.ride_plan_why_price_earlier, from, to)
                        !s.hasPrice && stop.choices.none { it.hasPrice || it.km > s.km } -> stringResource(Res.string.ride_plan_why_price_none, from, to)
                        !s.hasPrice -> stringResource(Res.string.ride_plan_why_price_unknown)
                        stop.choices.any { !it.hasPrice } -> stringResource(Res.string.ride_plan_why_price_some, from, to)
                        stop.choices.size <= 1 -> stringResource(Res.string.ride_plan_why_price_one, from, to)
                        else -> pluralStringResource(Res.plurals.ride_plan_why_price_many, stop.choices.size, stop.choices.size, from, to)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val off = s.station.offKm
            Text(
                if (off < 0.05) stringResource(Res.string.ride_plan_why_route_on)
                else stringResource(Res.string.ride_plan_why_route_off, distanceText(off), distanceText(s.detourKm)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val others = stop.choices.filter { it.price.id != s.price.id }
        if (others.isNotEmpty() && !stop.kept) {
            Text(stringResource(Res.string.ride_plan_others), style = MaterialTheme.typography.titleSmall, color = scheme.primary)
            others.forEach { o ->
                Surface(color = scheme.surfaceContainerHigh, shape = Radius.Card, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.ride_plan_other_name, stationName(o), planKm(stop.dayKm(o.km))), style = MaterialTheme.typography.bodyMedium)
                            if (o.hasPrice) Text(priceLine(o), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                        FilledTonalButton(onClick = { onUse(o) }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.ride_plan_use)) }
                    }
                }
            }
        }
        if (!stop.kept) {
            TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.ride_plan_remove)) }
        }
    }
}

/** What the plan sheet needs for the days: the days with their reasons, and what "Move the end" does. */
class PlanDaysInput(
    val planned: PlannedDays,
    /** Days done so far (#821) and whether the ride goes day by day: only the next day has "Go day N". */
    val daysDone: Int = 0,
    val dayByDay: Boolean = false,
    /** A day row was tapped: show that day's road on the map; never starts navigation. */
    val onShowDay: (Int) -> Unit = {},
    val onMove: (day: Int, to: DayMoves.Candidate) -> Unit,
)

/** A place of a day: its name, else the stop number, else where on the road. */
@Composable
private fun placeText(p: PlanPlace): String =
    p.name ?: p.tag?.let { stopTagText(it) } ?: stringResource(Res.string.day_on_road, planKm(p.km))

/** "405 km · 5 h 16 · arrive 15:30 · sunset 17:02": the day's figures with the rider's pace. */
@Composable
private fun dayFigures(d: PlanDay): String {
    val h24 = is24HourClock()
    return listOfNotNull(
        distanceText(d.km),
        durationText(d.seconds),
        d.arriveMinutes?.let { stringResource(Res.string.ride_plan_day_arrive, StopPlan.timeText(it, h24)) },
        d.sunsetMinutes?.let { stringResource(Res.string.ride_plan_day_sunset, StopPlan.timeText(it, h24)) },
    ).joinToString(" · ")
}

/** One day of the plan: its number, where it goes and its figures; a day that ends before the finish opens its reasons. */
@Composable
internal fun PlanDayRow(d: PlanDay, open: Boolean, onClick: () -> Unit, state: DayProgress.State? = null) {
    val scheme = MaterialTheme.colorScheme
    // Every day can be looked at (#821), also one that cannot be started yet.
    val modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min).clickable(role = Role.Button, onClick = onClick)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).background(scheme.onSurface, Radius.Tag), contentAlignment = Alignment.Center) {
            if (state == DayProgress.State.DONE) Icon(AppIcons.Check, contentDescription = null, tint = scheme.surface, modifier = Modifier.size(16.dp))
            else Text("${d.day}", color = scheme.surface, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Column(Modifier.weight(1f)) {
            Text("${placeText(d.from)} \u2192 ${placeText(d.to)}", style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val figures = when (state) {
                DayProgress.State.DONE -> "${distanceText(d.km)} · ${stringResource(Res.string.ride_plan_day_done)}"
                DayProgress.State.LATER -> "${distanceText(d.km)} · ${durationText(d.seconds)} · ${stringResource(Res.string.ride_plan_day_after, d.day - 1)}"
                else -> dayFigures(d)
            }
            Text(figures, style = MaterialTheme.typography.bodySmall.merge(TabularFigures), color = scheme.onSurfaceVariant)
        }
        if (!d.last) Icon(AppIcons.Chevron, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** Why a day ends where it does and where the end can move: the reasons of the layers and the nearby towns and stops. */
@Composable
internal fun PlanDayDetail(d: PlanDay, planned: PlannedDays, onMove: (Int, DayMoves.Candidate) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val reasons = d.reason?.let { planReasonLines(it, planned) }.orEmpty().ifEmpty { listOf(AppIcons.Route to stringResource(Res.string.ride_plan_reason_balanced)) }
    Column(Modifier.padding(start = 34.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.ride_plan_day_why_title), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
        reasons.forEach { (icon, text) ->
            Row(verticalAlignment = Alignment.Top) {
                Icon(icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                Spacer(Modifier.width(10.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
        Text(stringResource(Res.string.ride_plan_move_title), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
        if (d.moves.isEmpty()) {
            Text(stringResource(Res.string.ride_plan_move_none), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        } else {
            val labels = d.moves.map { moveLabel(it) }
            ChoiceGrid(labels, d.moves.indexOfFirst { it.current }, minCellHeight = Touch.Min, onSelect = { i -> if (!d.moves[i].current) onMove(d.day, d.moves[i]) })
        }
    }
}

/** "Albergo Sole, Foggia · km 405": a candidate end. */
@Composable
private fun moveLabel(c: DayMoves.Candidate): String {
    val name = c.name?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }
    val place = when {
        name != null && c.town != null && !name.contains(c.town, ignoreCase = true) -> "$name, ${c.town}"
        name != null -> name
        c.town != null -> c.town
        c.tag != null -> stopTagText(c.tag)
        else -> stringResource(Res.string.day_on_road, planKm(c.km))
    }
    return "${place.take(28)} \u00B7 ${planKm(c.km)}"
}

/** The reasons of a day end in plain words, one line each with the icon of its layer; the shifts of the fuel and cold layers say what they moved. */
@Composable
internal fun planReasonLines(reason: DayEndReason, planned: PlannedDays): List<Pair<ImageVector, String>> {
    val h24 = is24HourClock()
    val shifts = reason.shifts
    return buildList {
        reason.daylight?.let { d ->
            add(
                AppIcons.Sun to stringResource(
                    Res.string.ride_plan_reason_daylight,
                    StopPlan.timeText(d.arriveMinutes, h24), StopPlan.timeText(d.sunsetMinutes, h24),
                    durationText(d.marginMinutes * 60.0), durationText(d.minMarginMinutes * 60.0),
                ),
            )
        }
        shifts.filterIsInstance<ShiftNote.FuelMovedEarlier>().forEach { n ->
            add(AppIcons.Fuel to stringResource(Res.string.ride_plan_shift_fuel_earlier, planKm(n.fromKm), planKm(n.toKm), planKm(n.reserveKm)))
        }
        reason.fuel?.let { f ->
            val line = stringResource(
                Res.string.ride_plan_reason_fuel,
                distanceText(f.reserveBeforeEndKm), f.fillName ?: stringResource(Res.string.ride_plan_reason_fuel_station), planKm(f.fillKm),
            )
            val next = f.nextFuelKm?.let { " " + stringResource(Res.string.ride_plan_reason_fuel_next, distanceText(it)) }.orEmpty()
            add(AppIcons.Fuel to line + next)
        }
        val coldNotes = shifts.filter { it is ShiftNote.ColdStartLater || it is ShiftNote.ColdEndMoved || it is ShiftNote.ColdKept }
        coldNotes.forEach { n ->
            when (n) {
                is ShiftNote.ColdStartLater -> add(
                    AppIcons.Snowflake to stringResource(
                        Res.string.ride_plan_shift_cold_later,
                        temperatureText(n.tempC), StopPlan.timeText(n.forecastMinutes, h24), distanceText(n.coldKmAfterStart), n.nextDay,
                        durationText(n.delayMinutes * 60.0), StopPlan.timeText(n.newStartMinutes, h24),
                    ),
                )
                is ShiftNote.ColdEndMoved -> add(
                    AppIcons.Snowflake to stringResource(
                        Res.string.ride_plan_shift_cold_end,
                        temperatureText(n.tempC), StopPlan.timeText(n.forecastMinutes, h24), distanceText(n.coldKmAfterStart), n.nextDay,
                        planKm(n.fromKm), planKm(n.toKm),
                    ),
                )
                is ShiftNote.ColdKept -> add(
                    AppIcons.Snowflake to stringResource(
                        Res.string.ride_plan_shift_cold_kept,
                        temperatureText(n.tempC), StopPlan.timeText(n.forecastMinutes, h24), distanceText(n.coldKmAfterStart), n.nextDay,
                    ),
                )
                else -> Unit
            }
        }
        if (coldNotes.isEmpty()) reason.cold?.let { c ->
            val name = planned.ride.stops.getOrNull(c.stop)?.name?.substringBefore(',') ?: stopTagText(stopTags(planned.ride.stops).getOrNull(c.stop) ?: StopTag(c.stop + 1, null))
            add(
                AppIcons.Snowflake to stringResource(
                    Res.string.ride_plan_reason_cold,
                    name, c.nextDay, distanceText(c.kmAfterStart), c.reachMinutes?.let { StopPlan.timeText(it, h24) } ?: "\u2013",
                    temperatureText(c.tempC), StopPlan.timeText(c.forecastMinutes, h24),
                ),
            )
        }
        reason.pace?.let { p ->
            add(
                AppIcons.Timer to stringResource(
                    if (p.percent > 0) Res.string.ride_plan_reason_pace_slower else Res.string.ride_plan_reason_pace_faster,
                    "${abs(p.percent)} %", durationText(p.seconds), durationText(p.mapSeconds),
                ),
            )
        }
    }
}
