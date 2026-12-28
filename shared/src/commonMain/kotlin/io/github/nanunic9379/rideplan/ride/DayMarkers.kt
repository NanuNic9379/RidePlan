package io.github.nanunic9379.rideplan.ride

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.day_title
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.format
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.dsl.textOffset
import org.maplibre.compose.expressions.dsl.span
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource

/**
 * Where each day of a multi-day trip ends (#12): the day number and the point.
 * The last day ends at the finish, which already has its own marker, so it is left out.
 * Without a real road only the days that end at a stop are shown: a point "on the road" would
 * sit on a straight line that the map does not draw.
 */
internal fun dayEnds(ride: Ride): List<Pair<Int, LatLon>> {
    if (!Stages.active(ride)) return emptyList()
    val days = Stages.split(ride)
    if (days.size < 2) return emptyList()
    return days.dropLast(1)
        .filter { !ride.straightLines || it.endStop != null }
        .map { it.day to it.stops.last().point }
}

/** Hand-made GeoJSON: one point per day end, with what is written on it ("Day 2") as text. */
internal fun dayEndsJson(ends: List<Pair<String, LatLon>>): String =
    ends.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { (day, p) ->
        """{"type":"Feature","properties":{"day":${JsonPrimitive(day)}},"geometry":{"type":"Point","coordinates":[${p.lon},${p.lat}]}}"""
    }

private const val DAY_TEXT_SP = 13

/** A dark label with a moon at the end of each day (#12, #987), above the stops: never to be taken for one of them. */
@Composable
fun DayEndLayers(ride: Ride) {
    val ends = remember(ride) { dayEnds(ride) }
    val named = ends.map { (day, p) -> stringResource(Res.string.day_title, day) to p }
    val json = remember(named) { dayEndsJson(named) }
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    if (named.isEmpty()) return
    // The label is as wide as its longest text; the map writes in a size of its own, whatever the text size of the phone.
    val measurer = rememberTextMeasurer()
    val label = remember(named.map { it.first }) {
        val style = TextStyle(fontSize = DAY_TEXT_SP.sp, fontWeight = FontWeight.Medium)
        DayEndPainter(named.maxOf { measurer.measure(it.first, style, density = Density(1f)).size.width }.toFloat())
    }
    CircleLayer(
        id = "ride-day-ends",
        source = source,
        color = const(DayEndPainter.Ink),
        radius = const(5.dp),
        strokeColor = const(Color.White),
        strokeWidth = const(2.dp),
    )
    SymbolLayer(
        id = "ride-day-numbers",
        source = source,
        iconImage = image(label, size = label.dpSize),
        iconAnchor = const(SymbolAnchor.Left),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
        textField = format(span(feature["day"].asString())),
        // A font of the map style: it is in the saved offline map too.
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(DAY_TEXT_SP.sp),
        textColor = const(Color.White),
        textOffset = textOffset((label.textCenter / DAY_TEXT_SP).em, 0.em),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
}
