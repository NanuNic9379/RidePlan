package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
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
import io.github.nanunic9379.rideplan.profile.LimitForm
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SERVICE_JOB_EVERY
import io.github.nanunic9379.rideplan.profile.ServiceJob
import io.github.nanunic9379.rideplan.profile.appliesTo
import io.github.nanunic9379.rideplan.profile.followedRules
import io.github.nanunic9379.rideplan.profile.limitStep
import io.github.nanunic9379.rideplan.profile.monthsStep
import io.github.nanunic9379.rideplan.profile.serviceJobChoices
import io.github.nanunic9379.rideplan.profile.serviceRule
import io.github.nanunic9379.rideplan.profile.serviceRuleFor
import io.github.nanunic9379.rideplan.profile.snoozeMaintenance
import io.github.nanunic9379.rideplan.profile.SNOOZE_KM
import io.github.nanunic9379.rideplan.resources.mnt_action_snooze
import io.github.nanunic9379.rideplan.profile.suggestedServiceJobs
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.profile.withService
import io.github.nanunic9379.rideplan.profile.withoutRule
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.ui.largeText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** "every service", "every 2 services". */
@Composable
internal fun everyServiceText(every: Int): String =
    if (every <= 1) stringResource(Res.string.svc_every_service) else pluralStringResource(Res.plurals.svc_every_n, every, every)

