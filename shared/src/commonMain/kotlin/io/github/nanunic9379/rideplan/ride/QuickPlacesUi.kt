package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.SavedPlace
import io.github.nanunic9379.rideplan.profile.vector
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.places_all
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * The saved places (#170) as one tap each under the search pill of the Explore map: "Go to"
 * starts the fastest road from where the rider is. Each pill wears the icon the rider chose
 * (#501); the last one, "All places", opens the list. Names are drawn on screen only; nothing
 * here is logged or sent.
 */
@Composable
fun QuickPlacesRow(
    places: List<SavedPlace>,
    enabled: Boolean,
    onGo: (SavedPlace) -> Unit,
    onAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        places.forEach { place ->
            PlacePill(onClick = { onGo(place) }, enabled = enabled) {
                Icon(place.pin.vector, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(place.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        PlacePill(onClick = onAll) {
            Text(stringResource(Res.string.places_all), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** One rounded pill of the row: at least 48 dp tall, the icon and the name side by side. */
@Composable
private fun PlacePill(onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 2.dp,
        modifier = Modifier.heightIn(min = Touch.Min),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}
