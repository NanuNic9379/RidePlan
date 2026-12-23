package io.github.nanunic9379.rideplan.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.update_action
import io.github.nanunic9379.rideplan.resources.update_available_beta_text
import io.github.nanunic9379.rideplan.resources.update_available_beta_title
import io.github.nanunic9379.rideplan.resources.update_available_text
import io.github.nanunic9379.rideplan.resources.update_channel_beta
import io.github.nanunic9379.rideplan.resources.update_channel_stable
import io.github.nanunic9379.rideplan.resources.update_checksum_title
import io.github.nanunic9379.rideplan.resources.update_migration_ok
import io.github.nanunic9379.rideplan.resources.update_migration_text
import io.github.nanunic9379.rideplan.resources.update_migration_title
import io.github.nanunic9379.rideplan.resources.update_open_releases
import io.github.nanunic9379.rideplan.resources.update_see_changes
import io.github.nanunic9379.rideplan.resources.update_signature_title
import io.github.nanunic9379.rideplan.resources.update_available_title
import io.github.nanunic9379.rideplan.resources.update_downloading
import io.github.nanunic9379.rideplan.resources.update_err_aborted
import io.github.nanunic9379.rideplan.resources.update_err_checksum
import io.github.nanunic9379.rideplan.resources.update_err_download
import io.github.nanunic9379.rideplan.resources.update_err_network
import io.github.nanunic9379.rideplan.resources.update_err_other
import io.github.nanunic9379.rideplan.resources.update_err_signature
import io.github.nanunic9379.rideplan.resources.update_failed_title
import io.github.nanunic9379.rideplan.resources.update_installing_text
import io.github.nanunic9379.rideplan.resources.update_installing_title
import io.github.nanunic9379.rideplan.resources.update_later
import io.github.nanunic9379.rideplan.resources.update_open_settings
import io.github.nanunic9379.rideplan.resources.update_permission_text
import io.github.nanunic9379.rideplan.resources.update_permission_title
import io.github.nanunic9379.rideplan.resources.update_retry
import io.github.nanunic9379.rideplan.ui.Radius
import org.jetbrains.compose.resources.stringResource

/** Banner at the top over the map. Non-blocking: "Later" closes it until the next launch. */
@Composable
fun UpdateBanner(
    state: UpdateUi,
    onUpdate: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** "See changes" on a Beta offer: opens the Release page of the offered version. */
    onSeeChanges: (String) -> Unit = {},
    /** The signature-mismatch card sends the rider to the Releases page. */
    onOpenReleases: () -> Unit = {},
) {
    Card(modifier.safeDrawingPadding().padding(12.dp).fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (state) {
                is UpdateUi.Available -> {
                    val beta = UpdateChannels.ENABLED && state.channel == UpdateChannel.BETA
                    // The channel is always visible (#183), while channels are on.
                    if (UpdateChannels.ENABLED) {
                        Text(
                            stringResource(if (beta) Res.string.update_channel_beta else Res.string.update_channel_stable),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        stringResource(if (beta) Res.string.update_available_beta_title else Res.string.update_available_title, state.versionName),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    state.notes?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Text(stringResource(if (beta) Res.string.update_available_beta_text else Res.string.update_available_text))
                    val tag = state.tag
                    Actions(
                        primary = stringResource(Res.string.update_action),
                        onPrimary = onUpdate,
                        onDismiss = onDismiss,
                        secondary = if (beta && tag != null) stringResource(Res.string.update_see_changes) else null,
                        onSecondary = { tag?.let(onSeeChanges) },
                    )
                }
                is UpdateUi.Downloading -> {
                    Text(stringResource(Res.string.update_downloading), style = MaterialTheme.typography.titleMedium)
                    val p = state.percent
                    if (p == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(progress = { p / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                }
                UpdateUi.NeedsPermission -> {
                    Text(stringResource(Res.string.update_permission_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(Res.string.update_permission_text))
                    Actions(primary = stringResource(Res.string.update_open_settings), onPrimary = onOpenSettings, onDismiss = onDismiss)
                }
                UpdateUi.Installing -> {
                    Text(stringResource(Res.string.update_installing_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(Res.string.update_installing_text))
                }
                is UpdateUi.Failed -> {
                    val signature = state.reason == UpdateError.SIGNATURE_CONFLICT
                    val title = when (state.reason) {
                        UpdateError.SIGNATURE_CONFLICT -> Res.string.update_signature_title
                        UpdateError.CHECKSUM -> Res.string.update_checksum_title
                        else -> Res.string.update_failed_title
                    }
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                    Text(failureText(state))
                    // A copy signed differently can never be updated by the app: the Releases page is the way out.
                    if (signature) {
                        Actions(primary = stringResource(Res.string.update_open_releases), onPrimary = onOpenReleases, onDismiss = onDismiss)
                    } else {
                        Actions(primary = stringResource(Res.string.update_retry), onPrimary = onUpdate, onDismiss = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun Actions(
    primary: String,
    onPrimary: () -> Unit,
    onDismiss: () -> Unit,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDismiss) { Text(stringResource(Res.string.update_later)) }
        if (secondary != null) TextButton(onClick = onSecondary) { Text(secondary) }
        Button(onClick = onPrimary, shape = Radius.Control) { Text(primary) }
    }
}

@Composable
private fun failureText(state: UpdateUi.Failed): String {
    val text = stringResource(
        when (state.reason) {
            UpdateError.NETWORK -> Res.string.update_err_network
            UpdateError.DOWNLOAD_HTTP -> Res.string.update_err_download
            UpdateError.CHECKSUM -> Res.string.update_err_checksum
            UpdateError.ABORTED -> Res.string.update_err_aborted
            UpdateError.SIGNATURE_CONFLICT -> Res.string.update_err_signature
            UpdateError.OTHER -> Res.string.update_err_other
        },
    )
    return if (state.detail != null && state.reason != UpdateError.CHECKSUM && state.reason != UpdateError.SIGNATURE_CONFLICT) "$text (${state.detail})" else text
}

/** The one-time notice for riders who already had RidePlan: they stay on Beta (#183). */
@Composable
fun ChannelMigrationDialog(onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.update_migration_title)) },
        text = { Text(stringResource(Res.string.update_migration_text)) },
        confirmButton = { Button(onClick = onDismiss, shape = Radius.Control) { Text(stringResource(Res.string.update_migration_ok)) } },
    )
}
