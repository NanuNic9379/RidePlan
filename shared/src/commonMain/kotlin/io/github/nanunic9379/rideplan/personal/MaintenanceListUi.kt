package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.IntervalSource
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.ReminderLevel
import io.github.nanunic9379.rideplan.profile.ReminderStatus
import io.github.nanunic9379.rideplan.profile.SNOOZE_KM
import io.github.nanunic9379.rideplan.profile.Units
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
import io.github.nanunic9379.rideplan.profile.soonKm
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
        rule.everyKm?.let { "${intervalShown(it, units)} ${units.symbol}" },
        rule.everyMonths?.let { pluralStringResource(Res.plurals.mnt_months, it, it) },
    )
    return stringResource(Res.string.mnt_every, parts.joinToString(" / "))
}

@Composable
private fun levelText(level: ReminderLevel): String = stringResource(
    when (level) {
        ReminderLevel.DUE -> Res.string.mnt_level_due
        ReminderLevel.SOON -> Res.string.mnt_level_soon
        ReminderLevel.OK -> Res.string.mnt_level_ok
    },
)

/** The maintenance list of one bike (#611): each item with how far it is, most urgent first. */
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
    SubPage(stringResource(Res.string.mnt_title), onBack = { rides.back() }) {
        if (bike == null) return@SubPage
        val statuses = bike.reminderStatuses(now)
        SettingGroup {
            SettingRow(
                stringResource(Res.string.mnt_reminders_switch),
                checked = bike.maintenanceReminders,
                onChecked = { on -> store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.copy(maintenanceReminders = on) else it }) } },
                explanation = stringResource(Res.string.mnt_reminders_switch_text),
            )
        }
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
        if (statuses.isEmpty()) {
            EmptyList(
                onSuggested = { store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.withSuggestedValues() else it }) } },
                onChoose = { rides.open(Dest.MaintenanceAdd(bikeId)) },
            )
        }
        statuses.forEach { s ->
            val canDone = bike.maintenanceReminders && s.level != ReminderLevel.OK
            ReminderCard(s, units, dim = !bike.maintenanceReminders, onDone = if (canDone) ({ confirming = s.rule.task }) else null) { picked = s.rule.task }
        }
        Text(stringResource(Res.string.mnt_generic_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { rides.open(Dest.MaintenanceAdd(bikeId)) }, shape = Radius.Control, modifier = Modifier.weight(1f).heightIn(min = Touch.Glove)) {
                Text(stringResource(Res.string.mnt_add))
            }
            OutlinedButton(onClick = { rides.open(Dest.Logbook(bikeId)) }, shape = Radius.Control, modifier = Modifier.weight(1f).heightIn(min = Touch.Glove)) {
                Text(stringResource(Res.string.maintenance_log))
            }
        }
    }
    val doneTask = confirming
    if (bike != null && doneTask != null) {
        val name = maintenanceTaskName(doneTask)
        val recorded = stringResource(Res.string.mnt_done_recorded, name)
        val after = bike.afterDone(doneTask, now)
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(Res.string.mnt_done_confirm_title, name)) },
            text = {
                Text(
                    stringResource(
                        Res.string.mnt_done_confirm_text,
                        dateText(now),
                        kmText(bike.odometerKm, units),
                        after?.let { ruleIntervalText(it, units) } ?: "",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirming = null
                        val before = bike
                        store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.markedDone(doneTask, ProfileData.newId(), store.time()) else it }) }
                        undoSnackbar(recorded) {
                            store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.undoDone(before) else it }) }
                        }
                    },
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
        val name = maintenanceTaskName(task)
        val done = stringResource(Res.string.mnt_done_recorded, name)
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(name) },
            text = {
                Column {
                    DialogAction(stringResource(Res.string.mnt_action_done)) {
                        picked = null
                        val before = bike
                        store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.markedDone(task, ProfileData.newId(), store.time()) else it }) }
                        undoSnackbar(done) {
                            store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.undoDone(before) else it }) }
                        }
                    }
                    DialogAction(stringResource(Res.string.mnt_action_edit)) { picked = null; rides.open(Dest.MaintenanceEdit(bikeId, task)) }
                    DialogAction(stringResource(Res.string.mnt_action_snooze, kmText(SNOOZE_KM, units))) {
                        picked = null
                        store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.snoozed(task) else it }) }
                    }
                    DialogAction(stringResource(Res.string.mnt_action_stop)) {
                        picked = null
                        store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.withoutRule(task) else it }) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picked = null }) { Text(stringResource(Res.string.mnt_close)) } },
        )
    }
    if (bike != null && askKm) OdometerDialog(bike, units, onDismiss = { askKm = false }) { km ->
        askKm = false
        store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.copy(odometerKm = km) else it }) }
    }
}

