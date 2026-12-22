package io.github.nanunic9379.rideplan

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
 * the price as the rider reads it, "c" is "1" for the cheapest of the route, "id" the MIMIT id.
 */
internal fun fuelPriceJson(priced: List<PricedStation>, cheapestId: Int?, comma: Boolean): String {
    if (priced.isEmpty()) return """{"type":"FeatureCollection","features":[]}"""
    return priced.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { p ->
        val c = if (p.price.id == cheapestId) "1" else "0"
        """{"type":"Feature","properties":{"id":${p.price.id},"p":"${Measures.number(p.price.perLitre, 3, comma)}","c":"$c"},""" +
            """"geometry":{"type":"Point","coordinates":[${p.station.station.point.lon},${p.station.station.point.lat}]}}"""
    }
}

private val GoodLight = Color(0xFF1B6B3A)
private val GoodDark = Color(0xFF7BD99A)
private val Ink = Color(0xFF201A17)
private val InkDark = Color(0xFFF0DFD6)
private val ChipDark = Color(0xFF251B15)
private val Orange = Color(0xFFE18A25)

/**
 * The price chips on the stations of the active route (#743): a dot on the station and its price
 * above it, the cheapest in green. Only the stations that have a price; a tap gives the station's
 * id to [onTap]. [dark] follows the map's colours.
 */
@Composable
internal fun FuelPriceLayers(json: String, dark: Boolean, onTap: (Int) -> Unit) {
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    val cheapest = feature["c"] eq const("1")
    CircleLayer(
        id = "fuel-price-dots",
        source = source,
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
    chip("fuel-price-chips", source, false, if (dark) InkDark else Ink, if (dark) ChipDark else Color.White, onTap)
    chip("fuel-price-chips-cheapest", source, true, if (dark) Color(0xFF1A120D) else Color(0xFFFFF8F5), if (dark) GoodDark else GoodLight, onTap)
}

@Composable
private fun chip(
    id: String,
    source: org.maplibre.compose.sources.GeoJsonSource,
    cheap: Boolean,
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
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
        hitPadding = 8.dp,
        onClick = { features ->
            val f = features.firstOrNull()
            val tapped = f?.properties?.get("id")?.jsonPrimitive?.intOrNull
            if (f == null || tapped == null || (f.geometry as? Point) == null) ClickResult.Pass else { onTap(tapped); ClickResult.Consume }
        },
    )
}
