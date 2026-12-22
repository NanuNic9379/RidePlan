package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.SavedPlace
import io.github.nanunic9379.rideplan.profile.vector
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.places_all
import io.github.nanunic9379.rideplan.resources.quick_add_place
import io.github.nanunic9379.rideplan.resources.quick_go_to
import io.github.nanunic9379.rideplan.resources.quick_home_hint
import io.github.nanunic9379.rideplan.ui.AppIcons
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
private fun PlacePill(onClick: () -> Unit, enabled: Boolean = true, outlined: Boolean = false, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (outlined) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = if (outlined) 0.dp else 2.dp,
        border = if (outlined) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = Modifier.heightIn(min = Touch.Min),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

/**
 * "Go to" on the Rides page (#170): the same places as the Explore row, one tap each, then "Add"
 * (the Saved places page). [onGo] starts the quick trip; the sheet that follows asks only for what
 * the trip needs. Names are drawn on screen only.
 */
@Composable
fun HomePlacesRow(
    places: List<SavedPlace>,
    onGo: (SavedPlace) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.quick_go_to),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            places.forEach { place ->
                PlacePill(onClick = { onGo(place) }) {
                    Icon(place.pin.vector, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(place.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (places.size < SavedPlace.MAX_PLACES) {
                PlacePill(onClick = onAdd, outlined = true) {
                    Icon(AppIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Text(stringResource(Res.string.quick_add_place), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        Text(
            stringResource(Res.string.quick_home_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}
