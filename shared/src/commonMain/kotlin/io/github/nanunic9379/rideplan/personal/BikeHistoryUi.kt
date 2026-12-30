package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.profile.localDay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.DoneBy
import io.github.nanunic9379.rideplan.profile.HistoryEntry
import io.github.nanunic9379.rideplan.profile.HistoryFact
import io.github.nanunic9379.rideplan.profile.OfficialCheck
import io.github.nanunic9379.rideplan.profile.OfficialCheckKind
import io.github.nanunic9379.rideplan.profile.OfficialSource
import io.github.nanunic9379.rideplan.profile.OfficialSources
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedWhen
import io.github.nanunic9379.rideplan.profile.bikeFacts
import io.github.nanunic9379.rideplan.profile.history
import io.github.nanunic9379.rideplan.profile.lastCheck
import io.github.nanunic9379.rideplan.profile.logbook
import io.github.nanunic9379.rideplan.profile.nextService
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.officialCountry
import io.github.nanunic9379.rideplan.profile.savedWhen
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.profile.toKm
import io.github.nanunic9379.rideplan.profile.withCheck
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// The bike history (Garage): the logbook and what the rider read on the official sites in one place.
// It is not a certificate: everything lives on the phone and every line says where it comes from.

@Composable
private fun kmLine(km: Int): String {
    val units = LocalUnits.current
    return "${groupedText(units.of(km.toDouble()).roundToInt().toLong())}\u00A0${units.symbol}"
}

/** Copies [text] to the clipboard (the plate, for the official site's form). */
@Composable
private fun rememberCopier(): (String) -> Unit {
    @Suppress("DEPRECATION")
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    return { text -> clipboard.setText(androidx.compose.ui.text.AnnotatedString(text)) }
}

@Composable
internal fun checkKindName(kind: OfficialCheckKind): String = stringResource(
    when (kind) {
        OfficialCheckKind.INSPECTION -> Res.string.bh_kind_inspection
        OfficialCheckKind.INSURANCE -> Res.string.bh_kind_insurance
        OfficialCheckKind.STOLEN_LIST -> Res.string.bh_kind_stolen
        OfficialCheckKind.ROAD_TAX -> Res.string.bh_kind_tax
    },
)

private fun kindIcon(kind: OfficialCheckKind): ImageVector = when (kind) {
    OfficialCheckKind.INSPECTION -> AppIcons.Check
    OfficialCheckKind.INSURANCE -> AppIcons.Shield
    OfficialCheckKind.STOLEN_LIST -> AppIcons.Search
    OfficialCheckKind.ROAD_TAX -> AppIcons.Document
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip12().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

private fun Modifier.clip12(): Modifier = this.then(Modifier.clip(RoundedCornerShape(14.dp)))

@Composable
private fun SourceChip(text: String, container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = container) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = content, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
    }
}

/** The line a fact says, in plain words. */
@Composable
internal fun factText(fact: HistoryFact): String = when (fact) {
    is HistoryFact.OdometerLower -> stringResource(
        if (fact.earlierOfficial) Res.string.bh_fact_lower_official else Res.string.bh_fact_lower,
        dateText(fact.at), kmLine(fact.km), kmLine(fact.earlierKm), dateText(fact.earlierAt),
    )
    is HistoryFact.Gap -> stringResource(Res.string.bh_fact_gap, dateText(fact.from), dateText(fact.to), fact.months, kmLine(fact.km))
    is HistoryFact.InspectionKmFar -> stringResource(Res.string.bh_fact_far, dateText(fact.at), kmLine(fact.officialKm), kmLine(fact.logbookKm))
}

