package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.live.friendAgeText
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.report_age_days
import io.github.nanunic9379.rideplan.resources.report_button_desc
import io.github.nanunic9379.rideplan.resources.report_cat_asphalt
import io.github.nanunic9379.rideplan.resources.report_cat_loose
import io.github.nanunic9379.rideplan.resources.report_cat_oil
import io.github.nanunic9379.rideplan.resources.report_cat_other
import io.github.nanunic9379.rideplan.resources.report_cat_pothole
import io.github.nanunic9379.rideplan.resources.report_cat_roadworks
import io.github.nanunic9379.rideplan.resources.report_cat_unspecified
import io.github.nanunic9379.rideplan.resources.report_discard
import io.github.nanunic9379.rideplan.resources.report_finish_note
import io.github.nanunic9379.rideplan.resources.report_finish_title
import io.github.nanunic9379.rideplan.resources.report_later
import io.github.nanunic9379.rideplan.resources.report_note_hint
import io.github.nanunic9379.rideplan.resources.report_picker_hint
import io.github.nanunic9379.rideplan.resources.report_picker_title
import io.github.nanunic9379.rideplan.resources.report_finish_save
import io.github.nanunic9379.rideplan.resources.report_saved
import io.github.nanunic9379.rideplan.resources.report_sev_high
import io.github.nanunic9379.rideplan.resources.report_sev_low
import io.github.nanunic9379.rideplan.resources.report_sev_medium
import io.github.nanunic9379.rideplan.resources.report_undo
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.ConditionCategory
import io.github.nanunic9379.rideplan.route.ConditionSeverity
import io.github.nanunic9379.rideplan.route.RoadCondition
import io.github.nanunic9379.rideplan.route.RoadConditionReporter
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** The categories a rider can pick, in the order of the picker (#732). [ConditionCategory.UNSPECIFIED] is "not chosen yet". */
internal val ReportCategories = listOf(
    ConditionCategory.POTHOLE, ConditionCategory.LOOSE_MATERIAL, ConditionCategory.DAMAGED_ASPHALT,
    ConditionCategory.OIL_WET, ConditionCategory.ROADWORKS, ConditionCategory.OTHER,
)

private fun strokeIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        for (d in paths) {
            addPath(
                addPathNodes(d), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private val PotholeIcon = strokeIcon("Pothole", "M4,14a8,4 0 1,0 16,0a8,4 0 1,0 -16,0", "M5,9l3,-3M19,9l-3,-3M12,7V4")
private val LooseIcon = strokeIcon(
    "LooseMaterial",
    "M5.4,9a1.6,1.6 0 1,0 3.2,0a1.6,1.6 0 1,0 -3.2,0", "M13.4,7a1.6,1.6 0 1,0 3.2,0a1.6,1.6 0 1,0 -3.2,0",
    "M9.4,14a1.6,1.6 0 1,0 3.2,0a1.6,1.6 0 1,0 -3.2,0", "M16.4,15a1.6,1.6 0 1,0 3.2,0a1.6,1.6 0 1,0 -3.2,0",
    "M4.4,18a1.6,1.6 0 1,0 3.2,0a1.6,1.6 0 1,0 -3.2,0",
)
private val AsphaltIcon = strokeIcon("DamagedAsphalt", "M3,5l6,5l-3,3l6,3l-2,4M21,8l-5,3l3,3")
private val OilIcon = strokeIcon("OilWet", "M12,3s6,6.5 6,11a6,6 0 0 1 -12,0c0,-4.5 6,-11 6,-11Z")
private val RoadworksIcon = strokeIcon("Roadworks", "M4,20h16M7,20l2,-14h6l2,14M8,11h8M7.6,15.5h8.8")
private val OtherIcon = strokeIcon("OtherCondition", "M12,3L2,20h20L12,3Z", "M12,10v4M12,17v0.5")

/** The icon of a category (the same drawings as the design); a category not chosen yet is the warning triangle. */
internal fun ConditionCategory.reportIcon(): ImageVector = when (this) {
    ConditionCategory.POTHOLE -> PotholeIcon
    ConditionCategory.LOOSE_MATERIAL -> LooseIcon
    ConditionCategory.DAMAGED_ASPHALT -> AsphaltIcon
    ConditionCategory.OIL_WET -> OilIcon
    ConditionCategory.ROADWORKS -> RoadworksIcon
    ConditionCategory.OTHER, ConditionCategory.UNSPECIFIED -> OtherIcon
}

@Composable
internal fun ConditionCategory.reportLabel(): String = stringResource(
    when (this) {
        ConditionCategory.POTHOLE -> Res.string.report_cat_pothole
        ConditionCategory.LOOSE_MATERIAL -> Res.string.report_cat_loose
        ConditionCategory.DAMAGED_ASPHALT -> Res.string.report_cat_asphalt
        ConditionCategory.OIL_WET -> Res.string.report_cat_oil
        ConditionCategory.ROADWORKS -> Res.string.report_cat_roadworks
        ConditionCategory.OTHER -> Res.string.report_cat_other
        ConditionCategory.UNSPECIFIED -> Res.string.report_cat_unspecified
    },
)

@Composable
internal fun ConditionSeverity.reportLabel(): String = stringResource(
    when (this) {
        ConditionSeverity.LOW -> Res.string.report_sev_low
        ConditionSeverity.MEDIUM -> Res.string.report_sev_medium
        ConditionSeverity.HIGH -> Res.string.report_sev_high
    },
)

/** "2 min ago", "3 h ago", "2 days ago": how long ago a report was made. */
@Composable
internal fun reportAgeText(ageMs: Long): String {
    val days = (ageMs / RoadCondition.MS_PER_DAY).toInt()
    return if (days >= 1) pluralStringResource(Res.plurals.report_age_days, days, days) else friendAgeText(ageMs.coerceAtLeast(0L))
}

internal fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

/**
 * The Report button of the Ride Display (#732): one big round tap, always in the same corner.
 * Nothing to read or type while riding; [enabled] is false until the first position fix.
 */
@Composable
internal fun ReportButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.report_button_desc)
    Box(
        modifier.size(ReportButtonSize).clip(CircleShape)
            .background(if (enabled) RideInk.Accent else RideInk.Accent.copy(alpha = 0.4f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.Warning, contentDescription = null, tint = Color(0xFF3A1B00), modifier = Modifier.size(40.dp))
    }
}

internal val ReportButtonSize = 72.dp

/** After the tap: "Reported. What is it?" with the categories, all optional (#732). */
@Composable
internal fun ReportPickerPanel(onPick: (ConditionCategory) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = Radius.Sheet,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)) {
            Text(stringResource(Res.string.report_picker_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                stringResource(Res.string.report_picker_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in ReportCategories.chunked(3)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (category in row) CategoryTile(category, { onPick(category) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(category: ConditionCategory, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 76.dp),
        shape = Radius.Card,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(category.reportIcon(), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Text(
                category.reportLabel(), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** "Report saved · Undo": what is left when the picker was ignored or used (#732). */
@Composable
internal fun ReportToast(onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = Radius.Card,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.report_saved), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
            TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = Touch.Glove)) {
                Text(stringResource(Res.string.report_undo), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}

/**
 * The flow after a tap on Report (#732): the category picker for [PICKER_MS], then "Report saved ·
 * Undo" for [TOAST_MS]. The report is held from the tap, but it is kept only if a category is
 * picked: a picker that closes by itself takes it back.
 */
@Stable
class ReportCapture(private val reporter: RoadConditionReporter) {
    /** The report whose picker is open. */
    var picking by mutableStateOf<String?>(null)
        private set

    /** The report the toast offers to undo. */
    var toast by mutableStateOf<String?>(null)
        private set

    /** Neither the picker nor the toast is on screen. */
    val idle: Boolean get() = picking == null && toast == null

    fun tap(position: LatLon, headingDeg: Double?) {
        val report = reporter.report(position, headingDeg)
        toast = null
        picking = report.id
    }

    internal fun pick(category: ConditionCategory) {
        val id = picking ?: return
        reporter.pick(id, category)
        picking = null
        toast = id
    }

    /**
     * The picker closed by itself with no category: the tap was most likely by mistake, so the
     * report is taken back and nothing is left to undo (user feedback: an ignored picker saved a
     * report nobody wanted).
     */
    internal fun pickerTimedOut(id: String) {
        if (picking == id) {
            reporter.undo(id)
            picking = null
        }
    }

    internal fun undo() {
        val id = toast ?: picking ?: return
        reporter.undo(id)
        picking = null
        toast = null
    }

    internal fun toastDone(id: String) {
        if (toast == id) toast = null
    }

    companion object {
        const val PICKER_MS = 5_000L
        const val TOAST_MS = 6_000L
    }
}

/** The picker and the toast of [capture], at the bottom of the screen over the controls. */
@Composable
internal fun BoxScope.ReportOverlay(capture: ReportCapture, controlsHeight: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val picking = capture.picking
    val toast = capture.toast
    LaunchedEffect(picking) {
        if (picking != null) {
            delay(ReportCapture.PICKER_MS)
            capture.pickerTimedOut(picking)
        }
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(ReportCapture.TOAST_MS)
            capture.toastDone(toast)
        }
    }
    if (picking != null) {
        ReportPickerPanel(capture::pick, modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp))
    } else if (toast != null) {
        ReportToast(capture::undo, modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).padding(bottom = controlsHeight + 8.dp))
    }
}

/**
 * "Finish your reports" (#733): the quick reports waiting for their details, each with category,
 * severity and a note. Shown when the rider is stopped or the ride is over; "Later" leaves them
 * pending. [now] is the time the ages are counted from.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FinishReportsSheet(
    reports: List<RoadCondition>,
    now: Long,
    onSave: (id: String, category: ConditionCategory, severity: ConditionSeverity, note: String) -> Unit,
    onDiscard: (id: String) -> Unit,
    onLater: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onLater, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        FinishReportsContent(reports, now, onSave, onDiscard, onLater)
    }
}

/** The inside of [FinishReportsSheet], without the sheet. */
@Composable
internal fun FinishReportsContent(
    reports: List<RoadCondition>,
    now: Long,
    onSave: (id: String, category: ConditionCategory, severity: ConditionSeverity, note: String) -> Unit,
    onDiscard: (id: String) -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(stringResource(Res.string.report_finish_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                pluralStringResource(Res.plurals.report_finish_note, reports.size, reports.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        for (report in reports) {
            PendingReportCard(report, now, onSave, onDiscard, Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
        TextButton(onClick = onLater, modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.report_later), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingReportCard(
    report: RoadCondition,
    now: Long,
    onSave: (String, ConditionCategory, ConditionSeverity, String) -> Unit,
    onDiscard: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var category by remember(report.id) { mutableStateOf(report.category) }
    var severity by remember(report.id) { mutableStateOf(report.severity) }
    var note by remember(report.id) { mutableStateOf(report.note.orEmpty()) }
    Surface(modifier.fillMaxWidth(), shape = Radius.Card, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(category.reportIcon(), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                Column(Modifier.weight(1f)) {
                    Text(category.reportLabel(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(reportAgeText(now - report.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // Still "to choose": the category comes first, the rest follows.
            if (category == ConditionCategory.UNSPECIFIED) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in ReportCategories) {
                        FilterChip(selected = false, onClick = { category = c }, label = { Text(c.reportLabel()) }, leadingIcon = { Icon(c.reportIcon(), null, Modifier.size(18.dp)) })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in ConditionSeverity.entries) {
                    FilterChip(
                        selected = severity == s, onClick = { severity = s }, label = { Text(s.reportLabel()) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(RoadCondition.MAX_NOTE) },
                placeholder = { Text(stringResource(Res.string.report_note_hint)) },
                modifier = Modifier.fillMaxWidth(),
                shape = Radius.Control,
                minLines = 1,
                maxLines = 3,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSave(report.id, category, severity, note) },
                    enabled = category != ConditionCategory.UNSPECIFIED,
                    modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
                ) { Text(stringResource(Res.string.report_finish_save), style = MaterialTheme.typography.titleSmall) }
                OutlinedButton(
                    onClick = { onDiscard(report.id) },
                    modifier = Modifier.heightIn(min = Touch.Min),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                ) { Text(stringResource(Res.string.report_discard), style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}

/**
 * The sheet that completes the reports once the ride is over (#733): shown when navigation ends
 * with quick reports still pending. Used by the app, outside navigation.
 */
@Composable
fun RoadConditionFinishHost(reporter: RoadConditionReporter, navigating: Boolean) {
    var wasNavigating by remember { mutableStateOf(navigating) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(navigating) {
        if (wasNavigating && !navigating) open = reporter.pending().isNotEmpty()
        if (navigating) open = false
        wasNavigating = navigating
    }
    val pending = reporter.pending()
    if (open && !navigating && pending.isNotEmpty()) FinishReports(reporter, pending) { open = false }
}

/** [FinishReportsSheet] wired to [reporter]: saving and discarding go to the store. */
@Composable
internal fun FinishReports(reporter: RoadConditionReporter, pending: List<RoadCondition>, onLater: () -> Unit) {
    FinishReportsSheet(
        reports = pending,
        now = nowMs(),
        onSave = { id, category, severity, note -> reporter.complete(id, category, severity, note) },
        onDiscard = { id -> reporter.discard(id) },
        onLater = onLater,
    )
}