/** The service of a bike (#1043): how often it is done and the jobs done at it. */
@Composable
fun ServicePage(store: ProfileStore, rides: RideScreenState, bikeId: String) {
    val bike = store.data.bikes.firstOrNull { it.id == bikeId }
    val units = LocalUnits.current
    SubPage(stringResource(Res.string.svc_title), onBack = { rides.back() }) {
        if (bike == null) return@SubPage
        val now = store.time()
        val firstTime = remember(bikeId) { bike.serviceJobs == null }
        val start = remember(bikeId) { bike.serviceRule }
        // All the jobs of the service: the ones this bike does not have now are kept, not shown.
        var jobs by remember(bikeId) { mutableStateOf(bike.serviceJobs ?: bike.suggestedServiceJobs()) }
        var lastTouched by remember(bikeId) { mutableStateOf(false) }
        var typed by remember(bikeId) { mutableStateOf(LimitForm.of(start, units).copy(kmOn = true, monthsOn = true, monthsFirst = false)) }
        var intervalTouched by remember(bikeId) { mutableStateOf(false) }
        // The first time the interval follows the jobs, until the rider sets one.
        val proposed = firstTime && !intervalTouched
        // Its start too: a job done before the last service is not put off.
        val base = if (firstTime) bike.serviceRuleFor(jobs.filter { it.job.appliesTo(bike.finalDrive, bike.cooling) }) else start
        val of = LimitForm.of(base, units)
        val form = typed.copy(
            km = if (proposed) of.km else typed.km,
            months = if (proposed) of.months else typed.months,
            last = if (firstTime && !lastTouched) of.last else typed.last,
        )
        val change = { new: LimitForm ->
            if (new.km != form.km || new.months != form.months) intervalTouched = true
            typed = new
        }
        val rule = form.rule(base, units, now, bike.odometerKm).let { if (proposed) it.copy(source = start.source) else it }
        val valid = rule.everyKm != null || rule.everyMonths != null

        RowGroup {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(Res.string.svc_every), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val kmLabel = stringResource(Res.string.limit_every_km)
                LimitStepper(
                    form.km,
                    onValueChange = { change(form.copy(km = it)) },
                    onStep = { up -> change(form.copy(km = limitStep(form.km.toIntOrNull() ?: 0, up).toString())) },
                    unit = units.symbol,
                    label = kmLabel,
                )
                val monthsLabel = stringResource(Res.string.limit_every_months)
                LimitStepper(
                    form.months,
                    onValueChange = { change(form.copy(months = it)) },
                    onStep = { up -> change(form.copy(months = monthsStep(form.months.toIntOrNull() ?: 0, up).toString())) },
                    unit = stringResource(Res.string.limit_months_unit),
                    label = monthsLabel,
                )
                Text(stringResource(Res.string.svc_first_wins), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        RowGroup {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LastDistanceField(stringResource(Res.string.svc_last), form.last) { lastTouched = true; typed = form.copy(last = it, fromToday = false) }
                TextButton(onClick = { lastTouched = true; typed = form.startedToday(units, bike.odometerKm) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(
                        if (bike.odometerKm > 0) stringResource(Res.string.mnt_edit_from_today, kmText(bike.odometerKm, units))
                        else stringResource(Res.string.limit_from_today),
                    )
                }
            }
        }
        LimitPreview(rule)

        val shown = jobs.filter { it.job.appliesTo(bike.finalDrive, bike.cooling) }.sortedBy { it.job.ordinal }
        val missing = bike.serviceJobChoices().filter { choice -> jobs.none { it.job == choice } }
        SectionLabel(stringResource(Res.string.svc_jobs), Modifier.padding(start = 4.dp))
        RowGroup {
            shown.forEachIndexed { i, planned ->
                if (i > 0) SettingDivider()
                JobRow(
                    planned,
                    onEvery = { every -> jobs = jobs.map { if (it.job == planned.job) it.copy(every = every) else it } },
                    onRemove = { jobs = jobs.filterNot { it.job == planned.job } },
                )
            }
            if (missing.isNotEmpty()) {
                if (shown.isNotEmpty()) SettingDivider()
                var open by remember { mutableStateOf(false) }
                Box(Modifier.padding(horizontal = 4.dp)) {
                    TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.svc_add)) }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        missing.forEach { job ->
                            DropdownMenuItem(text = { Text(jobName(job)) }, onClick = { open = false; jobs = jobs + ServiceJob(job) })
                        }
                    }
                }
            }
        }
        Button(
            onClick = {
                store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.withService(rule, jobs) else it }) }
                rides.back()
            },
            enabled = valid,
            shape = Radius.Control,
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
        ) { Text(stringResource(Res.string.save)) }
        if (bike.followedRules.any { it.task == MaintenanceTask.GENERAL_SERVICE }) {
            TextButton(
                onClick = {
                    store.update { it.snoozeMaintenance(bikeId, MaintenanceTask.GENERAL_SERVICE) }
                    rides.back()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            ) { Text(stringResource(Res.string.mnt_action_snooze, kmText(SNOOZE_KM, units))) }
            TextButton(
                onClick = {
                    store.update { d -> d.copy(bikes = d.bikes.map { if (it.id == bikeId) it.withoutRule(MaintenanceTask.GENERAL_SERVICE) else it }) }
                    rides.back()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            ) { Text(stringResource(Res.string.mnt_action_stop), color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** A job of the service: how often, and taking it out. At large text the name has its own line. */
@Composable
private fun JobRow(planned: ServiceJob, onEvery: (Int) -> Unit, onRemove: () -> Unit) {
    val name = jobName(planned.job)
    var open by remember { mutableStateOf(false) }
    val chip: @Composable () -> Unit = {
        Box {
            FilledTonalButton(onClick = { open = true }, shape = Radius.Control, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(everyServiceText(planned.every))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                SERVICE_JOB_EVERY.forEach { n ->
                    DropdownMenuItem(text = { Text(everyServiceText(n)) }, onClick = { open = false; onEvery(n) })
                }
            }
        }
    }
    val remove: @Composable () -> Unit = {
        val spoken = stringResource(Res.string.svc_remove, name)
        IconButton(onClick = onRemove, modifier = Modifier.size(Touch.Min)) { Icon(AppIcons.Close, contentDescription = spoken) }
    }
    val padding = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
    if (largeText()) {
        Column(padding) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                remove()
            }
            chip()
        }
    } else {
        Row(padding, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            chip()
            remove()
        }
    }
}
