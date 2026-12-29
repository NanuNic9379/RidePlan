package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.resources.auto_ride_keep_route
import io.github.nanunic9379.rideplan.resources.auto_ride_keep_route_text
import io.github.nanunic9379.rideplan.resources.auto_ride_recognise
import io.github.nanunic9379.rideplan.resources.auto_ride_recognise_text
import io.github.nanunic9379.rideplan.resources.odometer_count
import io.github.nanunic9379.rideplan.resources.odometer_count_text
import io.github.nanunic9379.rideplan.resources.settings_syn_odometer
import io.github.nanunic9379.rideplan.resources.track_sessions_title
import io.github.nanunic9379.rideplan.resources.mnt_notifications_title
import io.github.nanunic9379.rideplan.resources.mnt_notifications_text
import io.github.nanunic9379.rideplan.resources.settings_syn_maintenance
import io.github.nanunic9379.rideplan.resources.bh_title
import io.github.nanunic9379.rideplan.resources.bike_models_help
import io.github.nanunic9379.rideplan.resources.bike_models_switch
import io.github.nanunic9379.rideplan.resources.settings_syn_bike_models
import io.github.nanunic9379.rideplan.resources.bh_setting_text
import io.github.nanunic9379.rideplan.resources.settings_syn_bike_history
import io.github.nanunic9379.rideplan.resources.bike_fuel_estimate
import io.github.nanunic9379.rideplan.resources.bike_fuel_estimate_text
import io.github.nanunic9379.rideplan.resources.settings_syn_bike_fuel
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve_widget
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve_widget_text
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve_notice
import io.github.nanunic9379.rideplan.resources.bike_fuel_reserve_notice_text
import io.github.nanunic9379.rideplan.resources.voice_button_title
import io.github.nanunic9379.rideplan.resources.settings_syn_voice_headset
import io.github.nanunic9379.rideplan.resources.voice_models_title
import io.github.nanunic9379.rideplan.resources.voice_model_note
import io.github.nanunic9379.rideplan.resources.now_playing_position_reset
import io.github.nanunic9379.rideplan.resources.layers_photo_hint
import io.github.nanunic9379.rideplan.resources.layers_offline_notice
import io.github.nanunic9379.rideplan.resources.layers_ask_location
import io.github.nanunic9379.rideplan.resources.settings_syn_map_notices
import io.github.nanunic9379.rideplan.resources.friend_speeds_switch
import io.github.nanunic9379.rideplan.resources.friend_warnings_switch
import io.github.nanunic9379.rideplan.resources.friend_warnings_moving_switch
import io.github.nanunic9379.rideplan.resources.friend_warnings_voice_switch
import io.github.nanunic9379.rideplan.resources.detour_switch
import io.github.nanunic9379.rideplan.resources.follow_switch
import io.github.nanunic9379.rideplan.resources.nearby_switch
import io.github.nanunic9379.rideplan.resources.settings_syn_group_menu
import io.github.nanunic9379.rideplan.resources.wipe_open
import io.github.nanunic9379.rideplan.resources.settings_syn_delete_all
import io.github.nanunic9379.rideplan.resources.crash_report_switch
import io.github.nanunic9379.rideplan.resources.crash_report_switch_text
import io.github.nanunic9379.rideplan.resources.settings_syn_crash
import io.github.nanunic9379.rideplan.resources.settings_syn_ztl
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.showRidingTrends
import io.github.nanunic9379.rideplan.resources.rider_pace_switch
import io.github.nanunic9379.rideplan.resources.day_by_day_switch
import io.github.nanunic9379.rideplan.resources.day_by_day_help
import io.github.nanunic9379.rideplan.resources.settings_syn_day_by_day
import io.github.nanunic9379.rideplan.resources.rider_pace_help
import io.github.nanunic9379.rideplan.resources.settings_syn_rider_pace
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.auto_data_text
import io.github.nanunic9379.rideplan.resources.group_link_ask_help
import io.github.nanunic9379.rideplan.resources.group_offer_existing_help
import io.github.nanunic9379.rideplan.resources.group_offer_existing_title
import io.github.nanunic9379.rideplan.resources.settings_syn_group_offer_existing
import io.github.nanunic9379.rideplan.resources.group_link_ask_title
import io.github.nanunic9379.rideplan.resources.group_link_setting_help
import io.github.nanunic9379.rideplan.resources.groups_setting_help
import io.github.nanunic9379.rideplan.resources.groups_setting_title
import io.github.nanunic9379.rideplan.resources.go_there_shares_help
import io.github.nanunic9379.rideplan.resources.go_there_shares_title
import io.github.nanunic9379.rideplan.resources.settings_syn_go_there_shares
import io.github.nanunic9379.rideplan.resources.member_details_setting_help
import io.github.nanunic9379.rideplan.resources.member_details_setting_title
import io.github.nanunic9379.rideplan.resources.settings_syn_member_details
import io.github.nanunic9379.rideplan.resources.ride_to_you_notify_help
import io.github.nanunic9379.rideplan.resources.ride_to_you_notify_title
import io.github.nanunic9379.rideplan.resources.ride_to_you_tell_help
import io.github.nanunic9379.rideplan.resources.keep_sharing_title
import io.github.nanunic9379.rideplan.resources.keep_sharing_help
import io.github.nanunic9379.rideplan.resources.settings_syn_keep_sharing
import io.github.nanunic9379.rideplan.resources.ride_to_you_tell_title
import io.github.nanunic9379.rideplan.resources.settings_syn_ride_to_you_notify
import io.github.nanunic9379.rideplan.resources.settings_syn_ride_to_you_tell
import io.github.nanunic9379.rideplan.resources.settings_syn_groups
import io.github.nanunic9379.rideplan.resources.group_link_setting_title
import io.github.nanunic9379.rideplan.resources.settings_syn_group_link
import io.github.nanunic9379.rideplan.resources.settings_syn_group_link_ask
import io.github.nanunic9379.rideplan.resources.average_speed_warning_note
import io.github.nanunic9379.rideplan.resources.road_reports_title
import io.github.nanunic9379.rideplan.resources.ride_maint_note
import io.github.nanunic9379.rideplan.resources.ride_maint_title
import io.github.nanunic9379.rideplan.resources.road_reports_note
import io.github.nanunic9379.rideplan.resources.road_reports_voice_title
import io.github.nanunic9379.rideplan.resources.road_reports_voice_note
import io.github.nanunic9379.rideplan.resources.settings_syn_road_reports
import io.github.nanunic9379.rideplan.resources.average_speed_warning_title
import io.github.nanunic9379.rideplan.resources.settings_syn_average_speed
import io.github.nanunic9379.rideplan.resources.auto_data_title
import io.github.nanunic9379.rideplan.resources.auto_next_stop_text
import io.github.nanunic9379.rideplan.resources.auto_next_stop_title
import io.github.nanunic9379.rideplan.resources.auto_recenter_text
import io.github.nanunic9379.rideplan.resources.auto_recenter_title
import io.github.nanunic9379.rideplan.resources.auto_ride_body
import io.github.nanunic9379.rideplan.resources.auto_ride_title
import io.github.nanunic9379.rideplan.resources.background_data_text
import io.github.nanunic9379.rideplan.resources.defer_details_text
import io.github.nanunic9379.rideplan.resources.defer_details_wifi_text
import io.github.nanunic9379.rideplan.resources.defer_details_wifi_title
import io.github.nanunic9379.rideplan.resources.defer_details_title
import io.github.nanunic9379.rideplan.resources.lazy_pieces_title
import io.github.nanunic9379.rideplan.resources.lazy_pieces_text
import io.github.nanunic9379.rideplan.resources.settings_syn_lazy_pieces
import io.github.nanunic9379.rideplan.resources.free_ridden_title
import io.github.nanunic9379.rideplan.resources.free_ridden_text
import io.github.nanunic9379.rideplan.resources.settings_syn_free_ridden
import io.github.nanunic9379.rideplan.resources.settings_syn_elevation
import io.github.nanunic9379.rideplan.resources.elevation_text_text
import io.github.nanunic9379.rideplan.resources.elevation_text_title
import io.github.nanunic9379.rideplan.resources.elevation_show_text
import io.github.nanunic9379.rideplan.resources.elevation_show_title
import io.github.nanunic9379.rideplan.resources.elevation_download_text
import io.github.nanunic9379.rideplan.resources.elevation_download_title
import io.github.nanunic9379.rideplan.resources.settings_syn_defer_details
import io.github.nanunic9379.rideplan.resources.settings_syn_defer_details_wifi
import io.github.nanunic9379.rideplan.resources.background_data_title
import io.github.nanunic9379.rideplan.resources.battery_saver_note
import io.github.nanunic9379.rideplan.resources.battery_saver_title
import io.github.nanunic9379.rideplan.resources.break_reminder_note
import io.github.nanunic9379.rideplan.resources.break_reminder_title
import io.github.nanunic9379.rideplan.resources.emergency_title
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_note
import io.github.nanunic9379.rideplan.resources.hairpin_warnings_title
import io.github.nanunic9379.rideplan.resources.language_title
import io.github.nanunic9379.rideplan.resources.lean_settings_text
import io.github.nanunic9379.rideplan.resources.lean_settings_toggle
import io.github.nanunic9379.rideplan.resources.loop_switch
import io.github.nanunic9379.rideplan.resources.loop_switch_help
import io.github.nanunic9379.rideplan.resources.map_colors_note
import io.github.nanunic9379.rideplan.resources.map_colors_title
import io.github.nanunic9379.rideplan.resources.mapdata_title
import io.github.nanunic9379.rideplan.resources.nostr_title
import io.github.nanunic9379.rideplan.resources.now_playing_text
import io.github.nanunic9379.rideplan.resources.now_playing_title
import io.github.nanunic9379.rideplan.resources.photo_spots_manage
import io.github.nanunic9379.rideplan.resources.pip_text
import io.github.nanunic9379.rideplan.resources.pip_title
import io.github.nanunic9379.rideplan.resources.place_details_online_help
import io.github.nanunic9379.rideplan.resources.place_online_switch
import io.github.nanunic9379.rideplan.resources.settings_syn_place_details
import io.github.nanunic9379.rideplan.resources.share_many_help
import io.github.nanunic9379.rideplan.resources.share_many_switch
import io.github.nanunic9379.rideplan.resources.settings_syn_share_many
import io.github.nanunic9379.rideplan.resources.external_links_help
import io.github.nanunic9379.rideplan.resources.external_links_switch
import io.github.nanunic9379.rideplan.resources.settings_syn_external_links
import io.github.nanunic9379.rideplan.resources.place_search_online_help
import io.github.nanunic9379.rideplan.resources.place_search_online_switch
import io.github.nanunic9379.rideplan.resources.cheap_fuel_help
import io.github.nanunic9379.rideplan.resources.ride_plan_days_help
import io.github.nanunic9379.rideplan.resources.ride_plan_days_switch
import io.github.nanunic9379.rideplan.resources.ride_plan_fuel_help
import io.github.nanunic9379.rideplan.resources.ride_plan_fuel_switch
import io.github.nanunic9379.rideplan.resources.ride_plan_stations_help
import io.github.nanunic9379.rideplan.resources.ride_plan_stations_switch
import io.github.nanunic9379.rideplan.resources.settings_syn_ride_plan
import io.github.nanunic9379.rideplan.resources.cheap_fuel_switch
import io.github.nanunic9379.rideplan.resources.prices_auto_help
import io.github.nanunic9379.rideplan.resources.prices_auto_switch
import io.github.nanunic9379.rideplan.resources.privacy_title
import io.github.nanunic9379.rideplan.resources.road_data_help
import io.github.nanunic9379.rideplan.resources.road_data_title
import io.github.nanunic9379.rideplan.resources.settings_syn_road_data
import io.github.nanunic9379.rideplan.resources.raw_ride_text
import io.github.nanunic9379.rideplan.resources.raw_ride_toggle
import io.github.nanunic9379.rideplan.resources.reduce_motion_text
import io.github.nanunic9379.rideplan.resources.reduce_motion_title
import io.github.nanunic9379.rideplan.resources.opening_animation_text
import io.github.nanunic9379.rideplan.resources.opening_animation_title
import io.github.nanunic9379.rideplan.resources.settings_syn_opening_animation
import io.github.nanunic9379.rideplan.resources.report_settings_note
import io.github.nanunic9379.rideplan.resources.report_settings_title
import io.github.nanunic9379.rideplan.resources.old_route_help
import io.github.nanunic9379.rideplan.resources.old_route_switch
import io.github.nanunic9379.rideplan.resources.route_diff_help
import io.github.nanunic9379.rideplan.resources.rides_filters_switch
import io.github.nanunic9379.rideplan.resources.rides_filters_help
import io.github.nanunic9379.rideplan.resources.settings_syn_rides_filters
import io.github.nanunic9379.rideplan.resources.route_diff_switch
import io.github.nanunic9379.rideplan.resources.settings_syn_auto_data
import io.github.nanunic9379.rideplan.resources.next_stop_wait_text
import io.github.nanunic9379.rideplan.resources.next_stop_wait_title
import io.github.nanunic9379.rideplan.resources.settings_syn_auto_next_stop
import io.github.nanunic9379.rideplan.resources.settings_syn_auto_recenter
import io.github.nanunic9379.rideplan.resources.settings_syn_auto_ride
import io.github.nanunic9379.rideplan.resources.settings_syn_background_data
import io.github.nanunic9379.rideplan.resources.settings_syn_battery_saver
import io.github.nanunic9379.rideplan.resources.settings_syn_break_reminder
import io.github.nanunic9379.rideplan.resources.settings_syn_emergency
import io.github.nanunic9379.rideplan.resources.settings_syn_hairpin
import io.github.nanunic9379.rideplan.resources.settings_syn_language
import io.github.nanunic9379.rideplan.resources.settings_syn_lean
import io.github.nanunic9379.rideplan.resources.settings_syn_loop
import io.github.nanunic9379.rideplan.resources.settings_syn_map_colors
import io.github.nanunic9379.rideplan.resources.settings_syn_mapdata
import io.github.nanunic9379.rideplan.resources.settings_syn_moderation
import io.github.nanunic9379.rideplan.resources.settings_syn_nostr
import io.github.nanunic9379.rideplan.resources.moderation_title
import io.github.nanunic9379.rideplan.resources.settings_syn_now_playing
import io.github.nanunic9379.rideplan.resources.settings_syn_photo_spots
import io.github.nanunic9379.rideplan.resources.settings_syn_pip
import io.github.nanunic9379.rideplan.resources.settings_syn_room_share
import io.github.nanunic9379.rideplan.resources.settings_syn_launcher_shortcuts
import io.github.nanunic9379.rideplan.resources.settings_syn_share_nickname
import io.github.nanunic9379.rideplan.resources.share_nickname_text
import io.github.nanunic9379.rideplan.resources.share_nickname_title
import io.github.nanunic9379.rideplan.resources.launcher_shortcuts_text
import io.github.nanunic9379.rideplan.resources.launcher_shortcuts_title
import io.github.nanunic9379.rideplan.resources.settings_syn_widget_fuel_hints
import io.github.nanunic9379.rideplan.resources.settings_syn_widget_hide
import io.github.nanunic9379.rideplan.resources.settings_syn_widget_summary
import io.github.nanunic9379.rideplan.resources.room_share_setting_help
import io.github.nanunic9379.rideplan.resources.room_share_setting_title
import io.github.nanunic9379.rideplan.resources.settings_syn_place_search
import io.github.nanunic9379.rideplan.resources.settings_syn_cheap_fuel
import io.github.nanunic9379.rideplan.resources.settings_syn_prices
import io.github.nanunic9379.rideplan.resources.settings_syn_privacy
import io.github.nanunic9379.rideplan.resources.settings_syn_raw_ride
import io.github.nanunic9379.rideplan.resources.settings_syn_reduce_motion
import io.github.nanunic9379.rideplan.resources.settings_syn_ride_display
import io.github.nanunic9379.rideplan.resources.ride_display_note
import io.github.nanunic9379.rideplan.resources.ride_display_title
import io.github.nanunic9379.rideplan.resources.settings_syn_report
import io.github.nanunic9379.rideplan.resources.settings_syn_old_route
import io.github.nanunic9379.rideplan.resources.settings_syn_route_diff
import io.github.nanunic9379.rideplan.resources.settings_syn_sheet_roads
import io.github.nanunic9379.rideplan.resources.settings_syn_sunset
import io.github.nanunic9379.rideplan.resources.settings_syn_theme
import io.github.nanunic9379.rideplan.resources.settings_syn_toll
import io.github.nanunic9379.rideplan.resources.settings_syn_track_mode
import io.github.nanunic9379.rideplan.resources.settings_syn_trends
import io.github.nanunic9379.rideplan.resources.settings_syn_units
import io.github.nanunic9379.rideplan.resources.settings_syn_voice
import io.github.nanunic9379.rideplan.resources.settings_syn_weather
import io.github.nanunic9379.rideplan.resources.settings_syn_wifi_only
import io.github.nanunic9379.rideplan.resources.sheet_roads_help
import io.github.nanunic9379.rideplan.resources.sheet_roads_switch
import io.github.nanunic9379.rideplan.resources.shorter_variant_help
import io.github.nanunic9379.rideplan.resources.shorter_variant_switch
import io.github.nanunic9379.rideplan.resources.settings_syn_shorter_variant
import io.github.nanunic9379.rideplan.resources.sunset_help
import io.github.nanunic9379.rideplan.resources.sunset_switch
import io.github.nanunic9379.rideplan.resources.theme_note
import io.github.nanunic9379.rideplan.resources.theme_title
import io.github.nanunic9379.rideplan.resources.toll_estimate_help
import io.github.nanunic9379.rideplan.resources.toll_estimate_switch
import io.github.nanunic9379.rideplan.resources.track_mode_switch_sub
import io.github.nanunic9379.rideplan.resources.track_mode_title
import io.github.nanunic9379.rideplan.resources.ride_layout_entry_note
import io.github.nanunic9379.rideplan.resources.ride_layout_syn
import io.github.nanunic9379.rideplan.resources.ride_layout_title
import io.github.nanunic9379.rideplan.resources.trends_switch
import io.github.nanunic9379.rideplan.resources.trends_switch_text
import io.github.nanunic9379.rideplan.resources.units_note
import io.github.nanunic9379.rideplan.resources.units_title
import io.github.nanunic9379.rideplan.resources.voice_commands_text
import io.github.nanunic9379.rideplan.resources.voice_commands_title
import io.github.nanunic9379.rideplan.resources.weather_help
import io.github.nanunic9379.rideplan.resources.weather_switch
import io.github.nanunic9379.rideplan.resources.wifi_only
import io.github.nanunic9379.rideplan.resources.wifi_only_text
import io.github.nanunic9379.rideplan.resources.widget_fuel_hints_text
import io.github.nanunic9379.rideplan.resources.widget_fuel_hints_title
import io.github.nanunic9379.rideplan.resources.widget_hide_text
import io.github.nanunic9379.rideplan.resources.widget_hide_title
import io.github.nanunic9379.rideplan.resources.widget_summary_text
import io.github.nanunic9379.rideplan.resources.widget_summary_title
import io.github.nanunic9379.rideplan.resources.ztl_set_avoid
import io.github.nanunic9379.rideplan.resources.ztl_set_avoid_sub
import io.github.nanunic9379.rideplan.resources.ztl_set_lez
import io.github.nanunic9379.rideplan.resources.ztl_set_lez_sub
import io.github.nanunic9379.rideplan.resources.ztl_set_map
import io.github.nanunic9379.rideplan.resources.ztl_set_map_sub
import io.github.nanunic9379.rideplan.resources.ztl_set_plan
import io.github.nanunic9379.rideplan.resources.ztl_set_plan_sub
import io.github.nanunic9379.rideplan.resources.ztl_trust_lead
import io.github.nanunic9379.rideplan.resources.ztl_trust_title
import io.github.nanunic9379.rideplan.resources.ztl_warning_note
import io.github.nanunic9379.rideplan.resources.ztl_warning_title
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.SettingsSection
import org.jetbrains.compose.resources.StringResource
import io.github.nanunic9379.rideplan.resources.cold_help
import io.github.nanunic9379.rideplan.resources.cold_switch
import io.github.nanunic9379.rideplan.resources.ride_hints_help
import io.github.nanunic9379.rideplan.resources.ride_hints_switch
import io.github.nanunic9379.rideplan.resources.ride_hints_voice_help
import io.github.nanunic9379.rideplan.resources.ride_hints_voice_switch
import io.github.nanunic9379.rideplan.resources.settings_syn_cold
import io.github.nanunic9379.rideplan.resources.settings_syn_ride_hints

