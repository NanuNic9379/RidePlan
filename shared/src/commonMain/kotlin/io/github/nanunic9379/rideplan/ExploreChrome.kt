package io.github.nanunic9379.rideplan

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.Avatar
import io.github.nanunic9379.rideplan.profile.PlaceIcon
import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.SavedPlace
import io.github.nanunic9379.rideplan.profile.marker
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.explore_profile
import io.github.nanunic9379.rideplan.resources.explore_rides_entry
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
 * rider's avatar at its end (#608): their picture when they set one, else their initial.
 * The avatar opens the profile; the rest of the pill opens planning.
 */
@Composable
fun ExploreSearchPill(
    profile: Profile,
    onClick: () -> Unit,
    onProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profileLabel = stringResource(Res.string.explore_profile)
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth().heightIn(min = Touch.Glove),
    ) {
        Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // Two separate targets, so a screen reader finds both the search and the profile.
            Row(
                Modifier.weight(1f).heightIn(min = Touch.Glove).clip(CircleShape).clickable(onClick = onClick).padding(start = 20.dp),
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
            }
            Box(
                Modifier.size(Touch.Glove).clip(CircleShape).clickable(role = Role.Button, onClickLabel = profileLabel, onClick = onProfile)
                    .semantics { contentDescription = profileLabel },
                contentAlignment = Alignment.Center,
            ) {
                Avatar(profile.name, profile.color, 36.dp, picture = profile.picture)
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

/** The way into the community rides (#98): a small chip under the search pill, shown only while that feature is on. */
@Composable
fun ExploreRidesEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
        modifier = modifier.heightIn(min = 36.dp),
    ) {
        Row(
            Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).heightIn(min = 36.dp).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Route, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(Res.string.explore_rides_entry), style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
