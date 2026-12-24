package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.location_blocked_confirm
import io.github.nanunic9379.rideplan.resources.location_blocked_text
import io.github.nanunic9379.rideplan.resources.location_blocked_title
import io.github.nanunic9379.rideplan.resources.location_dialog_not_now
import io.github.nanunic9379.rideplan.resources.location_off_confirm
import io.github.nanunic9379.rideplan.resources.location_off_text
import io.github.nanunic9379.rideplan.resources.location_off_title
import org.jetbrains.compose.resources.stringResource

/** What the location button has to do before it can look for a position (#846). */
enum class LocationGate {
    /** Go and look for the position. */
    READY,

    /** The permission was not given yet: the normal permission request. */
    ASK_PERMISSION,

    /** The permission is given but the phone's location switch is off: explain, then open its settings. */
    SERVICES_OFF,

    /** The permission was refused for good: the system will not ask again, only the app settings can. */
    PERMISSION_BLOCKED,
    ;

    companion object {
        /**
         * Decides from what the phone says. [askToTurnOn] is the settings switch "Ask to turn on
         * location": off, the button behaves as it always did (no dialog).
         */
        fun decide(granted: Boolean, servicesOn: Boolean, permanentlyDenied: Boolean, askToTurnOn: Boolean = true): LocationGate = when {
            !granted && permanentlyDenied && askToTurnOn -> PERMISSION_BLOCKED
            !granted -> ASK_PERMISSION
            !servicesOn && askToTurnOn -> SERVICES_OFF
            else -> READY
        }
    }
}

/** The dialog of [LocationGate.SERVICES_OFF] ([blocked] false) or [LocationGate.PERMISSION_BLOCKED] (true). */
@Composable
fun LocationGateDialog(blocked: Boolean, onNotNow: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNotNow,
        title = { Text(stringResource(if (blocked) Res.string.location_blocked_title else Res.string.location_off_title)) },
        text = { Text(stringResource(if (blocked) Res.string.location_blocked_text else Res.string.location_off_text)) },
        dismissButton = { TextButton(onClick = onNotNow) { Text(stringResource(Res.string.location_dialog_not_now)) } },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(if (blocked) Res.string.location_blocked_confirm else Res.string.location_off_confirm)) }
        },
    )
}

/** The same dialog drawn in place (a dialog window is not in a screenshot): for the golden. */
@Composable
fun LocationGateDialogPreview(blocked: Boolean, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                Text(stringResource(if (blocked) Res.string.location_blocked_title else Res.string.location_off_title))
            }
            Text(stringResource(if (blocked) Res.string.location_blocked_text else Res.string.location_off_text))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {}) { Text(stringResource(Res.string.location_dialog_not_now)) }
                TextButton(onClick = {}) { Text(stringResource(if (blocked) Res.string.location_blocked_confirm else Res.string.location_off_confirm)) }
            }
        }
    }
}
