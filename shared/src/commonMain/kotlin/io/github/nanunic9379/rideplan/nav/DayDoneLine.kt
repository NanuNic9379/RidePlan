package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.day_done_line
import io.github.nanunic9379.rideplan.resources.day_done_line_no_time
import io.github.nanunic9379.rideplan.resources.nav_arrived_title
import io.github.nanunic9379.rideplan.resources.nav_exit
import io.github.nanunic9379.rideplan.resources.nav_not_now
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import org.jetbrains.compose.resources.stringResource

/**
 * The one line of the Ride Display at the end of a day of a multi-day ride (#821): "Day 1 of 3 done,
 * tomorrow 5 h 19 min". Shown only at the day end, never while riding and never spoken.
 */
@Composable
fun DayDoneLine(done: DayDone, modifier: Modifier = Modifier) {
    val text = done.nextSeconds?.let { stringResource(Res.string.day_done_line, done.day, done.days, durationText(it)) }
        ?: stringResource(Res.string.day_done_line_no_time, done.day, done.days)
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer, shape = MaterialTheme.shapes.large, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(AppIcons.Home, contentDescription = null)
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** The arrival summary at a day end that is not the finish (#821). */
@Composable
fun DayDoneDialog(done: DayDone, onDismiss: () -> Unit, onExit: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.nav_arrived_title)) },
        text = { DayDoneLine(done) },
        confirmButton = {
            Button(onClick = { onDismiss(); onExit() }, Modifier.heightIn(min = 64.dp), shape = Radius.Control) { Text(stringResource(Res.string.nav_exit)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, Modifier.heightIn(min = 64.dp)) { Text(stringResource(Res.string.nav_not_now)) }
        },
    )
}
