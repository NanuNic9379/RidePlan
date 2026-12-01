package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.RoadSurfacePicker
import io.github.nanunic9379.rideplan.profile.RoadSurface
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nav_end_confirm
import io.github.nanunic9379.rideplan.resources.nav_end_done
import io.github.nanunic9379.rideplan.resources.nav_end_title
import io.github.nanunic9379.rideplan.resources.nav_keep_going
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * "End navigation?" (#66): a wet glove on Exit or an edge swipe must not end guidance in the
 * middle of a pass. Two full-width 56 dp buttons, "Keep navigating" on top, far from the finger
 * that just touched Exit at the bottom; tapping outside or Back keeps navigating. With
 * [onEndDone] the ride can be ended and marked as done in the same step, with the road surface
 * the rider picks here (#296 D1; "Not specified" unless they tap one).
 */
@Composable
internal fun EndNavigationDialog(onEnd: () -> Unit, onKeep: () -> Unit, onEndDone: ((RoadSurface?) -> Unit)? = null) {
    var surface by remember { mutableStateOf<RoadSurface?>(null) }
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(Res.string.nav_end_title)) },
        text = if (onEndDone != null) ({ RoadSurfacePicker(surface, minCellHeight = Touch.Glove) { surface = it } }) else null,
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onKeep, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = Radius.Control) {
                    Text(stringResource(Res.string.nav_keep_going), style = MaterialTheme.typography.titleMedium)
                }
                if (onEndDone != null) OutlinedButton(
                    onClick = { onEndDone(surface) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = Radius.Control,
                ) {
                    Text(stringResource(Res.string.nav_end_done), style = MaterialTheme.typography.titleMedium)
                }
                OutlinedButton(
                    onClick = onEnd,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = Radius.Control,
                ) {
                    Text(stringResource(Res.string.nav_end_confirm), style = MaterialTheme.typography.titleMedium)
                }
            }
        },
    )
}
