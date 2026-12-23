package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.decimalComma
import io.github.nanunic9379.rideplan.personal.distanceNumber
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.personal.formatMoney
import io.github.nanunic9379.rideplan.personal.distanceUnit
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.cheap_fuel_add_stop
import io.github.nanunic9379.rideplan.resources.cheap_fuel_area_average
import io.github.nanunic9379.rideplan.resources.cheap_fuel_detour
import io.github.nanunic9379.rideplan.resources.cheap_fuel_map_source
import io.github.nanunic9379.rideplan.resources.cheap_fuel_updated
import io.github.nanunic9379.rideplan.resources.cheap_fuel_check_pump
import io.github.nanunic9379.rideplan.resources.cheap_fuel_cheapest
import io.github.nanunic9379.rideplan.resources.cheap_fuel_none_text
import io.github.nanunic9379.rideplan.resources.cheap_fuel_none_title
import io.github.nanunic9379.rideplan.resources.cheap_fuel_offline_text
import io.github.nanunic9379.rideplan.resources.cheap_fuel_offline_title
import io.github.nanunic9379.rideplan.resources.cheap_fuel_old
import io.github.nanunic9379.rideplan.resources.cheap_fuel_old_note
import io.github.nanunic9379.rideplan.resources.cheap_fuel_per_litre
import io.github.nanunic9379.rideplan.resources.cheap_fuel_price_of
import io.github.nanunic9379.rideplan.resources.cheap_fuel_saving
import io.github.nanunic9379.rideplan.resources.cheap_fuel_source
import io.github.nanunic9379.rideplan.resources.cheap_fuel_stop_line
import io.github.nanunic9379.rideplan.resources.cheap_fuel_title
import io.github.nanunic9379.rideplan.resources.fuel_station
import io.github.nanunic9379.rideplan.route.CheapFuel
import io.github.nanunic9379.rideplan.route.CheapFuelPricing
import io.github.nanunic9379.rideplan.route.FuelRange
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.PriceAge
import io.github.nanunic9379.rideplan.route.PricedStation
import io.github.nanunic9379.rideplan.route.RouteIndex
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.StationPriceResult
import io.github.nanunic9379.rideplan.route.priceDateText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * What the screens know about the petrol prices of a ride's stations (#743): off (the switch, no
 * data source, or a ride that is not routed on roads), being read, not available, or ready.
 */
internal sealed interface CheapFuelView {
    data object Off : CheapFuelView
    data object Loading : CheapFuelView

    /** The ride is outside the countries with station prices. */
    data object NoCoverage : CheapFuelView

    /** No station prices on the phone and none could be downloaded. */
    data object NotDownloaded : CheapFuelView

    data class Ready(val pricing: CheapFuelPricing) : CheapFuelView
}

/** Today as YYYY-MM-DD (UTC): prices are only ever counted in whole days. */
internal fun todayIso(): String = io.github.nanunic9379.rideplan.route.todayIso(Clock.System.now().toEpochMilliseconds())

/**
 * The station prices of [ride]'s road, matched to its fuel stations and planned, read off the main
 * thread; [CheapFuelView.Off] while the switch is off or nothing can say anything.
 */
