package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import io.github.nanunic9379.rideplan.personal.formatMoney
import io.github.nanunic9379.rideplan.personal.LocalFuelUnits
import io.github.nanunic9379.rideplan.personal.decimalComma
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.parseDecimal
import io.github.nanunic9379.rideplan.resources.fuel_estimate
import io.github.nanunic9379.rideplan.resources.fuel_estimate_cost
import io.github.nanunic9379.rideplan.resources.fuel_estimate_hide
import io.github.nanunic9379.rideplan.resources.fuel_estimate_no_data
import io.github.nanunic9379.rideplan.resources.fuel_estimate_show
import io.github.nanunic9379.rideplan.resources.fuel_price_label
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.fuel_hide
import io.github.nanunic9379.rideplan.resources.fuel_longest
import io.github.nanunic9379.rideplan.resources.fuel_no_range
import io.github.nanunic9379.rideplan.resources.fuel_none
import io.github.nanunic9379.rideplan.resources.fuel_over_range
import io.github.nanunic9379.rideplan.resources.fuel_refuel_here
import io.github.nanunic9379.rideplan.resources.fuel_show
import io.github.nanunic9379.rideplan.resources.fuel_station
import io.github.nanunic9379.rideplan.resources.fuel_stretch
import io.github.nanunic9379.rideplan.resources.fuel_title
import io.github.nanunic9379.rideplan.resources.fuel_unknown
import io.github.nanunic9379.rideplan.resources.fuel_within_range
import io.github.nanunic9379.rideplan.route.Countries
import io.github.nanunic9379.rideplan.route.FuelAlong
import io.github.nanunic9379.rideplan.route.PriceBook
import io.github.nanunic9379.rideplan.route.FuelRange
import io.github.nanunic9379.rideplan.route.PriceBooks
import io.github.nanunic9379.rideplan.route.RideFuelPrice
import io.github.nanunic9379.rideplan.route.priceDateText
import io.github.nanunic9379.rideplan.resources.fuel_price_auto
import io.github.nanunic9379.rideplan.route.FuelReport
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.withRefuelStop
import io.github.nanunic9379.rideplan.ui.Reveal
import io.github.nanunic9379.rideplan.ui.RevealOf
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the ride sheet knows about fuel along the ride. */
internal sealed interface FuelView {
    data object Loading : FuelView

    /** No station list on the phone for part of the ride: nothing is said about fuel. */
    data object Unknown : FuelView

    data class Ready(val report: FuelReport) : FuelView
}

/**
 * Fuel along the ride (#7), in the ride sheet: the longest stretch without a station, a warning
 * when it is longer than the bike's range (only if the rider entered tank and consumption), and
 * the stations near the road with "Refuel here". Only rides with a real road.
 */
@Composable
internal fun FuelSection(state: RideScreenState, actions: RouteActions?, bike: Bike?, cost: FuelCostSettings? = null) {
    val ride = state.ride ?: return
    val load = actions?.fuelStations ?: return
    if (ride.straightLines || state.plan != null) return
    val line = ride.line
    val totalKm = ride.lengthKm
    val view = rememberFuelView(ride, load)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // The fuel section opens in place once it is known instead of pushing the sheet at once (#463).
    RevealOf(view.takeIf { it != FuelView.Loading }) { v -> when (v) {
        FuelView.Loading -> Unit
        FuelView.Unknown -> Text(stringResource(Res.string.fuel_unknown), style = MaterialTheme.typography.bodyMedium, color = muted)
        is FuelView.Ready -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val report = v.report
            val range = FuelRange.usableKm(bike)
            val over = FuelRange.overRange(report, bike)
            val warn = MaterialTheme.colorScheme.error
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Fuel, contentDescription = null, tint = if (over.isNotEmpty()) warn else muted, modifier = Modifier.size(20.dp))
                Text(stringResource(Res.string.fuel_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            }
            if (cost != null) FuelEstimateRow(line, totalKm, bike, cost)
            if (cost?.cheapFuel == true) {
                // The cheapest stop by station prices (#743): only when it saves at least 1 EUR.
                val cheap = rememberCheapFuel(ride, bike, true, load, actions.stationPrices)
                val canAdd = ride.stopsEditable && state.route == RouteState.Idle
                CheapFuelSection(cheap, if (canAdd) ({ s ->
                    val fresh = ride.withRefuelStop(s)
                    if (fresh !== ride) {
                        state.stopsEdited = true
                        actions.editStops(fresh)
                    }
                }) else null)
            }
            if (report.stations.isEmpty()) {
                Text(stringResource(Res.string.fuel_none), style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                stringResource(Res.string.fuel_longest, distanceText(report.longest.km)),
                style = MaterialTheme.typography.bodyLarge,
                color = if (over.isNotEmpty()) warn else MaterialTheme.colorScheme.onSurface,
            )
            when {
                range == null -> Text(stringResource(Res.string.fuel_no_range), style = MaterialTheme.typography.bodyMedium, color = muted)
                over.isEmpty() -> Text(stringResource(Res.string.fuel_within_range, distanceText(range)), style = MaterialTheme.typography.bodyMedium, color = muted)
                else -> {
                    Text(stringResource(Res.string.fuel_over_range, distanceText(range)), style = MaterialTheme.typography.bodyMedium, color = warn)
                    over.forEach { s ->
                        Text(stringResource(Res.string.fuel_stretch, distanceText(s.fromKm), distanceText(s.toKm)), style = MaterialTheme.typography.bodyMedium, color = warn)
                    }
                }
            }
            if (report.stations.isNotEmpty()) {
                var open by remember(line) { mutableStateOf(false) }
                TextButton(onClick = { open = !open }, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(if (open) stringResource(Res.string.fuel_hide) else pluralStringResource(Res.plurals.fuel_show, report.stations.size, report.stations.size))
                }
                Reveal(open) { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val canEdit = ride.stopsEditable && state.route == RouteState.Idle
                    report.stations.forEach { s ->
                        StationRow(s, isStop = ride.stops.any { distanceKm(it.point, s.station.point) < 0.03 }, onRefuel = if (canEdit) ({
                            val fresh = ride.withRefuelStop(s)
                            if (fresh !== ride) {
                                state.stopsEdited = true
                                actions.editStops(fresh)
                            }
                        }) else null)
                    }
                } }
            }
        }
    } }
}

