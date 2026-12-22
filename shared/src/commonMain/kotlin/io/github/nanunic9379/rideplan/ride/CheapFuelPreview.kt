package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.fuel_title
import io.github.nanunic9379.rideplan.route.CheapFuelPricing
import io.github.nanunic9379.rideplan.route.FuelPlan
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.FuelSuggestion
import io.github.nanunic9379.rideplan.route.PlannedStop
import io.github.nanunic9379.rideplan.route.PricedStation
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.StationPrice
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.stringResource

private fun priced(id: Int, km: Double, off: Double, perLitre: Double, date: String, today: String, brand: String, name: String): PricedStation {
    val point = LatLon(43.31 + id * 0.001, 10.52)
    val age = io.github.nanunic9379.rideplan.route.StationPrices.ageDays(date, today) ?: 0
    return PricedStation(StationOnRide(FuelStation(point, brand, name), km, off), StationPrice(id, point, perLitre, date, brand), age)
}

/** An example of a priced ride for the previews: the cheap stop at km 168 and the first useful one at km 205. */
internal fun cheapFuelExample(date: String = "2026-12-21", extracted: String = "2026-12-21", today: String = "2026-12-22"): CheapFuelPricing {
    val cheap = priced(1, 168.0, 0.3, 1.789, date, today, "Q8", "Q8 Cecina")
    val first = priced(2, 205.0, 0.2, 1.899, date, today, "Eni", "Eni Rosignano")
    val other = priced(3, 90.0, 0.4, 1.839, date, today, "IP", "IP Grosseto")
    val plan = FuelPlan(listOf(PlannedStop(cheap, 9.4, 9.4 * 1.789)))
    val baseline = FuelPlan(listOf(PlannedStop(first, 9.4, 9.4 * 1.899)))
    val suggestion = FuelSuggestion(plan, baseline, baseline.costEur - plan.costEur + 0.17)
    return CheapFuelPricing(listOf(other, cheap, first), extracted, today, suggestion)
}

@Composable
private fun FuelHeader() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(AppIcons.Fuel, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(stringResource(Res.string.fuel_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
    }
}

/** The cheapest stop in the fuel section of the ride sheet, as in the design "Foglio percorso". */
@Composable
fun CheapFuelSheetPreview() {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FuelHeader()
        CheapFuelSection(CheapFuelView.Ready(cheapFuelExample()), onAdd = {})
    }
}

/** Prices older than 3 days: the warning, and the price of the stop with its date and "check at the pump". */
@Composable
fun CheapFuelOldPreview() {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FuelHeader()
        CheapFuelSection(CheapFuelView.Ready(cheapFuelExample(date = "2026-12-13", extracted = "2026-12-13")), onAdd = {})
    }
}

/** No station prices for the country, and no file downloaded yet. */
@Composable
fun CheapFuelNoDataPreview() {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FuelHeader()
        CheapFuelSection(CheapFuelView.NoCoverage, onAdd = null)
        CheapFuelSection(CheapFuelView.NotDownloaded, onAdd = null)
    }
}

/** The detail of a station tapped on the map, as in the design "Mappa". */
@Composable
fun FuelPriceDetailPreview() {
    val pricing = cheapFuelExample()
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        FuelPriceDetail(pricing.cheapest!!, pricing.average, isCheapest = true, onAdd = {})
    }
}
