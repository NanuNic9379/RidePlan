package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.route_avoid
import io.github.nanunic9379.rideplan.resources.route_avoid_ferries
import io.github.nanunic9379.rideplan.resources.route_avoid_motorways
import io.github.nanunic9379.rideplan.resources.route_avoid_tolls
import io.github.nanunic9379.rideplan.resources.route_avoid_ztl
import io.github.nanunic9379.rideplan.resources.route_avoid_ztl_note
import io.github.nanunic9379.rideplan.resources.route_avoid_ztl_sub
import io.github.nanunic9379.rideplan.route.Lez
import io.github.nanunic9379.rideplan.route.Ztl
import io.github.nanunic9379.rideplan.route.ZtlExemption
import io.github.nanunic9379.rideplan.route.ZtlOnRide
import io.github.nanunic9379.rideplan.route.ZtlTime
import io.github.nanunic9379.rideplan.route.ZtlVehicle
import org.jetbrains.compose.resources.stringResource

private fun square(lat: Double, lon: Double, d: Double = 0.004) = listOf(
    LatLon(lat - d, lon - d), LatLon(lat - d, lon + d), LatLon(lat + d, lon + d), LatLon(lat + d, lon - d), LatLon(lat - d, lon - d),
)

/** Example data of the design (Florence): every name, hour and distance below is made up. */
internal fun ztlExampleZones(): List<Ztl> = listOf(
    Ztl(
        "r1", ring = square(43.77, 11.25),
        tags = mapOf("access" to "yes", "access:conditional" to "no @ (Mo-Fr 07:30-20:00)"),
        names = mapOf("name" to "ZTL Centro Storico, Firenze"),
        motorcycleRule = ZtlExemption.NOT_ALLOWED,
        ruleNote = "Motorcycles need a permit in the historic centre",
        ruleSource = "comune.example.it/ztl",
        ruleChecked = "2026-12-10",
    ),
    Ztl("r2", ring = square(43.78, 11.3), tags = mapOf("access" to "yes", "access:conditional" to "no @ (Mo-Fr 20:00-22:00)"), names = mapOf("name" to "ZTL Pisa")),
    Ztl("r3", ring = square(43.74, 11.2), tags = mapOf("description" to "ZTL"), names = mapOf("name" to "ZTL Lucca")),
    Ztl("r4", ring = square(43.73, 11.3), tags = mapOf("access" to "no"), names = mapOf("name" to "ZTL Bologna Centro"), motorcycleRule = ZtlExemption.ALLOWED, ruleSource = "comune.example.it/ztl", ruleChecked = "2026-12-10"),
)

private val wednesday = ZtlTime(5, 3, 10 * 60 + 15)

private fun onRide(z: Ztl, km: Double) = ZtlOnRide(z, km, km + 1.2, LatLon(43.77, 11.25), emptyList())

/** The sheet of a ZTL tapped on the map: two pills, the sentence, the checked rule, the data line (design "Map overlay"). */
@Composable
fun ZtlSheetPreview() {
    ZtlSheetContent(ztlExampleZones()[0], ZtlVehicle.MOTORCYCLE, wednesday, "Wed, May 13", "10:15", "2026-12-01", onTrust = {})
}

/** A low-emission zone: information only. */
@Composable
fun LezSheetPreview() {
    LezSheetContent(
        Lez("l1", square(43.77, 11.25, 0.02), tags = mapOf("boundary" to "low_emission_zone", "name" to "ZBE Firenze"), names = mapOf("name" to "ZBE Firenze")),
        "2026-12-01", onTrust = {},
    )
}

/** "How much can you trust this?": the one plain sheet. */
@Composable
fun ZtlTrustPreview() {
    ZtlTrustContent(onClose = {})
}

/** The ZTL part of "Things to know": the card, the one-time offer, and the quiet states (design "Warning"). */
@Composable
fun ZtlWarningPreview() {
    val zones = ztlExampleZones()
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ZtlWarningCard(onRide(zones[0], 12.0), ZtlVehicle.MOTORCYCLE, "en", wednesday, "Wed, May 13", "10:15", noWayAround = false, onAvoid = {})
        ZtlAvoidOffer {}
        ZtlWarningCard(onRide(zones[1], 20.0), ZtlVehicle.MOTORCYCLE, "en", wednesday, "Wed, May 13", "10:15", noWayAround = false, onAvoid = null)
        ZtlWarningCard(onRide(zones[2], 25.0), ZtlVehicle.MOTORCYCLE, "en", wednesday, "Wed, May 13", "10:15", noWayAround = true, onAvoid = {})
        ZtlWarningCard(onRide(zones[3], 30.0), ZtlVehicle.MOTORCYCLE, "en", wednesday, "Wed, May 13", "10:15", noWayAround = false, onAvoid = null)
        ZtlFooter("2026-12-01", onTrust = {})
    }
}

/** The "Avoid" group of the route options with the new Restricted zones switch (design "Route options"). */
@Composable
fun ZtlOptionsPreview() {
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Text(stringResource(Res.string.route_avoid), style = MaterialTheme.typography.titleSmall)
        OptionSwitch(stringResource(Res.string.route_avoid_motorways), true, true, last = false) {}
        OptionSwitch(stringResource(Res.string.route_avoid_tolls), true, true, last = false) {}
        OptionSwitch(stringResource(Res.string.route_avoid_ztl), true, true, note = stringResource(Res.string.route_avoid_ztl_sub), last = false) {}
        OptionSwitch(stringResource(Res.string.route_avoid_ferries), false, true, last = true) {}
        Text(
            stringResource(Res.string.route_avoid_ztl_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** The key to the outlines, as in the map layers sheet. */
@Composable
fun ZtlLegendPreview() {
    Column(Modifier.padding(16.dp)) { ZtlLegend(showLez = true) }
}