/** The fuel report of [ride]'s road, read off the main thread; [FuelView.Loading] until it is known. */
@Composable
internal fun rememberFuelView(ride: Ride, load: suspend (List<LatLon>) -> List<io.github.nanunic9379.rideplan.route.FuelStation>?): FuelView {
    val line = ride.line
    val totalKm = ride.lengthKm
    val view by produceState<FuelView>(FuelView.Loading, line, totalKm) {
        // Not the stations of the road before while the ones of this one are read.
        value = FuelView.Loading
        value = try {
            val stations = load(line)
            if (stations == null) FuelView.Unknown
            else FuelView.Ready(withContext(Dispatchers.Default) { FuelAlong.report(line, stations, totalKm) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FuelView.Unknown
        }
    }
    return view
}

/** Switch and price of the fuel estimate (#405), shown with the estimate itself. */
class FuelCostSettings(
    val enabled: Boolean,
    /** Price per litre typed by the rider; null = not set, the average of [prices] is used (#436). */
    val pricePerLitre: Double?,
    /** Average prices by country: downloaded or built in (#436). */
    val prices: PriceBook = PriceBooks.BUILT_IN,
    /** The cheapest fuel stops by station prices are on (#743, the switch in Settings). */
    val cheapFuel: Boolean = false,
    val onChange: (enabled: Boolean, pricePerLitre: Double?) -> Unit,
)

@Composable
private fun FuelEstimateRow(line: List<LatLon>, km: Double, bike: Bike?, cost: FuelCostSettings) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val fuel = LocalFuelUnits.current
    val comma = decimalComma()
    if (!cost.enabled) {
        TextButton(onClick = { cost.onChange(true, cost.pricePerLitre) }, modifier = Modifier.heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.fuel_estimate_show))
        }
        return
    }
    // The average price of the countries of the ride (#436), only when the rider typed none.
    val typed = cost.pricePerLitre
    val auto by produceState<RideFuelPrice?>(null, line, cost.prices, typed) {
        value = withContext(Dispatchers.Default) { PriceBooks.averageFor(typed, cost.prices) { Countries.kmByCountry(line) } }
    }
    val estimate = FuelEstimate.forBike(km, bike, typed, auto)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (estimate == null) {
            Text(stringResource(Res.string.fuel_estimate_no_data), style = MaterialTheme.typography.bodyMedium, color = muted)
        } else {
            val amount = Measures.number(fuel.tankFromLitres(estimate.litres), 1, comma) + "\u00A0" + fuel.tankSymbol
            Text(
                if (estimate.cost != null) stringResource(Res.string.fuel_estimate_cost, amount, Measures.number(estimate.cost, 2, comma))
                else stringResource(Res.string.fuel_estimate, amount),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        // The price is shown and typed per displayed unit (litre or gallon), stored per litre.
        val perUnit = fuel.tankToLitres(1.0)
        var price by remember(cost.pricePerLitre) {
            mutableStateOf(cost.pricePerLitre?.let { Measures.number(it * perUnit, 2, comma) }.orEmpty())
        }
        OutlinedTextField(
            value = price,
            onValueChange = {
                price = it
                val parsed = if (it.isBlank()) null else parseDecimal(it)?.div(perUnit)
                if (it.isBlank() || parsed != null) cost.onChange(true, parsed)
            },
            label = { Text(stringResource(Res.string.fuel_price_label, fuel.tankSymbol)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        val average = auto
        if (typed == null && average != null) {
            Text(
                stringResource(
                    Res.string.fuel_price_auto,
                    formatMoney(average.perLitre * perUnit),
                    fuel.tankSymbol,
                    priceDateText(average.date),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
        TextButton(onClick = { cost.onChange(false, cost.pricePerLitre) }, modifier = Modifier.heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.fuel_estimate_hide))
        }
    }
}

@Composable
private fun StationRow(s: StationOnRide, isStop: Boolean, onRefuel: (() -> Unit)?) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(distanceText(s.km), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.widthIn(min = 64.dp))
        Column(Modifier.weight(1f)) {
            val name = s.station.name
            val brand = s.station.brand
            Text(name ?: brand ?: stringResource(Res.string.fuel_station), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (name != null && brand != null && !name.contains(brand, ignoreCase = true)) {
                Text(brand, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onRefuel != null && !isStop) {
            TextButton(onClick = onRefuel, modifier = Modifier.heightIn(min = Touch.Glove)) {
                Text(stringResource(Res.string.fuel_refuel_here))
            }
        }
    }
}
