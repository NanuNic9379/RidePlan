package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.SavedPlace
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch

/**
 * The saved places (#170) as one tap each on the Explore map: "Go to" starts the fastest road from
 * where the rider is. Names are drawn on screen only; nothing here is logged or sent.
 */
@Composable
fun QuickPlacesRow(places: List<SavedPlace>, enabled: Boolean, onGo: (SavedPlace) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        places.forEach { place ->
            AssistChip(
                onClick = { onGo(place) },
                enabled = enabled,
                label = { Text(place.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(AppIcons.Pin, contentDescription = null) },
                modifier = Modifier.heightIn(min = Touch.Glove),
            )
        }
    }
}
