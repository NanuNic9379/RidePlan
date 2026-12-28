package io.github.nanunic9379.rideplan

import org.maplibre.compose.expressions.dsl.image
import io.github.nanunic9379.rideplan.ride.FuelSignPainter
import io.github.nanunic9379.rideplan.ride.StopSignSize
import io.github.nanunic9379.rideplan.ride.SignPadding
import io.github.nanunic9379.rideplan.ride.STOP_TEXT_SP
import io.github.nanunic9379.rideplan.ride.FuelLetterColor
import org.maplibre.compose.layers.FeaturesClickHandler
import io.github.nanunic9379.rideplan.ride.FuelLetterInk
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.route.PricedStation
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.format
import org.maplibre.compose.expressions.dsl.span
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.spatialk.geojson.Point

/**
 * GeoJSON of the price chips (#743): one point for each station of the ride with a price. "p" is
 * the price as the rider reads it, "c" is "1" for the highlighted (cheapest) ones, "id" the MIMIT id.
 */
internal fun fuelPriceJson(priced: List<PricedStation>, cheapestIds: Set<Int>, comma: Boolean): String {
    if (priced.isEmpty()) return """{"type":"FeatureCollection","features":[]}"""
    return priced.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { p ->
        val c = if (p.price.id in cheapestIds) "1" else "0"
        """{"type":"Feature","properties":{"id":${p.price.id},"p":"${Measures.number(p.price.perLitre, 3, comma)}","c":"$c"},""" +
            """"geometry":{"type":"Point","coordinates":[${p.station.station.point.lon},${p.station.station.point.lat}]}}"""
    }
}

/**
 * Whole-route zoom (a 1200 km ride at zoom 5-6) would draw hundreds of chips and dots on top of
 * each other. Below this zoom only the cheapest station of the route is drawn; from here the
 * others appear too, and close chips hide each other (collision) instead of stacking.
 */
internal const val ROUTE_MARKER_MIN_ZOOM = 9f

private val GoodLight = Color(0xFF1B6B3A)
private val GoodDark = Color(0xFF7BD99A)
private val Ink = Color(0xFF201A17)
private val InkDark = Color(0xFFF0DFD6)
private val ChipDark = Color(0xFF251B15)
private val Orange = Color(0xFFE18A25)

/**
 * With [gated] (no fuel data: every station of the route) the dots and the plain chips wait for
 * [ROUTE_MARKER_MIN_ZOOM]; without it the json already holds only the stations of the reserve points.
 *
 * The price chips on the stations of the active route (#743): a dot on the station and its price
 * above it, the cheapest in green. Only the stations that have a price; a tap gives the station's
 * id to [onTap]. [dark] follows the map's colours.
 */
@Composable
internal fun FuelPriceLayers(json: String, dark: Boolean, gated: Boolean = true, onTap: (Int) -> Unit) {
    val minZoom = if (gated) ROUTE_MARKER_MIN_ZOOM else 0f
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    val cheapest = feature["c"] eq const("1")
    CircleLayer(
        id = "fuel-price-dots",
        source = source,
        minZoom = minZoom,
        color = const(Orange),
        radius = const(5.dp),
        strokeColor = const(Color.White),
        strokeWidth = const(2.dp),
    )
    CircleLayer(
        id = "fuel-price-dot-cheapest",
        source = source,
        filter = cheapest,
        color = const(if (dark) GoodDark else GoodLight),
        radius = const(7.dp),
        strokeColor = const(if (dark) ChipDark else Color.White),
        strokeWidth = const(3.dp),
    )
    chip("fuel-price-chips", source, false, minZoom, if (dark) InkDark else Ink, if (dark) ChipDark else Color.White, onTap)
    chip("fuel-price-chips-cheapest", source, true, minZoom, if (dark) Color(0xFF1A120D) else Color(0xFFFFF8F5), if (dark) GoodDark else GoodLight, onTap)
}

@Composable
private fun chip(
    id: String,
    source: org.maplibre.compose.sources.GeoJsonSource,
    cheap: Boolean,
    minZoom: Float,
    text: Color,
    halo: Color,
    onTap: (Int) -> Unit,
) {
    SymbolLayer(
        id = id,
        source = source,
        filter = feature["c"] eq const(if (cheap) "1" else "0"),
        textField = format(span(feature["p"].asString())),
        // A font of the map style: it is in the saved offline map too.
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(13.sp),
        textColor = const(text),
        textHaloColor = const(halo),
        textHaloWidth = const(4.dp),
        textAnchor = const(SymbolAnchor.Bottom),
        textRadialOffset = const(0.9.em),
        // The cheapest is placed first (top layer) and never hidden; the others give way to it
        // and to each other, and only show from ROUTE_MARKER_MIN_ZOOM.
        minZoom = if (cheap) 0f else minZoom,
        textAllowOverlap = const(cheap),
        textIgnorePlacement = const(cheap),
        hitPadding = 8.dp,
        onClick = { features ->
            val f = features.firstOrNull()
            val tapped = f?.properties?.get("id")?.jsonPrimitive?.intOrNull
            if (f == null || tapped == null || (f.geometry as? Point) == null) ClickResult.Pass else { onTap(tapped); ClickResult.Consume }
        },
    )
}

/**
 * GeoJSON of the planned fuel stops (Ride plan): one point for each, "l" its letter (A, B, C), "s" its slot in the plan
 * (what a tap gives back).
 */
internal fun plannedStopsJson(stops: List<io.github.nanunic9379.rideplan.route.FuelStopPlan>): String {
    if (stops.isEmpty()) return """{"type":"FeatureCollection","features":[]}"""
    return stops.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { s ->
        val p = s.station.station.station.point
        """{"type":"Feature","properties":{"s":${s.slot},"l":"${s.letter}"},"geometry":{"type":"Point","coordinates":[${p.lon},${p.lat}]}}"""
    }
}

/**
 * The planned fuel stops on the route preview: the amber square with its letter, the same sign a fuel stop of the ride
 * has, where there is room for it, and always its dot (#987). A tap on either gives the slot to [onTap].
 */
@Composable
internal fun PlannedFuelLayers(json: String, onTap: (Int) -> Unit) {
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    val tap: FeaturesClickHandler = { features ->
        val tapped = features.firstOrNull()?.properties?.get("s")?.jsonPrimitive?.intOrNull
        if (tapped == null) ClickResult.Pass else { onTap(tapped); ClickResult.Consume }
    }
    CircleLayer(
        id = "planned-fuel-dots",
        source = source,
        color = const(FuelLetterColor),
        radius = const(4.dp),
        strokeColor = const(FuelLetterInk),
        strokeWidth = const(1.5.dp),
        hitPadding = 16.dp,
        onClick = tap,
    )
    SymbolLayer(
        id = "planned-fuel-letters",
        source = source,
        iconImage = image(FuelSignPainter, size = StopSignSize),
        iconPadding = const(SignPadding),
        textField = format(span(feature["l"].asString())),
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(STOP_TEXT_SP.sp),
        textColor = const(FuelLetterInk),
        textPadding = const(0.dp),
        hitPadding = 10.dp,
        onClick = tap,
    )
}
