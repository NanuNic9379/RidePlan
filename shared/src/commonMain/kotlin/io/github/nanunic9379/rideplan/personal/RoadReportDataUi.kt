package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.TonalAction
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.Tag
import io.github.nanunic9379.rideplan.ride.categoryRes
import io.github.nanunic9379.rideplan.ride.severityRes
import io.github.nanunic9379.rideplan.route.ConditionCategory
import io.github.nanunic9379.rideplan.route.ConditionReview
import io.github.nanunic9379.rideplan.route.ConditionSeverity
import io.github.nanunic9379.rideplan.route.ConditionSource
import io.github.nanunic9379.rideplan.route.ExportFile
import io.github.nanunic9379.rideplan.route.ExportOptions
import io.github.nanunic9379.rideplan.route.ImportParse
import io.github.nanunic9379.rideplan.route.ImportPreview
import io.github.nanunic9379.rideplan.route.ImportProblem
import io.github.nanunic9379.rideplan.route.ImportReceipt
import io.github.nanunic9379.rideplan.route.RoadCondition
import io.github.nanunic9379.rideplan.route.RoadConditionExchange
import io.github.nanunic9379.rideplan.route.RoadConditionReporter
import io.github.nanunic9379.rideplan.route.RoadConditionStore
import io.github.nanunic9379.rideplan.route.RoadReportCounts
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the sheet over the page shows (#739). Nothing is written until the rider confirms the import. */
private sealed interface RoadDataSheet {
    data object Export : RoadDataSheet
    data object ExportEmpty : RoadDataSheet
    data class Import(val name: String, val preview: ImportPreview) : RoadDataSheet
    data object WrongFile : RoadDataSheet
    data class NewerFormat(val version: Int) : RoadDataSheet
    data class NothingNew(val preview: ImportPreview) : RoadDataSheet
}

/**
 * Road report data (#739): how many reports are on the phone, and Export / Import, laid out like
 * Backup. The export sheet shows the file name and size before anything is shared; the import
 * shows a preview first and an Undo snackbar after.
 */
@Composable
fun RoadReportDataPage(
    reporter: RoadConditionReporter,
    rides: RideScreenState,
    files: RoadReportFileActions?,
    shareFiles: ((List<Pair<String, String>>) -> Unit)?,
    snackbar: SnackbarHostState,
    undoSnackbar: (String, () -> Unit) -> Unit,
) {
    var sheet by remember { mutableStateOf<RoadDataSheet?>(null) }
    var options by remember { mutableStateOf(ExportOptions()) }
    var latest by remember { mutableStateOf<ImportReceipt?>(null) }
    var before by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val counts = reporter.counts()
    val doneText = stringResource(Res.string.road_export_saved)
    val failedText = stringResource(Res.string.road_export_save_failed)

    fun pickFile() {
        files?.pick { picked ->
            if (picked == null) return@pick
            sheet = when (val r = reporter.previewImport(picked.text)) {
                is ImportParse.Failed -> when (val p = r.problem) {
                    ImportProblem.NotReportsFile -> RoadDataSheet.WrongFile
                    is ImportProblem.NewerFormat -> RoadDataSheet.NewerFormat(p.version)
                }
                is ImportParse.Ready -> if (r.preview.added == 0) RoadDataSheet.NothingNew(r.preview) else RoadDataSheet.Import(picked.name, r.preview)
            }
        }
    }

    SubPage(stringResource(Res.string.road_data_title), onBack = { rides.back() }) {
        RoadReportDataContent(
            counts = counts,
            before = before,
            latest = latest?.added.orEmpty().sortedByDescending { it.createdAt }.take(2),
            canImport = files != null,
            onExport = {
                sheet = if (reporter.exportCount(ExportOptions(includeFinished = true, includeImported = true)) == 0) RoadDataSheet.ExportEmpty else RoadDataSheet.Export
            },
            onImport = ::pickFile,
        )
    }

    val close = { sheet = null }
    when (val s = sheet) {
        null -> {}
        RoadDataSheet.Export -> RoadDataSheetFrame(close) {
            val file = remember(options, counts) { reporter.exportFile(options) }
            ExportSheetContent(
                options = options,
                onOptions = { options = it },
                liveCount = reporter.exportCount(options.copy(includeFinished = false)),
                allCount = reporter.exportCount(options.copy(includeFinished = true)),
                file = file,
                canShare = shareFiles != null,
                canSave = files != null,
                onShare = { shareFiles?.invoke(listOf(file.name to file.text)); close() },
                onSave = {
                    files?.save(file.name, file.text) { ok -> scope.launch { snackbar.showSnackbar(if (ok) doneText else failedText) } }
                    close()
                },
            )
        }
        RoadDataSheet.ExportEmpty -> RoadDataSheetFrame(close) {
            MessageSheetContent(stringResource(Res.string.road_empty_title), stringResource(Res.string.road_empty_text), stringResource(Res.string.road_condition_close), close)
        }
        is RoadDataSheet.Import -> RoadDataSheetFrame(close) {
            ImportSheetContent(
                name = s.name,
                preview = s.preview,
                nowMs = remember { Clock.System.now().toEpochMilliseconds() },
                onImport = {
                    val total = reporter.counts().total
                    val receipt = reporter.importReports(s.preview)
                    before = total
                    latest = receipt
                    close()
                    scope.launch {
                        val message = getString(Res.string.road_import_done, receipt.added.size, receipt.duplicates, receipt.skipped)
                        undoSnackbar(message) { reporter.undoImport(receipt); latest = null; before = null }
                    }
                },
                onCancel = close,
            )
        }
        RoadDataSheet.WrongFile -> RoadDataSheetFrame(close) {
            MessageSheetContent(
                stringResource(Res.string.road_wrong_title), stringResource(Res.string.road_wrong_text),
                stringResource(Res.string.road_wrong_again), { close(); pickFile() },
            )
        }
        is RoadDataSheet.NewerFormat -> RoadDataSheetFrame(close) {
            MessageSheetContent(
                stringResource(Res.string.road_newer_title), stringResource(Res.string.road_newer_text, s.version),
                stringResource(Res.string.road_condition_close), close,
            )
        }
        is RoadDataSheet.NothingNew -> RoadDataSheetFrame(close) {
            val p = s.preview
            val text = if (p.unreadable == 0 && p.overCap == 0) pluralStringResource(Res.plurals.road_none_text, p.total, p.total)
            else stringResource(Res.string.road_none_other)
            MessageSheetContent(stringResource(Res.string.road_none_title), text, stringResource(Res.string.road_condition_close), close)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoadDataSheetFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { content() }
}

// ---- the page -----------------------------------------------------------------------------------

/** The page body: counts, the privacy line, the two buttons. [before]: the count before an import, to show "12 → 21". */
@Composable
internal fun RoadReportDataContent(
    counts: RoadReportCounts,
    before: Int?,
    latest: List<RoadCondition>,
    canImport: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    Text(
        if (before != null && before != counts.total) pluralStringResource(Res.plurals.road_data_count_change, counts.total, before, counts.total)
        else pluralStringResource(Res.plurals.road_data_count, counts.total, counts.total),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    ConditionCard {
        CountRow(counts.live, Res.string.road_data_live)
        CountRow(counts.finished, Res.string.road_data_finished)
        CountRow(counts.imported, Res.string.road_data_imported)
    }
    Text(stringResource(Res.string.road_data_privacy), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (latest.isNotEmpty()) {
        SectionLabel(stringResource(Res.string.road_data_latest))
        latest.forEach { c ->
            ConditionCard {
                Text(stringResource(categoryRes(c.category)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(Res.string.road_data_reported, dateText(c.createdAt), dateText(c.expiresAt)),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ConditionTags(c)
            }
        }
    }
    TonalAction(AppIcons.Upload, stringResource(Res.string.road_data_export), onExport, Modifier.fillMaxWidth())
    if (canImport) TonalAction(AppIcons.Download, stringResource(Res.string.road_data_import), onImport, Modifier.fillMaxWidth())
    Text(stringResource(Res.string.road_data_footer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ConditionCard(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConditionTags(c: RoadCondition) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tag(stringResource(severityRes(c.severity)), strong = c.severity == ConditionSeverity.HIGH)
        if (c.source == ConditionSource.IMPORTED) Tag(stringResource(Res.string.road_data_source_imported), strong = false)
        Tag(stringResource(Res.string.road_data_confidence, "${(c.confidence * 100).roundToInt()}%"), strong = false)
    }
}

// ---- the sheets ---------------------------------------------------------------------------------

@Composable
private fun SheetColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun SheetTitle(text: String) =
    Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })

/** The export sheet: which reports, what goes in the file, the file card, Share and Save. */
@Composable
internal fun ExportSheetContent(
    options: ExportOptions,
    onOptions: (ExportOptions) -> Unit,
    liveCount: Int,
    allCount: Int,
    file: ExportFile,
    canShare: Boolean,
    canSave: Boolean,
    onShare: () -> Unit,
    onSave: () -> Unit,
) = SheetColumn {
    SheetTitle(stringResource(Res.string.road_export_title))
    SectionLabel(stringResource(Res.string.road_export_which))
    RadioChoice(stringResource(Res.string.road_export_live), pluralStringResource(Res.plurals.road_export_live_sub, liveCount, liveCount), !options.includeFinished) {
        onOptions(options.copy(includeFinished = false))
    }
    RadioChoice(stringResource(Res.string.road_export_all), pluralStringResource(Res.plurals.road_export_all_sub, allCount, allCount), options.includeFinished) {
        onOptions(options.copy(includeFinished = true))
    }
    SwitchChoice(
        stringResource(Res.string.road_export_imported),
        stringResource(if (options.includeImported) Res.string.road_export_imported_on else Res.string.road_export_imported_off),
        options.includeImported,
    ) { onOptions(options.copy(includeImported = it)) }
    SectionLabel(stringResource(Res.string.road_export_contents))
    SwitchChoice(stringResource(Res.string.road_export_notes), stringResource(Res.string.road_export_notes_sub), options.includeNotes) { onOptions(options.copy(includeNotes = it)) }
    Text(stringResource(Res.string.road_export_fixed), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(Res.string.road_export_home), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    ConditionCard {
        Text(file.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        val size = stringResource(Res.string.road_export_size, ((file.bytes + 1023) / 1024).coerceAtLeast(1)).replace(' ', '\u00A0')
        Text(
            pluralStringResource(Res.plurals.road_export_file_info, file.count, file.count, size),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val has = file.count > 0
    if (canShare) Button(onClick = onShare, enabled = has, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
        Text(stringResource(Res.string.road_export_share))
    }
    if (canSave) OutlinedButton(onClick = onSave, enabled = has, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
        Text(stringResource(Res.string.road_export_save))
    }
}

@Composable
private fun RadioChoice(title: String, sub: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Glove).selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchChoice(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Glove).toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** The import preview: what would happen, the first reports, Import and Cancel. */
@Composable
internal fun ImportSheetContent(name: String, preview: ImportPreview, nowMs: Long, onImport: () -> Unit, onCancel: () -> Unit) = SheetColumn {
    SheetTitle(stringResource(Res.string.road_import_title))
    Column {
        Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        val exported = preview.exportedAt?.let { dateText(it) } ?: "?"
        Text(
            pluralStringResource(Res.plurals.road_import_exported, preview.total, preview.total, exported, RoadConditionStore.CURRENT_VERSION),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // One row per count, the figure left and the label right: a label never breaks mid-word at large text.
    ConditionCard {
        CountRow(preview.added, Res.string.road_import_added)
        CountRow(preview.duplicates, Res.string.road_import_dups)
        CountRow(preview.expired, Res.string.road_import_expired)
        CountRow(preview.unreadable, Res.string.road_import_unreadable)
    }
    if (preview.overCap > 0) Text(stringResource(Res.string.road_import_over, preview.overCap), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    SectionLabel(stringResource(Res.string.road_import_preview))
    val shown = preview.toAdd.take(2)
    shown.forEach { c ->
        ConditionCard {
            Text(stringResource(categoryRes(c.category)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            val left = ((c.expiresAt - nowMs) / RoadCondition.MS_PER_DAY).toInt().coerceAtLeast(0)
            Text(pluralStringResource(Res.plurals.road_condition_expires, left, left), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ConditionTags(c)
        }
    }
    if (preview.added > shown.size) Text(stringResource(Res.string.road_import_more, preview.added - shown.size), style = MaterialTheme.typography.bodyMedium)
    Text(
        stringResource(Res.string.road_import_note, "${(RoadCondition.BASE_IMPORTED * 100).roundToInt()}%"),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
        Text(pluralStringResource(Res.plurals.road_import_button, preview.added, preview.added))
    }
    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
        Text(stringResource(Res.string.road_import_cancel))
    }
}

@Composable
private fun CountRow(count: Int, label: org.jetbrains.compose.resources.StringResource) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            count.toString(), Modifier.widthIn(min = 40.dp),
            style = MaterialTheme.typography.headlineSmall.merge(io.github.nanunic9379.rideplan.ui.TabularFigures), color = MaterialTheme.colorScheme.primary,
        )
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

/** A short message with one button: the empty and error states. None of them changes any data. */
@Composable
internal fun MessageSheetContent(title: String, text: String, action: String, onAction: () -> Unit) = SheetColumn {
    SheetTitle(title)
    Text(text, style = MaterialTheme.typography.bodyLarge)
    Button(onClick = onAction, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) { Text(action) }
}

// ---- previews for the screenshot tests (#188) ---------------------------------------------------

private const val PREVIEW_NOW = 1_797_897_600_000L
private const val PREVIEW_DAY = RoadCondition.MS_PER_DAY

private fun previewCondition(i: Int, category: ConditionCategory, source: ConditionSource = ConditionSource.MANUAL, severity: ConditionSeverity = ConditionSeverity.HIGH, expiresInDays: Int = 52) =
    RoadCondition(
        "p$i", category, severity, 44.1 + i * 0.01, 9.5, 215.0, PREVIEW_NOW - 19 * PREVIEW_DAY, PREVIEW_NOW + expiresInDays * PREVIEW_DAY,
        source = source, authorId = if (source == ConditionSource.MANUAL) "me" else null, reviews = emptyList<ConditionReview>(),
    )

private val PreviewOwn = (1..7).map { previewCondition(it, ConditionCategory.POTHOLE) }

private val PreviewAll = PreviewOwn +
    listOf(
        previewCondition(8, ConditionCategory.OIL_WET, ConditionSource.IMPORTED, expiresInDays = 2),
        previewCondition(9, ConditionCategory.LOOSE_MATERIAL, ConditionSource.IMPORTED, ConditionSeverity.LOW),
    ) +
    listOf(10, 11, 12).map { previewCondition(it, ConditionCategory.DAMAGED_ASPHALT, expiresInDays = -3) }

private val PreviewCounts = RoadReportCounts(total = 12, live = 9, finished = 3, imported = 2)

/** The page: counts, the privacy line and the two buttons. */
@Composable
fun RoadReportDataPreview() {
    SubPage(stringResource(Res.string.road_data_title), onBack = {}, scroll = false) {
        RoadReportDataContent(PreviewCounts, before = null, latest = emptyList(), canImport = true, onExport = {}, onImport = {})
    }
}

/** The export sheet with the safe defaults. */
@Composable
fun RoadReportExportPreview() {
    val options = ExportOptions()
    val file = RoadConditionExchange.export(PreviewAll, options, PREVIEW_NOW, emptyList())
    ExportSheetContent(
        options, {}, liveCount = RoadConditionExchange.select(PreviewAll, options, PREVIEW_NOW, emptyList()).size,
        allCount = RoadConditionExchange.select(PreviewAll, options.copy(includeFinished = true), PREVIEW_NOW, emptyList()).size,
        file = file, canShare = true, canSave = true, onShare = {}, onSave = {},
    )
}

/** The import preview: nine to add, two on the phone, three expired, one unreadable. */
@Composable
fun RoadReportImportPreview() {
    val toAdd = listOf(
        previewCondition(1, ConditionCategory.POTHOLE, ConditionSource.IMPORTED),
        previewCondition(2, ConditionCategory.OIL_WET, ConditionSource.IMPORTED, ConditionSeverity.MEDIUM, expiresInDays = 2),
    ) + (3..9).map { previewCondition(it, ConditionCategory.OTHER, ConditionSource.IMPORTED) }
    ImportSheetContent(
        "road-reports-2026-12-22.json",
        ImportPreview(exportedAt = PREVIEW_NOW, total = 15, toAdd = toAdd, duplicates = 2, expired = 3, unreadable = 1, overCap = 0),
        nowMs = PREVIEW_NOW, onImport = {}, onCancel = {},
    )
}

/** A file that is not a road reports file. */
@Composable
fun RoadReportWrongFilePreview() =
    MessageSheetContent(
        stringResource(Res.string.road_wrong_title), stringResource(Res.string.road_wrong_text), stringResource(Res.string.road_wrong_again), {},
    )
