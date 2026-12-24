package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.day_done_title
import io.github.nanunic9379.rideplan.resources.day_done_tomorrow
import io.github.nanunic9379.rideplan.resources.day_done_tomorrow_route
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.day_done_line
import io.github.nanunic9379.rideplan.resources.day_done_line_no_time
import io.github.nanunic9379.rideplan.resources.day_done_mark
import io.github.nanunic9379.rideplan.resources.ride_plan_go_day
import io.github.nanunic9379.rideplan.resources.nav_arrived_title
import io.github.nanunic9379.rideplan.resources.nav_exit
import io.github.nanunic9379.rideplan.resources.nav_not_now
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import org.jetbrains.compose.resources.stringResource

/**
 * The end of a day of a multi-day ride (#821): which day it closes, how many days the ride has and how long
 * tomorrow's riding is ([nextSeconds], with the rider's pace; null without time).
 */
data class DayDone(val day: Int, val days: Int, val nextSeconds: Double?, val nextFrom: String? = null, val nextTo: String? = null)

/**
 * The Ride Display's line at the end of a day (#821, variant A2): "Day 1 of 3 done" and under it "Tomorrow 5 h 19 min
 * · Pescara to Vasto". A card to read, no buttons: it is never interactive while moving.
 */
@Composable
fun DayDoneCard(done: DayDone, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val tomorrow = when {
        done.nextSeconds != null && done.nextFrom != null && done.nextTo != null ->
            stringResource(Res.string.day_done_tomorrow_route, durationText(done.nextSeconds), done.nextFrom, done.nextTo)
        done.nextSeconds != null -> stringResource(Res.string.day_done_tomorrow, durationText(done.nextSeconds))
        else -> null
    }
    Surface(
        color = scheme.surfaceContainerLowest, contentColor = scheme.onSurface, shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(3.dp, scheme.primary), modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.day_done_title, done.day, done.days), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            if (tomorrow != null) Text(tomorrow, style = MaterialTheme.typography.titleMedium, color = scheme.primary)
        }
    }
}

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

/** The four parts of the day-done dialog, shared by the real dialog and its screenshot. */
private class DaySlots(
    val title: @Composable () -> Unit,
    val text: @Composable () -> Unit,
    val confirm: @Composable () -> Unit,
    val dismiss: @Composable () -> Unit,
)

private fun daySlots(done: DayDone, marked: Boolean, onMark: () -> Unit, onNextDay: () -> Unit, onExit: () -> Unit) = DaySlots(
    title = { Text(stringResource(Res.string.nav_arrived_title)) },
    text = { DayDoneLine(done) },
    confirm = {
        if (marked) {
            Button(onClick = onNextDay, Modifier.heightIn(min = 64.dp), shape = Radius.Control) { Text(stringResource(Res.string.ride_plan_go_day, done.day + 1)) }
        } else {
            Button(onClick = onMark, Modifier.heightIn(min = 64.dp), shape = Radius.Control) { Text(stringResource(Res.string.day_done_mark)) }
        }
    },
    dismiss = {
        TextButton(onClick = onExit, Modifier.heightIn(min = 64.dp)) { Text(stringResource(if (marked) Res.string.nav_exit else Res.string.nav_not_now)) }
    },
)

/** The arrival summary at the end of a day that is not the finish (#821, #829). */
@Composable
fun DayDoneDialog(
    done: DayDone,
    marked: Boolean,
    onMark: () -> Unit,
    onNextDay: () -> Unit,
    onExit: () -> Unit,
) {
    val slots = daySlots(done, marked, onMark, onNextDay, onExit)
    AlertDialog(onDismissRequest = {}, title = slots.title, text = slots.text, confirmButton = slots.confirm, dismissButton = slots.dismiss)
}

/** The same dialog drawn in place (a dialog window is not in a screenshot): for the golden. */
@Composable
fun DayDoneDialogPreview(done: DayDone, marked: Boolean, modifier: Modifier = Modifier) {
    val slots = daySlots(done, marked, {}, {}, {})
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ProvideTextStyle(MaterialTheme.typography.headlineSmall) { slots.title() }
            slots.text()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                slots.dismiss()
                slots.confirm()
            }
        }
    }
}
