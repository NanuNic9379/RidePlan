package io.github.nanunic9379.rideplan.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.SwitchRow
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.personal.monthShort
import io.github.nanunic9379.rideplan.personal.osmDateText
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.toll_estimate
import io.github.nanunic9379.rideplan.resources.toll_estimate_note
import io.github.nanunic9379.rideplan.resources.toll_estimate_other
import io.github.nanunic9379.rideplan.resources.toll_estimate_switch
import io.github.nanunic9379.rideplan.resources.toll_money
import io.github.nanunic9379.rideplan.resources.toll_title
import io.github.nanunic9379.rideplan.ride.Ride
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * The estimated motorway toll cost for a motorcycle (#404), in the ride sheet: toll km of the
 * computed road times a per-country rate ([TollRates]), all on the phone. Nothing for a ride
 * without priced tolls. [enabled] turns the estimate off (the switch stays here, so it can come
 * back); [onEnabled] null hides the switch. [rates] are downloaded or built in (#436); the note
 * shows the date of the oldest rate used.
 */
@Composable
fun TollEstimateSection(ride: Ride, enabled: Boolean, onEnabled: ((Boolean) -> Unit)?, rates: Map<String, TollRates.Rate> = TollRates.rates) {
    val e = rememberTollEstimate(ride, rates) ?: return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (onEnabled != null) {
            SwitchRow(null, stringResource(Res.string.toll_estimate_switch), null, enabled, onChange = onEnabled)
        } else if (enabled) {
            Text(stringResource(Res.string.toll_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        }
        if (!enabled) return@Column
        Text(
            stringResource(Res.string.toll_estimate, moneyText(e.roundedCost.toString(), e.currency), distanceText(e.pricedKm)),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = if (onEnabled != null) 16.dp else 0.dp),
        )
        val side = Modifier.padding(horizontal = if (onEnabled != null) 16.dp else 0.dp)
        if (e.unpricedKm >= TollEstimator.MIN_PRICED_KM) {
            Text(stringResource(Res.string.toll_estimate_other, distanceText(e.unpricedKm)), style = MaterialTheme.typography.bodySmall, color = muted, modifier = side)
        }
        val date = e.byCountry.mapNotNull { rates[it.country]?.date }.minOrNull() ?: TollRates.REFERENCE
        Text(stringResource(Res.string.toll_estimate_note, priceDateText(date)), style = MaterialTheme.typography.bodySmall, color = muted, modifier = side)
    }
}

/** The toll estimate of [ride] (#404), computed off the main thread; null while it runs and for a ride without priced tolls. */
@Composable
fun rememberTollEstimate(ride: Ride, rates: Map<String, TollRates.Rate> = TollRates.rates): TollEstimate? {
    val tolls = ride.tolls
    val track = ride.track
    var estimate by remember(tolls, track, rates) { mutableStateOf<TollEstimate?>(null) }
    LaunchedEffect(tolls, track, rates) {
        estimate = if (tolls.isEmpty) null else withContext(Dispatchers.Default) { TollEstimator.estimate(tolls, track, rates) }
    }
    return estimate
}

@Composable
internal fun moneyText(amount: String, currency: String): String =
    stringResource(Res.string.toll_money, amount, if (currency == "EUR") "€" else currency)

/** The date of a price or rate (#436): "6 Dec 2026" for a day, "Dec 2026" for a month. */
@Composable
fun priceDateText(date: String): String {
    if (date.length == 10) return osmDateText(date)
    val year = date.take(4).toIntOrNull()
    val month = date.drop(5).take(2).toIntOrNull()
    return if (year != null && month != null && month in 1..12) "${monthShort(month)} $year" else date
}
