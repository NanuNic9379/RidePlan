package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.update_auto_title
import io.github.nanunic9379.rideplan.resources.update_available_title
import io.github.nanunic9379.rideplan.resources.update_background_beta
import io.github.nanunic9379.rideplan.resources.update_background_text
import io.github.nanunic9379.rideplan.resources.update_background_title
import io.github.nanunic9379.rideplan.resources.update_channel_beta_text
import io.github.nanunic9379.rideplan.resources.update_channel_stable_text
import io.github.nanunic9379.rideplan.resources.update_channel_option_beta
import io.github.nanunic9379.rideplan.resources.update_channel_option_stable
import io.github.nanunic9379.rideplan.resources.update_channel_summary_beta
import io.github.nanunic9379.rideplan.resources.update_channel_summary_stable
import io.github.nanunic9379.rideplan.resources.update_channel_title
import io.github.nanunic9379.rideplan.resources.update_check_failed_text
import io.github.nanunic9379.rideplan.resources.update_check_failed_title
import io.github.nanunic9379.rideplan.resources.update_check_now
import io.github.nanunic9379.rideplan.resources.update_check_text
import io.github.nanunic9379.rideplan.resources.update_checking
import io.github.nanunic9379.rideplan.resources.update_fdroid_open
import io.github.nanunic9379.rideplan.resources.update_fdroid_text
import io.github.nanunic9379.rideplan.resources.update_fdroid_title
import io.github.nanunic9379.rideplan.resources.update_details
import io.github.nanunic9379.rideplan.resources.update_installed_stable
import io.github.nanunic9379.rideplan.resources.update_last_checked_date
import io.github.nanunic9379.rideplan.resources.update_last_checked_today
import io.github.nanunic9379.rideplan.resources.update_last_checked_yesterday
import io.github.nanunic9379.rideplan.resources.update_latest
import io.github.nanunic9379.rideplan.resources.update_no_apk_text
import io.github.nanunic9379.rideplan.resources.update_no_apk_title
import io.github.nanunic9379.rideplan.resources.update_no_stable_text
import io.github.nanunic9379.rideplan.resources.update_no_stable_title
import io.github.nanunic9379.rideplan.resources.update_offline_text
import io.github.nanunic9379.rideplan.resources.update_offline_title
import io.github.nanunic9379.rideplan.resources.update_section_title
import io.github.nanunic9379.rideplan.resources.update_switch_beta_confirm
import io.github.nanunic9379.rideplan.resources.update_switch_beta_stay
import io.github.nanunic9379.rideplan.resources.update_switch_beta_text
import io.github.nanunic9379.rideplan.resources.update_switch_beta_title
import io.github.nanunic9379.rideplan.resources.update_beta_switch_title
import io.github.nanunic9379.rideplan.resources.update_switch_stable_confirm
import io.github.nanunic9379.rideplan.resources.update_switch_stable_stay
import io.github.nanunic9379.rideplan.resources.update_switch_stable_text
import io.github.nanunic9379.rideplan.resources.update_switch_stable_title
import io.github.nanunic9379.rideplan.resources.update_waiting_stable_text
import io.github.nanunic9379.rideplan.resources.update_waiting_stable_title
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.update.UpdateChannel
import io.github.nanunic9379.rideplan.update.UpdateChannels
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/**
 * The Updates group of Info & updates (#183): the choice between Stable and Beta, the result of
 * the last check, the check button and the automatic checks. The stable-to-beta switch asks once;
 * the beta-to-stable switch asks only when the installed build is newer than the latest Stable.
 */
