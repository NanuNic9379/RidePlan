package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.whats_new_all_changes
import io.github.nanunic9379.rideplan.resources.whats_new_done
import io.github.nanunic9379.rideplan.resources.whats_new_generic
import io.github.nanunic9379.rideplan.resources.whats_new_intro
import io.github.nanunic9379.rideplan.resources.whats_new_take_tour
import io.github.nanunic9379.rideplan.resources.whats_new_title
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * The highlights of [releases] (newest first, from [WhatsNewCatalog.releasesSince]); with none, a
 * single generic "Fixes and improvements" line, so every update says something. [onOpenReleases]
 * opens the full list of changes on GitHub; [onTour] (when one of the releases offers it) closes the
 * dialog and starts the guided tour.
 */
@Composable
fun WhatsNewDialog(
    releases: List<WhatsNewRelease>,
    onDismiss: () -> Unit,
    onOpenReleases: (() -> Unit)? = null,
    onTour: (() -> Unit)? = null,
) {
    val items = releases.flatMap { it.items }.ifEmpty { listOf(Highlight(AppIcons.Check, Res.string.whats_new_generic)) }
    val tour = onTour?.takeIf { releases.any { it.offersTour } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.whats_new_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.whats_new_intro))
                items.forEach { highlight ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            highlight.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 2.dp).size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(highlight.text), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (onOpenReleases != null) {
                    TextButton(onClick = onOpenReleases, modifier = Modifier.heightIn(min = Touch.Min)) {
                        Text(stringResource(Res.string.whats_new_all_changes))
                    }
                }
            }
        },
        confirmButton = {
            if (tour != null) {
                TextButton(onClick = tour, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.whats_new_take_tour)) }
            } else {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.whats_new_done)) }
            }
        },
        dismissButton = if (tour != null) {
            { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.whats_new_done)) } }
        } else {
            null
        },
    )
}
