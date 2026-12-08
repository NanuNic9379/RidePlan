package io.github.nanunic9379.rideplan

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.poi_off
import io.github.nanunic9379.rideplan.resources.poi_on
import io.github.nanunic9379.rideplan.resources.poi_toggle
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.route.FuelMap
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.format
import org.maplibre.compose.expressions.dsl.has
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.dsl.not
import org.maplibre.compose.expressions.dsl.span
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.Point
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import io.github.nanunic9379.rideplan.ride.LatLon
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.GeoJsonOptions
import org.maplibre.compose.sources.VectorSource
import org.maplibre.compose.sources.getBaseSource
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.expressions.value.SymbolAnchor

/**
 * Chargers show from this zoom (about a 10 km scale bar on a phone), instead of only from 13.5
 * (#403). Fuel stations too where the phone has no offline list; where it has one, the clustered
 * offline source covers this range and the tile pins start at [FuelMap.PIN_MIN_ZOOM].
 */
private const val FUEL_MIN_ZOOM = FuelMap.CLUSTER_MIN_ZOOM

/** The fuel pin's colour, for the cluster bubbles. */
private val FuelClusterColor = Color(0xFFE18A25)

/** Stations within about 48 px merge, up to zoom 13; the offline layers stop at 13.5 anyway. */
private val FuelClusterOptions = GeoJsonOptions {
    cluster = true
    clusterRadius = 48
    clusterMaxZoom = 13
}

/**
 * Replaces the basemap's tiny category glyphs with the same clear pin treatment as photo spots.
 * [offlineFuel]: GeoJSON of the fuel stations on the phone around the map ([FuelMap]), null when
 * no list covers the area. [onClusterTap] gets the point of a tapped cluster bubble.
 */
@Composable
internal fun MapPoiMarkerLayers(
    showFuelStations: Boolean = true,
    showSpeedCameras: Boolean = true,
    showViewpoints: Boolean = true,
    offlineFuel: String? = null,
    onPinTap: (MapPin) -> Unit = {},
    onClusterTap: (LatLon) -> Unit = {},
) {
    val fuel = rememberVectorPainter(AppIcons.FuelMarker)
    if (showFuelStations && offlineFuel != null) OfflineFuelLayers(offlineFuel, fuel, onPinTap, onClusterTap)
    val source = getBaseSource<VectorSource>("openmaptiles") ?: return
    val charging = rememberVectorPainter(AppIcons.ChargingMarker)
    val viewpoint = rememberVectorPainter(AppIcons.ViewpointMarker)
    val camera = rememberVectorPainter(AppIcons.SpeedCameraMarker)
    // OpenMapTiles puts chargers in class "fuel" too: tell them apart by subclass (#400).
    if (showFuelStations) {
        // One source per zoom range, so no station is drawn twice: the tiles from 13.5; below
        // that the offline clusters, or the tiles where the phone has no list for the area.
        MarkerLayer(source, PinKind.FUEL, "fuel", fuel, onPinTap, minZoom = FuelMap.PIN_MIN_ZOOM)
        if (offlineFuel == null) {
            MarkerLayer(
                source, PinKind.FUEL, "fuel", fuel, onPinTap,
                minZoom = FUEL_MIN_ZOOM, maxZoom = FuelMap.PIN_MIN_ZOOM, id = PinKind.FUEL.layerId + "-low",
            )
        }
        MarkerLayer(source, PinKind.CHARGING, "charging_station", charging, onPinTap, minZoom = FUEL_MIN_ZOOM)
    }
    if (showViewpoints) MarkerLayer(source, PinKind.VIEWPOINT, "viewpoint", viewpoint, onPinTap)
    if (showSpeedCameras) MarkerLayer(source, PinKind.SPEED_CAMERA, "speed_camera", camera, onPinTap)
}

/**
 * The fuel stations on the phone between zoom 11 and 13.5 (#403): close ones merge into one
 * bubble with their count, lone ones keep the fuel pin. From 13.5 the tile pins take over.
 */
