package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.route.ConditionCategory
import io.github.nanunic9379.rideplan.route.ConditionSeverity
import io.github.nanunic9379.rideplan.route.ConditionStatus
import io.github.nanunic9379.rideplan.route.RoadCondition

private const val NOW = 1_700_000_000_000L

private fun sample(id: String, category: ConditionCategory, ageMs: Long, status: ConditionStatus = ConditionStatus.PENDING) = RoadCondition(
    id = id, category = category, severity = ConditionSeverity.MEDIUM, lat = 46.0, lon = 10.0, headingDeg = 0.0,
    createdAt = NOW - ageMs, expiresAt = NOW + 7 * RoadCondition.MS_PER_DAY, status = status,
)

/** "Reported. What is it?" (#732), for the screenshot tests. */
@Composable
fun ReportPickerPreview() {
    Column(Modifier.fillMaxWidth()) { ReportPickerPanel(onPick = {}) }
}

/** "Report saved · Undo" (#732), for the screenshot tests. */
@Composable
fun ReportToastPreview() {
    Column(Modifier.fillMaxWidth().padding(16.dp)) { ReportToast(onUndo = {}) }
}

/** "Finish your reports" (#733) with a categorised and an unspecified report, for the screenshot tests. */
@Composable
fun FinishReportsPreview() {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        FinishReportsContent(
            reports = listOf(
                sample("a", ConditionCategory.POTHOLE, 2 * 60_000L),
                sample("b", ConditionCategory.UNSPECIFIED, 9 * 60_000L),
            ),
            now = NOW, onSave = { _, _, _, _ -> }, onDiscard = {}, onLater = {},
        )
    }
}

/** The warning ahead (#735): a severe pothole in 300 m, and an oil patch with the voice off, for the screenshot tests. */
@Composable
fun RoadConditionWarningPreview() {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RoadConditionCard(sample("a", ConditionCategory.POTHOLE, 2 * RoadCondition.MS_PER_DAY, ConditionStatus.ACTIVE).copy(severity = ConditionSeverity.HIGH), 300.0, NOW)
        RoadConditionCard(sample("b", ConditionCategory.OIL_WET, 90 * 60_000L, ConditionStatus.ACTIVE), 450.0, NOW)
    }
}
