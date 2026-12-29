package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.profile.DoneBy
import io.github.nanunic9379.rideplan.profile.MaintenanceAction
import io.github.nanunic9379.rideplan.profile.MaintenanceItem
import io.github.nanunic9379.rideplan.profile.MaintenanceJob
import io.github.nanunic9379.rideplan.profile.MaintenancePreset
import io.github.nanunic9379.rideplan.profile.MaintenanceRecord
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.JobGroup
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.profile.entryItems
import io.github.nanunic9379.rideplan.profile.entryPreset
import io.github.nanunic9379.rideplan.profile.presetItems
import io.github.nanunic9379.rideplan.profile.jobsFor
import io.github.nanunic9379.rideplan.profile.logbook
import io.github.nanunic9379.rideplan.profile.mergeItems
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.options
import io.github.nanunic9379.rideplan.profile.parseDecimal
import io.github.nanunic9379.rideplan.profile.presetsFor
import io.github.nanunic9379.rideplan.profile.resets
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.profile.taskStart
import io.github.nanunic9379.rideplan.profile.toKm
import io.github.nanunic9379.rideplan.profile.toggleAction
import io.github.nanunic9379.rideplan.profile.toggleJob
import io.github.nanunic9379.rideplan.profile.withRecord
import io.github.nanunic9379.rideplan.profile.withoutRecord
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// The service logbook of a bike: the list, the two-step form and the page of one entry.

@Composable
internal fun jobName(job: MaintenanceJob): String = stringResource(when (job) {
    MaintenanceJob.OIL -> Res.string.maint_job_oil
    MaintenanceJob.OIL_FILTER -> Res.string.maint_job_oil_filter
    MaintenanceJob.AIR_FILTER -> Res.string.maint_job_air_filter
    MaintenanceJob.SPARK_PLUGS -> Res.string.maint_job_spark_plugs
    MaintenanceJob.VALVES -> Res.string.maint_job_valves
    MaintenanceJob.COOLANT -> Res.string.maint_job_coolant
    MaintenanceJob.CHAIN -> Res.string.maint_job_chain
    MaintenanceJob.SHAFT -> Res.string.maint_job_shaft
    MaintenanceJob.GEARBOX -> Res.string.maint_job_gearbox
    MaintenanceJob.BELT -> Res.string.maint_job_belt
    MaintenanceJob.CLUTCH -> Res.string.maint_job_clutch
    MaintenanceJob.BRAKE_PADS -> Res.string.maint_job_brake_pads
    MaintenanceJob.BRAKE_FLUID -> Res.string.maint_job_brake_fluid
    MaintenanceJob.BRAKE_DISCS -> Res.string.maint_job_brake_discs
    MaintenanceJob.TYRES -> Res.string.maint_job_tyres
    MaintenanceJob.FORK -> Res.string.maint_job_fork
    MaintenanceJob.BATTERY -> Res.string.maint_job_battery
    MaintenanceJob.INSPECTION -> Res.string.maint_job_inspection
    MaintenanceJob.INSURANCE -> Res.string.maint_job_insurance
    MaintenanceJob.ROAD_TAX -> Res.string.maint_job_road_tax
})

@Composable
internal fun actionName(action: MaintenanceAction): String = stringResource(when (action) {
    MaintenanceAction.CHANGED -> Res.string.maint_act_changed
    MaintenanceAction.TOPPED_UP -> Res.string.maint_act_topped_up
    MaintenanceAction.CLEANED -> Res.string.maint_act_cleaned
    MaintenanceAction.CHANGED_PL -> Res.string.maint_act_changed_pl
    MaintenanceAction.CHECKED_PL -> Res.string.maint_act_checked_pl
    MaintenanceAction.CHECKED_M_PL -> Res.string.maint_act_checked_m_pl
    MaintenanceAction.NEW_M_PL -> Res.string.maint_act_new_m_pl
    MaintenanceAction.VALVES_ADJUSTED -> Res.string.maint_act_valves_adjusted
    MaintenanceAction.CHECKED -> Res.string.maint_act_checked
    MaintenanceAction.CHECKED_F -> Res.string.maint_act_checked_f
    MaintenanceAction.ADJUSTED_F -> Res.string.maint_act_adjusted_f
    MaintenanceAction.NEW_F -> Res.string.maint_act_new_f
    MaintenanceAction.NEW_KIT -> Res.string.maint_act_new_kit
    MaintenanceAction.GREASED -> Res.string.maint_act_greased
    MaintenanceAction.TENSIONED -> Res.string.maint_act_tensioned
    MaintenanceAction.OIL_CHANGED -> Res.string.maint_act_oil_changed
    MaintenanceAction.NEW_FRONT -> Res.string.maint_act_new_front
    MaintenanceAction.NEW_REAR -> Res.string.maint_act_new_rear
    MaintenanceAction.FRONT -> Res.string.maint_act_front
    MaintenanceAction.REAR -> Res.string.maint_act_rear
    MaintenanceAction.PRESSURE -> Res.string.maint_act_pressure
    MaintenanceAction.SEALS -> Res.string.maint_act_seals
    MaintenanceAction.PASSED -> Res.string.maint_act_passed
    MaintenanceAction.RENEWED -> Res.string.maint_act_renewed
})