/** A switch that the search results can flip without opening the page (#559). */
class SettingToggle(val read: (AppSettings) -> Boolean, val write: (AppSettings, Boolean) -> AppSettings)

/**
 * One row of the settings, as data (#559): the pages draw their rows from it (title and help come
 * from here) and the search indexes it, so a setting added here is searchable and the two cannot
 * drift apart.
 *
 * - [toggle] set: a plain switch the results can flip. Switches with side effects (a dialog, a
 *   running session to end) have none and open their page instead.
 * - [page] set: the page of the row itself (Emergency, Map data...); null: the row sits on the
 *   page of its [section], which scrolls to it.
 * - [available]: false where the phone does not offer the setting, so it is not found either.
 * - [advanced]: the row sits in the collapsed "Advanced" group of its page (#896); the search says
 *   "Page › Advanced" and the page opens the group before scrolling to the row.
 * - [scrollTo]: the key of the row to scroll to when the setting itself is no row of its own, but an
 *   option in the sheet of another row (headset button, music bubble position...).
 */
class SettingEntry(
    val key: String,
    val section: SettingsSection,
    val title: StringResource,
    val help: StringResource? = null,
    val synonyms: StringResource? = null,
    val toggle: SettingToggle? = null,
    val page: Dest? = null,
    val advanced: Boolean = false,
    val scrollTo: String? = null,
    val available: (PlatformActions?) -> Boolean = { true },
)

