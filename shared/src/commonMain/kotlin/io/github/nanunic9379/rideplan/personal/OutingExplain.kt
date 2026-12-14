package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.QualityLevel
import io.github.nanunic9379.rideplan.log.RecordingQuality
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.curve_info_lateral
import io.github.nanunic9379.rideplan.resources.curve_info_quality
import io.github.nanunic9379.rideplan.resources.curve_lateral
import io.github.nanunic9379.rideplan.resources.curve_section_recording
import io.github.nanunic9379.rideplan.resources.lean_brake
import io.github.nanunic9379.rideplan.resources.lean_corrections
import io.github.nanunic9379.rideplan.resources.lean_how_curves
import io.github.nanunic9379.rideplan.resources.lean_how_lean
import io.github.nanunic9379.rideplan.resources.lean_how_limits
import io.github.nanunic9379.rideplan.resources.lean_how_title
import io.github.nanunic9379.rideplan.resources.lean_info_brake
import io.github.nanunic9379.rideplan.resources.lean_info_corrections
import io.github.nanunic9379.rideplan.resources.lean_info_physics
import io.github.nanunic9379.rideplan.resources.lean_info_reopen
import io.github.nanunic9379.rideplan.resources.lean_info_trail
import io.github.nanunic9379.rideplan.resources.lean_physics
import io.github.nanunic9379.rideplan.resources.lean_reopen
import io.github.nanunic9379.rideplan.resources.lean_trail
import io.github.nanunic9379.rideplan.resources.quality_accuracy
import io.github.nanunic9379.rideplan.resources.quality_accuracy_90
import io.github.nanunic9379.rideplan.resources.quality_coverage
import io.github.nanunic9379.rideplan.resources.quality_cut
import io.github.nanunic9379.rideplan.resources.quality_fair
import io.github.nanunic9379.rideplan.resources.quality_forward
import io.github.nanunic9379.rideplan.resources.quality_forward_no
import io.github.nanunic9379.rideplan.resources.quality_forward_yes
import io.github.nanunic9379.rideplan.resources.quality_gaps
import io.github.nanunic9379.rideplan.resources.quality_gaps_value
import io.github.nanunic9379.rideplan.resources.quality_good
import io.github.nanunic9379.rideplan.resources.quality_gps
import io.github.nanunic9379.rideplan.resources.quality_info
import io.github.nanunic9379.rideplan.resources.quality_intro
import io.github.nanunic9379.rideplan.resources.quality_left_out
import io.github.nanunic9379.rideplan.resources.quality_limited
import io.github.nanunic9379.rideplan.resources.quality_meters
import io.github.nanunic9379.rideplan.resources.quality_mount
import io.github.nanunic9379.rideplan.resources.quality_mount_loose
import io.github.nanunic9379.rideplan.resources.quality_mount_steady
import io.github.nanunic9379.rideplan.resources.quality_no_accuracy
import io.github.nanunic9379.rideplan.resources.quality_rate
import io.github.nanunic9379.rideplan.resources.quality_sensors
import io.github.nanunic9379.rideplan.resources.quality_title
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * "How is this calculated" (#296 A3): short, plain explanations of the figures, with their units
 * and limits, for riders who never met them. They describe the measure, never the riding. The
 * same definitions, for developers, are in docs/handbook/riding-telemetry.md.
 */
internal enum class Explain(val title: StringResource, val texts: List<StringResource>) {
    HOW(Res.string.lean_how_title, listOf(Res.string.lean_how_lean, Res.string.lean_how_curves, Res.string.lean_how_limits)),
    PHYSICS(Res.string.lean_physics, listOf(Res.string.lean_info_physics)),
    BRAKE(Res.string.lean_brake, listOf(Res.string.lean_info_brake)),
    TRAIL(Res.string.lean_trail, listOf(Res.string.lean_info_trail)),
    REOPEN(Res.string.lean_reopen, listOf(Res.string.lean_info_reopen)),
    CORRECTIONS(Res.string.lean_corrections, listOf(Res.string.lean_info_corrections)),
    QUALITY(Res.string.quality_title, listOf(Res.string.quality_info)),
    LATERAL(Res.string.curve_lateral, listOf(Res.string.curve_info_lateral)),
    CURVE_QUALITY(Res.string.curve_section_recording, listOf(Res.string.curve_info_quality)),
}

@Composable
internal fun ExplainDialog(explain: Explain, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(explain.title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                explain.texts.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } },
    )
}

/** The (i) next to a figure: a full 48 dp target, labelled with what it explains. */
@Composable
internal fun InfoButton(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(Touch.Min)) {
        Icon(AppIcons.Info, contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/**
 * How well the outing was recorded (#296 A4): GPS and motion sensors, each Good, Fair or Limited,
 * with the numbers behind it. It speaks about the recording, never about the riding.
 */
@Composable
internal fun QualitySection(q: RecordingQuality, totalS: Int, status: LeanStatus?) {
    var info by remember { mutableStateOf(false) }
    // On its own page (#519) the page title names it already: the (i) goes next to the intro.
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.quality_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        InfoButton(stringResource(Res.string.quality_title)) { info = true }
    }
    RowGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Heading(stringResource(Res.string.quality_gps), q.gpsLevel(totalS))
            val acc = q.accM
            if (acc == null) {
                Text(stringResource(Res.string.quality_no_accuracy), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Detail(stringResource(Res.string.quality_accuracy), stringResource(Res.string.quality_meters, acc))
                q.acc90M?.let { Detail(stringResource(Res.string.quality_accuracy_90), stringResource(Res.string.quality_meters, it)) }
            }
            Detail(stringResource(Res.string.quality_left_out), "${q.badFixes + q.jumps}")
            if (q.gaps > 0) Detail(stringResource(Res.string.quality_gaps), stringResource(Res.string.quality_gaps_value, q.gaps, durationText(q.gapS.toDouble())))
            if (q.fixesCut) Text(stringResource(Res.string.quality_cut), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val pct = q.sensorPct
        if (pct != null) {
            GroupDivider()
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Heading(stringResource(Res.string.quality_sensors), q.sensorLevel(status))
                Detail(stringResource(Res.string.quality_coverage), "$pct%")
                q.sensorHz?.let { Detail(stringResource(Res.string.quality_rate), "$it") }
                val mount = listOfNotNull(q.mountDeg, q.mountMovedDeg).maxOrNull()
                if (status == LeanStatus.NOT_MOUNTED) Detail(stringResource(Res.string.quality_mount), stringResource(Res.string.quality_mount_loose))
                else if (mount != null) Detail(stringResource(Res.string.quality_mount), stringResource(Res.string.quality_mount_steady, mount))
                q.forward?.let { Detail(stringResource(Res.string.quality_forward), stringResource(if (it) Res.string.quality_forward_yes else Res.string.quality_forward_no)) }
            }
        }
    }
    if (info) ExplainDialog(Explain.QUALITY) { info = false }
}

@Composable
private fun Heading(title: String, level: QualityLevel?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (level != null) Text(stringResource(level.label()), style = MaterialTheme.typography.titleSmall)
    }
}

internal fun QualityLevel.label() = when (this) {
    QualityLevel.GOOD -> Res.string.quality_good
    QualityLevel.FAIR -> Res.string.quality_fair
    QualityLevel.LIMITED -> Res.string.quality_limited
}
