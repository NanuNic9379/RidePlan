package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.personal.decimalComma
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.cheap_fuel_dismiss
import io.github.nanunic9379.rideplan.resources.cheap_fuel_display_price
import io.github.nanunic9379.rideplan.resources.cheap_fuel_display_title
import io.github.nanunic9379.rideplan.resources.cheap_fuel_hint_line
import io.github.nanunic9379.rideplan.resources.cheap_fuel_hint_price
import io.github.nanunic9379.rideplan.resources.cheap_fuel_hint_title
import io.github.nanunic9379.rideplan.resources.ride_plan_display_in
import io.github.nanunic9379.rideplan.resources.ride_plan_display_line
import io.github.nanunic9379.rideplan.resources.ride_plan_hint_price
import io.github.nanunic9379.rideplan.resources.ride_plan_hint_title
import io.github.nanunic9379.rideplan.ride.goodColors
import io.github.nanunic9379.rideplan.ride.moneyText
import io.github.nanunic9379.rideplan.ride.priceText
import io.github.nanunic9379.rideplan.ride.stationName
import io.github.nanunic9379.rideplan.route.PlannedStop
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/** The next stop of the cheapest plan ahead of the rider (#743) and what it saves, for the hint. */
internal class CheapFuelHint(val stop: PlannedStop, val savingEur: Double, val planned: Boolean = false)

/**
 * "Next cheap fill-up" under the turn banner (#743): the station, how far, its price and the
 * saving. Never spoken, never urgent: a warning of the lowest priority that "Ignore" removes.
 */
@Composable
internal fun CheapFuelHintCard(hint: CheapFuelHint, alongKm: Double, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val good = goodColors()
    val away = Measures.shortDistance(((hint.stop.at.km - alongKm) * 1000).coerceAtLeast(0.0), LocalUnits.current, decimalComma())
    Surface(
        color = scheme.surfaceContainerLowest,
        contentColor = scheme.onSurface,
        shape = Radius.Card,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(good.container, CircleShape), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Fuel, contentDescription = null, tint = good.ink, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (hint.planned) Res.string.ride_plan_hint_title else Res.string.cheap_fuel_hint_title), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Text(
                    stringResource(Res.string.cheap_fuel_hint_line, stationName(hint.stop.at), away),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (hint.planned) stringResource(Res.string.ride_plan_hint_price, priceText(hint.stop.at.price.perLitre))
                    else stringResource(Res.string.cheap_fuel_hint_price, priceText(hint.stop.at.price.perLitre), moneyText(hint.savingEur)),
                    style = MaterialTheme.typography.bodyMedium, color = good.ink, fontWeight = FontWeight.SemiBold,
                )
            }
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.cheap_fuel_dismiss)) }
        }
    }
}

/**
 * The same hint on the Ride Display (#743): one dark card with a green line, the distance as the
 * big figure. A tap on it dismisses it; there is no other control.
 */
@Composable
internal fun RideDisplayCheapFuel(hint: CheapFuelHint, alongKm: Double, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val away = Measures.shortDistance(((hint.stop.at.km - alongKm) * 1000).coerceAtLeast(0.0), LocalUnits.current, decimalComma())
    val dismiss = stringResource(Res.string.cheap_fuel_dismiss)
    val green = Color(0xFF7BD99A)
    Row(
        modifier.fillMaxWidth()
            .background(RideInk.Glass, Radius.Card)
            .border(BorderStroke(2.dp, green), Radius.Card)
            .clip(Radius.Card)
            .clickable(role = Role.Button, onClickLabel = dismiss, onClick = onDismiss)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(AppIcons.Fuel, contentDescription = null, tint = green, modifier = Modifier.size(40.dp))
        Column {
            Text(stringResource(if (hint.planned) Res.string.ride_plan_hint_title else Res.string.cheap_fuel_display_title), style = TextStyle(fontSize = 14.sp, color = RideInk.Label))
            Text(if (hint.planned) stringResource(Res.string.ride_plan_display_in, away) else away, style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White), maxLines = 1)
            Text(
                if (hint.planned) stringResource(Res.string.ride_plan_display_line, stationName(hint.stop.at), priceText(hint.stop.at.price.perLitre))
                else stringResource(Res.string.cheap_fuel_display_price, priceText(hint.stop.at.price.perLitre), stationName(hint.stop.at)),
                style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = green), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
