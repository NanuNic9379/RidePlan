package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.profile.DayPicker
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.MenuItem
import io.github.nanunic9379.rideplan.profile.RenameDialog
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.menu_done
import io.github.nanunic9379.rideplan.resources.menu_more
import io.github.nanunic9379.rideplan.resources.menu_rename
import io.github.nanunic9379.rideplan.resources.outing_average
import io.github.nanunic9379.rideplan.resources.outing_distance
import io.github.nanunic9379.rideplan.resources.outing_moving
import io.github.nanunic9379.rideplan.resources.ride_options_row
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.TabularFigures
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * A ride the phone recorded by itself (#391), open on the map (#526): the sheet shows what the
 * outing was (distance, moving time, average) instead of a plan, and leads to its statistics.
 */
class RecordedRide(
    val km: Double,
    val movingS: Int,
    val averageKmh: Double,
    /** Opens the outing page with every figure, the curves and the chart. */
    val onStats: () -> Unit,
    val onRename: (String) -> Unit,
    /** "I rode it" on the picked day. */
    val onRidden: (Long) -> Unit,
)

/** The three headline figures of a recorded ride: distance, moving time, average speed. */
@Composable
internal fun RecordedFigures(recorded: RecordedRide, modifier: Modifier = Modifier) {
    val units = LocalUnits.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        RecordedFigure(stringResource(Res.string.outing_distance), distanceText(recorded.km), Modifier.weight(1f))
        RecordedFigure(stringResource(Res.string.outing_moving), durationText(recorded.movingS.toDouble()), Modifier.weight(1f))
        RecordedFigure(stringResource(Res.string.outing_average), Measures.speedText(recorded.averageKmh, units), Modifier.weight(1f))
    }
}

@Composable
private fun RecordedFigure(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge.merge(TabularFigures),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/**
 * The ⋮ of a recorded ride: Rename and I rode it, which a planned ride shows on its "Saved"
 * page; [onOptions] (the route settings) when the ride can be routed again, null = not offered.
 */
@Composable
internal fun RecordedMenu(name: String?, recorded: RecordedRide, onOptions: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var pickDay by remember { mutableStateOf(false) }
    if (rename) RenameDialog(name.orEmpty(), onDismiss = { rename = false }, onSave = { rename = false; recorded.onRename(it) })
    if (pickDay) DayPicker(onDismiss = { pickDay = false }, onPick = { day -> pickDay = false; recorded.onRidden(day) })
    Box {
        IconButton(onClick = { menu = true }, modifier = Modifier.size(Touch.Glove)) {
            Icon(AppIcons.More, contentDescription = stringResource(Res.string.menu_more))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            MenuItem(AppIcons.Edit, stringResource(Res.string.menu_rename)) { menu = false; rename = true }
            MenuItem(AppIcons.Check, stringResource(Res.string.menu_done)) { menu = false; pickDay = true }
            if (onOptions != null) MenuItem(AppIcons.Tune, stringResource(Res.string.ride_options_row)) { menu = false; onOptions() }
        }
    }
}
