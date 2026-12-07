package io.github.nanunic9379.rideplan

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.spatialk.geojson.Point
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import io.github.nanunic9379.rideplan.ride.LatLon
import org.maplibre.compose.sources.VectorSource
import org.maplibre.compose.sources.getBaseSource
import org.maplibre.compose.expressions.value.SymbolAnchor

/**
 * Fuel stations and chargers show from this zoom (about a 10 km scale bar on a phone), instead of
 * only from 13.5 (#403). Vector tiles carry no counts, so they cannot merge into one marker here.
 */
private const val FUEL_MIN_ZOOM = 11f

/** Replaces the basemap's tiny category glyphs with the same clear pin treatment as photo spots. */
@Composable
internal fun MapPoiMarkerLayers(showFuelStations: Boolean = true, showSpeedCameras: Boolean = true, showViewpoints: Boolean = true, onPinTap: (MapPin) -> Unit = {}) {
    val source = getBaseSource<VectorSource>("openmaptiles") ?: return
    val fuel = rememberVectorPainter(AppIcons.FuelMarker)
    val charging = rememberVectorPainter(AppIcons.ChargingMarker)
    val viewpoint = rememberVectorPainter(AppIcons.ViewpointMarker)
    val camera = rememberVectorPainter(AppIcons.SpeedCameraMarker)
    // OpenMapTiles puts chargers in class "fuel" too: tell them apart by subclass (#400).
    if (showFuelStations) {
        MarkerLayer(source, PinKind.FUEL, "fuel", fuel, onPinTap, minZoom = FUEL_MIN_ZOOM)
        MarkerLayer(source, PinKind.CHARGING, "charging_station", charging, onPinTap, minZoom = FUEL_MIN_ZOOM)
    }
    if (showViewpoints) MarkerLayer(source, PinKind.VIEWPOINT, "viewpoint", viewpoint, onPinTap)
    if (showSpeedCameras) MarkerLayer(source, PinKind.SPEED_CAMERA, "speed_camera", camera, onPinTap)
}

@Composable
private fun MarkerLayer(source: VectorSource, kind: PinKind, value: String, painter: androidx.compose.ui.graphics.painter.Painter, onPinTap: (MapPin) -> Unit, minZoom: Float = 13.5f) {
    SymbolLayer(
        id = kind.layerId,
        source = source,
        sourceLayer = "poi",
        minZoom = minZoom,
        filter = feature["subclass"] eq const(value),
        iconImage = image(painter, size = DpSize(40.dp, 48.dp)),
        iconAnchor = const(SymbolAnchor.Bottom),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
        hitPadding = 6.dp,
        // A tap on a pin opens its card (#401); only on demand, so the pin switches above cover it.
        onClick = { features ->
            val f = features.firstOrNull()
            val p = (f?.geometry as? Point)?.coordinates
            if (f == null || p == null) ClickResult.Pass else {
                fun text(key: String) = f.properties?.get(key)?.jsonPrimitive?.contentOrNull
                onPinTap(MapPin(kind, LatLon(p.latitude, p.longitude), text("name"), text("brand")))
                ClickResult.Consume
            }
        },
    )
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