private fun switchOf(read: (AppSettings) -> Boolean, write: AppSettings.(Boolean) -> AppSettings) = SettingToggle(read) { s, v -> s.write(v) }

/** Every row of the settings pages that can be found by search, in the order the pages show them. */
object SettingEntries {
    val AutoRide = SettingEntry("auto_ride", SettingsSection.RIDES, Res.string.auto_ride_title, Res.string.auto_ride_body, Res.string.settings_syn_auto_ride) { it?.rideDetection != null }
    val Emergency = SettingEntry("emergency", SettingsSection.RIDING, Res.string.emergency_title, null, Res.string.settings_syn_emergency, page = Dest.Emergency)
    val BreakReminder = SettingEntry("break_reminder", SettingsSection.RIDING, Res.string.break_reminder_title, Res.string.break_reminder_note, Res.string.settings_syn_break_reminder)
    val Hairpin = SettingEntry("hairpin", SettingsSection.RIDING, Res.string.hairpin_warnings_title, Res.string.hairpin_warnings_note, Res.string.settings_syn_hairpin)
    val Ztl = SettingEntry("ztl", SettingsSection.MAPS, Res.string.ztl_warning_title, Res.string.ztl_warning_note, Res.string.settings_syn_ztl)
    val ZtlMap = SettingEntry(
        "ztl_map", SettingsSection.MAPS, Res.string.ztl_set_map, Res.string.ztl_set_map_sub, Res.string.settings_syn_ztl,
        toggle = switchOf({ it.ztlOnMap }) { copy(ztlOnMap = it) },
    )
    val ZtlPlanning = SettingEntry(
        "ztl_planning", SettingsSection.MAPS, Res.string.ztl_set_plan, Res.string.ztl_set_plan_sub, Res.string.settings_syn_ztl,
        toggle = switchOf({ it.ztlPlanning }) { copy(ztlPlanning = it) },
    )
    val ZtlAvoid = SettingEntry("ztl_avoid", SettingsSection.MAPS, Res.string.ztl_set_avoid, Res.string.ztl_set_avoid_sub, Res.string.settings_syn_ztl)
    val ZtlLez = SettingEntry(
        "ztl_lez", SettingsSection.MAPS, Res.string.ztl_set_lez, Res.string.ztl_set_lez_sub, Res.string.settings_syn_ztl,
        toggle = switchOf({ it.lezOnMap }) { copy(lezOnMap = it) },
    )
    val ZtlTrust = SettingEntry("ztl_trust", SettingsSection.MAPS, Res.string.ztl_trust_title, Res.string.ztl_trust_lead, Res.string.settings_syn_ztl)
    val AverageSpeed = SettingEntry(
        "average_speed", SettingsSection.RIDING, Res.string.average_speed_warning_title, Res.string.average_speed_warning_note, Res.string.settings_syn_average_speed,
        toggle = switchOf({ it.averageSpeedWarnings }) { copy(averageSpeedWarnings = it) },
    )
    val RoadReports = SettingEntry(
        "road_reports", SettingsSection.RIDING, Res.string.road_reports_title, Res.string.road_reports_note, Res.string.settings_syn_road_reports,
        toggle = switchOf({ it.roadConditionReports }) { copy(roadConditionReports = it) },
    )
    val RoadReportsVoice = SettingEntry(
        "road_reports_voice", SettingsSection.RIDING, Res.string.road_reports_voice_title, Res.string.road_reports_voice_note,
        toggle = switchOf({ it.roadConditionVoice }) { copy(roadConditionVoice = it) },
        advanced = true,
    )
    val RoadReportData = SettingEntry(
        "road_report_data", SettingsSection.RIDING, Res.string.road_data_title, Res.string.road_data_help, Res.string.settings_syn_road_data,
        page = Dest.RoadReportData,
        advanced = true,
    )
    val TrackMode = SettingEntry("track_mode", SettingsSection.RIDES, Res.string.track_mode_title, Res.string.track_mode_switch_sub, Res.string.settings_syn_track_mode)
    val AutoRecenter = SettingEntry(
        "auto_recenter", SettingsSection.RIDING, Res.string.auto_recenter_title, Res.string.auto_recenter_text, Res.string.settings_syn_auto_recenter,
        toggle = switchOf({ it.autoRecenter }) { copy(autoRecenter = it) },
    )
    val AutoNextStop = SettingEntry(
        "auto_next_stop", SettingsSection.RIDING, Res.string.auto_next_stop_title, Res.string.auto_next_stop_text, Res.string.settings_syn_auto_next_stop,
        toggle = switchOf({ it.autoNextStop }) { copy(autoNextStop = it) },
    )
    val NextStopWait = SettingEntry(
        "next_stop_wait", SettingsSection.RIDING, Res.string.next_stop_wait_title, Res.string.next_stop_wait_text, Res.string.settings_syn_auto_next_stop,
    )
    val BatterySaver = SettingEntry("battery_saver", SettingsSection.RIDING, Res.string.battery_saver_title, Res.string.battery_saver_note, Res.string.settings_syn_battery_saver)
    val Pip = SettingEntry(
        "pip", SettingsSection.RIDING, Res.string.pip_title, Res.string.pip_text, Res.string.settings_syn_pip,
        toggle = switchOf({ it.pictureInPicture }) { copy(pictureInPicture = it) },
        available = { it?.pictureInPictureAvailable == true },
        advanced = true,
    )
    val RideDisplay = SettingEntry(
        "ride_display", SettingsSection.RIDING, Res.string.ride_display_title, Res.string.ride_display_note, Res.string.settings_syn_ride_display,
    )
    val RideMaintenance = SettingEntry(
        "ride_maintenance", SettingsSection.RIDING, Res.string.ride_maint_title, Res.string.ride_maint_note,
        toggle = switchOf({ it.maintenanceOnRideDisplay }) { copy(maintenanceOnRideDisplay = it) },
    )
    val RideLayouts = SettingEntry(
        "ride_layouts", SettingsSection.RIDING, Res.string.ride_layout_title, Res.string.ride_layout_entry_note, Res.string.ride_layout_syn,
        page = Dest.RideLayouts,
        advanced = true,
    )
    val Voice = SettingEntry("voice", SettingsSection.RIDING, Res.string.voice_commands_title, Res.string.voice_commands_text, Res.string.settings_syn_voice) { it != null }
    val NowPlaying = SettingEntry("now_playing", SettingsSection.RIDING, Res.string.now_playing_title, Res.string.now_playing_text, Res.string.settings_syn_now_playing) { it?.mediaAccess != null }