@Composable
internal fun presetName(preset: MaintenancePreset): String = stringResource(when (preset) {
    MaintenancePreset.SERVICE -> Res.string.maint_preset_service
    MaintenancePreset.TYRES -> Res.string.maint_preset_tyres
    MaintenancePreset.CHAIN -> Res.string.maint_preset_chain
    MaintenancePreset.SHAFT -> Res.string.maint_preset_shaft
    MaintenancePreset.BELT -> Res.string.maint_preset_belt
})

/** The title of an entry: its quick start ("Service"), else the first jobs by name. */
@Composable
internal fun entryTitle(record: MaintenanceRecord): String {
    record.entryPreset?.let { return presetName(it) }
    val names = record.entryItems.map { jobName(it.job) }
    return when {
        names.isEmpty() -> stringResource(Res.string.maintenance_title)
        names.size <= 2 -> names.joinToString(", ")
        else -> names.take(2).joinToString(", ") + " +${names.size - 2}"
    }
}

/** "3 Dec": the day and the short month, for the lines of the list. */
@Composable
private fun shortDate(millis: Long): String {
    val (d, m, _) = civilDate(millis)
    return "$d ${monthShort(m)}"
}

/** An odometer reading in the chosen unit with thousands separators and the unit: "18.420 km". */
@Composable
private fun odometerText(km: Int): String {
    val units = LocalUnits.current
    return "${groupedText(units.of(km.toDouble()).roundToInt().toLong())}\u00A0${units.symbol}"
}

private fun costText(cost: Double): String = formatMoney(cost)

