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
import io.github.nanunic9379.rideplan.resources.know_clear
import io.github.nanunic9379.rideplan.resources.know_closure_closed
import io.github.nanunic9379.rideplan.resources.know_closure_line
import io.github.nanunic9379.rideplan.resources.know_fuel_long_title
import io.github.nanunic9379.rideplan.resources.know_sunset_line
import io.github.nanunic9379.rideplan.resources.know_sunset_title
import io.github.nanunic9379.rideplan.resources.fuel_longest
import io.github.nanunic9379.rideplan.resources.ride_days_count
import io.github.nanunic9379.rideplan.resources.ride_days_stops
import io.github.nanunic9379.rideplan.resources.ride_fuel_tolls
import io.github.nanunic9379.rideplan.resources.ride_how_to_ride
import io.github.nanunic9379.rideplan.resources.ride_long_rides
import io.github.nanunic9379.rideplan.resources.know_title
import io.github.nanunic9379.rideplan.resources.ride_options_title
import io.github.nanunic9379.rideplan.resources.ride_cost_about
import io.github.nanunic9379.rideplan.resources.route_avoid
import io.github.nanunic9379.rideplan.resources.route_avoid_ferries
import io.github.nanunic9379.rideplan.resources.route_avoid_motorways
import io.github.nanunic9379.rideplan.resources.route_avoid_tolls
import io.github.nanunic9379.rideplan.resources.route_avoid_unpaved
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.Unpaved
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * The ride sheet and its pages without a map, a route engine or a phone: what the screenshot tests
 * of #188 draw. They compose the real pieces, only with fixed data.
 */

/** The summary at the foot of the map: the riding mode chips and the card with its two rows. */
@Composable
fun RideSheetSummaryPreview(options: RouteOptions = RidingMode.CURVY.options, knowCount: Int = 3) {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RideModeChips(options, enabled = true, onPick = {}, onCustom = {})
        RideSummaryCard(optionsSummary(options), knowCount, onOptions = {}, onKnow = {})
    }
}

/** The "Route options" page: mode tiles, the avoid switches, the rows for long rides. */
@Composable
fun RideOptionsPreview(options: RouteOptions = RidingMode.CURVY.options) {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(stringResource(Res.string.ride_options_title), style = MaterialTheme.typography.titleLarge)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(Res.string.ride_how_to_ride), style = MaterialTheme.typography.titleSmall)
            ModeTiles(options, enabled = true, onPick = {}, onCustom = {})
        }
        Column {
            Text(stringResource(Res.string.route_avoid), style = MaterialTheme.typography.titleSmall)
            OptionSwitch(stringResource(Res.string.route_avoid_motorways), options.avoidHighways, true, last = false) {}
            OptionSwitch(stringResource(Res.string.route_avoid_tolls), options.avoidTolls, true, last = false) {}
            OptionSwitch(stringResource(Res.string.route_avoid_unpaved), options.unpaved == Unpaved.AVOID, true, last = false) {}
            OptionSwitch(stringResource(Res.string.route_avoid_ferries), options.avoidFerries, true, last = true) {}
        }
        Column {
            Text(stringResource(Res.string.ride_long_rides), style = MaterialTheme.typography.titleSmall)
            LinkRow(stringResource(Res.string.ride_days_stops), pluralStringResource(Res.plurals.ride_days_count, 1, 1), last = false) {}
            LinkRow(stringResource(Res.string.ride_fuel_tolls), stringResource(Res.string.ride_cost_about, "€24"), last = true) {}
        }
    }
}

/** The "Things to know" page with three warnings and the line for what was checked. */
@Composable
fun RideKnowPreview() {
    val warn = MaterialTheme.colorScheme.primary
    val cool = MaterialTheme.colorScheme.tertiary
    val items = listOf(
        KnowItem("sunset", AppIcons.Moon, warn, stringResource(Res.string.know_sunset_title), stringResource(Res.string.know_sunset_line, "16:48", "17:20")),
        KnowItem("fuel", AppIcons.Fuel, warn, stringResource(Res.string.know_fuel_long_title), stringResource(Res.string.fuel_longest, "62 km")),
        KnowItem("closure", AppIcons.Snowflake, cool, stringResource(Res.string.know_closure_closed, "Passo dello Stelvio", "Nov – May"), stringResource(Res.string.know_closure_line)),
    )
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(Res.string.know_title), style = MaterialTheme.typography.titleLarge)
        items.forEach { KnowCard(it) }
        Text(
            stringResource(Res.string.know_clear, "ZTL, motorcycle bans, country rules"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
