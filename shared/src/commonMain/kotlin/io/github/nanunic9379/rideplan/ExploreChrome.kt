package io.github.nanunic9379.rideplan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.PlaceIcon
import io.github.nanunic9379.rideplan.profile.SavedPlace
import io.github.nanunic9379.rideplan.profile.marker
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.explore_search_hint
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource

/**
 * The top of the Explore map (#500): one pill, "Where to?", that opens planning, with the
 * rider's initial at its end. Tapping anywhere on it is the same action.
 */
@Composable
fun ExploreSearchPill(name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth().heightIn(min = Touch.Glove),
    ) {
        Row(
            Modifier.padding(start = 20.dp, end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(Res.string.explore_search_hint),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // The initial is decoration: the pill already says where it goes.
            Box(
                Modifier.size(36.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape).clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                val initial = name.trim().firstOrNull()?.uppercase()
                if (initial != null) {
                    Text(initial, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                } else {
                    Icon(AppIcons.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * The saved places as fixed pins (#501), each with the icon the rider chose, one layer per icon.
 * A tap on a pin gets its name and point through [onPinTap], like the fuel and viewpoint pins.
 * The places stay on the phone: they are drawn on the map and go nowhere.
 */
@Composable
internal fun SavedPlaceLayers(places: List<SavedPlace>, onPinTap: (MapPin) -> Unit) {
    PlaceIcon.entries.forEach { icon ->
        val group = places.filter { it.pin == icon }
        if (group.isNotEmpty()) key(icon) { SavedPlaceIconLayer(icon, group, onPinTap) }
    }
}

@Composable
private fun SavedPlaceIconLayer(icon: PlaceIcon, places: List<SavedPlace>, onPinTap: (MapPin) -> Unit) {
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(savedPlacesJson(places)))
    SymbolLayer(
        id = PinKind.SAVED_PLACE.layerId + "-" + icon.key,
        source = source,
        iconImage = image(rememberVectorPainter(icon.marker), size = DpSize(40.dp, 48.dp)),
        iconAnchor = const(SymbolAnchor.Bottom),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
        hitPadding = 6.dp,
        onClick = { features -> pinClick(PinKind.SAVED_PLACE, features, onPinTap) },
    )
}

/** The places as GeoJSON points with their name, for the tap card. */
internal fun savedPlacesJson(places: List<SavedPlace>): String =
    places.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { p ->
        """{"type":"Feature","properties":{"name":${JsonPrimitive(p.name)}},"geometry":{"type":"Point","coordinates":[${p.lon},${p.lat}]}}"""
    }
