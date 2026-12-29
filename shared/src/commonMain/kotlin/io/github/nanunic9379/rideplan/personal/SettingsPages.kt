package io.github.nanunic9379.rideplan.personal


import io.github.nanunic9379.rideplan.profile.NEXT_STOP_WAITS
import io.github.nanunic9379.rideplan.profile.nextStopWait
import io.github.nanunic9379.rideplan.resources.emergency_seconds
import io.github.nanunic9379.rideplan.resources.settings_group_rides
import io.github.nanunic9379.rideplan.resources.settings_group_groups
import io.github.nanunic9379.rideplan.resources.settings_group_privacy
import io.github.nanunic9379.rideplan.resources.settings_h_safety
import io.github.nanunic9379.rideplan.resources.settings_h_nav_screen
import io.github.nanunic9379.rideplan.resources.settings_h_warnings
import io.github.nanunic9379.rideplan.resources.settings_h_voice_sound
import io.github.nanunic9379.rideplan.resources.settings_h_light_weather
import io.github.nanunic9379.rideplan.resources.settings_h_long_rides
import io.github.nanunic9379.rideplan.resources.settings_h_tolls
import io.github.nanunic9379.rideplan.resources.settings_h_downloads
import io.github.nanunic9379.rideplan.resources.settings_h_recording
import io.github.nanunic9379.rideplan.resources.settings_h_statistics
import io.github.nanunic9379.rideplan.resources.settings_h_bike
import io.github.nanunic9379.rideplan.resources.settings_h_rides_list
import io.github.nanunic9379.rideplan.resources.groups_title
import io.github.nanunic9379.rideplan.resources.nostr_title
import io.github.nanunic9379.rideplan.resources.settings_h_widgets
import io.github.nanunic9379.rideplan.resources.photo_spots_title
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.BackupActions
import io.github.nanunic9379.rideplan.profile.BackupNotice
import io.github.nanunic9379.rideplan.profile.countsOdometer
import io.github.nanunic9379.rideplan.profile.withOdometerCounting
import io.github.nanunic9379.rideplan.profile.BatterySaverMode
import io.github.nanunic9379.rideplan.profile.HairpinWarningMode
import io.github.nanunic9379.rideplan.profile.MobileDownloads
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.ThemeMode
import io.github.nanunic9379.rideplan.profile.MapColors
import io.github.nanunic9379.rideplan.profile.TonalAction
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.showRidingTrends
import io.github.nanunic9379.rideplan.resources.rider_pace_from
import io.github.nanunic9379.rideplan.resources.rider_pace_not_enough
import io.github.nanunic9379.rideplan.resources.rider_pace_slower
import io.github.nanunic9379.rideplan.resources.rider_pace_faster
import io.github.nanunic9379.rideplan.resources.rider_pace_same
import io.github.nanunic9379.rideplan.resources.trends_switch
import io.github.nanunic9379.rideplan.resources.trends_switch_text
import io.github.nanunic9379.rideplan.profile.VoiceButton
import io.github.nanunic9379.rideplan.profile.WipeSummary
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.mnt_notifications_text
import io.github.nanunic9379.rideplan.resources.bh_title
import io.github.nanunic9379.rideplan.resources.bh_setting_text
import io.github.nanunic9379.rideplan.resources.mnt_notifications_title
import io.github.nanunic9379.rideplan.resources.track_circuits_count
import io.github.nanunic9379.rideplan.resources.track_mode_switch_sub
import io.github.nanunic9379.rideplan.resources.track_mode_title
import io.github.nanunic9379.rideplan.resources.track_session_running
import io.github.nanunic9379.rideplan.resources.track_sessions_title
import io.github.nanunic9379.rideplan.resources.update_auto_title
import io.github.nanunic9379.rideplan.resources.ride_plan_title
import io.github.nanunic9379.rideplan.resources.settings_planning_routes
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
import io.github.nanunic9379.rideplan.resources.emergency_state_off
import io.github.nanunic9379.rideplan.resources.emergency_state_on
import io.github.nanunic9379.rideplan.resources.emergency_title
import io.github.nanunic9379.rideplan.resources.export_all
import io.github.nanunic9379.rideplan.resources.export_done
import io.github.nanunic9379.rideplan.resources.export_failed
import io.github.nanunic9379.rideplan.resources.export_sub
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
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_note
import io.github.nanunic9379.rideplan.resources.battery_saver_auto
import io.github.nanunic9379.rideplan.resources.battery_saver_note
import io.github.nanunic9379.rideplan.resources.battery_saver_off
import io.github.nanunic9379.rideplan.resources.battery_saver_on
import io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile
import io.github.nanunic9379.rideplan.nav.rideDisplayProfileName
import io.github.nanunic9379.rideplan.resources.auto_recenter_text
import io.github.nanunic9379.rideplan.resources.auto_recenter_title
import io.github.nanunic9379.rideplan.resources.pip_text
import io.github.nanunic9379.rideplan.resources.pip_title
import io.github.nanunic9379.rideplan.resources.battery_saver_title
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_off
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_sound
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_title
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_voice
import io.github.nanunic9379.rideplan.resources.ztl_group_title
import io.github.nanunic9379.rideplan.resources.ztl_warning_note
import io.github.nanunic9379.rideplan.resources.ztl_warning_off
import io.github.nanunic9379.rideplan.resources.ztl_warning_title
import io.github.nanunic9379.rideplan.resources.info_coffee
import io.github.nanunic9379.rideplan.resources.info_facebook
import io.github.nanunic9379.rideplan.resources.info_instagram
import io.github.nanunic9379.rideplan.resources.info_licences
import io.github.nanunic9379.rideplan.resources.info_report
import io.github.nanunic9379.rideplan.resources.crash_report_switch
import io.github.nanunic9379.rideplan.resources.crash_report_switch_text
import io.github.nanunic9379.rideplan.resources.crash_report_share_row
import io.github.nanunic9379.rideplan.resources.info_privacy
import io.github.nanunic9379.rideplan.resources.info_source
import io.github.nanunic9379.rideplan.resources.app_logo
import io.github.nanunic9379.rideplan.resources.info_title
import io.github.nanunic9379.rideplan.resources.info_version
import io.github.nanunic9379.rideplan.resources.info_version_build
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
import io.github.nanunic9379.rideplan.resources.lean_settings_toggle
import io.github.nanunic9379.rideplan.resources.auto_data_text
import io.github.nanunic9379.rideplan.resources.background_data_text
import io.github.nanunic9379.rideplan.resources.defer_details_off_note
import io.github.nanunic9379.rideplan.resources.defer_details_text
import io.github.nanunic9379.rideplan.resources.defer_details_wifi_text
import io.github.nanunic9379.rideplan.resources.defer_details_title
import io.github.nanunic9379.rideplan.resources.background_data_title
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
import io.github.nanunic9379.rideplan.resources.mapdata_stale
import io.github.nanunic9379.rideplan.resources.mapdata_details
import io.github.nanunic9379.rideplan.resources.mapdata_title
import io.github.nanunic9379.rideplan.resources.mapdata_update
import io.github.nanunic9379.rideplan.resources.mapdata_update_failed
import io.github.nanunic9379.rideplan.resources.mapdata_update_no_space
import io.github.nanunic9379.rideplan.resources.mapdata_used
import io.github.nanunic9379.rideplan.resources.mapdata_auto
import io.github.nanunic9379.rideplan.resources.mapdata_auto_note
import io.github.nanunic9379.rideplan.resources.now_playing_access_hint
import io.github.nanunic9379.rideplan.resources.now_playing_position_reset
import io.github.nanunic9379.rideplan.resources.now_playing_position_reset_done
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
import io.github.nanunic9379.rideplan.resources.privacy_asked
import io.github.nanunic9379.rideplan.resources.privacy_asked_text
import io.github.nanunic9379.rideplan.resources.privacy_leaves
import io.github.nanunic9379.rideplan.resources.privacy_needed
import io.github.nanunic9379.rideplan.resources.privacy_needed_text
import io.github.nanunic9379.rideplan.resources.privacy_never
import io.github.nanunic9379.rideplan.resources.privacy_never_text
import io.github.nanunic9379.rideplan.resources.privacy_promise
import io.github.nanunic9379.rideplan.resources.privacy_title
import io.github.nanunic9379.rideplan.resources.room_share_30min
import io.github.nanunic9379.rideplan.resources.room_share_1h
import io.github.nanunic9379.rideplan.resources.room_share_tonight
import io.github.nanunic9379.rideplan.resources.room_share_exact
import io.github.nanunic9379.rideplan.resources.room_share_city
import io.github.nanunic9379.rideplan.resources.room_share_default_duration
import io.github.nanunic9379.rideplan.resources.room_share_default_precision
import io.github.nanunic9379.rideplan.resources.ride_default_name
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.route_diff_help
import io.github.nanunic9379.rideplan.resources.route_diff_switch
import io.github.nanunic9379.rideplan.resources.route_mobile_ask
import io.github.nanunic9379.rideplan.resources.route_mobile_confirm
import io.github.nanunic9379.rideplan.resources.settings_group_look
import io.github.nanunic9379.rideplan.resources.settings_group_maps
import io.github.nanunic9379.rideplan.resources.settings_group_planning
import io.github.nanunic9379.rideplan.resources.settings_group_riding
import io.github.nanunic9379.rideplan.resources.settings_title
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
import io.github.nanunic9379.rideplan.resources.update_available_title
import io.github.nanunic9379.rideplan.resources.update_background_text
import io.github.nanunic9379.rideplan.resources.update_background_title
import io.github.nanunic9379.rideplan.resources.update_check_now
import io.github.nanunic9379.rideplan.resources.update_check_text
import io.github.nanunic9379.rideplan.resources.update_checking
import io.github.nanunic9379.rideplan.resources.update_err_network
import io.github.nanunic9379.rideplan.resources.update_latest
import io.github.nanunic9379.rideplan.resources.tour_open
import io.github.nanunic9379.rideplan.resources.whats_new_open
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
import io.github.nanunic9379.rideplan.ride.SettingsSection
import io.github.nanunic9379.rideplan.ui.BrandIcons
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Reveal
import io.github.nanunic9379.rideplan.ui.StateSwap
import io.github.nanunic9379.rideplan.ui.motionSize
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.github.nanunic9379.rideplan.resources.cold_at_note
import io.github.nanunic9379.rideplan.resources.cold_at_title
import io.github.nanunic9379.rideplan.resources.dark_at_15
import io.github.nanunic9379.rideplan.resources.dark_at_30
import io.github.nanunic9379.rideplan.resources.dark_at_note
import io.github.nanunic9379.rideplan.resources.dark_at_sunset
import io.github.nanunic9379.rideplan.resources.dark_at_title

