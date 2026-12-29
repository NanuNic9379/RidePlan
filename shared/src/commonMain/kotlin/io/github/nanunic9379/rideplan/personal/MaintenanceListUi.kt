package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.ReminderLevel
import io.github.nanunic9379.rideplan.profile.ReminderStatus
import io.github.nanunic9379.rideplan.profile.LimitForm
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.nextServiceJobs
import io.github.nanunic9379.rideplan.profile.serviceTasks
import io.github.nanunic9379.rideplan.profile.afterDone
import io.github.nanunic9379.rideplan.profile.appliesTo
import io.github.nanunic9379.rideplan.profile.dateOnly
import io.github.nanunic9379.rideplan.profile.needsManual
import io.github.nanunic9379.rideplan.profile.withSuggestedValues
import io.github.nanunic9379.rideplan.profile.followedRules
import io.github.nanunic9379.rideplan.profile.genericRule
import io.github.nanunic9379.rideplan.profile.intervalShown
import io.github.nanunic9379.rideplan.profile.markedDone
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.reminderStatuses
import io.github.nanunic9379.rideplan.profile.snoozed
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.profile.toKm
import io.github.nanunic9379.rideplan.profile.withRule
import io.github.nanunic9379.rideplan.profile.undoDone
import io.github.nanunic9379.rideplan.profile.withoutRule
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.largeText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/** "1.200 km" / "750 mi": a distance in the rider's units, rounded to ten so it reads like a plan. */
@Composable
internal fun kmText(km: Int, units: Units): String {
    val shown = units.of(km.toDouble()).roundToInt()
    val rounded = if (abs(shown) >= 200) (shown / 10.0).roundToInt() * 10 else shown
    return "${groupedText(rounded.toLong())}\u00A0${units.symbol}"
}

/** How far an item is from its next service: "in 1,580 km", "overdue by 620 km", or in days. */
@Composable
internal fun reminderLeftText(status: ReminderStatus, units: Units): String {
    val km = status.kmLeft
    val days = status.daysLeft
    // The limit that is closer (as a share of its interval) says it; an overdue item says by how much.
    val kmShare = km?.let { it.toFloat() / (status.rule.everyKm ?: 1) }
    val timeShare = days?.let { it / ((status.rule.everyMonths ?: 1) * 30.4375f) }
    val byKm = km != null && (timeShare == null || kmShare!! <= timeShare)
    return when {
        byKm && km != null ->
            if (km >= 0) stringResource(Res.string.mnt_in_km, kmText(km, units)) else stringResource(Res.string.mnt_over_km, kmText(-km, units))
        days != null ->
            if (days >= 0) pluralStringResource(Res.plurals.mnt_days_left, days, days) else pluralStringResource(Res.plurals.mnt_days_over, -days, -days)
        else -> ""
    }
}

/** "every 6,000 km / 12 months", with where the number comes from. */
@Composable
internal fun ruleIntervalText(rule: MaintenanceRule, units: Units): String {
    val parts = listOfNotNull(
        rule.everyKm?.let { "${groupedText(intervalShown(it, units).toLong())} ${units.symbol}" },
        rule.everyMonths?.let { pluralStringResource(Res.plurals.mnt_months, it, it) },
    )
    return stringResource(Res.string.mnt_every, parts.joinToString(" / "))
}

