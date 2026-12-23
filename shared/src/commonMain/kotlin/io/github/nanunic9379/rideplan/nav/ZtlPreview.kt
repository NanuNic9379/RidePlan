package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.ride.ztlExampleZones
import io.github.nanunic9379.rideplan.route.ZtlVehicle
import io.github.nanunic9379.rideplan.route.ZtlVerdict

/** The Ride Display alert (design "Ride Display"): the zone ahead with its two buttons (slow), the same without them (riding), and "inside a ZTL". */
@Composable
fun ZtlAlertPreview() {
    val zone = ztlExampleZones()[0]
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ZtlAlertCard("ZTL Centro Storico", zone, ZtlVehicle.MOTORCYCLE, ZtlVerdict.ACTIVE, inside = false, distance = "300 m", onReroute = {}, onDismiss = {})
        ZtlAlertCard("ZTL Centro Storico", zone, ZtlVehicle.MOTORCYCLE, ZtlVerdict.ACTIVE, inside = false, distance = "300 m", onReroute = null, onDismiss = {})
        ZtlAlertCard("ZTL Lucca", ztlExampleZones()[2], ZtlVehicle.MOPED, ZtlVerdict.UNKNOWN, inside = false, distance = "450 m", onReroute = null, onDismiss = {})
        ZtlAlertCard(null, zone, ZtlVehicle.MOTORCYCLE, ZtlVerdict.ACTIVE, inside = true, distance = "0 m", onReroute = null, onDismiss = {})
    }
}
