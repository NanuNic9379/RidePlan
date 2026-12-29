package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.IntervalSource
import io.github.nanunic9379.rideplan.profile.LimitForm
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.SNOOZE_KM
import io.github.nanunic9379.rideplan.profile.dateOnly
import io.github.nanunic9379.rideplan.profile.distancePresets
import io.github.nanunic9379.rideplan.profile.followedRules
import io.github.nanunic9379.rideplan.profile.genericRule
import io.github.nanunic9379.rideplan.profile.intervalShown
import io.github.nanunic9379.rideplan.profile.limitStep
import io.github.nanunic9379.rideplan.profile.monthPresets
import io.github.nanunic9379.rideplan.profile.monthsStep
import io.github.nanunic9379.rideplan.profile.soonKm
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.ui.largeText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The interval the app starts from for [task] on this bike: the rider's, else the suggested one. */
internal fun Bike.limitStart(task: MaintenanceTask): MaintenanceRule =
    followedRules.firstOrNull { it.task == task }
        ?: maintenance.firstOrNull { it.task == task }?.takeIf { it.everyKm != null || it.everyMonths != null }
        ?: genericRule(task) ?: MaintenanceRule(task, source = IntervalSource.MANUAL)

/** A number between minus and plus, that can also be typed (#1043). */
@Composable
internal fun LimitStepper(
    value: String,
    onValueChange: (String) -> Unit,
    onStep: (Boolean) -> Unit,
    unit: String,
    /** What the number is, for screen readers. */
    label: String,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable
        fun StepButton(up: Boolean) {
            val spoken = "${stringResource(if (up) Res.string.limit_more else Res.string.limit_less)}: $label"
            FilledTonalIconButton(onClick = { onStep(up) }, shape = Radius.Control, modifier = Modifier.size(Touch.Glove)) {
                Icon(if (up) AppIcons.Add else AppIcons.Remove, contentDescription = spoken)
            }
        }
        StepButton(false)
        OutlinedTextField(
            value = value,
            onValueChange = { onValueChange(it.filter(Char::isDigit).take(6)) },
            suffix = { Text(unit) },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
        StepButton(true)
    }
}

/** The three quick values under a stepper. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetRow(values: List<Int>, current: String, unit: String, onPick: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { v ->
            val chosen = current == v.toString()
            val spoken = "${groupedText(v.toLong())} $unit"
            OutlinedButton(
                onClick = { onPick(v) },
                shape = Radius.Control,
                border = if (chosen) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).widthIn(min = 88.dp).heightIn(min = Touch.Min).semantics {
                    selected = chosen
                    contentDescription = spoken
                },
            ) { Text(groupedText(v.toLong()), maxLines = 1) }
        }
    }
}

@Composable
private fun EditorCard(content: @Composable ColumnScope.() -> Unit) {
    RowGroup {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

/**
 * The limits of one item (#1043): how often, by distance and by time, and when it was last done. The same editor is in
 * the sheet of an item of the list and on the page of an item being added.
 */