@Composable
private fun DialogAction(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
        Text(text, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun OdometerDialog(bike: Bike, units: Units, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var text by remember { mutableStateOf(bike.odometerKm.takeIf { it > 0 }?.let { units.of(it.toDouble()).roundToInt().toString() }.orEmpty()) }
    val km = text.toIntOrNull()?.takeIf { it >= 0 }?.let { units.toKm(it.toDouble()).roundToInt() }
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

/** One item: its name and state in words (never colour alone), a bar of how much is used, and how far it is. */
@Composable
private fun ReminderCard(status: ReminderStatus, units: Units, dim: Boolean, onDone: (() -> Unit)? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (container, bar) = when (status.level) {
        ReminderLevel.DUE -> colors.errorContainer to colors.error
        ReminderLevel.SOON -> colors.tertiaryContainer to colors.tertiary
        ReminderLevel.OK -> colors.surfaceContainerLow to colors.primary
    }
    val name = maintenanceTaskName(status.rule.task)
    val state = levelText(status.level)
    Card(
        colors = CardDefaults.cardColors(containerColor = container),
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val stateText = if (dim) stringResource(Res.string.mnt_not_followed) else state
            if (largeText()) {
                // The name and the state would cut each other off at large text: one under the other.
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(stateText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(stateText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceVariant)) {
                Box(Modifier.fillMaxWidth(status.progress.coerceIn(0.02f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (dim) colors.outline else bar))
            }
            Text(reminderLeftText(status, units), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                listOfNotNull(
                    ruleIntervalText(status.rule, units),
                    status.rule.lastKm?.let { stringResource(Res.string.mnt_last_at, kmText(it, units)) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            // One tap for what is due or coming up (#611): the rider confirms, and can undo afterwards.
            if (onDone != null) {
                Button(onClick = onDone, shape = Radius.Control, modifier = Modifier.padding(top = 4.dp).heightIn(min = Touch.Min)) {
                    Text(stringResource(Res.string.mnt_done_today))
                }
            }
        }
    }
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
        val followed = bike.followedRules.map { it.task }.toSet()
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
                    onClick = { rides.open(Dest.MaintenanceEdit(bikeId, task)) },
                )
            }
        }
    }
}

/**
 * One item: "every" in km and months (either or both, the first to arrive counts), the last time,
 * and where the number comes from (#611). The preview says when the next notice comes.
 */
@Composable
fun MaintenanceEditPage(store: ProfileStore, rides: RideScreenState, bikeId: String, task: MaintenanceTask) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    val units = LocalUnits.current
    SubPage(maintenanceTaskName(task), onBack = { rides.back() }) {
        if (bike == null) return@SubPage
        val followed = bike.followedRules.firstOrNull { it.task == task }
        val start = remember(bikeId, task) {
            followed ?: bike.maintenance.firstOrNull { it.task == task }?.takeIf { it.everyKm != null || it.everyMonths != null }
                ?: genericRule(task) ?: MaintenanceRule(task, source = IntervalSource.MANUAL)
        }
        var kmText by remember(bikeId, task) { mutableStateOf(start.everyKm?.let { intervalShown(it, units).toString() }.orEmpty()) }
        var monthsText by remember(bikeId, task) { mutableStateOf(start.everyMonths?.toString().orEmpty()) }
        var lastText by remember(bikeId, task) { mutableStateOf(start.lastKm?.let { units.of(it.toDouble()).roundToInt().toString() }.orEmpty()) }
        var source by remember(bikeId, task) { mutableStateOf(start.source) }
        // Insurance and road tax count months only: no km field.
        val dateOnly = task.dateOnly
        val everyKm = kmText.toIntOrNull()?.takeIf { it > 0 && !dateOnly }?.let { units.toKm(it.toDouble()).roundToInt() }
        val everyMonths = monthsText.toIntOrNull()?.takeIf { it in 1..240 }
        val lastKm = lastText.toIntOrNull()?.takeIf { it >= 0 && !dateOnly }?.let { units.toKm(it.toDouble()).roundToInt() }
        val valid = everyKm != null || everyMonths != null
        // The date of the last time is kept when the km are left as they were; a new starting point is today.
        val keepsBaseline = lastKm == start.lastKm
        val draft = start.copy(
            everyKm = everyKm,
            everyMonths = everyMonths,
            lastKm = lastKm,
            // A date item starts counting today, the day the rider adds it; "Done" moves it forward later.
            lastAt = if (dateOnly) start.lastAt ?: store.time() else if (keepsBaseline) start.lastAt else store.time().takeIf { lastKm != null },
            source = source,
        )
        if (!dateOnly) OutlinedTextField(
            value = kmText,
            onValueChange = { kmText = it.filter(Char::isDigit).take(6) },
            label = { Text(stringResource(Res.string.maintenance_km_interval)) },
            suffix = { Text(units.symbol) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = monthsText,
            onValueChange = { monthsText = it.filter(Char::isDigit).take(3) },
            label = { Text(stringResource(Res.string.maintenance_month_interval)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(if (dateOnly) Res.string.mnt_date_only_note else Res.string.mnt_edit_first), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!dateOnly) OutlinedTextField(
            value = lastText,
            onValueChange = { lastText = it.filter(Char::isDigit).take(7) },
            label = { Text(stringResource(Res.string.mnt_edit_last)) },
            suffix = { Text(units.symbol) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        if (bike.odometerKm > 0 && !dateOnly) {
            TextButton(onClick = { lastText = units.of(bike.odometerKm.toDouble()).roundToInt().toString() }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.mnt_edit_from_today, kmText(bike.odometerKm, units)))
            }
        }
        val sources = listOf(IntervalSource.GENERIC, IntervalSource.MANUAL, IntervalSource.WORKSHOP, IntervalSource.OWN)
        ChoiceSettingRow(
            stringResource(Res.string.mnt_edit_source),
            sources.map { stringResource(when (it) {
                IntervalSource.GENERIC -> Res.string.mnt_source_generic
                IntervalSource.MANUAL -> Res.string.mnt_source_manual
                IntervalSource.WORKSHOP -> Res.string.mnt_source_workshop
                IntervalSource.OWN -> Res.string.mnt_source_own
            }) },
            sources.indexOf(source),
            note = stringResource(Res.string.mnt_edit_source_note),
        ) { source = sources[it] }
        genericRule(task)?.let { suggested ->
            if (suggested.everyKm != everyKm || suggested.everyMonths != everyMonths || source != IntervalSource.GENERIC) {
                TextButton(
                    onClick = {
                        kmText = suggested.everyKm?.let { intervalShown(it, units).toString() }.orEmpty()
                        monthsText = suggested.everyMonths?.toString().orEmpty()
                        source = IntervalSource.GENERIC
                    },
                    modifier = Modifier.heightIn(min = Touch.Min),
                ) { Text(stringResource(Res.string.mnt_reset_suggested)) }
            }
        }
        val preview = draft.previewText()
        Text(
            if (valid) preview else stringResource(Res.string.mnt_edit_needs_interval),
            style = MaterialTheme.typography.bodyMedium,
            color = if (valid) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
        )
        Button(
            onClick = {
                store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.withRule(draft) else it }) }
                rides.back()
            },
            enabled = valid,
            shape = Radius.Control,
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
        ) { Text(stringResource(Res.string.save)) }
        if (followed != null) {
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

/** "Next service at 20,820 km, or 12 months after the last time. You are told 600 km before." */
@Composable
private fun MaintenanceRule.previewText(): String {
    val units = LocalUnits.current
    val parts = mutableListOf<String>()
    everyKm?.let { parts += stringResource(Res.string.mnt_edit_preview_km, kmText((lastKm ?: 0) + it, units)) }
    everyMonths?.let { parts += pluralStringResource(Res.plurals.mnt_edit_preview_months, it, it) }
    val warn = everyKm?.let { stringResource(Res.string.mnt_edit_preview_warn, kmText(soonKm(it), units)) }
    return listOfNotNull(parts.joinToString(" · "), warn).joinToString(" ")
}