/** Data & privacy (#21): what leaves the phone, the backup, export, and deleting everything. */
@Composable
fun PrivacyPage(store: ProfileStore, rides: RideScreenState, backup: BackupActions?, platform: PlatformActions?) {
    val data = store.data
    var savingBackup by remember { mutableStateOf(false) }
    if (backup != null) {
        if (savingBackup) BackupSaveDialog(onDismiss = { savingBackup = false }, onSave = { savingBackup = false; backup.save(it) })
        BackupPasswordDialog(store)
    }
    SubPage(stringResource(Res.string.privacy_title), onBack = { rides.back() }) {
        // Summary rows (#522): one line each, the details in the sheet they open.
        SettingGroup {
            SettingRow(
                stringResource(Res.string.privacy_leaves),
                icon = AppIcons.Lock,
                value = stringResource(Res.string.privacy_promise),
                facts = listOf(
                    "${stringResource(Res.string.privacy_never)}: ${stringResource(Res.string.privacy_never_text)}",
                    "${stringResource(Res.string.privacy_asked)}: ${stringResource(Res.string.privacy_asked_text)}",
                    "${stringResource(Res.string.privacy_needed)}: ${stringResource(Res.string.privacy_needed_text)}",
                ),
            )
            if (backup != null) {
                SettingDivider()
                SettingRow(
                    stringResource(Res.string.backup_title),
                    icon = AppIcons.Upload,
                    value = data.settings.lastBackupAt?.let { stringResource(Res.string.backup_last, dateText(it)) },
                    explanation = stringResource(Res.string.backup_text),
                    options = {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TonalAction(AppIcons.Upload, stringResource(Res.string.backup_save), { savingBackup = true }, Modifier.weight(1f))
                            TonalAction(AppIcons.Download, stringResource(Res.string.backup_restore), backup.restore, Modifier.weight(1f))
                        }
                    },
                )
            }
            val export = platform?.exportAll
            if (export != null) {
                SettingDivider()
                SettingRow(
                    stringResource(Res.string.export_all),
                    icon = AppIcons.Document,
                    explanation = pluralStringResource(Res.plurals.export_sub, data.rides.size, data.rides.size),
                    options = {
                        Box(Modifier.padding(12.dp)) {
                            TonalAction(AppIcons.Document, stringResource(Res.string.export_all), export, Modifier.fillMaxWidth())
                        }
                    },
                    enabled = data.rides.isNotEmpty(),
                )
            }
        }
        if (backup != null) {
            when (val n = store.backupNotice) {
                null -> {}
                BackupNotice.Saved -> Text(stringResource(Res.string.backup_saved), style = MaterialTheme.typography.bodyMedium)
                is BackupNotice.Restored -> Text(stringResource(Res.string.backup_restored, n.added), style = MaterialTheme.typography.bodyMedium)
                BackupNotice.Failed -> Text(stringResource(Res.string.backup_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                BackupNotice.WrongPassword -> Text(stringResource(Res.string.backup_wrong_password), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
        when (platform?.exportNotice) {
            true -> Text(stringResource(Res.string.export_done), style = MaterialTheme.typography.bodyMedium)
            false -> Text(stringResource(Res.string.export_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            null -> {}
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
 * Settings (#21, #499, #516): the list of groups, each opening its own screen, and About and
 * updates on its own card with the version. Every setting lives in one place only (#517).
 */
@Composable
fun SettingsPage(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    SubPage(stringResource(Res.string.settings_title), onBack = { rides.back() }) {
        // Search (#559): while something is typed, the groups give way to the matching rows.
        SettingsSearchField(rides.settingsQuery, { rides.settingsQuery = it })
        if (rides.settingsQuery.isNotBlank()) {
            SettingsSearchResults(rides.settingsQuery, store, rides, platform)
            return@SubPage
        }
        SettingGroup {
            SettingsSection.entries.filter { it != SettingsSection.ABOUT }.forEachIndexed { i, section ->
                if (i > 0) SettingDivider()
                SettingRow(
                    stringResource(section.title),
                    icon = section.icon,
                    onClick = { rides.open(Dest.SettingsGroup(section)) },
                )
            }
        }
        SettingGroup {
            SettingRow(
                stringResource(Res.string.info_title),
                icon = AppIcons.Info,
                value = platform?.let { stringResource(Res.string.info_version, it.versionName) },
                onClick = { rides.open(Dest.Info) },
            )
        }
    }
}

internal val SettingsSection.title: StringResource
    get() = when (this) {
        SettingsSection.RIDING -> Res.string.settings_group_riding
        SettingsSection.PLANNING -> Res.string.settings_group_planning
        SettingsSection.MAPS -> Res.string.settings_group_maps
        SettingsSection.RIDES -> Res.string.settings_group_rides
        SettingsSection.GROUPS -> Res.string.settings_group_groups
        SettingsSection.PRIVACY -> Res.string.settings_group_privacy
        SettingsSection.LOOK -> Res.string.settings_group_look
        SettingsSection.ABOUT -> Res.string.info_title
    }

private val SettingsSection.icon: ImageVector
    get() = when (this) {
        SettingsSection.RIDING -> AppIcons.Moto
        SettingsSection.PLANNING -> AppIcons.Route
        SettingsSection.MAPS -> AppIcons.Map
        SettingsSection.RIDES -> AppIcons.Chart
        SettingsSection.GROUPS -> AppIcons.Group
        SettingsSection.PRIVACY -> AppIcons.Shield
        SettingsSection.LOOK -> AppIcons.Sun
        SettingsSection.ABOUT -> AppIcons.Info
    }

/**
 * One group of the settings (#516): a screen of one-line rows. Each row is the name of the setting
 * and, on the right, its switch or current value; what it does, its facts and its options are in
 * the sheet it opens.
 */
@Composable
fun SettingsGroupPage(
    section: SettingsSection,
    store: ProfileStore,
    rides: RideScreenState,
    platform: PlatformActions?,
    roadConditions: io.github.nanunic9379.rideplan.route.RoadConditionReporter? = null,
) {
    SettingsFocusScope(rides) {
        SubPage(stringResource(section.title), onBack = { rides.back() }) {
            when (section) {
                SettingsSection.RIDING -> RidingSettings(store, rides, platform, roadConditions)
                SettingsSection.PLANNING -> PlanningSettings(store)
                SettingsSection.MAPS -> MapSettings(store, rides, platform)
                SettingsSection.RIDES -> RidesSettings(store, rides, platform)
                SettingsSection.GROUPS -> GroupsSettings(store, rides, platform)
                SettingsSection.PRIVACY -> PrivacySettings(store, rides, platform)
                SettingsSection.LOOK -> LookSettings(store, rides, platform)
                // About and updates has its own page, opened from the list under the groups.
                SettingsSection.ABOUT -> {}
            }
        }
    }
}

/**
 * A row the search pointed at (#559) scrolls into view and flashes; whatever is left over is dropped
 * on leaving. A collapsed Advanced group holding that row opens first (#896).
 */
@Composable
internal fun SettingsFocusScope(rides: RideScreenState, content: @Composable () -> Unit) {
    val focusKey = rides.settingFocus
    val focus = remember(focusKey) { focusKey?.let { k -> SettingFocus(k) { rides.settingFocus = null } } }
    DisposableEffect(Unit) { onDispose { rides.settingFocus = null } }
    CompositionLocalProvider(LocalSettingFocus provides focus, content = content)
}

internal fun ProfileStore.editSettings(change: AppSettings.() -> AppSettings) = update { it.copy(settings = it.settings.change()) }

/** The keys of the rows in the collapsed Advanced group of a page, so a search hit can open it. */
private fun advancedKeys(section: SettingsSection): Set<String> =
    SettingEntries.all.filter { it.section == section && it.advanced }.map { it.key }.toSet()

/** Riding: safety, the navigation screen, the warnings and the voice and sounds (#896). */
@Composable
private fun RidingSettings(
    store: ProfileStore,
    rides: RideScreenState,
    platform: PlatformActions?,
    roadConditions: io.github.nanunic9379.rideplan.route.RoadConditionReporter? = null,
) {
    val s = store.data.settings
    var showMediaDisclosure by remember { mutableStateOf(false) }
    SettingGroup(stringResource(Res.string.settings_h_safety)) {
        SettingRow(
            SettingEntries.Emergency,
            value = stringResource(if (s.emergency.active) Res.string.emergency_state_on else Res.string.emergency_state_off),
            onClick = { rides.open(Dest.Emergency) },
        )
        SettingDivider()
        val breakChoices = listOf(0, 90, 120, 180)
        ChoiceSettingRow(
            SettingEntries.BreakReminder,
            listOf(
                stringResource(Res.string.break_reminder_off),
                stringResource(Res.string.break_reminder_90),
                stringResource(Res.string.break_reminder_120),
                stringResource(Res.string.break_reminder_180),
            ),
            breakChoices.indexOf(s.breakReminderMinutes).takeIf { it >= 0 } ?: 2,
        ) { i -> store.editSettings { copy(breakReminderMinutes = breakChoices[i]) } }
    }

    SettingGroup(stringResource(Res.string.settings_h_nav_screen)) {
        SettingRow(
            SettingEntries.AutoRecenter,
            checked = s.autoRecenter,
            onChecked = { v -> store.editSettings { copy(autoRecenter = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.AutoNextStop,
            checked = s.autoNextStop,
            onChecked = { v -> store.editSettings { copy(autoNextStop = v) } },
        )
        SettingDivider()
        ChoiceSettingRow(
            SettingEntries.NextStopWait,
            NEXT_STOP_WAITS.map { stringResource(Res.string.emergency_seconds, it) },
            NEXT_STOP_WAITS.indexOf(s.nextStopWait),
            enabled = s.autoNextStop,
        ) { i -> store.editSettings { copy(nextStopWaitS = NEXT_STOP_WAITS[i]) } }
        SettingDivider()
        val saverChoices = BatterySaverMode.entries
        ChoiceSettingRow(
            SettingEntries.BatterySaver,
            listOf(
                stringResource(Res.string.battery_saver_off),
                stringResource(Res.string.battery_saver_auto),
                stringResource(Res.string.battery_saver_on),
            ),
            saverChoices.indexOf(s.batterySaver).coerceAtLeast(0),
        ) { i -> store.editSettings { copy(batterySaver = saverChoices[i]) } }
        SettingDivider()
        val rideProfiles = listOf(RideDisplayProfile.ESSENTIAL, RideDisplayProfile.TOURING, RideDisplayProfile.SPORT)
        ChoiceSettingRow(
            SettingEntries.RideDisplay,
            rideProfiles.map { rideDisplayProfileName(it) },
            rideProfiles.indexOf(RideDisplayProfile.fromId(s.rideDisplayProfile)).coerceAtLeast(0),
        ) { i -> store.editSettings { copy(rideDisplayProfile = rideProfiles[i].id) } }
        SettingDivider()
        SettingRow(
            SettingEntries.RideMaintenance,
            checked = s.maintenanceOnRideDisplay,
            onChecked = { v -> store.editSettings { copy(maintenanceOnRideDisplay = v) } },
        )
    }

    SettingGroup(stringResource(Res.string.settings_h_warnings)) {
        val hairpinChoices = HairpinWarningMode.entries
        ChoiceSettingRow(
            SettingEntries.Hairpin,
            listOf(
                stringResource(Res.string.hairpin_warnings_off),
                stringResource(Res.string.hairpin_warnings_sound),
                stringResource(Res.string.hairpin_warnings_voice),
            ),
            hairpinChoices.indexOf(s.hairpinWarnings).coerceAtLeast(0),
        ) { i -> store.editSettings { copy(hairpinWarnings = hairpinChoices[i]) } }
        SettingDivider()
        SettingRow(
            SettingEntries.AverageSpeed,
            checked = s.averageSpeedWarnings,
            onChecked = { v -> store.editSettings { copy(averageSpeedWarnings = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.RoadReports,
            checked = s.roadConditionReports,
            onChecked = { v -> store.editSettings { copy(roadConditionReports = v) } },
        )
    }

    if (platform != null) {
        SettingGroup(stringResource(Res.string.settings_h_voice_sound)) {
            // Without the phone's own recognizer the offline model can still be downloaded (#227).
            val voiceOk = platform.voiceCommandsAvailable || platform.offlineVoice != null
            val voiceOn = s.voiceCommands && voiceOk
            SettingRow(
                SettingEntries.Voice,
                checked = voiceOn,
                onChecked = { v -> store.editSettings { copy(voiceCommands = v) } },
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
                            ) { i: Int -> store.editSettings { copy(voiceButton = buttonChoices[i]) } }
                        }
                        platform.offlineVoice?.let { offline ->
                            VoiceModelSection(offline, androidx.compose.ui.text.intl.Locale.current.language, s.voiceOfflineModel) { v ->
                                store.editSettings { copy(voiceOfflineModel = v) }
                            }
                        }
                    }
                } else null,
            )
            platform.mediaAccess?.let { media ->
                SettingDivider()
                SettingRow(
                    SettingEntries.NowPlaying,
                    checked = s.nowPlayingBubble,
                    onChecked = { enabled ->
                        if (enabled) showMediaDisclosure = true
                        else store.editSettings { copy(nowPlayingBubble = false) }
                    },
                    facts = if (s.nowPlayingBubble && !media.granted.value) listOf(stringResource(Res.string.now_playing_access_hint)) else emptyList(),
                )
                if (s.nowPlayingBubble) {
                    // The bubble can be dragged on the Ride Display (#836): one row to bring it back to its default spot.
                    var positionReset by remember { mutableStateOf(false) }
                    LaunchedEffect(positionReset) {
                        if (!positionReset) return@LaunchedEffect
                        delay(3_000)
                        positionReset = false
                    }
                    SettingDivider()
                    SettingRow(
                        title = stringResource(if (positionReset) Res.string.now_playing_position_reset_done else Res.string.now_playing_position_reset),
                        onClick = {
                            store.editSettings { copy(nowPlayingDockPortrait = "", nowPlayingDockLandscape = "") }
                            positionReset = true
                        },
                        key = SettingEntries.NowPlayingReset.key,
                    )
                }
            }
        }
    }

    SettingAdvanced(advancedKeys(SettingsSection.RIDING)) {
        SettingRow(SettingEntries.RideLayouts, onClick = { rides.open(Dest.RideLayouts) })
        if (platform?.pictureInPictureAvailable == true) {
            SettingDivider()
            SettingRow(
                SettingEntries.Pip,
                checked = s.pictureInPicture,
                onChecked = { v -> store.editSettings { copy(pictureInPicture = v) } },
            )
        }
        // The voice only makes sense while the reports are on.
        if (s.roadConditionReports) {
            SettingDivider()
            SettingRow(
                SettingEntries.RoadReportsVoice,
                checked = s.roadConditionVoice,
                onChecked = { v -> store.editSettings { copy(roadConditionVoice = v) } },
            )
            // Export and import of the reports (#739): only while they are on, like the voice row.
            if (roadConditions != null) {
                SettingDivider()
                SettingRow(
                    SettingEntries.RoadReportData,
                    icon = AppIcons.Document,
                    value = roadConditions.counts().total.toString(),
                    onClick = { rides.open(Dest.RoadReportData) },
                )
            }
        }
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
                        store.editSettings { copy(nowPlayingBubble = true) }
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

/**
 * Planning: the routes, the light and weather, the long rides and their fuel, the tolls. These are
 * the only switches of the toll estimate and the route difference warning (#517): the ride sheet
 * keeps a "Don't show again".
 */
@Composable
private fun PlanningSettings(store: ProfileStore) {
    val s = store.data.settings
    SettingGroup(stringResource(Res.string.settings_planning_routes)) {
        // The loop generator (#168) on the plan sheet: off hides "Loop from here".
        SettingRow(
            SettingEntries.Loop,
            checked = s.loopRides,
            onChecked = { v -> store.editSettings { copy(loopRides = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.ShareMany,
            checked = s.shareMany,
            onChecked = { v -> store.editSettings { copy(shareMany = v) } },
        )
        SettingDivider()
        val paceResult = remember(store.data.rides, store.data.tracks) {
            io.github.nanunic9379.rideplan.ride.RiderPace.ofOutings(io.github.nanunic9379.rideplan.profile.RideStats.outings(store.data))
        }
        SettingRow(
            SettingEntries.RiderPace,
            checked = s.riderPace,
            onChecked = { v -> store.editSettings { copy(riderPace = v) } },
            value = paceResult?.let { r -> pacePercentText(r.percent) },
            facts = listOf(
                paceResult?.let { r -> stringResource(Res.string.rider_pace_from, r.outings, distanceText(r.km)) }
                    ?: stringResource(Res.string.rider_pace_not_enough, io.github.nanunic9379.rideplan.ride.RiderPace.MIN_KM.toInt()),
            ),
        )
        SettingDivider()
        SettingRow(
            SettingEntries.RideHints,
            checked = s.rideHints,
            onChecked = { v -> store.editSettings { copy(rideHints = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.RideHintsVoice,
            checked = s.rideHintsVoice,
            enabled = s.rideHints,
            onChecked = { v -> store.editSettings { copy(rideHintsVoice = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.SheetRoads,
            checked = s.roadMixOnSheet,
            onChecked = { v -> store.editSettings { copy(roadMixOnSheet = v) } },
        )
    }
    SettingGroup(stringResource(Res.string.settings_h_light_weather)) {
        SettingRow(
            SettingEntries.Weather,
            checked = s.weatherForecast,
            onChecked = { v -> store.editSettings { copy(weatherForecast = v) } },
        )
        SettingDivider()
        // Sunset and cold (#231): each has its own switch; the thresholds are presets, not free numbers.
        val dark = io.github.nanunic9379.rideplan.ride.WarnThresholds.DARK_PRESETS
        val cold = io.github.nanunic9379.rideplan.ride.WarnThresholds.COLD_PRESETS
        val th = io.github.nanunic9379.rideplan.ride.WarnThresholds.of(s.coldThresholdC, s.darkLeadMinutes)
        SettingRow(
            SettingEntries.Sunset,
            checked = s.sunsetWarnings,
            onChecked = { v -> store.editSettings { copy(sunsetWarnings = v) } },
            options = {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.dark_at_title), style = MaterialTheme.typography.titleSmall)
                    ChoiceGrid(
                        listOf(stringResource(Res.string.dark_at_sunset), stringResource(Res.string.dark_at_15), stringResource(Res.string.dark_at_30)),
                        dark.indexOf(th.darkLeadMinutes), enabled = s.sunsetWarnings,
                    ) { i: Int -> store.editSettings { copy(darkLeadMinutes = dark[i]) } }
                    Text(stringResource(Res.string.dark_at_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.Cold,
            checked = s.coldWarnings,
            onChecked = { v -> store.editSettings { copy(coldWarnings = v) } },
            options = {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.cold_at_title), style = MaterialTheme.typography.titleSmall)
                    ChoiceGrid(
                        cold.map { temperatureText(it.toDouble()) },
                        cold.indexOf(th.coldC), enabled = s.coldWarnings,
                    ) { i: Int -> store.editSettings { copy(coldThresholdC = cold[i]) } }
                    Text(
                        stringResource(Res.string.cold_at_note, temperatureText(io.github.nanunic9379.rideplan.ride.RideWeather.ICE_C)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }
    // Long rides (#886): the days and the fuel stops suggested when a ride is longer than a day or the range.
    SettingGroup(stringResource(Res.string.settings_h_long_rides)) {
        SettingRow(
            SettingEntries.SuggestDays,
            checked = s.suggestSplit,
            onChecked = { v -> store.editSettings { copy(suggestSplit = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.DayByDay,
            checked = s.dayByDay,
            onChecked = { v -> store.editSettings { copy(dayByDay = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.SuggestFuelStops,
            checked = s.suggestFuelStops,
            onChecked = { v -> store.editSettings { copy(suggestFuelStops = v) } },
        )
        SettingDivider()
        // The cheapest fuel stops (#743): one switch, it shares the download of the prices below.
        SettingRow(
            SettingEntries.CheapFuel,
            checked = s.cheapFuel && s.suggestFuelStops,
            onChecked = { v -> store.editSettings { copy(cheapFuel = v) } },
            // It only picks among the suggested fuel stops: greyed out while those are off (#945).
            enabled = s.suggestFuelStops,
        )
        SettingDivider()
        // Fuel prices and toll rates updated once a day (#436): next to the estimates that use them.
        SettingRow(
            SettingEntries.Prices,
            checked = s.autoPrices,
            onChecked = { v -> store.editSettings { copy(autoPrices = v) } },
        )
    }
    SettingGroup(stringResource(Res.string.settings_h_tolls)) {
        SettingRow(
            SettingEntries.Toll,
            checked = s.tollEstimate,
            onChecked = { v -> store.editSettings { copy(tollEstimate = v) } },
        )
    }
    SettingAdvanced(advancedKeys(SettingsSection.PLANNING)) {
        // The phone's online place search, used for an address opened from another app (#90).
        SettingRow(
            SettingEntries.PlaceSearch,
            checked = s.onlinePlaceSearch,
            onChecked = { v -> store.editSettings { copy(onlinePlaceSearch = v) } },
        )
        SettingDivider()
        // Details and a photo of a tapped viewpoint (#589): the switch lives only here, not in the sheet.
        SettingRow(
            SettingEntries.PlaceDetails,
            checked = s.placeDetailsOnline,
            onChecked = { v -> store.editSettings { copy(placeDetailsOnline = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.ExternalLinks,
            checked = s.openExternalLinks,
            onChecked = { v -> store.editSettings { copy(openExternalLinks = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.ShorterVariant,
            checked = s.shorterVariant,
            onChecked = { v -> store.editSettings { copy(shorterVariant = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.ShowAllStations,
            checked = s.showAllStations,
            onChecked = { v -> store.editSettings { copy(showAllStations = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.RouteDiff,
            checked = s.routeDiffWarning,
            onChecked = { v -> store.editSettings { copy(routeDiffWarning = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.OldRoute,
            checked = s.showOldRoute,
            onChecked = { v -> store.editSettings { copy(showOldRoute = v) } },
        )
    }
}

/**
 * Maps and data: the restricted zones, the road data and elevation downloaded to the phone, the
 * photo spots, and in Advanced the fetching on mobile data and the three map notices. What shows
 * on the map (fuel, photo spots, speed cameras, saved places) is switched in the Map layers sheet
 * only (#517).
 */
@Composable
private fun MapSettings(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val s = store.data.settings
    // Restricted zones (#287): one group, a switch for each part, so the map layer can stay while the alerts go, or the reverse.
    var trustOpen by remember { mutableStateOf(false) }
    if (trustOpen) io.github.nanunic9379.rideplan.ride.ZtlTrustSheet { trustOpen = false }
    SettingGroup(stringResource(Res.string.ztl_group_title)) {
        SettingRow(
            SettingEntries.ZtlMap,
            checked = s.ztlOnMap,
            onChecked = { v -> store.editSettings { copy(ztlOnMap = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.ZtlPlanning,
            checked = s.ztlPlanning,
            onChecked = { v -> store.editSettings { copy(ztlPlanning = v) } },
        )
        SettingDivider()
        // The same switch as in Route options: the rider's default for new routes.
        SettingRow(
            SettingEntries.ZtlAvoid,
            checked = rides.defaultOptions.avoidZtl,
            onChecked = { v -> rides.setDefaultOptions(rides.defaultOptions.copy(avoidZtl = v)); rides.defaultOptions = rides.defaultOptions.copy(avoidZtl = v) },
        )
        SettingDivider()
        val ztlChoices = listOf(0, 300, 500, 1000)
        ChoiceSettingRow(
            SettingEntries.Ztl,
            listOf(stringResource(Res.string.ztl_warning_off)) + ztlChoices.drop(1).map { distanceText(it / 1000.0) },
            ztlChoices.indexOf(s.ztlWarningM).takeIf { it >= 0 } ?: 2,
        ) { i -> store.editSettings { copy(ztlWarningM = ztlChoices[i]) } }
        SettingDivider()
        SettingRow(
            SettingEntries.ZtlLez,
            checked = s.lezOnMap,
            onChecked = { v -> store.editSettings { copy(lezOnMap = v) } },
        )
        SettingDivider()
        SettingRow(SettingEntries.ZtlTrust, onClick = { trustOpen = true })
    }
    SettingGroup(stringResource(Res.string.settings_h_downloads)) {
        if (platform?.mapData != null) {
            SettingRow(SettingEntries.MapData, onClick = { rides.open(Dest.MapData) })
            SettingDivider()
        }
        SettingRow(
            SettingEntries.WifiOnly,
            checked = s.wifiOnly,
            onChecked = { v -> store.editSettings { copy(wifiOnly = v) } },
        )
        SettingDivider()
        // Elevation gain and altitude (#84): the DEM tiles come in the background during navigation.
        SettingRow(
            SettingEntries.ElevationDownload,
            checked = s.elevationDownload,
            onChecked = { v -> store.editSettings { copy(elevationDownload = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.ElevationShow,
            checked = s.elevationOnSheet,
            onChecked = { v -> store.editSettings { copy(elevationOnSheet = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.ElevationText,
            checked = s.elevationInText,
            onChecked = { v -> store.editSettings { copy(elevationInText = v) } },
            enabled = s.elevationOnSheet,
        )
        SettingDivider()
        // Route first, local roads along the route later (#898).
        SettingRow(
            SettingEntries.DeferDetails,
            checked = s.deferNavigationDetails,
            onChecked = { v -> store.editSettings { copy(deferNavigationDetails = v) } },
        )
        SettingDivider()
        // Only while the details are deferred: the background download waits for Wi-Fi (#898).
        SettingRow(
            SettingEntries.DeferDetailsWifi,
            checked = s.deferDetailsWifiOnly,
            onChecked = { v -> store.editSettings { copy(deferDetailsWifiOnly = v) } },
            enabled = s.deferNavigationDetails,
            explanation = stringResource(if (s.deferNavigationDetails) Res.string.defer_details_wifi_text else Res.string.defer_details_off_note),
        )
        SettingDivider()
        // One ride piece at a time, and free what is ridden (#955).
        SettingRow(
            SettingEntries.LazyPieces,
            checked = s.lazyPieces,
            onChecked = { v -> store.editSettings { copy(lazyPieces = v) } },
            enabled = s.deferNavigationDetails,
        )
        SettingDivider()
        SettingRow(
            SettingEntries.FreeRidden,
            checked = s.freeRiddenPieces,
            onChecked = { v -> store.editSettings { copy(freeRiddenPieces = v) } },
            enabled = s.deferNavigationDetails,
        )
        SettingDivider()
        // Road data fetched by itself (#418): switchable, and limited on mobile data.
        SettingRow(
            SettingEntries.AutoData,
            checked = s.autoRoadData,
            onChecked = { v -> store.editSettings { copy(autoRoadData = v) } },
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
                        ) { i: Int -> store.editSettings { copy(autoOnMobile = mobileChoices[i]) } }
                    }
                }
            } else null,
        )
    }
    // The rider's own photo spots (#292): their page; showing them on the map is a layer.
    SettingGroup(stringResource(Res.string.photo_spots_title)) {
        SettingRow(
            SettingEntries.PhotoSpots,
            value = stringResource(Res.string.photo_spots_count, store.data.photoSpots.size),
            onClick = { rides.open(Dest.PhotoSpots) },
        )
    }
    SettingAdvanced(advancedKeys(SettingsSection.MAPS)) {
        // Fetched while navigating (#521): the switch for mobile data is next to the choices above.
        SettingRow(
            SettingEntries.BackgroundData,
            checked = s.backgroundOnMobile,
            onChecked = { v -> store.editSettings { copy(backgroundOnMobile = v) } },
        )
        // The notices of the map, moved here from the layers sheet (#896).
        SettingDivider()
        SettingRow(
            SettingEntries.PhotoHint,
            checked = s.photoLayerHint,
            onChecked = { v -> store.editSettings { copy(photoLayerHint = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.OfflineNotice,
            checked = s.offlineMapNotice,
            onChecked = { v -> store.editSettings { copy(offlineMapNotice = v) } },
        )
        SettingDivider()
        SettingRow(
            SettingEntries.AskLocation,
            checked = s.askToTurnOnLocation,
            onChecked = { v -> store.editSettings { copy(askToTurnOnLocation = v) } },
        )
    }
}

/** Rides and bike: recording, the statistics, the bike, the rides list, and in Advanced the raw data. */
@Composable
private fun RidesSettings(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val s = store.data.settings
    SettingGroup(stringResource(Res.string.settings_h_recording)) {
        // Automatic ride detection (#391): its own switch, separate from the crash detection of Emergency.
        platform?.rideDetection?.let { detection ->
            RideDetectionSetting(
                detection,
                keepRoute = s.keepBackgroundRoute,
                onKeepRoute = { v -> store.editSettings { copy(keepBackgroundRoute = v) } },
                recogniseRides = s.recogniseRides,
                // Turned back on: the rides recorded meanwhile are looked at again (#577).
                onRecogniseRides = { v -> store.editSettings { copy(recogniseRides = v, outingsRecognised = if (v) false else outingsRecognised) } },
            )
            SettingDivider()
            // The odometer of the default bike counts on its own, also with the rides not saved (#610).
            if (store.data.defaultBike != null) {
                OdometerCountSetting(
                    detection,
                    on = store.data.countsOdometer,
                    onChange = { v -> store.update { it.withOdometerCounting(v) } },
                )
                SettingDivider()
            }
        }
        // Track mode (#476): off by default; while it is on, You shows the track sessions.
        SettingRow(
            SettingEntries.TrackMode,
            checked = s.trackMode,
            onChecked = { on ->
                if (!on) rides.circuitSession?.finish()
                store.editSettings { copy(trackMode = on) }
            },
        )
        // While it is on, its own page (circuits and sessions) opens from right under the switch.
        if (s.trackMode) {
            SettingDivider()
            val running = rides.circuitSession?.active == true
            val circuits = store.data.circuits.size
            SettingRow(
                SettingEntries.TrackSessions,
                icon = AppIcons.Timer,
                value = if (running) stringResource(Res.string.track_session_running)
                else pluralStringResource(Res.plurals.track_circuits_count, circuits, circuits),
                onClick = { rides.open(Dest.TrackMode) },
            )
        }
    }
    // What keeps the ride detection from working, once, under its switch, only when there is a problem.
    platform?.rideDetection?.takeIf { it.active }?.let { DetectionNoticeCard(it) }

    // Ride statistics: opt-in recordings of curves and lean, and what is made of them.
    SettingGroup(stringResource(Res.string.settings_h_statistics)) {
        SettingRow(
            SettingEntries.Lean,
            checked = s.leanStats,
            onChecked = { v -> store.editSettings { copy(leanStats = v) } },
            facts = listOf(stringResource(Res.string.lean_settings_note)),
        )
        // Riding trends over many outings (#296): by default as curves and lean.
        SettingDivider()
        SettingRow(
            SettingEntries.Trends,
            checked = s.showRidingTrends,
            onChecked = { v -> store.editSettings { copy(ridingTrends = v) } },
        )
        platform?.rideReport?.let { report ->
            SettingDivider()
            RideReportSettingRow(store, report, s.leanStats)
        }
    }
    SettingGroup(stringResource(Res.string.settings_h_bike)) {
        // Notices of the maintenance list (#611): off until turned on; the permission is asked then.
        SettingRow(
            SettingEntries.MaintenanceNotices,
            checked = s.maintenanceNotifications,
            onChecked = { v -> store.editSettings { copy(maintenanceNotifications = v) } },
        )
        SettingDivider()
        // The bike history page of the Garage: on unless the rider turns it off.
        SettingRow(
            SettingEntries.BikeHistory,
            checked = s.bikeHistory,
            onChecked = { v -> store.editSettings { copy(bikeHistory = v) } },
        )
        SettingDivider()
        // Newer models and limits, asked for only when a bike is added (#1043).
        SettingRow(
            SettingEntries.BikeModels,
            checked = s.autoBikeModels,
            onChecked = { v -> store.editSettings { copy(autoBikeModels = v) } },
        )
    }
    SettingGroup(stringResource(Res.string.settings_h_rides_list)) {
        SettingRow(
            SettingEntries.RidesFilters,
            checked = s.ridesFilters,
            onChecked = { v -> store.editSettings { copy(ridesFilters = v) } },
        )
    }
    platform?.rawRide?.let { raw ->
        SettingAdvanced(advancedKeys(SettingsSection.RIDES)) {
            RawRideSetting(raw, s.leanStats, s.keepRawRide) { v -> store.editSettings { copy(keepRawRide = v) } }
        }
    }
}

/** Look and language. */
@Composable
private fun LookSettings(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val s = store.data.settings
    SettingGroup {
        platform?.language?.let { lang ->
            SettingRow(
                SettingEntries.Language,
                value = languageName(lang.current()) ?: stringResource(Res.string.language_phone),
                onClick = { rides.open(Dest.Language) },
            )
            SettingDivider()
        }
        // "Automatic" (null) follows the country of the phone (#15).
        val unitChoices = listOf(null) + Units.entries
        ChoiceSettingRow(
            SettingEntries.Units,
            listOf(stringResource(Res.string.units_auto), Units.KM.symbol, Units.MILES.symbol),
            unitChoices.indexOf(s.units),
        ) { i -> store.editSettings { copy(units = unitChoices[i]) } }
        SettingDivider()
        ChoiceSettingRow(
            SettingEntries.Theme,
            listOf(stringResource(Res.string.theme_system), stringResource(Res.string.theme_light), stringResource(Res.string.theme_dark)),
            ThemeMode.entries.indexOf(s.theme),
        ) { i -> store.editSettings { copy(theme = ThemeMode.entries[i]) } }
        SettingDivider()
        val mapColorChoices = MapColors.entries
        ChoiceSettingRow(
            SettingEntries.MapColors,
            listOf(
                stringResource(Res.string.map_colors_daylight),
                stringResource(Res.string.map_colors_light),
                stringResource(Res.string.map_colors_dark),
            ),
            mapColorChoices.indexOf(s.mapColors).coerceAtLeast(0),
            // One per row: "Follow daylight" is too long for a third of the width in every language.
            columns = 1,
        ) { i -> store.editSettings { copy(mapColors = mapColorChoices[i]) } }
        SettingDivider()
        // Transitions (#463): off here, or with animations removed on the phone.
        SettingRow(
            SettingEntries.ReduceMotion,
            checked = s.reduceMotion,
            onChecked = { v -> store.editSettings { copy(reduceMotion = v) } },
        )
        SettingDivider()
        // The opening animation on a cold start (off here; reduced motion skips it too).
        SettingRow(
            SettingEntries.OpeningAnimation,
            checked = s.openingAnimation,
            onChecked = { v -> store.editSettings { copy(openingAnimation = v) } },
        )
    }
}

/** Groups and sharing: the groups, publishing on Nostr, and in Advanced the group link. */
@Composable
private fun GroupsSettings(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val s = store.data.settings
    if (platform?.roomShare != null) {
        SettingGroup(stringResource(Res.string.groups_title)) {
            // Sharing the position with a ride group outside a ride (#617): off, and always for a time.
            val durations = io.github.nanunic9379.rideplan.live.RoomShareDuration.entries
            val precisions = io.github.nanunic9379.rideplan.live.SharePrecision.entries
            SettingRow(
                SettingEntries.RoomShare,
                checked = s.roomShare,
                onChecked = { v -> store.editSettings { copy(roomShare = v) } },
                options = {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(Res.string.room_share_default_duration), style = MaterialTheme.typography.titleSmall)
                        ChoiceGrid(
                            listOf(Res.string.room_share_30min, Res.string.room_share_1h, Res.string.room_share_tonight).map { stringResource(it) },
                            durations.indexOf(s.roomShareDuration),
                            enabled = s.roomShare,
                        ) { i: Int -> store.editSettings { copy(roomShareDuration = durations[i]) } }
                        Text(stringResource(Res.string.room_share_default_precision), style = MaterialTheme.typography.titleSmall)
                        ChoiceGrid(
                            listOf(Res.string.room_share_exact, Res.string.room_share_city).map { stringResource(it) },
                            precisions.indexOf(s.roomSharePrecision),
                            enabled = s.roomShare,
                        ) { i: Int -> store.editSettings { copy(roomSharePrecision = precisions[i]) } }
                    }
                },
            )
            // Groups on their own, outside any ride (#835): off on a new install; off hides them and stops any sharing.
            SettingDivider()
            SettingRow(
                SettingEntries.Groups,
                checked = s.groupsOn,
                onChecked = { v -> store.editSettings { copy(groupsOn = v) } },
            )
            SettingDivider()
            SettingRow(
                SettingEntries.MemberDetails,
                checked = s.memberDetails,
                onChecked = { v -> store.editSettings { copy(memberDetails = v) } },
            )
            SettingDivider()
            SettingRow(
                SettingEntries.GoThereShares,
                checked = s.goThereSharesWithGroup,
                onChecked = { v -> store.editSettings { copy(goThereSharesWithGroup = v) } },
            )
            SettingDivider()
            SettingRow(
                SettingEntries.RideToYouNotify,
                checked = s.rideToYouNotify,
                onChecked = { v -> store.editSettings { copy(rideToYouNotify = v) } },
            )
            SettingDivider()
            SettingRow(
                SettingEntries.RideToYouTell,
                checked = s.rideToYouTell,
                onChecked = { v -> store.editSettings { copy(rideToYouTell = v) } },
            )
            SettingDivider()
            SettingRow(
                SettingEntries.KeepSharing,
                checked = s.keepSharingAfterNavigation,
                onChecked = { v -> store.editSettings { copy(keepSharingAfterNavigation = v) } },
            )
        }
    }
    platform?.nostr?.let {
        SettingGroup(stringResource(Res.string.nostr_title)) {
            io.github.nanunic9379.rideplan.social.NostrSettingsRow(it, rides)
            SettingDivider()
            SettingRow(
                SettingEntries.OfferExistingGroups,
                checked = s.offerExistingGroups,
                onChecked = { v -> store.editSettings { copy(offerExistingGroups = v) } },
            )
        }
        // Renewing the link of a group the rider organises: off by default; the prompt after a ride is a second switch.
        SettingAdvanced(advancedKeys(SettingsSection.GROUPS)) {
            SettingRow(
                SettingEntries.GroupLink,
                checked = s.groupLinkRenewal,
                onChecked = { v -> store.editSettings { copy(groupLinkRenewal = v) } },
            )
            SettingDivider()
            SettingRow(
                SettingEntries.GroupLinkAsk,
                checked = s.groupLinkAskAfterRide,
                enabled = s.groupLinkRenewal,
                onChecked = { v -> store.editSettings { copy(groupLinkAskAfterRide = v) } },
            )
        }
    }
}

/** Privacy and backup: the nickname, the widgets and shortcuts, the data and privacy page and deleting everything (#896). */
@Composable
private fun PrivacySettings(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val s = store.data.settings
    SettingGroup {
        // The nickname of the profile goes with the rides this rider creates or sends (#847): on, and off sends "Unknown".
        SettingRow(
            SettingEntries.ShareNickname,
            checked = s.shareNickname,
            onChecked = { v -> store.editSettings { copy(shareNickname = v) } },
        )
    }
    if (platform?.homeWidgets != null || platform?.placeShortcuts != null) {
        SettingGroup(stringResource(Res.string.settings_h_widgets)) {
            // Launcher widgets (#643): the summary they read is saved only when this is on; "hide" blanks their values.
            if (platform.homeWidgets != null) {
                SettingRow(
                    SettingEntries.WidgetSummary,
                    checked = s.widgetSummary,
                    onChecked = { v -> store.editSettings { copy(widgetSummary = v) } },
                )
                SettingDivider()
                SettingRow(
                    SettingEntries.WidgetHide,
                    checked = s.widgetHideSensitive,
                    onChecked = { v -> store.editSettings { copy(widgetHideSensitive = v) } },
                )
                SettingDivider()
                SettingRow(
                    SettingEntries.WidgetFuelHints,
                    checked = s.widgetFuelHints,
                    onChecked = { v -> store.editSettings { copy(widgetFuelHints = v) } },
                )
            }
            // Launcher shortcuts to the first saved places (#755): off until turned on, since some launchers index their names.
            if (platform.placeShortcuts != null) {
                if (platform.homeWidgets != null) SettingDivider()
                SettingRow(
                    SettingEntries.LauncherShortcuts,
                    checked = s.launcherShortcuts,
                    onChecked = { v -> store.editSettings { copy(launcherShortcuts = v) } },
                )
            }
        }
    }
    SettingGroup {
        SettingRow(SettingEntries.Privacy, onClick = { rides.open(Dest.Privacy) })
        SettingDivider()
        SettingRow(SettingEntries.DeleteAll, icon = AppIcons.Delete, onClick = { rides.open(Dest.DeleteAll) })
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
        SettingEntries.RawRide,
        checked = keep && leanOn,
        onChecked = { v ->
            if (!v) { raw.delete(); refresh++ }
            onKeep(v)
        },
        enabled = leanOn,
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
    // Space used and status first (#522): one row opens its details, the notes and the clean-up open under "Details".
    var openItem by remember { mutableStateOf<String?>(null) }
    var detailsOpen by remember { mutableStateOf(false) }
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
                    // The status: how much space, and what needs attention.
                    val status = buildList {
                        add(sizeText(item.bytes))
                        if (item.isStale) add(stringResource(Res.string.mapdata_stale))
                        item.updateBytes?.takeIf { it > 0 }?.let { add(stringResource(Res.string.mapdata_update, sizeText(it))) }
                    }.joinToString(" · ")
                    // The rest, one tap away.
                    val more = buildList {
                        if (item.autoBytes > 0) add(stringResource(Res.string.mapdata_auto, sizeText(item.autoBytes)))
                        item.osmDate?.takeIf(String::isNotBlank)?.let { add(stringResource(Res.string.mapdata_date, osmDateText(it))) }
                        if (days > 0) item.lastUsed?.let { used ->
                            add(
                                when {
                                    item.inUse -> stringResource(Res.string.mapdata_cleanup_in_use)
                                    MapRetention.isDue(used, now, days) -> stringResource(Res.string.mapdata_cleanup_due)
                                    else -> pluralStringResource(Res.plurals.mapdata_unused_days, MapRetention.idleDays(used, now), MapRetention.idleDays(used, now))
                                },
                            )
                        }
                    }
                    val details = if (openItem == item.id) (listOf(status) + more).joinToString("\n") else status
                    NavRow(
                        AppIcons.Map,
                        if (item.isCells) io.github.nanunic9379.rideplan.route.cellsLabel(item.area) else regionLabel(item.id),
                        details,
                        onClick = if (item.id == openItem) ({ openItem = null }) else ({ openItem = item.id }),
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
        TextButton(onClick = { detailsOpen = !detailsOpen }, modifier = Modifier.heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.mapdata_details))
        }
        Reveal(detailsOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Road data fetched by itself for rides (#418): how much, and that it does not stay.
                items.sumOf { it.autoBytes }.takeIf { it > 0 }?.let { auto ->
                    Text(stringResource(Res.string.mapdata_auto_note, sizeText(auto)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(stringResource(Res.string.mapdata_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (md != null) CleanupSection(rides, store, items, loaded != null)
            }
        }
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

/**
 * About and updates (#21, #30, #518): the app and its version, the updates, the tour and what is
 * new, then the links (each opens outside the app), then reporting a problem. Well-known entries
 * have no description under them.
 */
@Composable
fun InfoPage(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?, snackbar: SnackbarHostState) {
    val s = store.data.settings
    // The guided tour starts from the basics or straight from "More features".
    var choosingTour by remember { mutableStateOf(false) }
    if (choosingTour) {
        TourChapterDialog(onPick = { chapter -> choosingTour = false; rides.openTour(chapter) }, onDismiss = { choosingTour = false })
    }
    SettingsFocusScope(rides) {
    SubPage(stringResource(Res.string.info_title), onBack = { rides.back() }) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Image(painterResource(Res.drawable.app_logo), contentDescription = null, modifier = Modifier.size(64.dp).clip(Radius.Card))
            Text("RidePlan", style = MaterialTheme.typography.headlineSmall)
            platform?.let {
                Text(
                    if (it.buildNumber > 0) stringResource(Res.string.info_version_build, it.versionName, it.buildNumber) else stringResource(Res.string.info_version, it.versionName),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        platform?.updates?.let { up ->
            UpdatesSection(
                channel = up.channel,
                status = up.status,
                available = up.available,
                installedVersionCode = up.installedVersionCode,
                latestStableVersionCode = up.latestStableVersionCode,
                // A new channel is looked at right away: the result says what happens (a newer build waits, no downgrade).
                onChannel = { to -> up.selectChannel(to); up.check() },
                onCheck = { up.check() },
                autoCheck = s.checkUpdates,
                onAutoCheck = { v -> store.update { it.copy(settings = it.settings.copy(checkUpdates = v)) } },
                backgroundAvailable = platform.backgroundUpdateChecksAvailable,
                background = s.backgroundUpdateChecks,
                onBackground = { v -> store.update { it.copy(settings = it.settings.copy(backgroundUpdateChecks = v)) } },
                lastCheckedMs = up.lastCheckedMs,
                failureDetail = up.failureDetail,
                installedStableName = up.installedStableName,
            )
        }
        platform?.storeUpdates?.let { StoreUpdatesSection(it.open) }
        SettingGroup {
            SettingRow(stringResource(Res.string.tour_open), icon = AppIcons.Explore, onClick = { choosingTour = true })
            platform?.whatsNew?.takeIf { it.canOpenLatest }?.let { whatsNew ->
                SettingDivider()
                SettingRow(stringResource(Res.string.whats_new_open), icon = AppIcons.Star, onClick = whatsNew::openLatest)
            }
        }
        val open = platform?.openUrl
        SettingGroup {
            LinkRow(BrandIcons.Instagram, stringResource(Res.string.info_instagram), open?.let { { it(Links.INSTAGRAM) } })
            SettingDivider()
            LinkRow(BrandIcons.Facebook, stringResource(Res.string.info_facebook), open?.let { { it(Links.FACEBOOK) } })
            SettingDivider()
            LinkRow(AppIcons.Code, stringResource(Res.string.info_source), open?.let { { it(Links.SOURCE) } }, tinted = true)
            SettingDivider()
            SettingRow(stringResource(Res.string.info_licences), icon = AppIcons.Document, onClick = { rides.open(Dest.Licences) })
            SettingDivider()
            LinkRow(AppIcons.Shield, stringResource(Res.string.info_privacy), open?.let { { it(Links.PRIVACY) } }, tinted = true)
            SettingDivider()
            LinkRow(AppIcons.Coffee, stringResource(Res.string.info_coffee), open?.let { { it(Links.COFFEE) } }, tinted = true)
        }
        val report = platform?.reportProblem
        val crash = platform?.crashReport
        if (report != null) {
            SettingGroup {
                SettingRow(
                    stringResource(Res.string.info_report),
                    icon = AppIcons.Mail,
                    onClick = { platform?.let { p -> report(ProblemReport.subject(p.versionName), ProblemReport.body(p.versionName, p.deviceInfo)) } },
                )
            }
        }
        // The crash report switches are rarely changed: collapsed under Advanced (#896).
        if (crash != null) {
            SettingAdvanced(advancedKeys(SettingsSection.ABOUT)) {
                SettingRow(
                    SettingEntries.CrashReports,
                    icon = AppIcons.Warning,
                    checked = crash.enabled,
                    onChecked = { crash.switchTo(it) },
                )
                if (crash.pending) {
                    SettingDivider()
                    SettingRow(stringResource(Res.string.crash_report_share_row), icon = AppIcons.Mail, onClick = { crash.share() })
                }
            }
        }
    }
    }
}

/**
 * A link that opens outside the app: its icon (a brand's own colours unless [tinted]), the name,
 * and the "opens outside" mark at the end.
 */
@Composable
private fun LinkRow(icon: ImageVector, title: String, onClick: (() -> Unit)?, tinted: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tinted) RowIcon(icon) else Image(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(AppIcons.OpenExternal, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** "6% slower", "4% faster" or "like the map": the shown value of the rider pace row (#819). */
@Composable
private fun pacePercentText(percent: Int): String = when {
    percent > 0 -> stringResource(Res.string.rider_pace_slower, percent)
    percent < 0 -> stringResource(Res.string.rider_pace_faster, -percent)
    else -> stringResource(Res.string.rider_pace_same)
}