    val Loop = SettingEntry(
        "loop", SettingsSection.PLANNING, Res.string.loop_switch, Res.string.loop_switch_help, Res.string.settings_syn_loop,
        toggle = switchOf({ it.loopRides }) { copy(loopRides = it) },
    )
    val PlaceSearch = SettingEntry(
        "place_search", SettingsSection.PLANNING, Res.string.place_search_online_switch, Res.string.place_search_online_help, Res.string.settings_syn_place_search,
        toggle = switchOf({ it.onlinePlaceSearch }) { copy(onlinePlaceSearch = it) },
        advanced = true,
    )
    val PlaceDetails = SettingEntry(
        "place_details", SettingsSection.PLANNING, Res.string.place_online_switch, Res.string.place_details_online_help, Res.string.settings_syn_place_details,
        toggle = switchOf({ it.placeDetailsOnline }) { copy(placeDetailsOnline = it) },
        advanced = true,
    )
    val ExternalLinks = SettingEntry(
        "external_links", SettingsSection.PLANNING, Res.string.external_links_switch, Res.string.external_links_help, Res.string.settings_syn_external_links,
        toggle = switchOf({ it.openExternalLinks }) { copy(openExternalLinks = it) },
        advanced = true,
    )
    val ShareMany = SettingEntry(
        "share_many", SettingsSection.PLANNING, Res.string.share_many_switch, Res.string.share_many_help, Res.string.settings_syn_share_many,
        toggle = switchOf({ it.shareMany }) { copy(shareMany = it) },
    )
    val Weather = SettingEntry(
        "weather", SettingsSection.PLANNING, Res.string.weather_switch, Res.string.weather_help, Res.string.settings_syn_weather,
        toggle = switchOf({ it.weatherForecast }) { copy(weatherForecast = it) },
    )
    val Sunset = SettingEntry(
        "sunset", SettingsSection.PLANNING, Res.string.sunset_switch, Res.string.sunset_help, Res.string.settings_syn_sunset,
        toggle = switchOf({ it.sunsetWarnings }) { copy(sunsetWarnings = it) },
    )
    val ShorterVariant = SettingEntry(
        "shorter_variant", SettingsSection.PLANNING, Res.string.shorter_variant_switch, Res.string.shorter_variant_help, Res.string.settings_syn_shorter_variant,
        toggle = switchOf({ it.shorterVariant }) { copy(shorterVariant = it) },
        advanced = true,
    )
    val Cold = SettingEntry(
        "cold", SettingsSection.PLANNING, Res.string.cold_switch, Res.string.cold_help, Res.string.settings_syn_cold,
        toggle = switchOf({ it.coldWarnings }) { copy(coldWarnings = it) },
    )
    val RiderPace = SettingEntry(
        "rider_pace", SettingsSection.PLANNING, Res.string.rider_pace_switch, Res.string.rider_pace_help, Res.string.settings_syn_rider_pace,
        toggle = switchOf({ it.riderPace }) { copy(riderPace = it) },
    )
    val DayByDay = SettingEntry(
        "day_by_day", SettingsSection.PLANNING, Res.string.day_by_day_switch, Res.string.day_by_day_help, Res.string.settings_syn_day_by_day,
        toggle = switchOf({ it.dayByDay }) { copy(dayByDay = it) },
    )
    val RideHints = SettingEntry(
        "ride_hints", SettingsSection.PLANNING, Res.string.ride_hints_switch, Res.string.ride_hints_help, Res.string.settings_syn_ride_hints,
        toggle = switchOf({ it.rideHints }) { copy(rideHints = it) },
    )
    val RideHintsVoice = SettingEntry(
        "ride_hints_voice", SettingsSection.PLANNING, Res.string.ride_hints_voice_switch, Res.string.ride_hints_voice_help, Res.string.settings_syn_ride_hints,
        toggle = switchOf({ it.rideHintsVoice }) { copy(rideHintsVoice = it) },
    )
    val Toll = SettingEntry(
        "toll", SettingsSection.PLANNING, Res.string.toll_estimate_switch, Res.string.toll_estimate_help, Res.string.settings_syn_toll,
        toggle = switchOf({ it.tollEstimate }) { copy(tollEstimate = it) },
    )
    val Prices = SettingEntry(
        "prices", SettingsSection.PLANNING, Res.string.prices_auto_switch, Res.string.prices_auto_help, Res.string.settings_syn_prices,
        toggle = switchOf({ it.autoPrices }) { copy(autoPrices = it) },
    )
    val CheapFuel = SettingEntry(
        "cheap_fuel", SettingsSection.PLANNING, Res.string.cheap_fuel_switch, Res.string.cheap_fuel_help, Res.string.settings_syn_cheap_fuel,
        toggle = switchOf({ it.cheapFuel }) { copy(cheapFuel = it) },
    )
    val SuggestDays = SettingEntry(
        "suggest_days", SettingsSection.PLANNING, Res.string.ride_plan_days_switch, Res.string.ride_plan_days_help, Res.string.settings_syn_ride_plan,
        toggle = switchOf({ it.suggestSplit }) { copy(suggestSplit = it) },
    )
    val SuggestFuelStops = SettingEntry(
        "suggest_fuel_stops", SettingsSection.PLANNING, Res.string.ride_plan_fuel_switch, Res.string.ride_plan_fuel_help, Res.string.settings_syn_ride_plan,
        toggle = switchOf({ it.suggestFuelStops }) { copy(suggestFuelStops = it) },
    )
    val ShowAllStations = SettingEntry(
        "show_all_stations", SettingsSection.PLANNING, Res.string.ride_plan_stations_switch, Res.string.ride_plan_stations_help, Res.string.settings_syn_ride_plan,
        toggle = switchOf({ it.showAllStations }) { copy(showAllStations = it) },
        advanced = true,
    )
    val SheetRoads = SettingEntry(
        "sheet_roads", SettingsSection.PLANNING, Res.string.sheet_roads_switch, Res.string.sheet_roads_help, Res.string.settings_syn_sheet_roads,
        toggle = switchOf({ it.roadMixOnSheet }) { copy(roadMixOnSheet = it) },
    )
    val OldRoute = SettingEntry(
        "old_route", SettingsSection.PLANNING, Res.string.old_route_switch, Res.string.old_route_help, Res.string.settings_syn_old_route,
        toggle = switchOf({ it.showOldRoute }) { copy(showOldRoute = it) },
        advanced = true,
    )
    val RouteDiff = SettingEntry(
        "route_diff", SettingsSection.PLANNING, Res.string.route_diff_switch, Res.string.route_diff_help, Res.string.settings_syn_route_diff,
        toggle = switchOf({ it.routeDiffWarning }) { copy(routeDiffWarning = it) },
        advanced = true,
    )
    val RidesFilters = SettingEntry(
        "rides_filters", SettingsSection.RIDES, Res.string.rides_filters_switch, Res.string.rides_filters_help, Res.string.settings_syn_rides_filters,
        toggle = switchOf({ it.ridesFilters }) { copy(ridesFilters = it) },
    )

