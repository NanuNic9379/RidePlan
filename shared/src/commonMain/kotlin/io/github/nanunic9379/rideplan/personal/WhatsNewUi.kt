package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import io.github.nanunic9379.rideplan.resources.whats_new_201_map_markers
import io.github.nanunic9379.rideplan.resources.whats_new_202_first_launch
import io.github.nanunic9379.rideplan.resources.whats_new_done
import io.github.nanunic9379.rideplan.resources.whats_new_intro
import io.github.nanunic9379.rideplan.resources.whats_new_title
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A bundled release note list. Add a versioned resource here when publishing highlights for a release. */
private fun highlights(releaseCode: Int): List<StringResource> = when (releaseCode) {
    201 -> listOf(Res.string.whats_new_201_map_markers)
    202 -> listOf(Res.string.whats_new_202_first_launch)
    else -> emptyList()
}

@Composable
fun WhatsNewDialog(releaseCode: Int, onDismiss: () -> Unit) {
    val releaseHighlights = highlights(releaseCode)
    if (releaseHighlights.isEmpty()) return

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.whats_new_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.whats_new_intro))
                releaseHighlights.forEach { highlight ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            AppIcons.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(highlight), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.whats_new_done)) }
        },
    )
}
