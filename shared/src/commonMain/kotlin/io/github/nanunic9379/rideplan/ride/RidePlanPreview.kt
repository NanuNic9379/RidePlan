package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.route.DaySpan
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.PricedStation
import io.github.nanunic9379.rideplan.route.RidePlan
import io.github.nanunic9379.rideplan.route.RidePlanAdvisor
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.StationPrice

private fun station(id: Int, name: String, km: Double, perLitre: Double, off: Double = 0.15) = PricedStation(
    StationOnRide(FuelStation(LatLon(41.0 + km / 100, 15.0), name = name), km, off),
    StationPrice(id, LatLon(41.0 + km / 100, 15.0), perLitre, "2026-12-21", ""),
    0,
)

private val exampleStations = listOf(
    station(1, "Termoli", 238.0, 1.839),
    station(2, "San Salvo", 259.0, 1.879),
    station(3, "Vasto Sud", 271.0, 1.949),
    station(4, "Senigallia", 651.0, 1.859),
    station(5, "Fiorenzuola", 1046.0, 1.849),
    station(6, "Ancona Nord", 640.0, 1.909),
)

private val exampleDays = listOf(
    DaySpan(1, 0.0, 405.0, 5 * 3600.0 + 16 * 60), DaySpan(2, 405.0, 815.0, 5 * 3600.0 + 19 * 60), DaySpan(3, 815.0, 1214.0, 5 * 3600.0 + 12 * 60),
)

/** The example of the canvas: three days of about 5 h, a fuel stop each, 280 km before the reserve. */
internal fun ridePlanExample(): RidePlan = RidePlanAdvisor.plan(exampleStations, exampleDays, 280.0)

private fun exampleProposal() = SplitProposal(
    days = 3, cap = DayCap(DayCap.Unit.HOURS, 5.3), ridingSeconds = 15 * 3600.0 + 47 * 60, daySeconds = 5 * 3600.0 + 16 * 60,
    byTime = true, bySunset = false, thresholdHours = 7.0, sunsetMinutes = null, month = null,
)

/** The Ride plan card of the route preview: the days line and the fuel line together. */
@Composable
fun RidePlanCardPreview() {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RidePlanCard(ridePlanExample(), onAdd = {}, onSee = {}, onNotNow = {}, proposal = exampleProposal())
    }
}

/** The fuel line alone, for a ride of one day. */
@Composable
fun RidePlanFuelOnlyPreview() {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        val plan = RidePlanAdvisor.plan(exampleStations, listOf(DaySpan(1, 0.0, 380.0)), 280.0)
        RidePlanCard(plan, onAdd = {}, onSee = {}, onNotNow = {})
    }
}

/** "See the plan": the days with their fuel stops. */
@Composable
fun RidePlanSheetPreview() {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        RidePlanSheetBody(ridePlanExample(), onAdd = {}, onOpenStop = {}, onNotNow = {}, onGoDay = {})
    }
}

/** Tap a fuel stop: why here, the other stations, remove. */
@Composable
fun FuelStopDetailPreview() {
    val plan = RidePlanAdvisor.plan(exampleStations, listOf(DaySpan(1, 0.0, 405.0)), 280.0)
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        FuelStopDetail(plan.stops.first(), days = 1, onUse = {}, onRemove = {})
    }
}