/** One choice chip: filled with the accent when selected, outlined otherwise; 48 dp to touch, 36 dp drawn. */
@Composable
private fun LogChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, role: Role = Role.Checkbox, strong: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.heightIn(min = Touch.Min).selectable(selected = selected, role = role, onClick = onClick), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = when {
                selected && strong -> colors.onSurface
                selected -> colors.primary
                else -> colors.surface
            },
            contentColor = when {
                selected && strong -> colors.surface
                selected -> colors.onPrimary
                else -> colors.onSurfaceVariant
            },
            border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Box(Modifier.heightIn(min = 36.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The small tag of a job in the list: tinted when something was replaced, grey when only checked. */
@Composable
private fun JobTag(item: MaintenanceItem) {
    val colors = MaterialTheme.colorScheme
    val replaced = item.actions.any { it.replacement }
    Surface(shape = RoundedCornerShape(10.dp), color = if (replaced) colors.primaryContainer else colors.surfaceContainerHighest) {
        Text(
            jobName(item.job),
            style = MaterialTheme.typography.labelMedium,
            color = if (replaced) colors.onPrimaryContainer else colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

// ---- the list ---------------------------------------------------------------------------------

private enum class LogFilter { ALL, SHOP, SELF }

/** The logbook of a bike: entries by year, newest first, with a filter and a button to add one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogbookPage(store: ProfileStore, rides: RideScreenState, bikeId: String) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    if (bike == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    var filter by remember { mutableStateOf(LogFilter.ALL) }
    val entries = bike.logbook.filter {
        when (filter) {
            LogFilter.ALL -> true
            LogFilter.SHOP -> it.doneBy == DoneBy.SHOP
            LogFilter.SELF -> it.doneBy == DoneBy.SELF
        }
    }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        SubPage(stringResource(Res.string.maintenance_log), onBack = { rides.back() }) {
            Text(
                "${bike.name} · ${odometerText(bike.odometerKm)}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LogChip(stringResource(Res.string.logbook_filter_all), filter == LogFilter.ALL, { filter = LogFilter.ALL }, role = Role.RadioButton, strong = true)
                LogChip(stringResource(Res.string.logbook_filter_shop), filter == LogFilter.SHOP, { filter = LogFilter.SHOP }, role = Role.RadioButton, strong = true)
                LogChip(stringResource(Res.string.logbook_filter_self), filter == LogFilter.SELF, { filter = LogFilter.SELF }, role = Role.RadioButton, strong = true)
            }
            if (entries.isEmpty()) {
                Text(stringResource(Res.string.logbook_empty_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
                Text(stringResource(Res.string.logbook_empty), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            entries.groupBy { civilDate(it.completedAt).third }.forEach { (year, list) ->
                Text(year.toString(), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                RowGroup {
                    list.forEachIndexed { index, entry ->
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
                        LogbookRow(entry) { rides.open(Dest.LogbookEntry(bikeId, entry.id)) }
                    }
                }
            }
            if (entries.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    LogLegend(colors.primaryContainer, stringResource(Res.string.logbook_legend_replaced))
                    LogLegend(colors.surfaceContainerHighest, stringResource(Res.string.logbook_legend_checked))
                }
            }
            // Room for the button over the last entry.
            Spacer(Modifier.height(72.dp))
        }
        ExtendedFloatingActionButton(
            onClick = { rides.open(Dest.LogbookForm(bikeId)) },
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp).heightIn(min = Touch.Glove),
            icon = { Icon(AppIcons.Add, contentDescription = null) },
            text = { Text(stringResource(Res.string.logbook_add), style = MaterialTheme.typography.labelLarge) },
        )
    }
}

@Composable
private fun LogLegend(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogbookRow(entry: MaintenanceRecord, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val items = entry.entryItems
    val who = if (entry.doneBy == DoneBy.SHOP) entry.shopName.ifBlank { stringResource(Res.string.logbook_who_shop) } else stringResource(Res.string.logbook_by_self)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(entryTitle(entry), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            entry.cost?.let { Text(costText(it), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }
        Text(
            "${shortDate(entry.completedAt)} · ${odometerText(entry.odometerKm)} · $who",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (items.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items.take(4).forEach { JobTag(it) }
                if (items.size > 4) {
                    Surface(shape = RoundedCornerShape(10.dp), color = colors.surfaceContainerHighest) {
                        Text("+${items.size - 4}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
            }
        }
    }
}

// ---- the form ---------------------------------------------------------------------------------

/**
 * A new entry, or an existing one to edit, in two steps: the jobs done (tiles, with quick starts),
 * then how it went (when, km, who, the options of each job, cost and notes). Opened from a
 * reminder's "Done", [startTask]'s job is already chosen.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LogbookFormPage(store: ProfileStore, rides: RideScreenState, bikeId: String, entryId: String?, startTask: MaintenanceTask?) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    if (bike == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val units = LocalUnits.current
    val colors = MaterialTheme.colorScheme
    val existing = remember(entryId) { entryId?.let { id -> bike.maintenanceLog.firstOrNull { it.id == id } } }
    val now = remember { store.time() }
    val start = remember(startTask) { startTask?.let(::taskStart) }
    val startPreset = existing?.entryPreset ?: start?.second
    var preset by remember(entryId, startTask) { mutableStateOf(startPreset) }
    var chosen by remember(entryId, startTask) {
        // A saved entry of a bike with its own service jobs stays as it was, even with none.
        val fill = startPreset?.takeIf { existing == null || bike.serviceJobs == null }
        mutableStateOf((existing?.entryItems ?: start?.first.orEmpty()).ifEmpty { fill?.let(bike::presetItems).orEmpty() })
    }
    // A service can have no job due: the entry then says "Service" alone.
    val complete = chosen.isNotEmpty() || preset == MaintenancePreset.SERVICE && bike.serviceJobs != null
    var step by remember(entryId, startTask) { mutableStateOf(if (complete) 2 else 1) }
    var at by remember(entryId) { mutableStateOf(existing?.completedAt ?: now) }
    var km by remember(entryId) {
        mutableStateOf((existing?.odometerKm ?: bike.odometerKm).takeIf { it > 0 }?.let { units.of(it.toDouble()).roundToInt().toString() }.orEmpty())
    }
    var doneBy by remember(entryId) { mutableStateOf(existing?.doneBy ?: DoneBy.SELF) }
    var shop by remember(entryId) { mutableStateOf(existing?.shopName.orEmpty()) }
    var cost by remember(entryId) { mutableStateOf(existing?.cost?.let { decimalText(it) }.orEmpty()) }
    var note by remember(entryId) { mutableStateOf(existing?.note.orEmpty()) }
    var showCost by remember(entryId) { mutableStateOf(cost.isNotEmpty()) }
    var showNote by remember(entryId) { mutableStateOf(note.isNotEmpty()) }
    var pickDate by remember { mutableStateOf(false) }
    var editKm by remember { mutableStateOf(false) }

    val kmValue = km.toIntOrNull()?.takeIf { it > 0 }?.let { units.toKm(it.toDouble()).roundToInt() }
    val valid = complete && kmValue != null

    if (step == 1) {
        // The jobs the bike has, plus any already chosen (an entry made before the bike's drive changed).
        val jobs = (jobsFor(bike.finalDrive, bike.cooling) + chosen.map { it.job }).distinct().sortedBy { it.ordinal }
        SubPage(
            stringResource(Res.string.logbook_step1_title),
            onBack = { rides.back() },
            scroll = false,
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.logbook_step1_sub), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.heightIn(min = Touch.Min), contentAlignment = Alignment.CenterStart) {
                            Text(stringResource(Res.string.logbook_start_from), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                        presetsFor(bike.finalDrive, bike.cooling).forEach { p ->
                            LogChip(
                                presetName(p),
                                selected = preset == p,
                                onClick = {
                                    if (preset == p) preset = null
                                    else {
                                        chosen = mergeItems(chosen, bike.presetItems(p))
                                        preset = p
                                    }
                                },
                                strong = true,
                            )
                        }
                    }
                }
                for (group in JobGroup.entries) {
                    val inGroup = jobs.filter { it.group == group }
                    if (inGroup.isEmpty()) continue
                    Text(
                        stringResource(when (group) {
                            JobGroup.ENGINE -> Res.string.logbook_group_engine
                            JobGroup.CHASSIS -> Res.string.logbook_group_chassis
                            JobGroup.OTHER -> Res.string.logbook_group_other
                        }),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                    inGroup.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { job ->
                                JobTile(job, jobName(job), chosen.any { it.job == job }, Modifier.weight(1f)) { chosen = chosen.toggleJob(job) }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Button(
                onClick = { step = 2 },
                enabled = complete,
                shape = Radius.Control,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            ) {
                Text(
                    when (chosen.size) {
                        0 -> stringResource(Res.string.logbook_next)
                        1 -> stringResource(Res.string.logbook_next_one)
                        else -> stringResource(Res.string.logbook_next_many, chosen.size)
                    },
                )
            }
        }
    } else {
        SubPage(
            stringResource(Res.string.logbook_step2_title),
            onBack = { step = 1 },
            actions = {
                Button(
                    onClick = {
                        val record = MaintenanceRecord(
                            id = existing?.id ?: ProfileData.newId(),
                            odometerKm = kmValue ?: return@Button,
                            completedAt = at,
                            note = note.trim(),
                            items = chosen,
                            preset = preset,
                            doneBy = doneBy,
                            shopName = if (doneBy == DoneBy.SHOP) shop.trim() else "",
                            cost = parseDecimal(cost),
                            // Set when the entry is created, kept when it is edited.
                            savedAt = existing?.savedAt ?: if (existing == null) store.time() else null,
                        )
                        store.update { data -> data.copy(bikes = data.bikes.map { if (it.id == bikeId) it.withRecord(record) else it }) }
                        rides.back()
                    },
                    enabled = valid,
                    shape = Radius.Control,
                    modifier = Modifier.padding(end = 8.dp).heightIn(min = Touch.Min),
                ) { Text(stringResource(Res.string.save)) }
            },
        ) {
            Text(stringResource(Res.string.logbook_step2_sub), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val today = civilDate(at) == civilDate(now)
                val dateShown = if (today) stringResource(Res.string.logbook_today, shortDate(at)) else dateText(at)
                InfoTile(stringResource(Res.string.logbook_when), dateShown, Modifier.weight(1f)) { pickDate = true }
                InfoTile(stringResource(Res.string.logbook_km), if (km.isEmpty()) "–" else "${groupedText(km.toLongOrNull() ?: 0L)}\u00A0${units.symbol}", Modifier.weight(1f), error = kmValue == null) { editKm = true }
            }
            Text(stringResource(Res.string.logbook_who), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceTile(stringResource(Res.string.logbook_who_self), doneBy == DoneBy.SELF, Modifier.weight(1f)) { doneBy = DoneBy.SELF }
                ChoiceTile(stringResource(Res.string.logbook_who_shop), doneBy == DoneBy.SHOP, Modifier.weight(1f)) { doneBy = DoneBy.SHOP }
            }
            if (doneBy == DoneBy.SHOP) {
                OutlinedTextField(
                    value = shop,
                    onValueChange = { shop = it.take(80) },
                    label = { Text(stringResource(Res.string.logbook_shop_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (chosen.isNotEmpty()) Text(stringResource(Res.string.logbook_what), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            if (chosen.isNotEmpty()) RowGroup {
                chosen.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        JobArtBox(item.job, Modifier.size(width = 64.dp, height = 56.dp).clip(RoundedCornerShape(12.dp)))
                        Column(Modifier.weight(1f)) {
                            Text(jobName(item.job), style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item.job.options.forEach { action ->
                                    LogChip(actionName(action), action in item.actions, { chosen = chosen.toggleAction(item.job, action) })
                                }
                            }
                        }
                    }
                }
            }
            if (showCost) {
                OutlinedTextField(
                    value = cost,
                    onValueChange = { cost = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(10) },
                    label = { Text(stringResource(Res.string.logbook_cost)) },
                    prefix = { Text("€") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (showNote) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(400) },
                    label = { Text(stringResource(Res.string.logbook_note)) },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!showCost || !showNote) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!showCost) OutlinedButton(onClick = { showCost = true }, shape = Radius.Control, modifier = Modifier.weight(1f).heightIn(min = Touch.Min)) {
                        Text(stringResource(Res.string.logbook_add_cost))
                    }
                    if (!showNote) OutlinedButton(onClick = { showNote = true }, shape = Radius.Control, modifier = Modifier.weight(1f).heightIn(min = Touch.Min)) {
                        Text(stringResource(Res.string.logbook_add_note))
                    }
                }
            }
        }
    }

    if (pickDate) {
        val today = remember { now.floorDiv(86_400_000L) * 86_400_000L }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = at.floorDiv(86_400_000L) * 86_400_000L,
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
                        state.selectedDateMillis?.let { picked ->
                            // The same day as the entry already had keeps its time, so two entries of a day stay in order.
                            at = if (picked == today) now else if (picked == at.floorDiv(86_400_000L) * 86_400_000L) at else picked
                        }
                        pickDate = false
                    },
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.save)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(Res.string.route_cancel)) } },
        ) {
            DatePicker(state, title = { Text(stringResource(Res.string.logbook_when), Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
    if (editKm) {
        var text by remember { mutableStateOf(km) }
        AlertDialog(
            onDismissRequest = { editKm = false },
            title = { Text(stringResource(Res.string.logbook_km)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(8) },
                    suffix = { Text(units.symbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = { km = text; editKm = false }, shape = Radius.Control, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editKm = false }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) } },
        )
    }
}

/** A small card with a name and a value that opens its editor when tapped. */
@Composable
private fun InfoTile(label: String, value: String, modifier: Modifier, error: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 64.dp),
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(if (error) 2.dp else 1.dp, if (error) colors.error else colors.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One of two choices as a large button; the chosen one has the 3 dp accent ring of the other tiles. */
@Composable
private fun ChoiceTile(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.heightIn(min = Touch.Min).clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .then(Modifier.background(if (selected) colors.primaryContainer else colors.surface))
            .border(if (selected) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = if (selected) colors.onPrimaryContainer else colors.onSurface)
    }
}

/**
 * The tile of a job: its drawing on the tint of its group, the name bottom left and, when chosen,
 * a 3 dp accent ring with a tick, like the tiles of the riding modes.
 */
@Composable
private fun JobTile(job: MaintenanceJob, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val look = jobLook(job)
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.height(92.dp).clip(shape).selectable(selected = selected, role = Role.Checkbox, onClick = onClick),
    ) {
        Canvas(Modifier.matchParentSize()) { drawJobTile(job, look, artTop = 8.dp.toPx(), widthFraction = 0.84f) }
        if (selected) {
            Box(Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(14.dp))
            }
        }
        ShrinkingJobLabel(label, look.label, selected, Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 6.dp, bottom = 7.dp))
        Box(Modifier.matchParentSize().border(if (selected) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant), shape))
    }
}

/** One line that gets smaller (down to 9 sp) instead of being cut when the tile is narrow. */
@Composable
private fun ShrinkingJobLabel(label: String, color: androidx.compose.ui.graphics.Color, selected: Boolean, modifier: Modifier) {
    var size by remember(label) { mutableStateOf(13f) }
    Text(
        label,
        fontSize = size.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && size > 9f) size -= 0.5f },
        modifier = modifier,
    )
}