    val MapData = SettingEntry("map_data", SettingsSection.MAPS, Res.string.mapdata_title, null, Res.string.settings_syn_mapdata, page = Dest.MapData) { it?.mapData != null }
    val WifiOnly = SettingEntry(
        "wifi_only", SettingsSection.MAPS, Res.string.wifi_only, Res.string.wifi_only_text, Res.string.settings_syn_wifi_only,
        toggle = switchOf({ it.wifiOnly }) { copy(wifiOnly = it) },
    )
    val ElevationDownload = SettingEntry(
        "elevation_download", SettingsSection.MAPS, Res.string.elevation_download_title, Res.string.elevation_download_text, Res.string.settings_syn_elevation,
        toggle = switchOf({ it.elevationDownload }) { copy(elevationDownload = it) },
    )
    val ElevationShow = SettingEntry(
        "elevation_show", SettingsSection.MAPS, Res.string.elevation_show_title, Res.string.elevation_show_text, Res.string.settings_syn_elevation,
        toggle = switchOf({ it.elevationOnSheet }) { copy(elevationOnSheet = it) },
    )
    val ElevationText = SettingEntry(
        "elevation_text", SettingsSection.MAPS, Res.string.elevation_text_title, Res.string.elevation_text_text, Res.string.settings_syn_elevation,
        toggle = switchOf({ it.elevationInText }) { copy(elevationInText = it) },
    )
    val DeferDetails = SettingEntry(
        "defer_details", SettingsSection.MAPS, Res.string.defer_details_title, Res.string.defer_details_text, Res.string.settings_syn_defer_details,
        toggle = switchOf({ it.deferNavigationDetails }) { copy(deferNavigationDetails = it) },
    )
    val DeferDetailsWifi = SettingEntry(
        "defer_details_wifi", SettingsSection.MAPS, Res.string.defer_details_wifi_title, Res.string.defer_details_wifi_text, Res.string.settings_syn_defer_details_wifi,
        toggle = switchOf({ it.deferDetailsWifiOnly }) { copy(deferDetailsWifiOnly = it) },
    )
    val LazyPieces = SettingEntry(
        "lazy_pieces", SettingsSection.MAPS, Res.string.lazy_pieces_title, Res.string.lazy_pieces_text, Res.string.settings_syn_lazy_pieces,
        toggle = switchOf({ it.lazyPieces }) { copy(lazyPieces = it) },
    )
    val FreeRidden = SettingEntry(
        "free_ridden", SettingsSection.MAPS, Res.string.free_ridden_title, Res.string.free_ridden_text, Res.string.settings_syn_free_ridden,
        toggle = switchOf({ it.freeRiddenPieces }) { copy(freeRiddenPieces = it) },
    )
    val AutoData = SettingEntry("auto_data", SettingsSection.MAPS, Res.string.auto_data_title, Res.string.auto_data_text, Res.string.settings_syn_auto_data)
    val BackgroundData = SettingEntry(
        "background_data", SettingsSection.MAPS, Res.string.background_data_title, Res.string.background_data_text, Res.string.settings_syn_background_data,
        toggle = switchOf({ it.backgroundOnMobile }) { copy(backgroundOnMobile = it) },
        advanced = true,
    )
    val PhotoSpots = SettingEntry("photo_spots", SettingsSection.MAPS, Res.string.photo_spots_manage, null, Res.string.settings_syn_photo_spots, page = Dest.PhotoSpots)