@Composable
internal fun LimitEditor(start: MaintenanceRule, form: LimitForm, onForm: (LimitForm) -> Unit, odometerKm: Int, now: Long) {
    val units = LocalUnits.current
    val dateOnly = start.task.dateOnly
    val suggested = genericRule(start.task)
    val months = stringResource(Res.string.limit_months_unit)

    val distance: @Composable () -> Unit = {
        val label = stringResource(Res.string.limit_every_km)
        LimitStepper(
            form.km,
            onValueChange = { onForm(form.copy(km = it, kmOn = true)) },
            onStep = { up -> onForm(form.copy(km = limitStep(form.km.toIntOrNull() ?: 0, up).toString(), kmOn = true)) },
            unit = units.symbol,
            label = label,
        )
    }
    val time: @Composable () -> Unit = {
        val label = stringResource(Res.string.limit_every_months)
        LimitStepper(
            form.months,
            onValueChange = { onForm(form.copy(months = it, monthsOn = true)) },
            onStep = { up -> onForm(form.copy(months = monthsStep(form.months.toIntOrNull() ?: 0, up).toString(), monthsOn = true)) },
            unit = months,
            label = label,
        )
    }

    EditorCard {
        Text(
            stringResource(if (form.monthsFirst) Res.string.limit_every_months else Res.string.limit_every_km),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (form.monthsFirst) {
            time()
            suggested?.everyMonths?.let { s ->
                PresetRow(monthPresets(s), form.months, months) { onForm(form.copy(months = it.toString(), monthsOn = true)) }
            }
        } else {
            distance()
            suggested?.everyKm?.let { s ->
                PresetRow(distancePresets(intervalShown(s, units)), form.km, units.symbol) { onForm(form.copy(km = it.toString(), kmOn = true)) }
            }
        }
    }
    // The other limit; a date item (insurance, road tax) has no distance.
    if (!dateOnly) RowGroup {
        val extraOn = if (form.monthsFirst) form.kmOn else form.monthsOn
        SettingRow(
            stringResource(if (form.monthsFirst) Res.string.limit_also_km else Res.string.limit_also_time),
            checked = extraOn,
            onChecked = { on ->
                onForm(
                    if (form.monthsFirst) form.copy(kmOn = on, km = form.km.ifEmpty { intervalShown(suggested?.everyKm ?: DEFAULT_EXTRA_KM, units).toString() })
                    else form.copy(monthsOn = on, months = form.months.ifEmpty { (suggested?.everyMonths ?: DEFAULT_EXTRA_MONTHS).toString() }),
                )
            },
        )
        if (extraOn) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            if (form.monthsFirst) distance() else time()
        }
    }
    EditorCard {
        if (dateOnly) {
            Text(stringResource(Res.string.mnt_date_only_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val last = if (form.fromToday) now else start.lastAt
            if (last != null) Text("${stringResource(Res.string.limit_last_date)}: ${dateText(last)}", style = MaterialTheme.typography.bodyLarge)
        } else {
            LastDistanceField(stringResource(Res.string.mnt_edit_last), form.last) { onForm(form.copy(last = it, fromToday = false)) }
        }
        TextButton(onClick = { onForm(form.startedToday(units, odometerKm)) }, modifier = Modifier.heightIn(min = Touch.Min)) {
            Text(
                if (odometerKm > 0 && !dateOnly) stringResource(Res.string.mnt_edit_from_today, kmText(odometerKm, units))
                else stringResource(Res.string.limit_from_today),
            )
        }
    }
}

/** The odometer of the last time. Its name stands above the field, where large text can wrap it. */
@Composable
internal fun LastDistanceField(label: String, value: String, onValueChange: (String) -> Unit) {
    val units = LocalUnits.current
    Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(7)) },
        suffix = { Text(units.symbol) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
    )
}

private const val DEFAULT_EXTRA_KM = 5_000
private const val DEFAULT_EXTRA_MONTHS = 12

/** "Next time at 13,600 km. You are told 100 km before.", or what is missing. */
@Composable
internal fun LimitPreview(rule: MaintenanceRule) {
    val units = LocalUnits.current
    val valid = rule.everyKm != null || rule.everyMonths != null
    val parts = mutableListOf<String>()
    rule.everyKm?.let { parts += stringResource(Res.string.mnt_edit_preview_km, kmText((rule.lastKm ?: 0) + it, units)) }
    rule.everyMonths?.let { parts += pluralStringResource(Res.plurals.mnt_edit_preview_months, it, it) }
    val warn = rule.everyKm?.let { stringResource(Res.string.mnt_edit_preview_warn, kmText(soonKm(it), units)) }
    Text(
        if (valid) listOfNotNull("${parts.joinToString(" · ")}.", warn).joinToString(" ") else stringResource(Res.string.mnt_edit_needs_interval),
        style = MaterialTheme.typography.bodyMedium,
        color = if (valid) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/** What the sheet of an item holds: its limits, Save, and what can be done with it now. */
@Composable
internal fun LimitSheetContent(
    bike: Bike,
    task: MaintenanceTask,
    now: Long,
    onSave: (MaintenanceRule) -> Unit,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onStop: () -> Unit,
) {
    val units = LocalUnits.current
    val start = remember(bike.id, task) { bike.limitStart(task) }
    var form by remember(bike.id, task) { mutableStateOf(LimitForm.of(start, units)) }
    val draft = form.rule(start, units, now, bike.odometerKm)
    Text(maintenanceTaskName(task), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    LimitEditor(start, form, { form = it }, bike.odometerKm, now)
    LimitPreview(draft)
    Button(
        onClick = { onSave(draft) },
        enabled = draft.everyKm != null || draft.everyMonths != null,
        shape = Radius.Control,
        modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
    ) { Text(stringResource(Res.string.save)) }
    OutlinedButton(onClick = onDone, shape = Radius.Control, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) {
        Text(stringResource(Res.string.mnt_done_today))
    }
    if (!task.dateOnly) TextButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
        Text(stringResource(Res.string.mnt_action_snooze, kmText(SNOOZE_KM, units)))
    }
    TextButton(onClick = onStop, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
        Text(stringResource(Res.string.mnt_action_stop), color = MaterialTheme.colorScheme.error)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LimitSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}