/** The page of one bike's history. [now] is injectable for the screenshots. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BikeHistoryPage(
    store: ProfileStore,
    rides: RideScreenState,
    bikeId: String,
    phoneCountry: String?,
    openUrl: ((String) -> Unit)?,
    canExport: Boolean = false,
) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    if (bike == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val colors = MaterialTheme.colorScheme
    val now = remember { store.time() }
    val copy = rememberCopier()
    val sources = OfficialSources.forCountry(bike.officialCountry(phoneCountry))
    val facts = bikeFacts(bike, now)
    val entries = bike.history
    val first = entries.lastOrNull()
    SubPage(stringResource(Res.string.bh_title), onBack = { rides.back() }) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(bike.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            val sub = listOfNotNull(
                bike.plate.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.bh_plate, it) },
                first?.let { stringResource(Res.string.bh_first_entry, dateText(it.at)) },
            ).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        val rideCount = store.data.rides.count { it.bikeId == bike.id }
        val lastService = bike.logbook.firstOrNull()
        val next = bike.nextService(now)
        val units = LocalUnits.current
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(stringResource(Res.string.bh_tile_odometer), if (bike.odometerKm > 0) kmLine(bike.odometerKm) else "–", Modifier.weight(1f))
            Tile(stringResource(Res.string.bh_tile_rides), rideCount.toString(), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(stringResource(Res.string.bh_tile_last_service), lastService?.let { dateText(it.completedAt) } ?: "–", Modifier.weight(1f))
            Tile(
                stringResource(Res.string.bh_tile_next),
                next?.let { "${maintenanceTaskName(it.rule.task)}, ${reminderLeftText(it, units)}" } ?: "–",
                Modifier.weight(1f),
            )
        }
        if (sources.isNotEmpty()) {
            SectionLabel(stringResource(Res.string.bh_official_title), Modifier.padding(start = 4.dp))
            sources.forEach { source ->
                val last = bike.lastCheck(source.kind)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Touch.Glove).clip12().background(colors.surfaceContainerLow)
                        .clickable {
                            if (bike.plate.isNotBlank()) copy(bike.plate)
                            openUrl?.invoke(source.url)
                            rides.open(Dest.OfficialCheck(bike.id, source.kind))
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(kindIcon(source.kind), contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text(checkKindName(source.kind), style = MaterialTheme.typography.bodyLarge)
                        Text(source.name, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Text(
                        last?.let { dateText(it.resultDate ?: it.checkedAt) } ?: stringResource(Res.string.bh_not_checked),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Text(
                stringResource(if (bike.plate.isNotBlank()) Res.string.bh_official_note_plate else Res.string.bh_official_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        if (facts.isNotEmpty()) {
            SectionLabel(stringResource(Res.string.bh_look_title), Modifier.padding(start = 4.dp))
            facts.forEach { fact ->
                Text(
                    factText(fact),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().clip12().background(colors.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        SectionLabel(stringResource(Res.string.bh_timeline_title), Modifier.padding(start = 4.dp))
        entries.forEach { entry -> TimelineRow(entry) }
        Text(stringResource(Res.string.bh_privacy), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (canExport) {
            Button(
                onClick = { rides.open(Dest.BikeHistoryExport(bike.id)) },
                shape = Radius.Control,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            ) { Text(stringResource(Res.string.bhx_button)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineRow(entry: HistoryEntry) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val km = entry.km
        Text(
            listOfNotNull(dateText(entry.at), km?.let { kmLine(it) }).joinToString(" · "),
            style = MaterialTheme.typography.titleSmall,
        )
        when (entry) {
            is HistoryEntry.Service -> {
                val r = entry.record
                Text(entryTitle(r), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (r.doneBy == DoneBy.SHOP) {
                        val shop = if (r.shopName.isBlank()) stringResource(Res.string.bh_src_workshop_plain) else stringResource(Res.string.bh_src_workshop, r.shopName)
                        SourceChip(shop, colors.secondaryContainer, colors.onSecondaryContainer)
                    } else {
                        SourceChip(stringResource(Res.string.bh_src_self), colors.surfaceContainerHighest, colors.onSurfaceVariant)
                    }
                    when (r.savedWhen()) {
                        SavedWhen.SAME_DAY -> SourceChip(stringResource(Res.string.bh_src_same_day), colors.primaryContainer, colors.onPrimaryContainer)
                        SavedWhen.LATER -> SourceChip(stringResource(Res.string.bh_src_later), colors.surfaceContainerHighest, colors.onSurfaceVariant)
                        null -> {}
                    }
                }
            }
            is HistoryEntry.Official -> {
                val c = entry.check
                val body = listOf(checkKindName(c.kind), c.result).filter { it.isNotBlank() }.joinToString(": ")
                Text(body, style = MaterialTheme.typography.bodyMedium)
                val site = OfficialSources.byId(c.source)?.name
                SourceChip(
                    if (site != null) stringResource(Res.string.bh_src_read_on, site) else stringResource(Res.string.bh_src_read_official),
                    colors.tertiaryContainer,
                    colors.onTertiaryContainer,
                )
            }
        }
    }
}

/**
 * Writing down what the rider read on an official site: open it (the plate is copied), then date,
 * result and km. The page itself is never read.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficialCheckPage(
    store: ProfileStore,
    rides: RideScreenState,
    bikeId: String,
    kind: OfficialCheckKind,
    phoneCountry: String?,
    openUrl: ((String) -> Unit)?,
) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    if (bike == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val units = LocalUnits.current
    val colors = MaterialTheme.colorScheme
    val copy = rememberCopier()
    val source: OfficialSource? = OfficialSources.forCountry(bike.officialCountry(phoneCountry)).firstOrNull { it.kind == kind }
    val now = remember { store.time() }
    var date by remember { mutableStateOf(now) }
    var result by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    var pickDate by remember { mutableStateOf(false) }
    val kmValue = km.toIntOrNull()?.takeIf { it > 0 }?.let { units.toKm(it.toDouble()).roundToInt() }
    val valid = result.isNotBlank() || kmValue != null
    SubPage(
        checkKindName(kind),
        onBack = { rides.back() },
        actions = {
            Button(
                onClick = {
                    val check = OfficialCheck(
                        id = ProfileData.newId(),
                        kind = kind,
                        checkedAt = store.time(),
                        resultDate = date,
                        result = result.trim(),
                        km = kmValue,
                        source = source?.id.orEmpty(),
                    )
                    store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.withCheck(check) else it }) }
                    rides.back()
                },
                enabled = valid,
                shape = Radius.Control,
                modifier = Modifier.padding(end = 8.dp).heightIn(min = Touch.Min),
            ) { Text(stringResource(Res.string.save)) }
        },
    ) {
        Text(stringResource(Res.string.bh_check_intro), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (bike.plate.isNotBlank()) stringResource(Res.string.bh_step_1_plate, bike.plate) else stringResource(Res.string.bh_step_1),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(stringResource(Res.string.bh_step_2), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(Res.string.bh_step_3), style = MaterialTheme.typography.bodyMedium)
        }
        if (source != null && openUrl != null) {
            Button(
                onClick = {
                    if (bike.plate.isNotBlank()) copy(bike.plate)
                    openUrl(source.url)
                },
                shape = Radius.Control,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            ) { Text(stringResource(Res.string.bh_open_site, source.name)) }
        }
        OutlinedButton(onClick = { pickDate = true }, shape = Radius.Control, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) {
            Text("${stringResource(Res.string.bh_field_date)}: ${dateText(date)}")
        }
        OutlinedTextField(
            value = result,
            onValueChange = { result = it.take(80) },
            label = { Text(stringResource(Res.string.bh_field_result)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = km,
            onValueChange = { km = it.filter(Char::isDigit).take(8) },
            label = { Text(stringResource(Res.string.bh_field_km)) },
            suffix = { Text(units.symbol) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(Res.string.bh_check_saved_as, source?.name ?: checkKindName(kind)),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
    if (pickDate) {
        val today = remember { localDay(now) }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = localDay(date),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                Button(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        state.selectedDateMillis?.let { picked -> date = picked }
                        pickDate = false
                    },
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.save)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(Res.string.route_cancel)) } },
        ) {
            DatePicker(state, title = { Text(stringResource(Res.string.bh_field_date), Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}