    val Lean = SettingEntry("lean", SettingsSection.RIDES, Res.string.lean_settings_toggle, Res.string.lean_settings_text, Res.string.settings_syn_lean)
    val RawRide = SettingEntry("raw_ride", SettingsSection.RIDES, Res.string.raw_ride_toggle, Res.string.raw_ride_text, Res.string.settings_syn_raw_ride, advanced = true) { it?.rawRide != null }
    val Trends = SettingEntry(
        "trends", SettingsSection.RIDES, Res.string.trends_switch, Res.string.trends_switch_text, Res.string.settings_syn_trends,
        toggle = SettingToggle({ it.showRidingTrends }) { s, v -> s.copy(ridingTrends = v) },
    )
    val Report = SettingEntry("report", SettingsSection.RIDES, Res.string.report_settings_title, Res.string.report_settings_note, Res.string.settings_syn_report) { it?.rideReport != null }

    val Language = SettingEntry("language", SettingsSection.LOOK, Res.string.language_title, null, Res.string.settings_syn_language, page = Dest.Language) { it?.language != null }
    val Units = SettingEntry("units", SettingsSection.LOOK, Res.string.units_title, Res.string.units_note, Res.string.settings_syn_units)
    val Theme = SettingEntry("theme", SettingsSection.LOOK, Res.string.theme_title, Res.string.theme_note, Res.string.settings_syn_theme)
    val MapColors = SettingEntry("map_colors", SettingsSection.LOOK, Res.string.map_colors_title, Res.string.map_colors_note, Res.string.settings_syn_map_colors)
    val ReduceMotion = SettingEntry(
        "reduce_motion", SettingsSection.LOOK, Res.string.reduce_motion_title, Res.string.reduce_motion_text, Res.string.settings_syn_reduce_motion,
        toggle = switchOf({ it.reduceMotion }) { copy(reduceMotion = it) },
    )
    val OpeningAnimation = SettingEntry(
        "opening_animation", SettingsSection.LOOK, Res.string.opening_animation_title, Res.string.opening_animation_text, Res.string.settings_syn_opening_animation,
        toggle = switchOf({ it.openingAnimation }) { copy(openingAnimation = it) },
    )

    val WidgetSummary = SettingEntry(
        "widget_summary", SettingsSection.PRIVACY, Res.string.widget_summary_title, Res.string.widget_summary_text, Res.string.settings_syn_widget_summary,
        toggle = switchOf({ it.widgetSummary }) { copy(widgetSummary = it) },
        available = { it?.homeWidgets != null },
    )
    val WidgetHide = SettingEntry(
        "widget_hide", SettingsSection.PRIVACY, Res.string.widget_hide_title, Res.string.widget_hide_text, Res.string.settings_syn_widget_hide,
        toggle = switchOf({ it.widgetHideSensitive }) { copy(widgetHideSensitive = it) },
        available = { it?.homeWidgets != null },
    )
    val WidgetFuelHints = SettingEntry(
        "widget_fuel_hints", SettingsSection.PRIVACY, Res.string.widget_fuel_hints_title, Res.string.widget_fuel_hints_text, Res.string.settings_syn_widget_fuel_hints,
        toggle = switchOf({ it.widgetFuelHints }) { copy(widgetFuelHints = it) },
        available = { it?.homeWidgets != null },
    )
    val LauncherShortcuts = SettingEntry(
        "launcher_shortcuts", SettingsSection.PRIVACY, Res.string.launcher_shortcuts_title, Res.string.launcher_shortcuts_text, Res.string.settings_syn_launcher_shortcuts,
        toggle = switchOf({ it.launcherShortcuts }) { copy(launcherShortcuts = it) },
        available = { it?.placeShortcuts != null },
    )
    val ShareNickname = SettingEntry(
        "share_nickname", SettingsSection.PRIVACY, Res.string.share_nickname_title, Res.string.share_nickname_text, Res.string.settings_syn_share_nickname,
        toggle = switchOf({ it.shareNickname }) { copy(shareNickname = it) },
    )
    val RoomShare = SettingEntry(
        "room_share", SettingsSection.GROUPS, Res.string.room_share_setting_title, Res.string.room_share_setting_help, Res.string.settings_syn_room_share,
        available = { it?.roomShare != null },
    )
    val Groups = SettingEntry(
        "groups", SettingsSection.GROUPS, Res.string.groups_setting_title, Res.string.groups_setting_help, Res.string.settings_syn_groups,
        toggle = switchOf({ it.groupsOn }) { copy(groupsOn = it) },
        available = { it?.roomShare != null },
    )
    val MemberDetails = SettingEntry(
        "member_details", SettingsSection.GROUPS, Res.string.member_details_setting_title, Res.string.member_details_setting_help, Res.string.settings_syn_member_details,
        toggle = switchOf({ it.memberDetails }) { copy(memberDetails = it) },
        available = { it?.roomShare != null },
    )
    val GoThereShares = SettingEntry(
        "go_there_shares", SettingsSection.GROUPS, Res.string.go_there_shares_title, Res.string.go_there_shares_help, Res.string.settings_syn_go_there_shares,
        toggle = switchOf({ it.goThereSharesWithGroup }) { copy(goThereSharesWithGroup = it) },
        available = { it?.roomShare != null },
    )
    val RideToYouNotify = SettingEntry(
        "ride_to_you_notify", SettingsSection.GROUPS, Res.string.ride_to_you_notify_title, Res.string.ride_to_you_notify_help, Res.string.settings_syn_ride_to_you_notify,
        toggle = switchOf({ it.rideToYouNotify }) { copy(rideToYouNotify = it) },
        available = { it?.roomShare != null },
    )
    val RideToYouTell = SettingEntry(
        "ride_to_you_tell", SettingsSection.GROUPS, Res.string.ride_to_you_tell_title, Res.string.ride_to_you_tell_help, Res.string.settings_syn_ride_to_you_tell,
        toggle = switchOf({ it.rideToYouTell }) { copy(rideToYouTell = it) },
        available = { it?.roomShare != null },
    )
    val KeepSharing = SettingEntry(
        "keep_sharing", SettingsSection.GROUPS, Res.string.keep_sharing_title, Res.string.keep_sharing_help, Res.string.settings_syn_keep_sharing,
        toggle = switchOf({ it.keepSharingAfterNavigation }) { copy(keepSharingAfterNavigation = it) },
        available = { it?.roomShare != null },
    )
    val GroupLink = SettingEntry(
        "group_link", SettingsSection.GROUPS, Res.string.group_link_setting_title, Res.string.group_link_setting_help, Res.string.settings_syn_group_link,
        toggle = switchOf({ it.groupLinkRenewal }) { copy(groupLinkRenewal = it) },
        available = { it?.nostr != null },
        advanced = true,
    )
    val OfferExistingGroups = SettingEntry(
        "offer_existing_groups", SettingsSection.GROUPS, Res.string.group_offer_existing_title, Res.string.group_offer_existing_help, Res.string.settings_syn_group_offer_existing,
        toggle = switchOf({ it.offerExistingGroups }) { copy(offerExistingGroups = it) },
        available = { it?.nostr != null },
    )
    val GroupLinkAsk = SettingEntry(
        "group_link_ask", SettingsSection.GROUPS, Res.string.group_link_ask_title, Res.string.group_link_ask_help, Res.string.settings_syn_group_link_ask,
        toggle = switchOf({ it.groupLinkAskAfterRide }) { copy(groupLinkAskAfterRide = it) },
        available = { it?.nostr != null },
        advanced = true,
    )
    val Privacy = SettingEntry("privacy", SettingsSection.PRIVACY, Res.string.privacy_title, null, Res.string.settings_syn_privacy, page = Dest.Privacy)
    val Nostr = SettingEntry("nostr", SettingsSection.GROUPS, Res.string.nostr_title, null, Res.string.settings_syn_nostr, page = Dest.Nostr) { it?.nostr != null }