/** The maintenance list of one bike (#611): the service first (#1043), then the other jobs, the most urgent first. */
@Composable
fun MaintenanceListPage(
    store: ProfileStore,
    rides: RideScreenState,
    bikeId: String,
    undoSnackbar: (String, () -> Unit) -> Unit,
    /** The "Done today" confirm already open, for the screenshot tests. */
    confirmFirst: MaintenanceTask? = null,
) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    val units = LocalUnits.current
    val now = store.time()
    var picked by remember { mutableStateOf<MaintenanceTask?>(null) }
    var confirming by remember { mutableStateOf(confirmFirst) }
    var askKm by remember { mutableStateOf(false) }
    val change = { changed: (Bike) -> Bike -> store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) changed(it) else it }) } }
    // "Done" writes the logbook at once and can be undone.
    val recordDone: @Composable (MaintenanceTask) -> () -> Unit = { task ->
        val recorded = stringResource(Res.string.mnt_done_recorded, maintenanceTaskName(task))
        val done: () -> Unit = done@{
            val before = store.data.bikes.firstOrNull { it.id == bikeId } ?: return@done
            change { it.markedDone(task, ProfileData.newId(), store.time()) }
            undoSnackbar(recorded) { change { it.undoDone(before) } }
        }
        done
    }
    SubPage(stringResource(Res.string.mnt_title), onBack = { rides.back() }) {
        if (bike == null) return@SubPage
        val statuses = bike.reminderStatuses(now)
        val bikeLine = stringResource(Res.string.mnt_bike_odometer, bike.name, kmText(bike.odometerKm, units))
        val updateKm = @Composable {
            OutlinedButton(onClick = { askKm = true }, shape = Radius.Control, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.mnt_update_km))
            }
        }
        // At large text the name and the button would squeeze each other to a letter a line: they stack.
        if (largeText()) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(bikeLine, style = MaterialTheme.typography.bodyLarge)
                updateKm()
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(bikeLine, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                updateKm()
            }
        }
        if (bike.odometerKm <= 0) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(Res.string.mnt_no_km_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(Res.string.mnt_no_km_text), style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else if (!bike.odometerFromRides) {
            Text(stringResource(Res.string.mnt_km_not_counted), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val service = statuses.firstOrNull { it.rule.task == MaintenanceTask.GENERAL_SERVICE }
        if (service != null) {
            ServiceCard(
                bike, service, units,
                onDone = { confirming = MaintenanceTask.GENERAL_SERVICE },
                onEdit = { rides.open(Dest.Service(bikeId)) },
            )
        }
        if (statuses.isEmpty()) {
            EmptyList(
                onSuggested = { change { it.withSuggestedValues() } },
                onChoose = { rides.open(Dest.MaintenanceAdd(bikeId)) },
            )
        } else {
            val others = statuses.filter { it.rule.task != MaintenanceTask.GENERAL_SERVICE }
            if (service != null && others.isNotEmpty()) SectionLabel(stringResource(Res.string.mnt_other_jobs), Modifier.padding(start = 4.dp))
            RowGroup {
                others.forEach { s ->
                    val canDone = bike.maintenanceReminders && s.level != ReminderLevel.OK
                    JobReminderRow(s, units, dim = !bike.maintenanceReminders, onDone = if (canDone) ({ confirming = s.rule.task }) else null) { picked = s.rule.task }
                    SettingDivider()
                }
                TextButton(onClick = { rides.open(Dest.MaintenanceAdd(bikeId)) }, modifier = Modifier.padding(horizontal = 4.dp).heightIn(min = Touch.Glove)) {
                    Text(stringResource(Res.string.mnt_add))
                }
            }
            Text(stringResource(Res.string.mnt_generic_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RowGroup {
            SettingRow(stringResource(Res.string.maintenance_log), value = bike.maintenanceLog.size.toString(), onClick = { rides.open(Dest.Logbook(bikeId)) })
            SettingDivider()
            SettingRow(
                stringResource(Res.string.mnt_reminders_switch),
                checked = bike.maintenanceReminders,
                onChecked = { on -> change { it.copy(maintenanceReminders = on) } },
                explanation = stringResource(Res.string.mnt_reminders_switch_text),
            )
        }
    }
    val doneTask = confirming
    if (bike != null && doneTask != null) {
        val name = maintenanceTaskName(doneTask)
        val record = recordDone(doneTask)
        val after = bike.afterDone(doneTask, now)
        // The service says which jobs go in the logbook with it.
        val jobs = if (doneTask != MaintenanceTask.GENERAL_SERVICE) emptyList()
        else bike.markedDone(doneTask, "preview", now).maintenanceLog.last().items.map { jobName(it.job) }
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(Res.string.mnt_done_confirm_title, name)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            Res.string.mnt_done_confirm_text,
                            dateText(now),
                            kmText(bike.odometerKm, units),
                            after?.let { ruleIntervalText(it, units) } ?: "",
                        ),
                    )
                    if (jobs.isNotEmpty()) Text(stringResource(Res.string.mnt_done_jobs, jobs.joinToString(", ")))
                }
            },
            confirmButton = {
                Button(
                    onClick = { confirming = null; record() },
                    shape = Radius.Control,
                    modifier = Modifier.heightIn(min = Touch.Min),
                ) { Text(stringResource(Res.string.mnt_done_confirm_yes)) }
            },
            dismissButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { confirming = null; rides.open(Dest.LogbookForm(bikeId, null, doneTask)) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                        Text(stringResource(Res.string.mnt_done_details))
                    }
                    TextButton(onClick = { confirming = null }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
                }
            },
        )
    }
    val task = picked
    if (bike != null && task != null) {
        val record = recordDone(task)
        LimitSheet(onDismiss = { picked = null }) {
            LimitSheetContent(
                bike, task, now,
                onSave = { rule -> picked = null; change { it.withRule(rule) } },
                onDone = { picked = null; record() },
                onSnooze = { picked = null; change { it.snoozed(task) } },
                onStop = { picked = null; change { it.withoutRule(task) } },
            )
        }
    }
    if (bike != null && askKm) OdometerDialog(bike, units, onDismiss = { askKm = false }) { km ->
        askKm = false
        change { it.copy(odometerKm = km) }
    }
}

