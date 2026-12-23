package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.BikeHistoryExportOptions
import io.github.nanunic9379.rideplan.profile.BikeHistoryPdfDoc
import io.github.nanunic9379.rideplan.profile.DoneBy
import io.github.nanunic9379.rideplan.profile.HistoryEntry
import io.github.nanunic9379.rideplan.profile.OfficialSources
import io.github.nanunic9379.rideplan.profile.PdfCell
import io.github.nanunic9379.rideplan.profile.PdfChip
import io.github.nanunic9379.rideplan.profile.PdfChipKind
import io.github.nanunic9379.rideplan.profile.PdfTable
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedWhen
import io.github.nanunic9379.rideplan.profile.bikeFacts
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.profile.entryItems
import io.github.nanunic9379.rideplan.profile.entryPreset
import io.github.nanunic9379.rideplan.profile.history
import io.github.nanunic9379.rideplan.profile.maskedId
import io.github.nanunic9379.rideplan.profile.nextService
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.savedWhen
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// Export of the bike history as a PDF: the rider picks what goes in, the phone makes the file, and it
// leaves the phone only when they share or save it. Never routes, places, home and work, ride times or group data.

/** The PDF content of [bike] for [options], in the language of the app. */
@Composable
internal fun bikeHistoryPdfDoc(bike: Bike, options: BikeHistoryExportOptions, now: Long, phoneCountry: String?): BikeHistoryPdfDoc {
    val units = LocalUnits.current
    fun km(value: Int) = "${groupedText(units.of(value.toDouble()).roundToInt().toLong())}\u00A0${units.symbol}"
    val shopPlain = stringResource(Res.string.bh_src_workshop_plain)
    val self = stringResource(Res.string.bh_src_self)
    val sameDay = stringResource(Res.string.bh_src_same_day)
    val later = stringResource(Res.string.bh_src_later)
    val readOfficial = stringResource(Res.string.bh_src_read_official)

    val plate = bike.plate.trim().let { if (options.fullPlate) it else maskedId(it) }
    val vin = bike.vin.trim().let { if (options.fullPlate) it else maskedId(it, keep = 4) }
    val subtitle = listOfNotNull(
        bike.name,
        plate.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.bhx_pdf_plate, it) },
        vin.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.bhx_pdf_frame, it) },
    ).joinToString(" · ")

    val entries = bike.history
    val first = entries.lastOrNull()
    val next = bike.nextService(now)
    val tiles = listOf(
        stringResource(Res.string.bh_tile_odometer) to if (bike.odometerKm > 0) km(bike.odometerKm) else "–",
        stringResource(Res.string.bhx_pdf_since) to (first?.let { monthYear(it.at) } ?: "–"),
        stringResource(Res.string.bhx_pdf_entries) to bike.maintenanceLog.size.toString(),
        stringResource(Res.string.bh_tile_next) to (next?.let { maintenanceTaskName(it.rule.task) } ?: "–"),
    )

    val officialRows = bike.officialChecks.sortedByDescending { it.checkedAt }.map { c ->
        val shown = listOfNotNull(
            (c.resultDate ?: c.checkedAt).let { dateText(it) },
            c.result.takeIf { it.isNotBlank() },
            c.km?.let { km(it) },
            c.note.takeIf { options.notes && it.isNotBlank() },
        ).joinToString(", ")
        val site = OfficialSources.byId(c.source)?.name
        listOf(
            PdfCell(checkKindName(c.kind)),
            PdfCell(dateText(c.checkedAt)),
            PdfCell(shown, listOf(PdfChip(site ?: readOfficial, PdfChipKind.OFFICIAL))),
        )
    }
    val official = officialRows.takeIf { it.isNotEmpty() }?.let {
        PdfTable(
            stringResource(Res.string.bhx_pdf_official),
            listOf(stringResource(Res.string.bhx_col_check), stringResource(Res.string.bhx_col_checked), stringResource(Res.string.bhx_col_showed)),
            listOf(0.30f, 0.20f, 0.50f),
            it,
        )
    }

    val facts = bikeFacts(bike, now).map { factText(it) }.ifEmpty { listOf(stringResource(Res.string.bhx_pdf_nothing)) }

    val withCosts = options.costs
    val rows = entries.map { entry ->
        val cells = mutableListOf<PdfCell>()
        cells += PdfCell(dateText(entry.at))
        cells += PdfCell(entry.km?.let { km(it) } ?: "")
        when (entry) {
            is HistoryEntry.Service -> {
                val r = entry.record
                val items = r.entryItems
                val preset = r.entryPreset?.let { presetName(it) }
                val jobs = items.map { item ->
                    val actions = item.actions.map { actionName(it).lowercase() }.joinToString(", ")
                    if (actions.isEmpty()) jobName(item.job) else "${jobName(item.job)}: $actions"
                }.joinToString("; ")
                var work = when {
                    preset != null && jobs.isNotEmpty() -> "$preset: $jobs"
                    jobs.isNotEmpty() -> jobs
                    else -> preset ?: entryTitle(r)
                }
                if (options.notes && r.note.isNotBlank()) work += " (${r.note.trim()})"
                cells += PdfCell(work)
                val chips = mutableListOf<PdfChip>()
                if (r.doneBy == DoneBy.SHOP) {
                    val name = r.shopName.takeIf { options.shopNames && it.isNotBlank() }
                    chips += PdfChip(if (name != null) stringResource(Res.string.bh_src_workshop, name) else shopPlain, PdfChipKind.SHOP)
                } else {
                    chips += PdfChip(self, PdfChipKind.HAND)
                }
                when (r.savedWhen()) {
                    SavedWhen.SAME_DAY -> chips += PdfChip(sameDay, PdfChipKind.APP)
                    SavedWhen.LATER -> chips += PdfChip(later, PdfChipKind.HAND)
                    null -> {}
                }
                cells += PdfCell("", chips)
                if (withCosts) cells += PdfCell(r.cost?.let { formatMoney(it) } ?: "")
            }
            is HistoryEntry.Official -> {
                val c = entry.check
                val body = listOf(checkKindName(c.kind), c.result).filter { it.isNotBlank() }.joinToString(": ")
                cells += PdfCell(if (options.notes && c.note.isNotBlank()) "$body (${c.note.trim()})" else body)
                val site = OfficialSources.byId(c.source)?.name
                cells += PdfCell("", listOf(PdfChip(if (site != null) stringResource(Res.string.bh_src_read_on, site) else readOfficial, PdfChipKind.OFFICIAL)))
                if (withCosts) cells += PdfCell("")
            }
        }
        cells.toList()
    }
    val headers = listOf(
        stringResource(Res.string.bhx_col_date), stringResource(Res.string.bhx_col_km),
        stringResource(Res.string.bhx_col_work), stringResource(Res.string.bhx_col_by),
    ) + if (withCosts) listOf(stringResource(Res.string.bhx_col_cost)) else emptyList()
    val widths = if (withCosts) listOf(0.14f, 0.12f, 0.31f, 0.29f, 0.14f) else listOf(0.14f, 0.12f, 0.40f, 0.34f)
    val logbook = PdfTable(stringResource(Res.string.bhx_pdf_logbook), headers, widths, rows)

    val pageText = stringResource(Res.string.bhx_pdf_page, "{page}", "{pages}")
    return BikeHistoryPdfDoc(
        title = stringResource(Res.string.bhx_pdf_title),
        subtitle = subtitle,
        madeLines = listOf(stringResource(Res.string.bhx_pdf_made, dateText(now)), stringResource(Res.string.bhx_pdf_kept)),
        tiles = tiles,
        official = official,
        lookTitle = stringResource(Res.string.bh_look_title),
        looks = facts,
        logbook = logbook,
        disclaimer = stringResource(Res.string.bhx_pdf_disclaimer),
        pageOf = { page, pages -> pageText.replace("{page}", page.toString()).replace("{pages}", pages.toString()) },
    )
}