    val Moderation = SettingEntry("moderation", SettingsSection.GROUPS, Res.string.moderation_title, null, Res.string.settings_syn_moderation, page = Dest.Moderation) { it?.nostr != null }

    // Rows that had no entry before #896: they are found now, and the page scrolls to them.
    val AutoRideKeepRoute = SettingEntry("auto_ride_keep_route", SettingsSection.RIDES, Res.string.auto_ride_keep_route, Res.string.auto_ride_keep_route_text, scrollTo = "auto_ride") { it?.rideDetection != null }
    val AutoRideRecognise = SettingEntry("auto_ride_recognise", SettingsSection.RIDES, Res.string.auto_ride_recognise, Res.string.auto_ride_recognise_text, scrollTo = "auto_ride") { it?.rideDetection != null }
    val OdometerKm = SettingEntry("odometer_km", SettingsSection.RIDES, Res.string.odometer_count, Res.string.odometer_count_text, Res.string.settings_syn_odometer) { it?.rideDetection != null }
    val TrackSessions = SettingEntry("track_sessions", SettingsSection.RIDES, Res.string.track_sessions_title, null, Res.string.settings_syn_track_mode, page = Dest.TrackMode)
    val MaintenanceNotices = SettingEntry(
        "maintenance_notices", SettingsSection.RIDES, Res.string.mnt_notifications_title, Res.string.mnt_notifications_text, Res.string.settings_syn_maintenance,
        toggle = switchOf({ it.maintenanceNotifications }) { copy(maintenanceNotifications = it) },
    )
    val BikeHistory = SettingEntry(
        "bike_history", SettingsSection.RIDES, Res.string.bh_title, Res.string.bh_setting_text, Res.string.settings_syn_bike_history,
        toggle = switchOf({ it.bikeHistory }) { copy(bikeHistory = it) },
    )
    val BikeModels = SettingEntry(
        "bike_models", SettingsSection.RIDES, Res.string.bike_models_switch, Res.string.bike_models_help, Res.string.settings_syn_bike_models,
        toggle = switchOf({ it.autoBikeModels }) { copy(autoBikeModels = it) },
    )
    // The three fuel switches are set for each bike, on its page in the Garage.
    val BikeFuelEstimate = SettingEntry("bike_fuel_estimate", SettingsSection.RIDES, Res.string.bike_fuel_estimate, Res.string.bike_fuel_estimate_text, Res.string.settings_syn_bike_fuel, page = Dest.Garage)
    val BikeFuelReserveWidget = SettingEntry("bike_fuel_reserve_widget", SettingsSection.RIDES, Res.string.bike_fuel_reserve_widget, Res.string.bike_fuel_reserve_widget_text, Res.string.settings_syn_bike_fuel, page = Dest.Garage)
    val BikeFuelReserveNotice = SettingEntry("bike_fuel_reserve_notice", SettingsSection.RIDES, Res.string.bike_fuel_reserve_notice, Res.string.bike_fuel_reserve_notice_text, Res.string.settings_syn_bike_fuel, page = Dest.Garage)
    val VoiceHeadset = SettingEntry("voice_headset", SettingsSection.RIDING, Res.string.voice_button_title, null, Res.string.settings_syn_voice_headset, scrollTo = "voice") { it != null }
    val VoiceOfflineModel = SettingEntry("voice_offline_model", SettingsSection.RIDING, Res.string.voice_models_title, Res.string.voice_model_note, Res.string.settings_syn_voice_headset, scrollTo = "voice") { it?.offlineVoice != null }
    val NowPlayingReset = SettingEntry("now_playing_reset", SettingsSection.RIDING, Res.string.now_playing_position_reset, null, Res.string.settings_syn_now_playing, scrollTo = "now_playing") { it?.mediaAccess != null }
    // The three map notices that used to be in the layers sheet.
    val PhotoHint = SettingEntry(
        "photo_hint", SettingsSection.MAPS, Res.string.layers_photo_hint, null, Res.string.settings_syn_map_notices,
        toggle = switchOf({ it.photoLayerHint }) { copy(photoLayerHint = it) },
        advanced = true,
    )
    val OfflineNotice = SettingEntry(
        "offline_notice", SettingsSection.MAPS, Res.string.layers_offline_notice, null, Res.string.settings_syn_map_notices,
        toggle = switchOf({ it.offlineMapNotice }) { copy(offlineMapNotice = it) },
        advanced = true,
    )
    val AskLocation = SettingEntry(
        "ask_location", SettingsSection.MAPS, Res.string.layers_ask_location, null, Res.string.settings_syn_map_notices,
        toggle = switchOf({ it.askToTurnOnLocation }) { copy(askToTurnOnLocation = it) },
        advanced = true,
    )
    // The switches of the group menu in a ride: they live in that menu, the entry opens the Groups page.
    val GroupMenuSpeeds = SettingEntry("group_menu_speeds", SettingsSection.GROUPS, Res.string.friend_speeds_switch, null, Res.string.settings_syn_group_menu, page = Dest.Groups) { it?.roomShare != null }
    val GroupMenuWarnings = SettingEntry("group_menu_warnings", SettingsSection.GROUPS, Res.string.friend_warnings_switch, null, Res.string.settings_syn_group_menu, page = Dest.Groups) { it?.roomShare != null }
    val GroupMenuWarningsMoving = SettingEntry("group_menu_warnings_moving", SettingsSection.GROUPS, Res.string.friend_warnings_moving_switch, null, Res.string.settings_syn_group_menu, page = Dest.Groups) { it?.roomShare != null }
    val GroupMenuWarningsVoice = SettingEntry("group_menu_warnings_voice", SettingsSection.GROUPS, Res.string.friend_warnings_voice_switch, null, Res.string.settings_syn_group_menu, page = Dest.Groups) { it?.roomShare != null }
    val GroupMenuDetours = SettingEntry("group_menu_detours", SettingsSection.GROUPS, Res.string.detour_switch, null, Res.string.settings_syn_group_menu, page = Dest.Groups) { it?.roomShare != null }
    val GroupMenuFollow = SettingEntry("group_menu_follow", SettingsSection.GROUPS, Res.string.follow_switch, null, Res.string.settings_syn_group_menu, page = Dest.Groups) { it?.roomShare != null }
    val GroupMenuNearby = SettingEntry("group_menu_nearby", SettingsSection.GROUPS, Res.string.nearby_switch, null, Res.string.settings_syn_group_menu, page = Dest.Groups) { it?.roomShare != null }
    val DeleteAll = SettingEntry("delete_all", SettingsSection.PRIVACY, Res.string.wipe_open, null, Res.string.settings_syn_delete_all, page = Dest.DeleteAll)
    // The page of About and updates is no group of Settings: the entry opens it.
    val CrashReports = SettingEntry(
        "crash_reports", SettingsSection.ABOUT, Res.string.crash_report_switch, Res.string.crash_report_switch_text, Res.string.settings_syn_crash,
        page = Dest.Info, advanced = true,
    ) { it?.crashReport != null }