/** The service (#1043): how far it is, what gets done at the next one, and its two actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServiceCard(bike: Bike, status: ReminderStatus, units: Units, onDone: () -> Unit, onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dim = !bike.maintenanceReminders
    RowGroup {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val name = maintenanceTaskName(status.rule.task)
            val left = stateLeftText(status, units, dim)
            if (largeText()) {
                Text(name, style = MaterialTheme.typography.titleLarge)
                Text(left, style = MaterialTheme.typography.titleSmall, color = levelColor(status.level, dim))
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Text(left, style = MaterialTheme.typography.titleSmall, color = levelColor(status.level, dim), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }
            }
            val bar = when {
                dim -> colors.outline
                status.level == ReminderLevel.OK -> colors.primary
                else -> levelColor(status.level, false)
            }
            ServiceBar(status.progress, bar, 8.dp)
            if (bike.serviceJobs == null) {
                Text(stringResource(Res.string.mnt_choose_jobs_line), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            } else {
                val next = bike.nextServiceJobs().map { jobName(it.job) }
                if (next.isNotEmpty()) Text(stringResource(Res.string.mnt_service_next, next.joinToString(", ")), style = MaterialTheme.typography.bodyMedium)
            }
            // Each button as wide as its words ask: two side by side, or one under the other.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onDone, shape = Radius.Control, modifier = Modifier.weight(1f).heightIn(min = Touch.Glove)) {
                    Text(stringResource(Res.string.mnt_service_done))
                }
                OutlinedButton(onClick = onEdit, shape = Radius.Control, modifier = Modifier.heightIn(min = Touch.Glove)) {
                    Text(stringResource(if (bike.serviceJobs == null) Res.string.mnt_choose_jobs else Res.string.mnt_service_edit))
                }
            }
        }
    }
}

@Composable
private fun levelColor(level: ReminderLevel, dim: Boolean): Color = when {
    dim -> MaterialTheme.colorScheme.onSurfaceVariant
    level == ReminderLevel.DUE -> MaterialTheme.colorScheme.error
    level == ReminderLevel.SOON -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.onSurface
}

/** How far, with the state in words: "Coming up · in 300 km", "overdue by 620 km". Never by colour alone. */
@Composable
private fun stateLeftText(status: ReminderStatus, units: Units, dim: Boolean): String {
    val left = reminderLeftText(status, units)
    val state = when {
        dim -> stringResource(Res.string.mnt_not_followed)
        // "Overdue by 60 days" says it itself; "in 340 km" does not say it is close.
        status.level == ReminderLevel.SOON -> stringResource(Res.string.mnt_level_soon)
        else -> null
    }
    return listOfNotNull(state, left.ifEmpty { null }).joinToString(" · ")
}

/**
 * One of the other jobs: its name, how far, and its interval as a chip. Tapping the row or the chip opens the limits;
 * what is due or coming up has "Done today".
 */
@Composable
private fun JobReminderRow(status: ReminderStatus, units: Units, dim: Boolean, onDone: (() -> Unit)?, onClick: () -> Unit) {
    val rule = status.rule
    // The chip is short: the distance, or the months of an item that goes by time.
    val interval = rule.everyKm?.let { stringResource(Res.string.mnt_every, "${groupedText(intervalShown(it, units).toLong())}\u00A0${units.symbol}") }
        ?: ruleIntervalText(rule, units)
    val chip: @Composable () -> Unit = {
        FilledTonalButton(onClick = onClick, shape = Radius.Control, modifier = Modifier.heightIn(min = Touch.Min)) { Text(interval) }
    }
    val words: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Text(maintenanceTaskName(rule.task), style = MaterialTheme.typography.titleMedium)
            Text(
                stateLeftText(status, units, dim),
                style = MaterialTheme.typography.bodyMedium,
                color = levelColor(status.level, dim),
                fontWeight = if (status.level == ReminderLevel.OK || dim) FontWeight.Normal else FontWeight.SemiBold,
            )
        }
    }
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (largeText()) {
            words(Modifier.fillMaxWidth())
            chip()
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                words(Modifier.weight(1f))
                chip()
            }
        }
        if (onDone != null) {
            OutlinedButton(onClick = onDone, shape = Radius.Control, modifier = Modifier.padding(top = 4.dp).heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.mnt_done_today))
            }
        }
    }
}