@Composable
internal fun rememberCheapFuel(
    ride: Ride?,
    bike: Bike?,
    enabled: Boolean,
    stations: (suspend (List<LatLon>) -> List<FuelStation>?)?,
    prices: (suspend (List<LatLon>) -> StationPriceResult?)?,
    /** Navigation passes its unscaled index so the stations' km compare with the rider's alongM. */
    route: RouteIndex? = null,
): CheapFuelView {
    val line = ride?.line.orEmpty()
    val totalKm = route?.lengthKm ?: ride?.lengthKm ?: 0.0
    val applies = enabled && ride != null && !ride.straightLines && stations != null && prices != null
    val range = FuelRange.fuelKm(bike)
    val kmPerLitre = bike?.kmPerLitre?.takeIf { bike.engine != Engine.ELECTRIC }
    val view by produceState<CheapFuelView>(CheapFuelView.Off, line, totalKm, applies, range, kmPerLitre) {
        if (!applies || stations == null || prices == null) {
            value = CheapFuelView.Off
            return@produceState
        }
        value = CheapFuelView.Loading
        value = try {
            when (val result = prices(line)) {
                null -> CheapFuelView.Off
                StationPriceResult.NoCoverage -> CheapFuelView.NoCoverage
                StationPriceResult.NotDownloaded -> CheapFuelView.NotDownloaded
                is StationPriceResult.Ready -> {
                    val osm = stations(line)
                    if (osm == null) CheapFuelView.Off
                    else CheapFuelView.Ready(
                        withContext(Dispatchers.Default) { CheapFuel.of(line, totalKm, osm, result, todayIso(), range, kmPerLitre) },
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CheapFuelView.Off
        }
    }
    return view
}

/** Colours of the "good news" pill and banner: readable on both themes (contrast above 4.5:1). */
internal data class GoodColors(val container: Color, val ink: Color)

@Composable
internal fun goodColors(): GoodColors =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) GoodColors(Color(0xFF12331F), Color(0xFF7BD99A))
    else GoodColors(Color(0xFFD6F0DD), Color(0xFF1B6B3A))

@Composable
private fun warnColors(): GoodColors =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) GoodColors(Color(0xFF4A3510), Color(0xFFFFD58A))
    else GoodColors(Color(0xFFFFEBC2), Color(0xFF6B4600))

/** "1,789": a price per litre with three decimals, in the rider's decimal mark. */
@Composable
internal fun priceText(perLitre: Double): String = Measures.number(perLitre, 3, decimalComma())

/** "1,20 €" or "€1.20": an amount of money. */
internal fun moneyText(eur: Double): String = formatMoney(eur)

/** The name of a priced station: the OSM name, the OSM brand, or the registry brand. */
@Composable
internal fun stationName(p: PricedStation): String =
    p.station.station.label ?: p.price.brand.takeIf { it.isNotBlank() } ?: stringResource(Res.string.fuel_station)

/** A small rounded tag in the card: neutral, good, or warning. */
@Composable
internal fun PriceTag(text: String, good: Boolean = false, warn: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val green = goodColors()
    val amber = warnColors()
    val (bg, fg) = when {
        good -> green.container to green.ink
        warn -> amber.container to amber.ink
        else -> scheme.surfaceContainerHigh to scheme.onSurfaceVariant
    }
    Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(999.dp)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * The cheapest stop of a ride (#743), in the fuel section of the ride sheet: one card for each
 * planned stop with its price, date and detour, the saving against stopping at the first
 * useful station, and "Add as a stop". Also the "old prices" warning and the two states without
 * data. Nothing at all while the plan does not save at least 1 EUR: it is never pushed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CheapFuelSection(view: CheapFuelView, onAdd: ((StationOnRide) -> Unit)?) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (view) {
        CheapFuelView.Off, CheapFuelView.Loading -> Unit
        CheapFuelView.NoCoverage -> InfoCard(stringResource(Res.string.cheap_fuel_none_title), stringResource(Res.string.cheap_fuel_none_text))
        CheapFuelView.NotDownloaded -> InfoCard(stringResource(Res.string.cheap_fuel_offline_title), stringResource(Res.string.cheap_fuel_offline_text))
        is CheapFuelView.Ready -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val pricing = view.pricing
            if (pricing.oldWarning) {
                val days = pricing.extractedAgeDays
                val amber = warnColors()
                Surface(color = amber.container, contentColor = amber.ink, shape = Radius.Card) {
                    Text(
                        pluralStringResource(Res.plurals.cheap_fuel_old, days, days, priceDateText(pricing.extracted)),
                        Modifier.fillMaxWidth().padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            val s = pricing.suggestion
            if (pricing.priced.isEmpty() && pricing.extractedAgeDays > io.github.nanunic9379.rideplan.route.StationPrices.STALE_DAYS) {
                Text(stringResource(Res.string.cheap_fuel_old_note), style = MaterialTheme.typography.bodySmall, color = muted)
            }
            if (s != null) {
                val stops = s.plan.stops
                Text(
                    pluralStringResource(Res.plurals.cheap_fuel_title, stops.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                val cheapestId = pricing.cheapest?.price?.id
                stops.forEachIndexed { i, stop ->
                    StopCard(i + 1, stop.at, isCheapest = stop.at.price.id == cheapestId)
                }
                val good = goodColors()
                Surface(color = good.container, contentColor = good.ink, shape = Radius.Card) {
                    Text(
                        stringResource(
                            Res.string.cheap_fuel_saving, moneyText(s.savingEur), priceText(s.baselineFirst.price.perLitre),
                            distanceUnit() + "\u00A0" + distanceNumber(s.baselineFirst.km),
                        ),
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    )
                }
                if (onAdd != null) {
                    Button(
                        onClick = { onAdd(stops.first().at.station) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
                    ) { Text(stringResource(Res.string.cheap_fuel_add_stop)) }
                }
                Text(
                    stringResource(Res.string.cheap_fuel_source, priceDateText(pricing.extracted), pricing.sources),
                    style = MaterialTheme.typography.bodySmall, color = muted,
                )
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, text: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = Radius.Card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One planned stop: its number, name, where it is, the price and the tags. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StopCard(number: Int?, p: PricedStation, isCheapest: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val good = goodColors()
    Surface(
        color = scheme.surfaceContainerLowest, shape = Radius.Card,
        border = BorderStroke(1.dp, scheme.outlineVariant), modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                if (number != null) {
                    Box(Modifier.size(32.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                        Text(number.toString(), color = scheme.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(stationName(p), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(
                            Res.string.cheap_fuel_stop_line,
                            distanceUnit() + "\u00A0" + distanceNumber(p.km),
                            distanceText(p.detourKm).replace(' ', '\u00A0'),
                        ),
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(priceText(p.price.perLitre), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(Res.string.cheap_fuel_per_litre), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.End)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isCheapest) PriceTag(stringResource(Res.string.cheap_fuel_cheapest), good = true)
                PriceTag(stringResource(Res.string.cheap_fuel_price_of, priceDateText(p.price.date)), warn = p.age == PriceAge.WARN)
                if (p.age == PriceAge.WARN) PriceTag(stringResource(Res.string.cheap_fuel_check_pump), warn = true)
            }
        }
    }
}

/** The fuel stations along [ride] with their prices: the numbers the map chips and the sheet share. */
internal fun CheapFuelView.pricedOrEmpty(): List<PricedStation> = (this as? CheapFuelView.Ready)?.pricing?.priced.orEmpty()

/**
 * The detail of a priced station tapped on the map (#743): its price, when it was reported, the
 * detour from the road, the average of the route and "Add as a stop".
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun FuelPriceSheet(
    p: PricedStation,
    average: Double?,
    isCheapest: Boolean,
    onAdd: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) { FuelPriceDetail(p, average, isCheapest, onAdd) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FuelPriceDetail(p: PricedStation, average: Double?, isCheapest: Boolean, onAdd: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val good = goodColors()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stationName(p), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                val brand = p.price.brand.takeIf { it.isNotBlank() && !stationName(p).contains(it, ignoreCase = true) }
                if (brand != null) Text(brand, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    priceText(p.price.perLitre), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold,
                    color = if (isCheapest) good.ink else scheme.onSurface,
                )
                Text(stringResource(Res.string.cheap_fuel_per_litre), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PriceTag(stringResource(Res.string.cheap_fuel_updated, priceDateText(p.price.date)), warn = p.age == PriceAge.WARN)
            PriceTag(stringResource(Res.string.cheap_fuel_detour, distanceText(p.detourKm).replace(' ', '\u00A0')))
            if (isCheapest) PriceTag(stringResource(Res.string.cheap_fuel_cheapest), good = true)
            if (p.age == PriceAge.WARN) PriceTag(stringResource(Res.string.cheap_fuel_check_pump), warn = true)
        }
        if (average != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(Res.string.cheap_fuel_area_average), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Text(priceText(average) + "\u00A0€/L", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
        }
        if (onAdd != null) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.cheap_fuel_add_stop))
            }
        }
        Text(stringResource(Res.string.cheap_fuel_map_source, io.github.nanunic9379.rideplan.route.StationPrices.sourceNames(listOf(p.price.country))), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}