    val all: List<SettingEntry> = listOf(
        // Riding
        Emergency, BreakReminder, AutoRecenter, AutoNextStop, NextStopWait, BatterySaver, RideDisplay, RideMaintenance, Hairpin, AverageSpeed, RoadReports, Voice, VoiceHeadset, VoiceOfflineModel, NowPlaying, NowPlayingReset,
        RoadReportsVoice, RoadReportData, RideLayouts, Pip,
        // Planning
        Loop, ShareMany, RiderPace, RideHints, RideHintsVoice, SheetRoads, Weather, Sunset, Cold, SuggestDays, DayByDay, SuggestFuelStops, CheapFuel, Prices, Toll,
        PlaceSearch, PlaceDetails, ExternalLinks, ShorterVariant, ShowAllStations, RouteDiff, OldRoute,
        // Maps and data
        ZtlMap, ZtlPlanning, ZtlAvoid, Ztl, ZtlLez, ZtlTrust, MapData, WifiOnly, ElevationDownload, ElevationShow, ElevationText, AutoData, DeferDetails, DeferDetailsWifi, LazyPieces, FreeRidden, PhotoSpots,
        BackgroundData, PhotoHint, OfflineNotice, AskLocation,
        // Rides and bike
        AutoRide, AutoRideKeepRoute, AutoRideRecognise, OdometerKm, TrackMode, TrackSessions, Lean, Trends, Report, MaintenanceNotices, BikeHistory, BikeModels, BikeFuelEstimate, BikeFuelReserveWidget, BikeFuelReserveNotice, RidesFilters,
        RawRide,
        // Groups and sharing
        RoomShare, Groups, MemberDetails, RideToYouNotify, RideToYouTell, KeepSharing, GroupMenuSpeeds, GroupMenuWarnings, GroupMenuWarningsMoving, GroupMenuWarningsVoice, GroupMenuDetours, GroupMenuFollow, GroupMenuNearby, Nostr, Moderation,
        OfferExistingGroups, GroupLink, GroupLinkAsk,
        // Privacy and backup
        ShareNickname, WidgetSummary, WidgetHide, WidgetFuelHints, LauncherShortcuts, Privacy, DeleteAll,
        // Look and language
        Language, Units, Theme, MapColors, ReduceMotion, OpeningAnimation,
        // About and updates
        CrashReports,
    )
}

/** The text of a [SettingEntry] in the app language, ready to be searched. */
class SearchableRow(
    val key: String,
    val title: String,
    val group: String,
    val help: String? = null,
    val synonyms: List<String> = emptyList(),
)

/** A character range of a text to highlight. */
class Mark(val start: Int, val end: Int)

/** A found row, with what to highlight in its title and, when only the help matched, an excerpt of it. */
class SettingHit(
    val row: SearchableRow,
    val titleMarks: List<Mark>,
    val snippet: String?,
    val snippetMarks: List<Mark>,
)

/**
 * Search over the settings (#559). Pure and local: nothing is stored or sent. Matching ignores
 * case and accents; every word of the query must be found in the title, the help text or the
 * synonyms of a row, and rows whose words are in the title come first.
 */
object SettingsSearch {
    private const val FROM = "àáâãäåāăąçćčďèéêëēėęěìíîïīįłñńňòóôõöøōőŕřśšßťùúûüūůűųýÿźżž"
    private const val TO = "aaaaaaaaaccc" + "d" + "eeeeeeee" + "iiiiii" + "l" + "nnn" + "oooooooo" + "rrsss" + "t" + "uuuuuuuu" + "yyzzz"

    /**
     * Lower case without accents, one character for each character in, so a position in the
     * folded text is the same position in the original.
     */
    fun fold(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) {
            val l = c.lowercaseChar()
            val i = FROM.indexOf(l)
            out.append(if (i >= 0 && i < TO.length) TO[i] else l)
        }
        return out.toString()
    }

    /** "Page" or, for a row in the collapsed group of its page, "Page › Advanced" (#896). */
    fun groupLabel(page: String, advanced: Boolean, advancedLabel: String): String =
        if (advanced) "$page › $advancedLabel" else page

    fun rowOf(entry: SettingEntry, title: String, group: String, help: String?, synonyms: String?) = SearchableRow(
        entry.key,
        title,
        group,
        help,
        synonyms.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
    )

    private const val TITLE = 0
    private const val SYNONYM = 1
    private const val HELP = 2

    /** The best place a [word] is found in a row: the title, a synonym or the help; null when nowhere. */
    private fun place(word: String, title: String, synonyms: List<String>, help: String?): Int? = when {
        word in title -> TITLE
        synonyms.any { word in it } -> SYNONYM
        help != null && word in help -> HELP
        else -> null
    }

    /** The rows that match [query], best first; blank query: none. */
    fun search(rows: List<SearchableRow>, query: String): List<SettingHit> {
        val words = fold(query).split(' ', '\t', '\n').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val found = ArrayList<Pair<Int, SettingHit>>()
        for (row in rows) {
            val title = fold(row.title)
            val synonyms = row.synonyms.map(::fold)
            val help = row.help?.let(::fold)
            var worst = TITLE
            var matched = true
            for (w in words) {
                val p = place(w, title, synonyms, help)
                if (p == null) { matched = false; break }
                if (p > worst) worst = p
            }
            if (!matched) continue
            val titleMarks = marks(title, words)
            val snippet = if (worst == HELP && help != null) excerpt(row.help!!, help, words) else null
            found += worst to SettingHit(row, titleMarks, snippet?.first, snippet?.second.orEmpty())
        }
        // sortedBy is stable: within a rank the order of the pages stays.
        return found.sortedBy { it.first }.map { it.second }
    }

    /** Where the [words] are in the folded [text], merged and in order. */
    private fun marks(text: String, words: List<String>): List<Mark> {
        val spans = ArrayList<Mark>()
        for (w in words) {
            var from = 0
            while (true) {
                val i = text.indexOf(w, from)
                if (i < 0) break
                spans += Mark(i, i + w.length)
                from = i + w.length
            }
        }
        spans.sortBy { it.start }
        val merged = ArrayList<Mark>()
        for (m in spans) {
            val last = merged.lastOrNull()
            if (last != null && m.start <= last.end) merged[merged.lastIndex] = Mark(last.start, maxOf(last.end, m.end)) else merged += m
        }
        return merged
    }

    /** A short piece of [original] around the first match in [folded], with the marks inside it. */
    private fun excerpt(original: String, folded: String, words: List<String>): Pair<String, List<Mark>> {
        val all = marks(folded, words)
        val first = all.firstOrNull() ?: return original.take(40) to emptyList()
        var start = maxOf(0, first.start - 24)
        var end = minOf(original.length, first.end + 40)
        // Start and end on a word edge, not in the middle of a word.
        if (start > 0) {
            val space = original.indexOf(' ', start)
            if (space in 0 until first.start) start = space + 1
        }
        if (end < original.length) {
            val space = original.lastIndexOf(' ', end)
            if (space > first.end) end = space
        }
        val lead = if (start > 0) "…" else ""
        val tail = if (end < original.length) "…" else ""
        val text = lead + original.substring(start, end) + tail
        val shift = lead.length - start
        val inside = all.filter { it.start >= start && it.end <= end }.map { Mark(it.start + shift, it.end + shift) }
        return text to inside
    }
}