@Composable
internal fun OdometerDialog(bike: Bike, units: Units, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    val shown = remember { bike.odometerKm.takeIf { it > 0 }?.let { units.of(it.toDouble()).roundToInt().toString() }.orEmpty() }
    var text by remember { mutableStateOf(shown) }
    // Saving the reading as it was keeps the stored km, without a trip through the units.
    val km = if (text == shown && shown.isNotEmpty()) bike.odometerKm else text.toIntOrNull()?.takeIf { it >= 0 }?.let { units.toKm(it.toDouble()).roundToInt() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.mnt_update_km_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(7) },
                label = { Text(stringResource(Res.string.maintenance_odometer)) },
                suffix = { Text(units.symbol) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { km?.let(onSave) }, enabled = km != null) { Text(stringResource(Res.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.mnt_close)) } },
    )
}

/** No item followed: one tap starts the suggested set, or the rider picks the items. */
@Composable
private fun EmptyList(onSuggested: () -> Unit, onChoose: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(Res.string.mnt_empty_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(Res.string.mnt_empty_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onSuggested, shape = Radius.Control, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) {
                Text(stringResource(Res.string.mnt_use_suggested))
            }
            OutlinedButton(onClick = onChoose, shape = Radius.Control, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) {
                Text(stringResource(Res.string.mnt_choose_myself))
            }
        }
    }
}

/** What can be added to the list: the items of the bike that are not followed yet (#611). */
@Composable
fun MaintenanceAddPage(store: ProfileStore, rides: RideScreenState, bikeId: String) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    val units = LocalUnits.current
    SubPage(stringResource(Res.string.mnt_add), onBack = { rides.back() }) {
        if (bike == null) return@SubPage
        // A job that counts with the service has no reminder of its own to add.
        val followed = bike.followedRules.map { it.task }.toSet() + bike.serviceTasks
        val options = MaintenanceTask.entries.filter { it.appliesTo(bike.finalDrive, bike.cooling) && it !in followed }
        Text(stringResource(Res.string.mnt_add_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (options.isEmpty()) {
            Text(stringResource(Res.string.mnt_add_all_followed), style = MaterialTheme.typography.bodyLarge)
        } else RowGroup {
            options.forEachIndexed { i, task ->
                if (i > 0) SettingDivider()
                val generic = genericRule(task)
                SettingRow(
                    maintenanceTaskName(task),
                    value = generic?.let { g -> g.everyKm?.let { "${intervalShown(it, units)} ${units.symbol}" } ?: g.everyMonths?.let { pluralStringResource(Res.plurals.mnt_months, it, it) } },
                    explanation = when {
                        generic == null -> stringResource(Res.string.mnt_add_none)
                        task.needsManual -> stringResource(Res.string.mnt_add_check_manual, ruleIntervalText(generic, units))
                        else -> stringResource(Res.string.mnt_add_generic, ruleIntervalText(generic, units))
                    },
                    onClick = { rides.open(if (task == MaintenanceTask.GENERAL_SERVICE) Dest.Service(bikeId) else Dest.MaintenanceEdit(bikeId, task)) },
                )
            }
        }
    }
}

/** An item being added (#611): the same editor as the sheet of the list (#1043). */
@Composable
fun MaintenanceEditPage(store: ProfileStore, rides: RideScreenState, bikeId: String, task: MaintenanceTask) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    val units = LocalUnits.current
    SubPage(maintenanceTaskName(task), onBack = { rides.back() }) {
        if (bike == null) return@SubPage
        val now = store.time()
        val start = remember(bikeId, task) { bike.limitStart(task) }
        var form by remember(bikeId, task) { mutableStateOf(LimitForm.of(start, units)) }
        val draft = form.rule(start, units, now, bike.odometerKm)
        LimitEditor(start, form, { form = it }, bike.odometerKm, now)
        LimitPreview(draft)
        Button(
            onClick = {
                store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.withRule(draft) else it }) }
                rides.back()
            },
            enabled = draft.everyKm != null || draft.everyMonths != null,
            shape = Radius.Control,
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
        ) { Text(stringResource(Res.string.save)) }
        if (bike.followedRules.any { it.task == task }) {
            TextButton(
                onClick = {
                    store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.withoutRule(task) else it }) }
                    rides.back()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            ) { Text(stringResource(Res.string.mnt_action_stop), color = MaterialTheme.colorScheme.error) }
        }
    }
}
