package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.ride.cheapFuelExample

private fun exampleHint(): CheapFuelHint {
    val stop = cheapFuelExample().suggestion!!.plan.stops.first()
    return CheapFuelHint(stop, 1.20)
}

/** The hint under the turn banner, as in the design "Navigazione", 38 km before the station. */
@Composable
fun CheapFuelHintPreview() {
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CheapFuelHintCard(exampleHint(), alongKm = 130.0, onDismiss = {})
    }
}

/** The hint on the Ride Display (always dark), 38 km before the station. */
@Composable
fun RideDisplayCheapFuelPreview() {
    Column(Modifier.fillMaxWidth().background(Color.Black).padding(12.dp)) {
        RideDisplayCheapFuel(exampleHint(), alongKm = 130.0, onDismiss = {})
    }
}

private fun plannedHint(): CheapFuelHint {
    val stop = cheapFuelExample().suggestion!!.plan.stops.first()
    return CheapFuelHint(stop, 0.0, planned = true)
}

/** The planned fuel stop under the turn banner: the stop of the Ride plan, 38 km ahead. */
@Composable
fun PlannedFuelHintPreview() {
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CheapFuelHintCard(plannedHint(), alongKm = 130.0, onDismiss = {})
    }
}

/** The planned fuel stop on the Ride Display. */
@Composable
fun RideDisplayPlannedFuelPreview() {
    Column(Modifier.fillMaxWidth().background(Color.Black).padding(12.dp)) {
        RideDisplayCheapFuel(plannedHint(), alongKm = 130.0, onDismiss = {})
    }
}
