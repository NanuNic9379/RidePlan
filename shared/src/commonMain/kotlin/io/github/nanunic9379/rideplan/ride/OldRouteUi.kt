package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.old_route_by
import io.github.nanunic9379.rideplan.resources.old_route_close
import io.github.nanunic9379.rideplan.resources.old_route_by_reason
import io.github.nanunic9379.rideplan.resources.old_route_hide
import io.github.nanunic9379.rideplan.resources.old_route_new
import io.github.nanunic9379.rideplan.resources.old_route_old
import io.github.nanunic9379.rideplan.resources.old_route_plain
import io.github.nanunic9379.rideplan.resources.old_route_reason
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.stringResource

/**
 * "Route updated by Marco: landslide on the SP12" at the top of the map (#159), a legend for the
 * new and the old road, and a button that takes the grey road off. Without an old road to show
 * (hidden, or the ride had none) it is just the sentence.
 */
@Composable
fun OldRouteBanner(view: OldRoute.View, onHide: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(AppIcons.Route, contentDescription = null, modifier = Modifier.size(24.dp))
                Text(bannerText(view), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (view.showOld) {
                    LegendKey(RouteLegendOrange, stringResource(Res.string.old_route_new))
                    LegendKey(OldRouteGrey, stringResource(Res.string.old_route_old))
                }
                Box(Modifier.weight(1f))
                // Without an old road the same button just closes the banner.
                TextButton(onClick = onHide, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(stringResource(if (view.showOld) Res.string.old_route_hide else Res.string.old_route_close))
                }
            }
        }
    }
}

private val RouteLegendOrange = io.github.nanunic9379.rideplan.ui.Brand.Orange

@Composable
private fun bannerText(view: OldRoute.View): String = when (view.wording) {
    OldRoute.Wording.BY_AND_REASON -> stringResource(Res.string.old_route_by_reason, view.by, view.reason)
    OldRoute.Wording.BY -> stringResource(Res.string.old_route_by, view.by)
    OldRoute.Wording.REASON -> stringResource(Res.string.old_route_reason, view.reason)
    OldRoute.Wording.PLAIN -> stringResource(Res.string.old_route_plain)
}

@Composable
private fun LegendKey(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(width = 22.dp, height = 4.dp).background(color, RoundedCornerShape(2.dp)))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
