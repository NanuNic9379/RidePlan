package io.github.nanunic9379.rideplan.ride

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.day_title
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.format
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.dsl.textOffset
import org.maplibre.compose.expressions.dsl.span
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.GeoJsonSource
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

/** How far around a day end the road is looked at to choose the side of its label. */
private const val SIDE_LOOK_KM = 20.0

/** True when the label of a day ending at [end] goes west of its point: most of the [road] around it lies east. */
internal fun dayLabelWest(end: LatLon, road: List<LatLon>): Boolean =
    // The latitude first: a long road has tens of thousands of points, most of them far.
    road.filter { abs(it.lat - end.lat) < 0.2 && distanceKm(end, it) <= SIDE_LOOK_KM }.sumOf { it.lon - end.lon } > 0.0

/** A day end as the map draws it: the [number] of the day, its [name] ("Day 2") and the side of its label. */
internal data class DayLabel(val number: Int, val name: String, val point: LatLon, val west: Boolean)

/** Hand-made GeoJSON: one point per day end, with what can be written on it as text. */
internal fun dayEndsJson(ends: List<DayLabel>): String =
    ends.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { e ->
        """{"type":"Feature","properties":{"day":${JsonPrimitive(e.name)},"num":"${e.number}","west":"${if (e.west) 1 else 0}"},"geometry":{"type":"Point","coordinates":[${e.point.lon},${e.point.lat}]}}"""
    }

private const val DAY_TEXT_SP = 13

/** Below this zoom a day end has only its small chip: the words would cover the road of a long trip. */
private const val DAY_NAME_MIN_ZOOM = 7f

/** The day ends of a ride ready for the map: their [source] and the labels in it. */
internal class DayEndsView(val source: GeoJsonSource, val labels: List<DayLabel>)

@Composable
internal fun rememberDayEnds(ride: Ride): DayEndsView {
    val ends = remember(ride) { dayEnds(ride).map { (day, p) -> Triple(day, p, dayLabelWest(p, ride.track)) } }
    val labels = ends.map { (day, p, west) -> DayLabel(day, stringResource(Res.string.day_title, day), p, west) }
    val json = remember(labels) { dayEndsJson(labels) }
    return DayEndsView(rememberGeoJsonSource(GeoJsonData.JsonString(json)), labels)
}

/** The dot of each day end on the road: it stays when there is no room for a label. */
@Composable
internal fun DayEndDots(ends: DayEndsView) {
    if (ends.labels.isEmpty()) return
    CircleLayer(
        id = "ride-day-ends",
        source = ends.source,
        color = const(DayEndPainter.Ink),
        radius = const(5.dp),
        strokeColor = const(Color.White),
        strokeWidth = const(2.dp),
    )
}

/**
 * A dark label with a moon beside the end of each day (#12, #987): never to be taken for a stop. It says "Day 2" seen
 * from near and where there is room; else a small chip with the number of the day; else only the dot.
 */
@Composable
internal fun DayEndSigns(ends: DayEndsView) {
    if (ends.labels.isEmpty()) return
    // From the last layer to the first is the order in which the map gives room: the named labels, then the chips.
    DaySigns(ends, compact = true, west = false)
    DaySigns(ends, compact = true, west = true)
    DaySigns(ends, compact = false, west = false)
    DaySigns(ends, compact = false, west = true)
}

@Composable
private fun DaySigns(ends: DayEndsView, compact: Boolean, west: Boolean) {
    val words = ends.labels.map { if (compact) it.number.toString() else it.name }
    // The label is as wide as its longest text; the map writes in a size of its own, whatever the text size of the phone.
    val measurer = rememberTextMeasurer()
    val sign = remember(words, west) {
        val style = TextStyle(fontSize = DAY_TEXT_SP.sp, fontWeight = FontWeight.Medium)
        val width = words.maxOf { measurer.measure(it, style, density = Density(1f)).size.width }
        DayEndPainter(width.toFloat(), compact, west)
    }
    val side = feature["west"] eq const(if (west) "1" else "0")
    SymbolLayer(
        id = "ride-day-${if (compact) "chips" else "names"}-${if (west) "west" else "east"}",
        source = ends.source,
        minZoom = if (compact) 0f else DAY_NAME_MIN_ZOOM,
        filter = side,
        iconImage = image(sign, size = sign.dpSize),
        iconAnchor = const(if (west) SymbolAnchor.Right else SymbolAnchor.Left),
        iconOffset = const(DpOffset(sign.offset.dp, 0.dp)),
        iconPadding = const(SignPadding),
        textField = format(span(feature[if (compact) "num" else "day"].asString())),
        // A font of the map style: it is in the saved offline map too.
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(DAY_TEXT_SP.sp),
        textColor = const(Color.White),
        textOffset = textOffset((sign.textCenter / DAY_TEXT_SP).em, 0.em),
        textPadding = const(0.dp),
    )
}