@Composable
private fun OfflineFuelLayers(json: String, painter: Painter, onPinTap: (MapPin) -> Unit, onClusterTap: (LatLon) -> Unit) {
    val source = rememberGeoJsonSource(
        GeoJsonData.JsonString(json),
        FuelClusterOptions,
    )
    val isCluster = feature.has("point_count")
    CircleLayer(
        id = "poi-fuel-clusters",
        source = source,
        minZoom = FuelMap.CLUSTER_MIN_ZOOM,
        maxZoom = FuelMap.PIN_MIN_ZOOM,
        filter = isCluster,
        color = const(FuelClusterColor),
        radius = const(15.dp),
        strokeColor = const(Color.White),
        strokeWidth = const(2.5.dp),
        // A tap on a bubble zooms in on its stations.
        onClick = { features ->
            val p = (features.firstOrNull()?.geometry as? Point)?.coordinates
            if (p == null) ClickResult.Pass else { onClusterTap(LatLon(p.latitude, p.longitude)); ClickResult.Consume }
        },
    )
    SymbolLayer(
        id = "poi-fuel-cluster-counts",
        source = source,
        minZoom = FuelMap.CLUSTER_MIN_ZOOM,
        maxZoom = FuelMap.PIN_MIN_ZOOM,
        filter = isCluster,
        textField = format(span(feature["point_count_abbreviated"].asString())),
        // A font of the map style: it is in the saved offline map too.
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(12.sp),
        textColor = const(Color.White),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
    SymbolLayer(
        id = "poi-fuel-offline-markers",
        source = source,
        minZoom = FuelMap.CLUSTER_MIN_ZOOM,
        maxZoom = FuelMap.PIN_MIN_ZOOM,
        filter = !isCluster,
        iconImage = image(painter, size = DpSize(40.dp, 48.dp)),
        iconAnchor = const(SymbolAnchor.Bottom),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
        hitPadding = 6.dp,
        onClick = { features -> pinClick(PinKind.FUEL, features, onPinTap) },
    )
}

@Composable
private fun MarkerLayer(
    source: VectorSource,
    kind: PinKind,
    value: String,
    painter: Painter,
    onPinTap: (MapPin) -> Unit,
    minZoom: Float = 13.5f,
    maxZoom: Float = 24f,
    id: String = kind.layerId,
) {
    SymbolLayer(
        id = id,
        source = source,
        sourceLayer = "poi",
        minZoom = minZoom,
        maxZoom = maxZoom,
        filter = feature["subclass"] eq const(value),
        iconImage = image(painter, size = DpSize(40.dp, 48.dp)),
        iconAnchor = const(SymbolAnchor.Bottom),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
        hitPadding = 6.dp,
        // A tap on a pin opens its card (#401); only on demand, so the pin switches above cover it.
        onClick = { features -> pinClick(kind, features, onPinTap) },
    )
}

private fun pinClick(kind: PinKind, features: List<Feature<*, JsonObject?>>, onPinTap: (MapPin) -> Unit): ClickResult {
    val f = features.firstOrNull()
    val p = (f?.geometry as? Point)?.coordinates
    return if (f == null || p == null) ClickResult.Pass else {
        fun text(key: String) = f.properties?.get(key)?.jsonPrimitive?.contentOrNull
        onPinTap(MapPin(kind, LatLon(p.latitude, p.longitude), text("name"), text("brand")))
        ClickResult.Consume
    }
}

/** Map button (#403): hides or shows the fuel, charger, viewpoint and speed camera pins together. */
@Composable
internal fun MapPoiToggle(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val state = stringResource(if (on) Res.string.poi_on else Res.string.poi_off)
    SmallFloatingActionButton(
        onClick = onToggle,
        modifier = modifier.size(io.github.nanunic9379.rideplan.ui.Touch.Glove).semantics { role = Role.Switch; stateDescription = state },
        containerColor = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Icon(AppIcons.Pin, contentDescription = stringResource(Res.string.poi_toggle))
    }
}
