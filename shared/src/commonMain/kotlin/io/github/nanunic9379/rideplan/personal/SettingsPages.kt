package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.BackupActions
import io.github.nanunic9379.rideplan.profile.BackupNotice
import io.github.nanunic9379.rideplan.profile.BatterySaverMode
import io.github.nanunic9379.rideplan.profile.HairpinWarningMode
import io.github.nanunic9379.rideplan.profile.MobileDownloads
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.ThemeMode
import io.github.nanunic9379.rideplan.profile.MapColors
import io.github.nanunic9379.rideplan.profile.TonalAction
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.showRidingTrends
import io.github.nanunic9379.rideplan.resources.trends_switch
import io.github.nanunic9379.rideplan.resources.trends_switch_text
import io.github.nanunic9379.rideplan.profile.VoiceButton
import io.github.nanunic9379.rideplan.profile.WipeSummary
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.backup_failed
import io.github.nanunic9379.rideplan.resources.backup_last
import io.github.nanunic9379.rideplan.resources.backup_restore
import io.github.nanunic9379.rideplan.resources.backup_restored
import io.github.nanunic9379.rideplan.resources.backup_save
import io.github.nanunic9379.rideplan.resources.backup_saved
import io.github.nanunic9379.rideplan.resources.backup_text
import io.github.nanunic9379.rideplan.resources.backup_wrong_password
import io.github.nanunic9379.rideplan.resources.backup_title
import io.github.nanunic9379.rideplan.resources.break_reminder_120
import io.github.nanunic9379.rideplan.resources.break_reminder_180
import io.github.nanunic9379.rideplan.resources.break_reminder_90
import io.github.nanunic9379.rideplan.resources.break_reminder_note
import io.github.nanunic9379.rideplan.resources.break_reminder_off
import io.github.nanunic9379.rideplan.resources.break_reminder_title
import io.github.nanunic9379.rideplan.resources.danger_title
import io.github.nanunic9379.rideplan.resources.emergency_row_text
import io.github.nanunic9379.rideplan.resources.emergency_state_off
import io.github.nanunic9379.rideplan.resources.emergency_state_on
import io.github.nanunic9379.rideplan.resources.emergency_title
import io.github.nanunic9379.rideplan.resources.export_all
import io.github.nanunic9379.rideplan.resources.export_done
import io.github.nanunic9379.rideplan.resources.export_failed
import io.github.nanunic9379.rideplan.resources.export_sub
import io.github.nanunic9379.rideplan.resources.export_title
import io.github.nanunic9379.rideplan.resources.fuel_map_help
import io.github.nanunic9379.rideplan.resources.toll_estimate_help
import io.github.nanunic9379.rideplan.resources.toll_estimate_switch
import io.github.nanunic9379.rideplan.resources.sheet_roads_help
import io.github.nanunic9379.rideplan.resources.sheet_roads_switch
import io.github.nanunic9379.rideplan.resources.sunset_help
import io.github.nanunic9379.rideplan.resources.sunset_switch
import io.github.nanunic9379.rideplan.resources.weather_help
import io.github.nanunic9379.rideplan.resources.weather_switch
import io.github.nanunic9379.rideplan.resources.loop_switch
import io.github.nanunic9379.rideplan.resources.loop_switch_help
import io.github.nanunic9379.rideplan.resources.place_search_online_help
import io.github.nanunic9379.rideplan.resources.place_search_online_switch
import io.github.nanunic9379.rideplan.resources.fuel_map_toggle
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_note
import io.github.nanunic9379.rideplan.resources.battery_saver_auto
import io.github.nanunic9379.rideplan.resources.battery_saver_note
import io.github.nanunic9379.rideplan.resources.battery_saver_off
import io.github.nanunic9379.rideplan.resources.battery_saver_on
import io.github.nanunic9379.rideplan.resources.auto_recenter_text
import io.github.nanunic9379.rideplan.resources.auto_recenter_title
import io.github.nanunic9379.rideplan.resources.pip_text
import io.github.nanunic9379.rideplan.resources.pip_title
import io.github.nanunic9379.rideplan.resources.battery_saver_title
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_off
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_sound
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_title
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_voice
import io.github.nanunic9379.rideplan.resources.ztl_warning_note
import io.github.nanunic9379.rideplan.resources.ztl_warning_off
import io.github.nanunic9379.rideplan.resources.ztl_warning_title
import io.github.nanunic9379.rideplan.resources.info_coffee
import io.github.nanunic9379.rideplan.resources.info_coffee_text
import io.github.nanunic9379.rideplan.resources.info_facebook
import io.github.nanunic9379.rideplan.resources.info_instagram
import io.github.nanunic9379.rideplan.resources.info_social_text
import io.github.nanunic9379.rideplan.resources.info_licences
import io.github.nanunic9379.rideplan.resources.info_report
import io.github.nanunic9379.rideplan.resources.crash_report_switch
import io.github.nanunic9379.rideplan.resources.crash_report_switch_text
import io.github.nanunic9379.rideplan.resources.crash_report_share_row
import io.github.nanunic9379.rideplan.resources.crash_report_share_row_text
import io.github.nanunic9379.rideplan.resources.info_report_text
import io.github.nanunic9379.rideplan.resources.info_licences_text
import io.github.nanunic9379.rideplan.resources.info_privacy
import io.github.nanunic9379.rideplan.resources.info_source
import io.github.nanunic9379.rideplan.resources.info_source_text
import io.github.nanunic9379.rideplan.resources.info_title
import io.github.nanunic9379.rideplan.resources.info_version
import io.github.nanunic9379.rideplan.resources.language_help
import io.github.nanunic9379.rideplan.resources.language_phone
import io.github.nanunic9379.rideplan.resources.language_title
import io.github.nanunic9379.rideplan.resources.lean_settings_note
import io.github.nanunic9379.rideplan.resources.raw_ride_delete
import io.github.nanunic9379.rideplan.resources.raw_ride_share
import io.github.nanunic9379.rideplan.resources.raw_ride_text
import io.github.nanunic9379.rideplan.resources.raw_ride_toggle
import io.github.nanunic9379.rideplan.resources.reduce_motion_text
import io.github.nanunic9379.rideplan.resources.reduce_motion_title
import io.github.nanunic9379.rideplan.resources.lean_settings_text
import io.github.nanunic9379.rideplan.resources.lean_settings_title
import io.github.nanunic9379.rideplan.resources.lean_settings_toggle
import io.github.nanunic9379.rideplan.resources.mapdata_cells
import io.github.nanunic9379.rideplan.resources.auto_data_text
import io.github.nanunic9379.rideplan.resources.auto_data_title
import io.github.nanunic9379.rideplan.resources.auto_mobile_always
import io.github.nanunic9379.rideplan.resources.auto_mobile_never
import io.github.nanunic9379.rideplan.resources.auto_mobile_note
import io.github.nanunic9379.rideplan.resources.auto_mobile_small
import io.github.nanunic9379.rideplan.resources.auto_mobile_title
import io.github.nanunic9379.rideplan.resources.mapdata_cleanup_days
import io.github.nanunic9379.rideplan.resources.mapdata_cleanup_due
import io.github.nanunic9379.rideplan.resources.mapdata_cleanup_in_use
import io.github.nanunic9379.rideplan.resources.mapdata_cleanup_never
import io.github.nanunic9379.rideplan.resources.mapdata_cleanup_note
import io.github.nanunic9379.rideplan.resources.mapdata_cleanup_nothing
import io.github.nanunic9379.rideplan.resources.mapdata_cleanup_off_note
import io.github.nanunic9379.rideplan.resources.mapdata_cleanup_reclaim
import io.github.nanunic9379.rideplan.resources.mapdata_cleanup_title
import io.github.nanunic9379.rideplan.resources.mapdata_unused_days
import io.github.nanunic9379.rideplan.route.MapRetention
import io.github.nanunic9379.rideplan.route.RouteError
import io.github.nanunic9379.rideplan.resources.mapdata_date
import io.github.nanunic9379.rideplan.resources.mapdata_delete_title
import io.github.nanunic9379.rideplan.resources.mapdata_free
import io.github.nanunic9379.rideplan.resources.mapdata_list
import io.github.nanunic9379.rideplan.resources.mapdata_none
import io.github.nanunic9379.rideplan.resources.mapdata_none_text
import io.github.nanunic9379.rideplan.resources.mapdata_note
import io.github.nanunic9379.rideplan.resources.mapdata_ride_map
import io.github.nanunic9379.rideplan.resources.mapdata_stale
import io.github.nanunic9379.rideplan.resources.mapdata_sub
import io.github.nanunic9379.rideplan.resources.mapdata_title
import io.github.nanunic9379.rideplan.resources.mapdata_update
import io.github.nanunic9379.rideplan.resources.mapdata_update_failed
import io.github.nanunic9379.rideplan.resources.mapdata_update_no_space
import io.github.nanunic9379.rideplan.resources.mapdata_used
import io.github.nanunic9379.rideplan.resources.mapdata_auto
import io.github.nanunic9379.rideplan.resources.mapdata_auto_note
import io.github.nanunic9379.rideplan.resources.now_playing_access_hint
import io.github.nanunic9379.rideplan.resources.now_playing_privacy_continue
import io.github.nanunic9379.rideplan.resources.now_playing_privacy_text
import io.github.nanunic9379.rideplan.resources.now_playing_privacy_title
import io.github.nanunic9379.rideplan.resources.now_playing_text
import io.github.nanunic9379.rideplan.resources.voice_button_double
import io.github.nanunic9379.rideplan.resources.voice_button_note
import io.github.nanunic9379.rideplan.resources.voice_button_off
import io.github.nanunic9379.rideplan.resources.voice_button_single
import io.github.nanunic9379.rideplan.resources.voice_button_title
import io.github.nanunic9379.rideplan.resources.voice_commands_text
import io.github.nanunic9379.rideplan.resources.voice_commands_title
import io.github.nanunic9379.rideplan.resources.voice_commands_unavailable
import io.github.nanunic9379.rideplan.resources.now_playing_title
import io.github.nanunic9379.rideplan.resources.photo_spots_count
import io.github.nanunic9379.rideplan.resources.photo_spots_manage
import io.github.nanunic9379.rideplan.resources.photo_spots_map_help
import io.github.nanunic9379.rideplan.resources.photo_spots_map_toggle
import io.github.nanunic9379.rideplan.resources.photo_spots_title
import io.github.nanunic9379.rideplan.resources.privacy_asked
import io.github.nanunic9379.rideplan.resources.privacy_asked_text
import io.github.nanunic9379.rideplan.resources.privacy_leaves
import io.github.nanunic9379.rideplan.resources.privacy_needed
import io.github.nanunic9379.rideplan.resources.privacy_needed_text
import io.github.nanunic9379.rideplan.resources.privacy_never
import io.github.nanunic9379.rideplan.resources.privacy_never_text
import io.github.nanunic9379.rideplan.resources.privacy_promise
import io.github.nanunic9379.rideplan.resources.privacy_title
import io.github.nanunic9379.rideplan.resources.ride_default_name
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.route_diff_help
import io.github.nanunic9379.rideplan.resources.route_diff_switch
import io.github.nanunic9379.rideplan.resources.route_mobile_ask
import io.github.nanunic9379.rideplan.resources.route_mobile_confirm
import io.github.nanunic9379.rideplan.resources.settings_group_look
import io.github.nanunic9379.rideplan.resources.settings_group_maps
import io.github.nanunic9379.rideplan.resources.settings_group_people
import io.github.nanunic9379.rideplan.resources.settings_group_planning
import io.github.nanunic9379.rideplan.resources.settings_group_riding
import io.github.nanunic9379.rideplan.resources.settings_group_stats
import io.github.nanunic9379.rideplan.resources.settings_maps
import io.github.nanunic9379.rideplan.resources.settings_title
import io.github.nanunic9379.rideplan.resources.speed_cameras
import io.github.nanunic9379.rideplan.resources.speed_cameras_text
import io.github.nanunic9379.rideplan.resources.theme_dark
import io.github.nanunic9379.rideplan.resources.theme_light
import io.github.nanunic9379.rideplan.resources.theme_note
import io.github.nanunic9379.rideplan.resources.map_colors_note
import io.github.nanunic9379.rideplan.resources.map_colors_dark
import io.github.nanunic9379.rideplan.resources.map_colors_light
import io.github.nanunic9379.rideplan.resources.map_colors_daylight
import io.github.nanunic9379.rideplan.resources.map_colors_title
import io.github.nanunic9379.rideplan.resources.theme_system
import io.github.nanunic9379.rideplan.resources.theme_title
import io.github.nanunic9379.rideplan.resources.units_auto
import io.github.nanunic9379.rideplan.resources.units_note
import io.github.nanunic9379.rideplan.resources.units_title
import io.github.nanunic9379.rideplan.resources.update_available_text
import io.github.nanunic9379.rideplan.resources.update_available_title
import io.github.nanunic9379.rideplan.resources.update_background_text
import io.github.nanunic9379.rideplan.resources.update_background_title
import io.github.nanunic9379.rideplan.resources.update_check_now
import io.github.nanunic9379.rideplan.resources.update_check_start
import io.github.nanunic9379.rideplan.resources.update_check_text
import io.github.nanunic9379.rideplan.resources.update_checking
import io.github.nanunic9379.rideplan.resources.update_err_network
import io.github.nanunic9379.rideplan.resources.update_latest
import io.github.nanunic9379.rideplan.resources.update_retry
import io.github.nanunic9379.rideplan.resources.tour_open
import io.github.nanunic9379.rideplan.resources.tour_open_sub
import io.github.nanunic9379.rideplan.resources.whats_new_open
import io.github.nanunic9379.rideplan.resources.whats_new_open_sub
import io.github.nanunic9379.rideplan.resources.prices_auto_help
import io.github.nanunic9379.rideplan.resources.prices_auto_switch
import io.github.nanunic9379.rideplan.resources.wifi_only
import io.github.nanunic9379.rideplan.resources.wifi_only_text
import io.github.nanunic9379.rideplan.resources.wipe_backup_first
import io.github.nanunic9379.rideplan.resources.wipe_bikes
import io.github.nanunic9379.rideplan.resources.wipe_confirm
import io.github.nanunic9379.rideplan.resources.wipe_no_undo
import io.github.nanunic9379.rideplan.resources.wipe_open
import io.github.nanunic9379.rideplan.resources.wipe_outings
import io.github.nanunic9379.rideplan.resources.wipe_rides
import io.github.nanunic9379.rideplan.resources.wipe_title
import io.github.nanunic9379.rideplan.resources.wipe_understood
import io.github.nanunic9379.rideplan.resources.wipe_zones
import io.github.nanunic9379.rideplan.resources.zones_delete
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Reveal
import io.github.nanunic9379.rideplan.ui.StateSwap
import io.github.nanunic9379.rideplan.ui.motionSize
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Data & privacy (#21): what leaves the phone, the backup, export, and deleting everything. */
@Composable
fun PrivacyPage(store: ProfileStore, rides: RideScreenState, backup: BackupActions?, platform: PlatformActions?) {
    val data = store.data
    SubPage(stringResource(Res.string.privacy_title), onBack = { rides.back() }) {
        SectionLabel(stringResource(Res.string.privacy_leaves))
        RowGroup {
            NavRow(AppIcons.Lock, stringResource(Res.string.privacy_never), stringResource(Res.string.privacy_never_text), onClick = null)
            GroupDivider()
            NavRow(AppIcons.Share, stringResource(Res.string.privacy_asked), stringResource(Res.string.privacy_asked_text), onClick = null)
            GroupDivider()
            NavRow(AppIcons.Map, stringResource(Res.string.privacy_needed), stringResource(Res.string.privacy_needed_text), onClick = null)
        }
        Text(stringResource(Res.string.privacy_promise), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (backup != null) {
            var savingBackup by remember { mutableStateOf(false) }
            if (savingBackup) BackupSaveDialog(onDismiss = { savingBackup = false }, onSave = { savingBackup = false; backup.save(it) })
            BackupPasswordDialog(store)
            SectionLabel(stringResource(Res.string.backup_title))
            Text(stringResource(Res.string.backup_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TonalAction(AppIcons.Upload, stringResource(Res.string.backup_save), { savingBackup = true }, Modifier.weight(1f))
                TonalAction(AppIcons.Download, stringResource(Res.string.backup_restore), backup.restore, Modifier.weight(1f))
            }
            when (val n = store.backupNotice) {
                null -> data.settings.lastBackupAt?.let {
                    Text(stringResource(Res.string.backup_last, dateText(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BackupNotice.Saved -> Text(stringResource(Res.string.backup_saved), style = MaterialTheme.typography.bodyMedium)
                is BackupNotice.Restored -> Text(stringResource(Res.string.backup_restored, n.added), style = MaterialTheme.typography.bodyMedium)
                BackupNotice.Failed -> Text(stringResource(Res.string.backup_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                BackupNotice.WrongPassword -> Text(stringResource(Res.string.backup_wrong_password), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }

        val export = platform?.exportAll
        if (export != null) {
            SectionLabel(stringResource(Res.string.export_title))
            RowGroup {
                NavRow(
                    AppIcons.Document,
                    stringResource(Res.string.export_all),
                    pluralStringResource(Res.plurals.export_sub, data.rides.size, data.rides.size),
                    enabled = data.rides.isNotEmpty(),
                    onClick = export,
                )
            }
            when (platform.exportNotice) {
                true -> Text(stringResource(Res.string.export_done), style = MaterialTheme.typography.bodyMedium)
                false -> Text(stringResource(Res.string.export_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                null -> {}
            }
        }

        SectionLabel(stringResource(Res.string.danger_title))
        OutlinedButton(
            onClick = { rides.open(Dest.DeleteAll) },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) {
            Icon(AppIcons.Delete, contentDescription = null)
            Text(stringResource(Res.string.wipe_open), Modifier.padding(start = 8.dp))
        }
    }
}

/** Deleting everything (#21): what goes, with numbers; a backup first; two gestures. */
@Composable
fun DeleteAllPage(store: ProfileStore, rides: RideScreenState, backup: BackupActions?, platform: PlatformActions?) {
    val w = WipeSummary.of(store.data)
    var understood by remember { mutableStateOf(false) }
    SubPage(stringResource(Res.string.wipe_open), onBack = { rides.back() }) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
        }
        Text(
            stringResource(Res.string.wipe_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(Res.string.wipe_no_undo),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        RowGroup {
            NavRow(AppIcons.Route, pluralStringResource(Res.plurals.wipe_rides, w.rides, w.rides, w.notes), onClick = null)
            GroupDivider()
            NavRow(AppIcons.History, pluralStringResource(Res.plurals.wipe_outings, w.outings, w.outings), onClick = null)
            GroupDivider()
            NavRow(AppIcons.Moto, pluralStringResource(Res.plurals.wipe_bikes, w.bikes, w.bikes), onClick = null)
            GroupDivider()
            NavRow(AppIcons.Lock, pluralStringResource(Res.plurals.wipe_zones, w.zones, w.zones), onClick = null)
        }
        if (backup != null) {
            var savingBackup by remember { mutableStateOf(false) }
            if (savingBackup) BackupSaveDialog(onDismiss = { savingBackup = false }, onSave = { savingBackup = false; backup.save(it) })
            OutlinedButton(onClick = { savingBackup = true }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                Icon(AppIcons.Upload, contentDescription = null)
                Text(stringResource(Res.string.wipe_backup_first), Modifier.padding(start = 8.dp))
            }
            if (store.backupNotice == BackupNotice.Saved) Text(stringResource(Res.string.backup_saved), style = MaterialTheme.typography.bodyMedium)
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Min)
                .toggleable(value = understood, role = Role.Checkbox, onValueChange = { understood = it }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = understood, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
            Text(stringResource(Res.string.wipe_understood), style = MaterialTheme.typography.bodyLarge)
        }
        Button(
            onClick = {
                platform?.wipeDevice?.invoke()
                store.wipe()
                rides.tab(io.github.nanunic9379.rideplan.ride.Page.HOME)
            },
            enabled = understood,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) { Text(stringResource(Res.string.wipe_confirm)) }
        TextButton(onClick = { rides.back() }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.route_cancel))
        }
    }
}

/** The languages the app has, each written in its own language. */
private val Languages = listOf("it" to "Italiano", "en" to "English", "de" to "Deutsch", "es" to "Español", "fr" to "Français")

internal fun languageName(tag: String?): String? = Languages.firstOrNull { tag != null && tag.startsWith(it.first) }?.second

/**
 * Settings (#21, #499): a few cards of one-line rows. Each row is the name of the setting and its
 * switch or current value; what it does, its facts and its options are in the sheet it opens.
 */
@Composable
fun SettingsPage(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val s = store.data.settings
    var showMediaDisclosure by remember { mutableStateOf(false) }
    fun edit(change: AppSettings.() -> AppSettings) = store.update { it.copy(settings = it.settings.change()) }
    SubPage(stringResource(Res.string.settings_title), onBack = { rides.back() }) {
        // Riding: what the app does while you ride and warns you about.
        SettingGroup(stringResource(Res.string.settings_group_riding)) {
            platform?.rideDetection?.let { detection ->
                RideDetectionSetting(detection)
                SettingDivider()
            }
            SettingRow(
                stringResource(Res.string.emergency_title),
                value = stringResource(if (s.emergency.active) Res.string.emergency_state_on else Res.string.emergency_state_off),
                onClick = { rides.open(Dest.Emergency) },
            )
            SettingDivider()
            val breakChoices = listOf(0, 90, 120, 180)
            ChoiceSettingRow(
                stringResource(Res.string.break_reminder_title),
                listOf(
                    stringResource(Res.string.break_reminder_off),
                    stringResource(Res.string.break_reminder_90),
                    stringResource(Res.string.break_reminder_120),
                    stringResource(Res.string.break_reminder_180),
                ),
                breakChoices.indexOf(s.breakReminderMinutes).takeIf { it >= 0 } ?: 2,
                note = stringResource(Res.string.break_reminder_note),
            ) { i -> edit { copy(breakReminderMinutes = breakChoices[i]) } }
            SettingDivider()
            val hairpinChoices = HairpinWarningMode.entries
            ChoiceSettingRow(
                stringResource(Res.string.hairpin_warnings_title),
                listOf(
                    stringResource(Res.string.hairpin_warnings_off),
                    stringResource(Res.string.hairpin_warnings_sound),
                    stringResource(Res.string.hairpin_warnings_voice),
                ),
                hairpinChoices.indexOf(s.hairpinWarnings).coerceAtLeast(0),
                note = stringResource(Res.string.hairpin_warnings_note),
            ) { i -> edit { copy(hairpinWarnings = hairpinChoices[i]) } }
            SettingDivider()
            val ztlChoices = listOf(0, 300, 500, 1000)
            ChoiceSettingRow(
                stringResource(Res.string.ztl_warning_title),
                listOf(stringResource(Res.string.ztl_warning_off)) + ztlChoices.drop(1).map { distanceText(it / 1000.0) },
                ztlChoices.indexOf(s.ztlWarningM).takeIf { it >= 0 } ?: 2,
                note = stringResource(Res.string.ztl_warning_note),
            ) { i -> edit { copy(ztlWarningM = ztlChoices[i]) } }
            SettingDivider()
            SettingRow(
                stringResource(Res.string.speed_cameras),
                checked = s.speedCameras,
                onChecked = { v -> edit { copy(speedCameras = v) } },
                explanation = stringResource(Res.string.speed_cameras_text),
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.auto_recenter_title),
                checked = s.autoRecenter,
                onChecked = { v -> edit { copy(autoRecenter = v) } },
                explanation = stringResource(Res.string.auto_recenter_text),
            )
            SettingDivider()
            val saverChoices = BatterySaverMode.entries
            ChoiceSettingRow(
                stringResource(Res.string.battery_saver_title),
                listOf(
                    stringResource(Res.string.battery_saver_off),
                    stringResource(Res.string.battery_saver_auto),
                    stringResource(Res.string.battery_saver_on),
                ),
                saverChoices.indexOf(s.batterySaver).coerceAtLeast(0),
                note = stringResource(Res.string.battery_saver_note),
            ) { i -> edit { copy(batterySaver = saverChoices[i]) } }
            if (platform?.pictureInPictureAvailable == true) {
                SettingDivider()
                SettingRow(
                    stringResource(Res.string.pip_title),
                    checked = s.pictureInPicture,
                    onChecked = { v -> edit { copy(pictureInPicture = v) } },
                    explanation = stringResource(Res.string.pip_text),
                )
            }
            if (platform != null) {
                SettingDivider()
                // Without the phone's own recognizer the offline model can still be downloaded (#227).
                val voiceOk = platform.voiceCommandsAvailable || platform.offlineVoice != null
                val voiceOn = s.voiceCommands && voiceOk
                SettingRow(
                    stringResource(Res.string.voice_commands_title),
                    checked = voiceOn,
                    onChecked = { v -> edit { copy(voiceCommands = v) } },
                    enabled = voiceOk,
                    explanation = stringResource(if (voiceOk) Res.string.voice_commands_text else Res.string.voice_commands_unavailable),
                    facts = if (voiceOn) listOf(stringResource(Res.string.voice_button_note)) else emptyList(),
                    options = if (voiceOn) {
                        {
                            // Which press of the headset media button opens the microphone (#227).
                            val buttonChoices = VoiceButton.entries
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(Res.string.voice_button_title), style = MaterialTheme.typography.titleSmall)
                                ChoiceGrid(
                                    listOf(
                                        stringResource(Res.string.voice_button_off),
                                        stringResource(Res.string.voice_button_double),
                                        stringResource(Res.string.voice_button_single),
                                    ),
                                    buttonChoices.indexOf(s.voiceButton).coerceAtLeast(0),
                                ) { i: Int -> edit { copy(voiceButton = buttonChoices[i]) } }
                            }
                            platform.offlineVoice?.let { offline ->
                                VoiceModelSection(offline, androidx.compose.ui.text.intl.Locale.current.language, s.voiceOfflineModel) { v ->
                                    edit { copy(voiceOfflineModel = v) }
                                }
                            }
                        }
                    } else null,
                )
            }
            platform?.mediaAccess?.let { media ->
                SettingDivider()
                SettingRow(
                    stringResource(Res.string.now_playing_title),
                    checked = s.nowPlayingBubble,
                    onChecked = { enabled ->
                        if (enabled) showMediaDisclosure = true
                        else edit { copy(nowPlayingBubble = false) }
                    },
                    explanation = stringResource(Res.string.now_playing_text),
                    facts = if (s.nowPlayingBubble && !media.granted.value) listOf(stringResource(Res.string.now_playing_access_hint)) else emptyList(),
                )
            }
        }

        // Planning: what the ride sheet and the plan sheet add up for you.
        SettingGroup(stringResource(Res.string.settings_group_planning)) {
            // The loop generator (#168) on the plan sheet: off hides "Loop from here".
            SettingRow(
                stringResource(Res.string.loop_switch),
                checked = s.loopRides,
                onChecked = { v -> edit { copy(loopRides = v) } },
                explanation = stringResource(Res.string.loop_switch_help),
            )
            SettingDivider()
            // The online fallback of the place search while planning (#90); also turned off from its panel.
            SettingRow(
                stringResource(Res.string.place_search_online_switch),
                checked = s.onlinePlaceSearch,
                onChecked = { v -> edit { copy(onlinePlaceSearch = v) } },
                explanation = stringResource(Res.string.place_search_online_help),
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.toll_estimate_switch),
                checked = s.tollEstimate,
                onChecked = { v -> edit { copy(tollEstimate = v) } },
                explanation = stringResource(Res.string.toll_estimate_help),
            )
            SettingDivider()
            // Fuel prices and toll rates updated once a day (#436): next to the estimates that use them.
            SettingRow(
                stringResource(Res.string.prices_auto_switch),
                checked = s.autoPrices,
                onChecked = { v -> edit { copy(autoPrices = v) } },
                explanation = stringResource(Res.string.prices_auto_help),
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.route_diff_switch),
                checked = s.routeDiffWarning,
                onChecked = { v -> edit { copy(routeDiffWarning = v) } },
                explanation = stringResource(Res.string.route_diff_help),
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.sheet_roads_switch),
                checked = s.roadMixOnSheet,
                onChecked = { v -> edit { copy(roadMixOnSheet = v) } },
                explanation = stringResource(Res.string.sheet_roads_help),
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.sunset_switch),
                checked = s.sunsetWarnings,
                onChecked = { v -> edit { copy(sunsetWarnings = v) } },
                explanation = stringResource(Res.string.sunset_help),
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.weather_switch),
                checked = s.weatherForecast,
                onChecked = { v -> edit { copy(weatherForecast = v) } },
                explanation = stringResource(Res.string.weather_help),
            )
        }

        // Map and data: road data on the phone, what is downloaded and what shows on the map.
        SettingGroup(stringResource(Res.string.settings_group_maps)) {
            if (platform?.mapData != null) {
                SettingRow(stringResource(Res.string.mapdata_title), onClick = { rides.open(Dest.MapData) })
                SettingDivider()
            }
            SettingRow(
                stringResource(Res.string.wifi_only),
                checked = s.wifiOnly,
                onChecked = { v -> edit { copy(wifiOnly = v) } },
                explanation = stringResource(Res.string.wifi_only_text),
            )
            SettingDivider()
            // Road data fetched by itself (#418): switchable, and limited on mobile data.
            SettingRow(
                stringResource(Res.string.auto_data_title),
                checked = s.autoRoadData,
                onChecked = { v -> edit { copy(autoRoadData = v) } },
                explanation = stringResource(Res.string.auto_data_text),
                facts = if (s.autoRoadData) listOf(stringResource(Res.string.auto_mobile_note)) else emptyList(),
                options = if (s.autoRoadData) {
                    {
                        val mobileChoices = MobileDownloads.entries
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(Res.string.auto_mobile_title), style = MaterialTheme.typography.titleSmall)
                            ChoiceGrid(
                                listOf(
                                    stringResource(Res.string.auto_mobile_never),
                                    stringResource(Res.string.auto_mobile_small),
                                    stringResource(Res.string.auto_mobile_always),
                                ),
                                mobileChoices.indexOf(s.autoOnMobile).coerceAtLeast(0),
                            ) { i: Int -> edit { copy(autoOnMobile = mobileChoices[i]) } }
                        }
                    }
                } else null,
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.fuel_map_toggle),
                checked = s.fuelStationsOnMap,
                onChecked = { v -> edit { copy(fuelStationsOnMap = v) } },
                explanation = stringResource(Res.string.fuel_map_help),
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.photo_spots_map_toggle),
                checked = s.photoSpots,
                onChecked = { v -> edit { copy(photoSpots = v) } },
                explanation = stringResource(Res.string.photo_spots_map_help),
                options = {
                    SettingRow(
                        stringResource(Res.string.photo_spots_manage),
                        value = stringResource(Res.string.photo_spots_count, store.data.photoSpots.size),
                        onClick = { rides.open(Dest.PhotoSpots) },
                    )
                },
            )
        }

        // Ride statistics: opt-in recordings of curves and lean, and what is made of them.
        SettingGroup(stringResource(Res.string.settings_group_stats)) {
            SettingRow(
                stringResource(Res.string.lean_settings_toggle),
                checked = s.leanStats,
                onChecked = { v -> edit { copy(leanStats = v) } },
                explanation = stringResource(Res.string.lean_settings_text),
                facts = listOf(stringResource(Res.string.lean_settings_note)),
            )
            platform?.rawRide?.let { raw ->
                SettingDivider()
                RawRideSetting(raw, s.leanStats, s.keepRawRide) { v -> edit { copy(keepRawRide = v) } }
            }
            // Riding trends over many outings (#296): by default as curves and lean; also on the trends page.
            SettingDivider()
            SettingRow(
                stringResource(Res.string.trends_switch),
                checked = s.showRidingTrends,
                onChecked = { v -> edit { copy(ridingTrends = v) } },
                explanation = stringResource(Res.string.trends_switch_text),
            )
            platform?.rideReport?.let { report ->
                SettingDivider()
                RideReportSettingRow(store, report, s.leanStats)
            }
        }

        // Look and language.
        SettingGroup(stringResource(Res.string.settings_group_look)) {
            platform?.language?.let { lang ->
                SettingRow(
                    stringResource(Res.string.language_title),
                    value = languageName(lang.current()) ?: stringResource(Res.string.language_phone),
                    onClick = { rides.open(Dest.Language) },
                )
                SettingDivider()
            }
            // "Automatic" (null) follows the country of the phone (#15).
            val unitChoices = listOf(null) + Units.entries
            ChoiceSettingRow(
                stringResource(Res.string.units_title),
                listOf(stringResource(Res.string.units_auto), Units.KM.symbol, Units.MILES.symbol),
                unitChoices.indexOf(s.units),
                note = stringResource(Res.string.units_note),
            ) { i -> edit { copy(units = unitChoices[i]) } }
            SettingDivider()
            ChoiceSettingRow(
                stringResource(Res.string.theme_title),
                listOf(stringResource(Res.string.theme_system), stringResource(Res.string.theme_light), stringResource(Res.string.theme_dark)),
                ThemeMode.entries.indexOf(s.theme),
                note = stringResource(Res.string.theme_note),
            ) { i -> edit { copy(theme = ThemeMode.entries[i]) } }
            SettingDivider()
            val mapColorChoices = MapColors.entries
            ChoiceSettingRow(
                stringResource(Res.string.map_colors_title),
                listOf(
                    stringResource(Res.string.map_colors_daylight),
                    stringResource(Res.string.map_colors_light),
                    stringResource(Res.string.map_colors_dark),
                ),
                mapColorChoices.indexOf(s.mapColors).coerceAtLeast(0),
                note = stringResource(Res.string.map_colors_note),
                // One per row: "Follow daylight" is too long for a third of the width in every language.
                columns = 1,
            ) { i -> edit { copy(mapColors = mapColorChoices[i]) } }
            SettingDivider()
            // Transitions (#463): off here, or with animations removed on the phone.
            SettingRow(
                stringResource(Res.string.reduce_motion_title),
                checked = s.reduceMotion,
                onChecked = { v -> edit { copy(reduceMotion = v) } },
                explanation = stringResource(Res.string.reduce_motion_text),
            )
        }

        // People and privacy.
        SettingGroup(stringResource(Res.string.settings_group_people)) {
            SettingRow(stringResource(Res.string.privacy_title), onClick = { rides.open(Dest.Privacy) })
            platform?.nostr?.let {
                SettingDivider()
                io.github.nanunic9379.rideplan.social.NostrSettingsRow(it, rides)
            }
        }

        // The app itself: updates, the tour and Info.
        SettingGroup {
            if (platform?.backgroundUpdateChecksAvailable == true) {
                SettingRow(
                    stringResource(Res.string.update_background_title),
                    checked = s.backgroundUpdateChecks,
                    onChecked = { v -> edit { copy(backgroundUpdateChecks = v) } },
                    explanation = stringResource(Res.string.update_background_text),
                )
                SettingDivider()
            }
            SettingRow(stringResource(Res.string.tour_open), onClick = { rides.tourOpen = true })
            SettingDivider()
            SettingRow(
                stringResource(Res.string.info_title),
                value = platform?.let { stringResource(Res.string.info_version, it.versionName) },
                onClick = { rides.open(Dest.Info) },
            )
        }
        platform?.rideDetection?.takeIf { it.active }?.let { DetectionNoticeCard(it) }
    }
    if (showMediaDisclosure) {
        val media = platform?.mediaAccess
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showMediaDisclosure = false },
            title = { Text(stringResource(Res.string.now_playing_privacy_title)) },
            text = { Text(stringResource(Res.string.now_playing_privacy_text)) },
            confirmButton = {
                Button(
                    onClick = {
                        showMediaDisclosure = false
                        edit { copy(nowPlayingBubble = true) }
                        if (media?.granted?.value != true) media?.openSettings?.invoke()
                    },
                    modifier = Modifier.heightIn(min = Touch.Min),
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.now_playing_privacy_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { showMediaDisclosure = false }, modifier = Modifier.heightIn(min = Touch.Min)) {
                    Text(stringResource(Res.string.route_cancel))
                }
            },
        )
    }
}