@Composable
fun UpdatesSection(
    channel: UpdateChannel,
    status: UpdateCheck,
    available: String?,
    installedVersionCode: Int,
    latestStableVersionCode: Int?,
    onChannel: (UpdateChannel) -> Unit,
    onCheck: () -> Unit,
    autoCheck: Boolean,
    onAutoCheck: (Boolean) -> Unit,
    backgroundAvailable: Boolean,
    background: Boolean,
    onBackground: (Boolean) -> Unit,
    /** When the last check succeeded (epoch millis), or null. */
    lastCheckedMs: Long? = null,
    /** Error kind or message of the failed check, shown under "Technical details". */
    failureDetail: String? = null,
    /** "1.0.0" when this build is a promoted Stable version. */
    installedStableName: String? = null,
    initialDetailsExpanded: Boolean = false,
    /** Millis "now" for the last-checked line; the clock by default (a fixed value in screenshots). */
    nowMs: Long = Clock.System.now().toEpochMilliseconds(),
) {
    var confirm by remember { mutableStateOf<UpdateChannel?>(null) }
    fun pick(to: UpdateChannel) {
        if (to == channel) return
        if (UpdateChannels.needsConfirmation(channel, to, installedVersionCode, latestStableVersionCode)) confirm = to else onChannel(to)
    }
    confirm?.let { to ->
        val toBeta = to == UpdateChannel.BETA
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(if (toBeta) Res.string.update_switch_beta_title else Res.string.update_switch_stable_title)) },
            text = { Text(stringResource(if (toBeta) Res.string.update_switch_beta_text else Res.string.update_switch_stable_text)) },
            confirmButton = {
                Button(onClick = { confirm = null; onChannel(to) }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(if (toBeta) Res.string.update_switch_beta_confirm else Res.string.update_switch_stable_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(stringResource(if (toBeta) Res.string.update_switch_beta_stay else Res.string.update_switch_stable_stay))
                }
            },
        )
    }
    SettingGroup(stringResource(Res.string.update_section_title)) {
        installedStableName?.let {
            Text(
                stringResource(Res.string.update_installed_stable, it),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        UpdateStatus(status, available, failureDetail, initialDetailsExpanded, onSwitchToBeta = { onChannel(UpdateChannel.BETA) })
        SettingRow(
            stringResource(Res.string.update_check_now),
            icon = AppIcons.Refresh,
            value = if (status == UpdateCheck.CHECKING) stringResource(Res.string.update_checking) else null,
            enabled = status != UpdateCheck.CHECKING,
            onClick = onCheck,
        )
        if (lastCheckedMs != null && status != UpdateCheck.CHECKING) {
            Text(
                lastCheckedText(lastCheckedMs, nowMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
        }
        SettingDivider()
        // One switch for automatic updates (#517): the check when the app opens; the check in the
        // background is its own choice in the sheet, where the phone allows it.
        SettingRow(
            stringResource(Res.string.update_auto_title),
            icon = AppIcons.Download,
            checked = autoCheck,
            onChecked = onAutoCheck,
            explanation = stringResource(Res.string.update_check_text),
            facts = if (backgroundAvailable) {
                listOfNotNull(stringResource(Res.string.update_background_text), stringResource(Res.string.update_background_beta))
            } else emptyList(),
            // Until the channels are on, Beta is one switch in this sheet: off follows the Release
            // marked "latest", on follows every build, pre-releases included, installed like any update.
            // With the channels on, the sheet also holds the choice of Stable or Beta (#929).
            summary = if (UpdateChannels.ENABLED) {
                stringResource(if (channel == UpdateChannel.BETA) Res.string.update_channel_summary_beta else Res.string.update_channel_summary_stable)
            } else null,
            options = {
                if (UpdateChannels.ENABLED) {
                    Text(
                        stringResource(Res.string.update_channel_title),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    )
                    ChannelOption(stringResource(Res.string.update_channel_option_stable), stringResource(Res.string.update_channel_stable_text), channel == UpdateChannel.STABLE) { pick(UpdateChannel.STABLE) }
                    ChannelOption(stringResource(Res.string.update_channel_option_beta), stringResource(Res.string.update_channel_beta_text), channel == UpdateChannel.BETA) { pick(UpdateChannel.BETA) }
                }
                if (backgroundAvailable) SettingOptionSwitch(stringResource(Res.string.update_background_title), background, onChange = onBackground)
                if (!UpdateChannels.ENABLED) {
                    SettingOptionSwitch(
                        stringResource(Res.string.update_beta_switch_title),
                        channel == UpdateChannel.BETA,
                        description = stringResource(Res.string.update_channel_beta_text),
                    ) { on -> pick(if (on) UpdateChannel.BETA else UpdateChannel.STABLE) }
                }
            },
        )
    }
}

/** The F-Droid version: no choice and no check button, only the store app (#183). */
@Composable
fun StoreUpdatesSection(onOpenStore: () -> Unit) {
    SettingGroup(stringResource(Res.string.update_section_title)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.update_fdroid_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(Res.string.update_fdroid_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onOpenStore, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) { Text(stringResource(Res.string.update_fdroid_open)) }
        }
    }
}

@Composable
private fun ChannelOption(title: String, text: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What the last check found, when it is more than "nothing new": one title, a sentence, sometimes a shortcut. */
@Composable
private fun UpdateStatus(
    status: UpdateCheck,
    available: String?,
    failureDetail: String?,
    initialDetailsExpanded: Boolean,
    onSwitchToBeta: () -> Unit,
) {
    val (title, text) = when (status) {
        UpdateCheck.AVAILABLE -> stringResource(Res.string.update_available_title, available.orEmpty()) to null
        UpdateCheck.LATEST -> stringResource(Res.string.update_latest) to null
        UpdateCheck.WAITING_FOR_STABLE -> stringResource(Res.string.update_waiting_stable_title) to stringResource(Res.string.update_waiting_stable_text)
        UpdateCheck.OFFLINE -> stringResource(Res.string.update_offline_title) to stringResource(Res.string.update_offline_text)
        UpdateCheck.FAILED -> stringResource(Res.string.update_check_failed_title) to stringResource(Res.string.update_check_failed_text)
        UpdateCheck.NO_STABLE_YET -> stringResource(Res.string.update_no_stable_title) to stringResource(Res.string.update_no_stable_text)
        UpdateCheck.NO_APK -> stringResource(Res.string.update_no_apk_title) to stringResource(Res.string.update_no_apk_text)
        UpdateCheck.IDLE, UpdateCheck.CHECKING -> return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (text != null) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (status == UpdateCheck.FAILED && !failureDetail.isNullOrBlank()) {
            // Collapsed by default: the rider rarely needs the message, support does.
            var expanded by remember { mutableStateOf(initialDetailsExpanded) }
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.update_details))
            }
            if (expanded) {
                Text(failureDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (status == UpdateCheck.NO_STABLE_YET && UpdateChannels.ENABLED) {
            TextButton(onClick = onSwitchToBeta, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.update_switch_beta_confirm))
            }
        }
    }
}

/** "Last checked today, 09:41", "yesterday, 18:40", or the date, with the phone's 12 or 24 hour clock. */
@Composable
private fun lastCheckedText(thenMs: Long, nowMs: Long): String {
    val thenOffset = localUtcOffsetMinutes(thenMs)
    val minutes = (((thenMs + thenOffset * 60_000L) / 60_000L) % 1440L).toInt().let { (it + 1440) % 1440 }
    val time = StopPlan.timeText(minutes, is24HourClock())
    return when (UpdateChannels.dayRelation(thenMs, nowMs, thenOffset, localUtcOffsetMinutes(nowMs))) {
        UpdateChannels.DayRelation.TODAY -> stringResource(Res.string.update_last_checked_today, time)
        UpdateChannels.DayRelation.YESTERDAY -> stringResource(Res.string.update_last_checked_yesterday, time)
        UpdateChannels.DayRelation.EARLIER -> stringResource(Res.string.update_last_checked_date, dateText(thenMs + thenOffset * 60_000L), time)
    }
}
