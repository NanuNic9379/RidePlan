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
    byTime = true, bySunset = false, endsInLight = true, thresholdHours = 7.0, sunsetMinutes = null, month = null,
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

private fun place(name: String?, km: Double, index: Int? = null) = PlanPlace(name, km, index, index?.let { StopTag(it + 1, null) })

private fun exampleDay(day: Int, from: PlanPlace, to: PlanPlace, startKm: Double, endKm: Double, seconds: Double, arrive: Int, sunset: Int, reason: DayEndReason?, moves: List<DayMoves.Candidate> = emptyList()) =
    PlanDay(day, from, to, startKm, endKm, seconds, 9 * 60, arrive, sunset, reason == null, reason, moves)

private fun examplePlanned(): PlannedDays {
    val ride = Ride(null, emptyList(), listOf(Stop("Modugno", LatLon(41.1, 16.8)), Stop("Albino", LatLon(45.8, 9.8))), Ride.Source.PLANNED)
    val first = DayEndReason(
        1, DayEndReason.Daylight(15 * 60 + 30, 17 * 60 + 2, 92, 45),
        DayEndReason.Fuel(125.0, "Termoli", 238.0, 131.0), null, DayEndReason.Pace(6, 335 * 60.0, 316 * 60.0),
        listOf(ShiftNote.ColdStartLater(1, 2, 60, 10 * 60, 38.0, 3.0, 8 * 60 + 40)),
    )
    val days = listOf(
        exampleDay(1, place("Modugno", 0.0, 0), place("Pescara", 405.0), 0.0, 405.0, 5 * 3600.0 + 16 * 60, 15 * 60 + 30, 17 * 60 + 2, first, listOf(
            DayMoves.Candidate(null, null, 372.0, false, town = "Vasto", point = LatLon(42.1, 14.7), insertAt = 1),
            DayMoves.Candidate(null, null, 405.0, true, town = "Pescara", point = LatLon(42.4, 14.2), insertAt = 1),
            DayMoves.Candidate(1, "Albergo Sole, Francavilla", 431.0, false, town = "Francavilla al Mare"),
        )),
        exampleDay(2, place("Pescara", 405.0), place("Cesena", 815.0), 405.0, 815.0, 5 * 3600.0 + 19 * 60, 15 * 60 + 35, 17 * 60 + 10, DayEndReason(2, null, null, null, null)),
        exampleDay(3, place("Cesena", 815.0), place("Albino", 1214.0), 815.0, 1214.0, 5 * 3600.0 + 12 * 60, 15 * 60 + 20, 17 * 60 + 18, null),
    )
    return PlannedDays(ride, emptyList(), days, null, emptyList())
}

/** "See the plan" with the first day open: arrival and sunset, why the day ends there and where the end can move. */
@Composable
fun RidePlanDaysPreview() {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        RidePlanSheetBody(ridePlanExample(), onAdd = {}, onOpenStop = {}, onNotNow = {}, onGoDay = {}, days = PlanDaysInput(examplePlanned()) { _, _ -> }, initiallyOpen = 1)
    }
}

/** Day by day (#821): day 1 done with its check, only day 2 has "Go day 2", day 3 can be looked at but not started. */
@Composable
fun RidePlanDayByDayPreview() {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        RidePlanSheetBody(
            ridePlanExample(), onAdd = null, onOpenStop = {}, onNotNow = {}, onGoDay = {},
            days = PlanDaysInput(examplePlanned(), daysDone = 1, dayByDay = true) { _, _ -> },
        )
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