// ---- one entry --------------------------------------------------------------------------------

/** One entry: its facts and jobs, with Edit (the same form, filled in) and Delete (with Undo). */
@Composable
fun LogbookEntryPage(
    store: ProfileStore,
    rides: RideScreenState,
    bikeId: String,
    entryId: String,
    undoSnackbar: (String, () -> Unit) -> Unit,
) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    val entry = bike?.maintenanceLog?.firstOrNull { it.id == entryId }
    if (bike == null || entry == null) {
        // Just deleted: the page that closes it is on its way out.
        Surface(Modifier.fillMaxSize()) {}
        return
    }
    val colors = MaterialTheme.colorScheme
    val deleted = stringResource(Res.string.logbook_deleted)
    val items = entry.entryItems
    val who = if (entry.doneBy == DoneBy.SHOP) entry.shopName.ifBlank { stringResource(Res.string.logbook_who_shop) } else stringResource(Res.string.logbook_by_self)
    SubPage(
        entryTitle(entry),
        onBack = { rides.back() },
        actions = {
            IconButton(onClick = { rides.open(Dest.LogbookForm(bikeId, entryId)) }, modifier = Modifier.size(Touch.Glove)) {
                Icon(AppIcons.Edit, contentDescription = stringResource(Res.string.logbook_edit))
            }
            IconButton(
                onClick = {
                    store.update { data -> data.copy(bikes = data.bikes.map { if (it.id == bikeId) it.withoutRecord(entryId) else it }) }
                    undoSnackbar(deleted) {
                        store.update { data -> data.copy(bikes = data.bikes.map { if (it.id == bikeId) it.withRecord(entry) else it }) }
                    }
                    rides.back()
                },
                modifier = Modifier.size(Touch.Glove),
            ) { Icon(AppIcons.Delete, contentDescription = stringResource(Res.string.logbook_delete)) }
        },
    ) {
        RowGroup {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EntryFact(stringResource(Res.string.logbook_date), dateText(entry.completedAt), Modifier.weight(1f))
                    EntryFact(stringResource(Res.string.logbook_odometer), odometerText(entry.odometerKm), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EntryFact(stringResource(Res.string.logbook_done_by), who, Modifier.weight(1f))
                    EntryFact(stringResource(Res.string.logbook_cost), entry.cost?.let(::costText) ?: "–", Modifier.weight(1f))
                }
            }
        }
        if (items.isNotEmpty()) {
            RowGroup {
                items.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
                    val replaced = item.actions.any { it.replacement }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(jobName(item.job), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            item.actions.map { actionName(it) }.joinToString(", "),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (replaced) colors.primary else colors.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (entry.note.isNotBlank()) {
            RowGroup {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(Res.string.logbook_note), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text(entry.note, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        val resets = entry.resets
        if (resets.isNotEmpty()) {
            Text(
                stringResource(Res.string.logbook_reminders, MaintenanceTask.entries.filter { it in resets }.map { maintenanceTaskName(it) }.joinToString(", ")),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun EntryFact(label: String, value: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