/** Language of the app: the phone's, or one of the five. */
@Composable
fun LanguagePage(rides: RideScreenState, platform: PlatformActions?) {
    val lang = platform?.language
    var current by remember { mutableStateOf(lang?.current()) }
    SubPage(stringResource(Res.string.language_title), onBack = { rides.back() }) {
        RowGroup {
            val options = listOf<Pair<String?, String>>(null to stringResource(Res.string.language_phone)) + Languages
            options.forEachIndexed { i, (tag, label) ->
                if (i > 0) GroupDivider()
                val selected = if (tag == null) current == null else current?.startsWith(tag) == true
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .selectable(selected = selected, role = Role.RadioButton) { current = tag; lang?.set(tag) }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 16.dp))
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Text(stringResource(Res.string.language_help), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * "Keep the raw data of the last ride" (#296 A6): a second opt-in under the lean statistics, off
 * by default. When a kept file exists it can be shared (validation, bug report) or deleted.
 * Turning the setting off deletes it.
 */
@Composable
private fun RawRideSetting(raw: RawRideActions, leanOn: Boolean, keep: Boolean, onKeep: (Boolean) -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    val size = remember(refresh, keep) { raw.size() }
    SettingRow(
        stringResource(Res.string.raw_ride_toggle),
        checked = keep && leanOn,
        onChecked = { v ->
            if (!v) { raw.delete(); refresh++ }
            onKeep(v)
        },
        enabled = leanOn,
        explanation = stringResource(Res.string.raw_ride_text),
        options = if (size != null) {
            {
                SettingRow(stringResource(Res.string.raw_ride_share), value = sizeText(size), onClick = raw.share)
                SettingDivider()
                SettingRow(stringResource(Res.string.raw_ride_delete), onClick = { raw.delete(); refresh++ })
            }
        } else null,
    )
}

/** 167 MB, 21.4 GB: one decimal only above 10 GB is noise. */
internal fun sizeText(bytes: Long): String {
    val mb = bytes / 1_048_576.0
    return when {
        mb < 1 -> "< 1 MB"
        mb < 1024 -> "${mb.roundToInt()} MB"
        else -> "${(mb / 1024 * 10).roundToInt() / 10.0} GB"
    }
}

/** Road data on the phone (#21): how much, and delete what you do not need. */
@Composable
fun MapDataPage(rides: RideScreenState, platform: PlatformActions?, store: ProfileStore) {
    val md = platform?.mapData
    var version by remember { mutableIntStateOf(0) }
    // Null while the first list loads: reading the files takes a moment, and showing "no road
    // data" in the meantime made riders think their downloads were gone.
    var loaded by remember(md) { mutableStateOf<List<MapDataItem>?>(null) }
    val items = loaded.orEmpty()
    val days = store.data.settings.mapCleanupDays
    val now = remember(loaded) { MapRetention.now() }
    var free by remember(md) { mutableStateOf<Long?>(null) }
    var confirm by remember { mutableStateOf<MapDataItem?>(null) }
    var confirmMobile by remember { mutableStateOf<MapDataItem?>(null) }
    var updating by remember { mutableStateOf<String?>(null) }
    var updateFailed by remember { mutableStateOf<RouteError?>(null) }
    LaunchedEffect(md, version) {
        val snapshot = withContext(Dispatchers.Default) {
            (md?.list().orEmpty()) to (md?.freeBytes() ?: 0L)
        }
        loaded = snapshot.first
        free = snapshot.second
    }
    fun update(item: MapDataItem, mobileConfirmed: Boolean) {
        updating = item.id
        md?.update?.invoke(item, mobileConfirmed) { error ->
            updating = null
            updateFailed = error
            // A full phone (#111): the list and the free space are read again, so the rider sees what to remove.
            if (error == null || error == RouteError.NO_SPACE) version++
        } ?: run { updating = null }
    }
    SubPage(stringResource(Res.string.mapdata_title), onBack = { rides.back() }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(if (loaded == null) "…" else sizeText(items.sumOf { it.bytes }), stringResource(Res.string.mapdata_used), Modifier.weight(1f))
            StatTile(free?.let(::sizeText) ?: "…", stringResource(Res.string.mapdata_free), Modifier.weight(1f))
        }
        // Road data fetched by itself for rides (#418): how much, and that it does not stay.
        items.sumOf { it.autoBytes }.takeIf { it > 0 }?.let { auto ->
            Text(stringResource(Res.string.mapdata_auto_note, sizeText(auto)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Loading, nothing, or the list: one fades into the other (#463).
        StateSwap(if (loaded == null) 0 else if (items.isEmpty()) 1 else 2) { shown -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (shown == 0) {
            Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (shown == 1) {
            EmptyState(stringResource(Res.string.mapdata_none), stringResource(Res.string.mapdata_none_text))
        } else {
            SectionLabel(stringResource(Res.string.mapdata_list))
            RowGroup(Modifier.motionSize()) {
                items.forEachIndexed { i, item ->
                    if (i > 0) GroupDivider()
                    val details = buildList {
                        add(sizeText(item.bytes))
                        if (item.autoBytes > 0) add(stringResource(Res.string.mapdata_auto, sizeText(item.autoBytes)))
                        item.osmDate?.takeIf(String::isNotBlank)?.let { add(stringResource(Res.string.mapdata_date, osmDateText(it))) }
                        if (item.isStale) add(stringResource(Res.string.mapdata_stale))
                        if (days > 0) item.lastUsed?.let { used ->
                            add(
                                when {
                                    item.inUse -> stringResource(Res.string.mapdata_cleanup_in_use)
                                    MapRetention.isDue(used, now, days) -> stringResource(Res.string.mapdata_cleanup_due)
                                    else -> pluralStringResource(Res.plurals.mapdata_unused_days, MapRetention.idleDays(used, now), MapRetention.idleDays(used, now))
                                },
                            )
                        }
                        item.updateBytes?.takeIf { it > 0 }?.let { add(stringResource(Res.string.mapdata_update, sizeText(it))) }
                    }.joinToString(" · ")
                    NavRow(
                        AppIcons.Map,
                        item.rideMap?.let { rideMapLabel(it) } ?: if (item.isCells) io.github.nanunic9379.rideplan.route.cellsLabel(item.area) else regionLabel(item.id),
                        details,
                        onClick = null,
                        end = {
                            Row {
                                if (item.updateData != null && item.updateBytes != null && updating == null) {
                                    IconButton(
                                        onClick = { if (md?.mustAskForMobile?.invoke() == true) confirmMobile = item else update(item, false) },
                                        modifier = Modifier.size(Touch.Min),
                                    ) {
                                        Icon(AppIcons.Refresh, contentDescription = stringResource(Res.string.mapdata_update, sizeText(item.updateBytes)))
                                    }
                                }
                                IconButton(onClick = { confirm = item }, modifier = Modifier.size(Touch.Min)) {
                                    Icon(AppIcons.Delete, contentDescription = stringResource(Res.string.zones_delete))
                                }
                            }
                        },
                    )
                }
            }
        }
        } }
        Text(stringResource(Res.string.mapdata_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (md != null) CleanupSection(rides, store, items, loaded != null)
        updateFailed?.let { error ->
            val message = if (error == RouteError.NO_SPACE) Res.string.mapdata_update_no_space else Res.string.mapdata_update_failed
            Text(stringResource(message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
    }
    confirm?.let { item ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = null },
            icon = { Icon(AppIcons.Delete, contentDescription = null) },
            title = { Text(stringResource(Res.string.mapdata_delete_title)) },
            text = { Text(stringResource(Res.string.mapdata_note)) },
            confirmButton = {
                Button(onClick = { md?.delete(item); confirm = null; version++ }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.zones_delete))
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) } },
        )
    }
    confirmMobile?.let { item ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmMobile = null },
            title = { Text(stringResource(Res.string.mapdata_update, sizeText(item.updateBytes ?: 0L))) },
            text = { Text(stringResource(Res.string.route_mobile_ask, sizeText(item.updateBytes ?: 0L))) },
            confirmButton = {
                Button(onClick = { confirmMobile = null; update(item, true) }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.route_mobile_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { confirmMobile = null }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) } },
        )
    }
}

/** "Remove unused map data" (#266): the period, what goes and when, and what it would free. */
@Composable
private fun CleanupSection(rides: RideScreenState, store: ProfileStore, items: List<MapDataItem>, ready: Boolean) {
    val days = store.data.settings.mapCleanupDays
    val choices = MapRetention.CHOICES
    val now = remember(items) { MapRetention.now() }
    SectionLabel(stringResource(Res.string.mapdata_cleanup_title))
    ChoiceGrid(
        choices.map { if (it == 0) stringResource(Res.string.mapdata_cleanup_never) else pluralStringResource(Res.plurals.mapdata_cleanup_days, it, it) },
        choices.indexOf(days).coerceAtLeast(0),
    ) { i -> store.update { it.copy(settings = it.settings.copy(mapCleanupDays = choices[i])) } }
    Text(
        if (days == 0) stringResource(Res.string.mapdata_cleanup_off_note)
        else pluralStringResource(Res.plurals.mapdata_cleanup_note, days, days),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (days > 0 && ready) {
        val bytes = MapRetention.reclaimable(items, now, days)
        Text(
            if (bytes > 0) stringResource(Res.string.mapdata_cleanup_reclaim, sizeText(bytes)) else stringResource(Res.string.mapdata_cleanup_nothing),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** A region id ("italy-nord-ovest") read as words. */
@Composable
private fun regionLabel(id: String): String = io.github.nanunic9379.rideplan.route.regionName(id)

@Composable
private fun rideMapLabel(name: String): String =
    stringResource(Res.string.mapdata_ride_map, name.ifEmpty { stringResource(Res.string.ride_default_name) })

/** Info & updates (#21, #30): version, the update card even after closing the banner, links. */
@Composable
fun InfoPage(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val s = store.data.settings
    SubPage(stringResource(Res.string.info_title), onBack = { rides.back() }) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(72.dp).padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                RowIcon(AppIcons.Route)
            }
            Text("RidePlan", style = MaterialTheme.typography.headlineSmall)
            platform?.let {
                Text(stringResource(Res.string.info_version, it.versionName), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        platform?.updates?.let { up ->
            RowGroup {
                val (title, sub) = when (up.status) {
                    UpdateCheck.IDLE -> stringResource(Res.string.update_check_now) to null
                    UpdateCheck.CHECKING -> stringResource(Res.string.update_checking) to null
                    UpdateCheck.LATEST -> stringResource(Res.string.update_latest) to stringResource(Res.string.update_check_now)
                    UpdateCheck.AVAILABLE -> stringResource(Res.string.update_available_title, up.available.orEmpty()) to stringResource(Res.string.update_available_text)
                    UpdateCheck.FAILED -> stringResource(Res.string.update_err_network) to stringResource(Res.string.update_retry)
                }
                NavRow(AppIcons.Refresh, title, sub, onClick = { up.check() }.takeIf { up.status != UpdateCheck.CHECKING })
            }
            RowGroup {
                SettingRow(
                    stringResource(Res.string.update_check_start),
                    icon = AppIcons.Refresh,
                    checked = s.checkUpdates,
                    onChecked = { v -> store.update { it.copy(settings = it.settings.copy(checkUpdates = v)) } },
                    explanation = stringResource(Res.string.update_check_text),
                )
            }
        }
        RowGroup {
            NavRow(AppIcons.Explore, stringResource(Res.string.tour_open), stringResource(Res.string.tour_open_sub), onClick = { rides.tourOpen = true })
        }
        platform?.whatsNew?.takeIf { it.canOpenLatest }?.let { whatsNew ->
            RowGroup {
                NavRow(
                    AppIcons.Info,
                    stringResource(Res.string.whats_new_open),
                    stringResource(Res.string.whats_new_open_sub),
                    onClick = whatsNew::openLatest,
                )
            }
        }
        val open = platform?.openUrl
        RowGroup {
            NavRow(AppIcons.Code, stringResource(Res.string.info_source), stringResource(Res.string.info_source_text), onClick = open?.let { { it(Links.SOURCE) } })
            GroupDivider()
            NavRow(AppIcons.Group, stringResource(Res.string.info_facebook), stringResource(Res.string.info_social_text), onClick = open?.let { { it(Links.FACEBOOK) } })
            GroupDivider()
            NavRow(AppIcons.Group, stringResource(Res.string.info_instagram), stringResource(Res.string.info_social_text), onClick = open?.let { { it(Links.INSTAGRAM) } })
            GroupDivider()
            NavRow(AppIcons.Document, stringResource(Res.string.info_licences), stringResource(Res.string.info_licences_text), onClick = { rides.open(Dest.Licences) })
            GroupDivider()
            NavRow(AppIcons.Shield, stringResource(Res.string.info_privacy), onClick = open?.let { { it(Links.PRIVACY) } })
            GroupDivider()
            NavRow(AppIcons.Coffee, stringResource(Res.string.info_coffee), stringResource(Res.string.info_coffee_text), onClick = open?.let { { it(Links.COFFEE) } })
        }
        platform?.crashReport?.let { crash ->
            RowGroup {
                SettingRow(
                    stringResource(Res.string.crash_report_switch),
                    icon = AppIcons.Warning,
                    checked = crash.enabled,
                    onChecked = { crash.switchTo(it) },
                    explanation = stringResource(Res.string.crash_report_switch_text),
                )
                if (crash.pending) {
                    GroupDivider()
                    SettingRow(stringResource(Res.string.crash_report_share_row), icon = AppIcons.Mail, onClick = { crash.share() })
                }
            }
        }
        platform?.reportProblem?.let { report ->
            RowGroup {
                NavRow(
                    AppIcons.Mail,
                    stringResource(Res.string.info_report),
                    stringResource(Res.string.info_report_text),
                    onClick = { report(ProblemReport.subject(platform.versionName), ProblemReport.body(platform.versionName, platform.deviceInfo)) },
                )
            }
        }
    }
}
