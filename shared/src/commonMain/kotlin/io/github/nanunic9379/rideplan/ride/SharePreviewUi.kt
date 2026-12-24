package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.share_hide_zones
import io.github.nanunic9379.rideplan.resources.share_no_zones
import io.github.nanunic9379.rideplan.resources.share_preview_empty
import io.github.nanunic9379.rideplan.resources.share_preview_hidden
import io.github.nanunic9379.rideplan.resources.share_preview_moved
import io.github.nanunic9379.rideplan.resources.share_key_only_note
import io.github.nanunic9379.rideplan.resources.share_nickname_key_note
import io.github.nanunic9379.rideplan.resources.share_nickname_note
import io.github.nanunic9379.rideplan.resources.share_nickname_off_note
import io.github.nanunic9379.rideplan.resources.share_preview_plan_hidden
import io.github.nanunic9379.rideplan.resources.share_preview_summary
import io.github.nanunic9379.rideplan.personal.distanceText
import org.jetbrains.compose.resources.stringResource

/** A checkbox row of the share dialog. */
@Composable
internal fun ShareOption(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Glove).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, Modifier.padding(start = 8.dp))
    }
}

/** The private zones switch (#6), or a hint to create one in the profile. */
@Composable
internal fun HideZonesOption(zones: List<PrivateZone>, checked: Boolean, onChange: (Boolean) -> Unit) {
    if (zones.isEmpty()) {
        Text(stringResource(Res.string.share_no_zones), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        ShareOption(stringResource(Res.string.share_hide_zones, zones.size), checked, onChange)
    }
}

/** Tells, before anything leaves, whether the rider's nickname goes with the ride (#847), and where to change it. */
@Composable
fun NicknameNote(identity: ShareIdentity) {
    val sent = identity.sent
    Text(
        when {
            sent == null -> stringResource(Res.string.share_nickname_off_note)
            sent.nickname.isEmpty() -> stringResource(Res.string.share_key_only_note)
            sent.key != null -> stringResource(Res.string.share_nickname_key_note, sent.nickname)
            else -> stringResource(Res.string.share_nickname_note, sent.nickname)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** What leaves the phone (#6): length, stops, and how far start and finish moved. */
/** Public only so the screenshot tests in :androidApp can render it. */
@Composable
fun SharePreviewText(preview: SharePreview) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (preview.empty) {
            Text(stringResource(Res.string.share_preview_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            return@Column
        }
        val style = MaterialTheme.typography.bodySmall
        Text(stringResource(Res.string.share_preview_summary, distanceText(preview.km), preview.ride.stops.size), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(Res.string.share_preview_moved, distanceText(preview.startMovedKm), distanceText(preview.finishMovedKm)), style = style)
        if (preview.hiddenStops > 0) Text(stringResource(Res.string.share_preview_hidden, preview.hiddenStops), style = style)
        if (preview.plannedStopsHiddenByZones > 0) Text(stringResource(Res.string.share_preview_plan_hidden), style = style)
        if (OsmCredit.applies(preview.ride)) Text(OsmCredit.TEXT, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