/** "Mar 2023". */
@Composable
private fun monthYear(millis: Long): String {
    val (_, m, y) = civilDate(millis)
    return "${monthShort(m)} $y"
}

/** The file name: the bike and the day, nothing else, safe in every file system. */
internal fun bikeHistoryFileName(bike: Bike, now: Long): String {
    val (d, m, y) = civilDate(now)
    val bikeName = bike.name.map { if (it.isLetterOrDigit()) it else '-' }.joinToString("").replace(Regex("-+"), "-").trim('-').take(40)
    val day = "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
    return "bike-history-${bikeName.ifEmpty { "bike" }}-$day.pdf"
}

/** What goes in the PDF, then "Share PDF" or "Save to phone". The PDF is made on the phone when the rider taps. */
@Composable
fun BikeHistoryExportPage(
    store: ProfileStore,
    rides: RideScreenState,
    bikeId: String,
    phoneCountry: String?,
    actions: BikeHistoryPdfActions?,
) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    if (bike == null || actions == null || !store.data.settings.bikeHistory) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val colors = MaterialTheme.colorScheme
    val now = remember { store.time() }
    var options by remember { mutableStateOf(BikeHistoryExportOptions()) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val doc = bikeHistoryPdfDoc(bike, options, now, phoneCountry)
    val name = bikeHistoryFileName(bike, now)
    val scope = rememberCoroutineScope()
    fun make(then: (ReportFile) -> Unit) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            val file = runCatching { actions.create(doc, name) }.getOrNull()
            busy = false
            if (file != null) then(file) else failed = true
        }
    }
    SubPage(stringResource(Res.string.bhx_title), onBack = { rides.back() }) {
        Text(stringResource(Res.string.bhx_intro), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OptionRow(stringResource(Res.string.bhx_opt_costs), options.costs) { options = options.copy(costs = it) }
            OptionRow(stringResource(Res.string.bhx_opt_shops), options.shopNames) { options = options.copy(shopNames = it) }
            OptionRow(stringResource(Res.string.bhx_opt_notes), options.notes) { options = options.copy(notes = it) }
            OptionRow(stringResource(Res.string.bhx_opt_plate), options.fullPlate) { options = options.copy(fullPlate = it) }
        }
        Text(
            stringResource(Res.string.bhx_never),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainerHigh).padding(12.dp),
        )
        if (failed) Text(stringResource(Res.string.bhx_failed), style = MaterialTheme.typography.bodyMedium, color = colors.error)
        Button(
            onClick = { make { actions.share(it) } },
            enabled = !busy,
            shape = Radius.Control,
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
        ) { Text(stringResource(if (busy) Res.string.bhx_making else Res.string.bhx_share)) }
        FilledTonalButton(
            onClick = { make { actions.save(it) } },
            enabled = !busy,
            shape = Radius.Control,
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
        ) { Text(stringResource(Res.string.bhx_save)) }
    }
}

@Composable
private fun OptionRow(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Glove).toggleable(value = checked, role = Role.Checkbox, onValueChange = onChecked),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Checkbox(checked = checked, onCheckedChange = null)
    }
}
