package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.bundle_already_saved
import io.github.nanunic9379.rideplan.resources.bundle_file_hint
import io.github.nanunic9379.rideplan.resources.bundle_file_summary
import io.github.nanunic9379.rideplan.resources.bundle_import
import io.github.nanunic9379.rideplan.resources.bundle_link_hint
import io.github.nanunic9379.rideplan.resources.bundle_not_now
import io.github.nanunic9379.rideplan.resources.bundle_privacy_note
import io.github.nanunic9379.rideplan.resources.bundle_received
import io.github.nanunic9379.rideplan.resources.bundle_left_out
import io.github.nanunic9379.rideplan.resources.bundle_update
import io.github.nanunic9379.rideplan.resources.bundle_share_file
import io.github.nanunic9379.rideplan.resources.bundle_share_link
import io.github.nanunic9379.rideplan.resources.bundle_share_title
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.qr_title
import io.github.nanunic9379.rideplan.resources.ride_stops
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What Share does with several selected rides (#850): RidePlan has already picked the way, so
 * this shows only that one: the QR and link when the rides fit, else the file for the share sheet.
 */
@Composable
internal fun BundleShareDialog(
    plan: RideBundle.Plan,
    sendLink: ((String) -> Unit)?,
    sendFile: ((name: String, content: String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val link = plan.link
    val file = plan.file
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(if (link != null) AppIcons.Qr else AppIcons.File, contentDescription = null) },
        title = { Text(pluralStringResource(Res.plurals.bundle_share_title, plan.count, plan.count)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (link != null) {
                    // Always black on white, even with the dark theme: cameras read it better.
                    Box(Modifier.background(Color.White, MaterialTheme.shapes.medium).padding(16.dp)) {
                        Image(rememberQrCodePainter(link), contentDescription = stringResource(Res.string.qr_title), modifier = Modifier.size(240.dp))
                    }
                    Text(stringResource(Res.string.bundle_link_hint), style = MaterialTheme.typography.bodyMedium)
                } else if (file != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.File, contentDescription = null)
                        Column {
                            Text(RideBundle.fileName(plan.count), style = MaterialTheme.typography.titleMedium)
                            Text(
                                pluralStringResource(Res.plurals.bundle_file_summary, plan.count, plan.count, sizeText(file.encodeToByteArray().size)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(stringResource(Res.string.bundle_file_hint), style = MaterialTheme.typography.bodyMedium)
                }
                Text(stringResource(Res.string.bundle_privacy_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            if (link != null && sendLink != null) {
                Button(onClick = { sendLink(link) }, shape = Radius.Control) { Text(stringResource(Res.string.bundle_share_link)) }
            } else if (file != null && sendFile != null) {
                Button(onClick = { sendFile(RideBundle.fileName(plan.count), file); onDismiss() }, shape = Radius.Control) { Text(stringResource(Res.string.bundle_share_file)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } },
    )
}

private fun sizeText(bytes: Int): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${(bytes + 512) / 1024} KB"
    else -> "${(bytes * 10L / (1024 * 1024)) / 10.0} MB"
}

/**
 * Rides received in one go (#850): every ride is ticked unless it is already saved, which is
 * flagged and left out; [onImport] gets the ticked ones.
 */
@Composable
internal fun BundleImportDialog(
    received: RideBundle.Received,
    saved: List<SavedRide>,
    onImport: (List<Ride>) -> Unit,
    onDismiss: () -> Unit,
) {
    val status = remember(received, saved) { received.rides.map { RideBundle.status(it, saved) } }
    val ticks = remember(received) { mutableStateListOf<Boolean>().apply { addAll(RideBundle.defaultTicks(received, saved)) } }
    val count = ticks.count { it }
    val total = received.rides.size
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Download, contentDescription = null) },
        title = { Text(pluralStringResource(Res.plurals.bundle_received, total, total)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (received.leftOut > 0) {
                    Text(
                        pluralStringResource(Res.plurals.bundle_left_out, received.leftOut, received.leftOut),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                received.rides.forEachIndexed { i, ride ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Touch.Min)
                            .toggleable(value = ticks[i], role = Role.Checkbox, onValueChange = { ticks[i] = it }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = ticks[i], onCheckedChange = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(ride.name?.ifBlank { null } ?: ride.stops.firstOrNull()?.name.orEmpty(), style = MaterialTheme.typography.titleMedium, maxLines = 2)
                            val line = buildList {
                                if (ride.lengthKm > 0) add(distanceText(ride.lengthKm))
                                add(pluralStringResource(Res.plurals.ride_stops, ride.stops.size, ride.stops.size))
                            }.joinToString(" · ")
                            Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            when (status[i]) {
                                RideBundle.Status.SAVED -> Text(stringResource(Res.string.bundle_already_saved), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                RideBundle.Status.UPDATE -> Text(stringResource(Res.string.bundle_update), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                RideBundle.Status.NEW -> {}
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = count > 0,
                onClick = { onImport(received.rides.filterIndexed { i, _ -> ticks[i] }) },
                shape = Radius.Control,
            ) { Text(pluralStringResource(Res.plurals.bundle_import, count, count)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.bundle_not_now)) } },
    )
}
