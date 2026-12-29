package io.github.nanunic9379.rideplan.personal

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.whats_new_201_map_markers
import io.github.nanunic9379.rideplan.resources.whats_new_202_first_launch
import io.github.nanunic9379.rideplan.resources.whats_new_418_compare
import io.github.nanunic9379.rideplan.resources.whats_new_418_csv
import io.github.nanunic9379.rideplan.resources.whats_new_418_replay
import io.github.nanunic9379.rideplan.resources.whats_new_418_report
import io.github.nanunic9379.rideplan.resources.whats_new_418_stats
import io.github.nanunic9379.rideplan.resources.whats_new_418_surface
import io.github.nanunic9379.rideplan.resources.whats_new_418_tour
import io.github.nanunic9379.rideplan.resources.whats_new_493_coverage
import io.github.nanunic9379.rideplan.resources.whats_new_493_fixes
import io.github.nanunic9379.rideplan.resources.whats_new_493_fuel
import io.github.nanunic9379.rideplan.resources.whats_new_493_group
import io.github.nanunic9379.rideplan.resources.whats_new_493_pip
import io.github.nanunic9379.rideplan.resources.whats_new_493_prices
import io.github.nanunic9379.rideplan.resources.whats_new_496_trends
import io.github.nanunic9379.rideplan.resources.whats_new_500_follow
import io.github.nanunic9379.rideplan.resources.whats_new_500_sunset
import io.github.nanunic9379.rideplan.resources.whats_new_503_loops
import io.github.nanunic9379.rideplan.resources.whats_new_504_motion
import io.github.nanunic9379.rideplan.resources.whats_new_505_places
import io.github.nanunic9379.rideplan.resources.whats_new_507_weather
import io.github.nanunic9379.rideplan.resources.whats_new_508_group_warnings
import io.github.nanunic9379.rideplan.resources.whats_new_509_shortcut
import io.github.nanunic9379.rideplan.resources.whats_new_510_nearby
import io.github.nanunic9379.rideplan.resources.whats_new_512_picture
import io.github.nanunic9379.rideplan.resources.whats_new_511_always_on
import io.github.nanunic9379.rideplan.resources.whats_new_514_license
import io.github.nanunic9379.rideplan.resources.whats_new_516_track_mode
import io.github.nanunic9379.rideplan.resources.whats_new_518_ride_mode
import io.github.nanunic9379.rideplan.resources.whats_new_520_recompute
import io.github.nanunic9379.rideplan.resources.whats_new_521_ride_day
import io.github.nanunic9379.rideplan.resources.whats_new_524_satnav_gpx
import io.github.nanunic9379.rideplan.resources.whats_new_525_place_search
import io.github.nanunic9379.rideplan.resources.whats_new_526_settings
import io.github.nanunic9379.rideplan.resources.whats_new_527_map_layers
import io.github.nanunic9379.rideplan.resources.whats_new_528_simpler_sheet
import io.github.nanunic9379.rideplan.resources.whats_new_529_settings_screens
import io.github.nanunic9379.rideplan.resources.whats_new_530_calmer_stats
import io.github.nanunic9379.rideplan.resources.whats_new_531_auto_weather
import io.github.nanunic9379.rideplan.resources.whats_new_532_rides_list
import io.github.nanunic9379.rideplan.resources.whats_new_533_background_data
import io.github.nanunic9379.rideplan.resources.whats_new_534_calmer_trends
import io.github.nanunic9379.rideplan.resources.whats_new_535_calmer_screens
import io.github.nanunic9379.rideplan.resources.whats_new_536_calmer_navigation
import io.github.nanunic9379.rideplan.resources.whats_new_539_town_corners
import io.github.nanunic9379.rideplan.resources.whats_new_541_auto_prices
import io.github.nanunic9379.rideplan.resources.whats_new_542_background_figures
import io.github.nanunic9379.rideplan.resources.whats_new_543_accent_colour
import io.github.nanunic9379.rideplan.resources.whats_new_544_ride_weather
import io.github.nanunic9379.rideplan.resources.whats_new_545_tour_more
import io.github.nanunic9379.rideplan.resources.whats_new_627_logbook
import io.github.nanunic9379.rideplan.resources.whats_new_628_profile
import io.github.nanunic9379.rideplan.resources.whats_new_629_place_sheet
import io.github.nanunic9379.rideplan.resources.whats_new_730_key_backup
import io.github.nanunic9379.rideplan.resources.whats_new_767_odometer
import io.github.nanunic9379.rideplan.resources.whats_new_814_maintenance
import io.github.nanunic9379.rideplan.resources.whats_new_857_ride_layouts
import io.github.nanunic9379.rideplan.resources.whats_new_858_motorway_countries
import io.github.nanunic9379.rideplan.resources.whats_new_860_comment_moderation
import io.github.nanunic9379.rideplan.resources.whats_new_861_author_hides
import io.github.nanunic9379.rideplan.resources.whats_new_863_room_share_followups
import io.github.nanunic9379.rideplan.resources.whats_new_864_background_road_data
import io.github.nanunic9379.rideplan.resources.whats_new_865_touring_mode
import io.github.nanunic9379.rideplan.resources.whats_new_866_average_speed
import io.github.nanunic9379.rideplan.resources.whats_new_867_widget_redesign
import io.github.nanunic9379.rideplan.resources.whats_new_868_cheap_fuel
import io.github.nanunic9379.rideplan.resources.whats_new_872_road_report_data
import io.github.nanunic9379.rideplan.resources.whats_new_874_ztl
import io.github.nanunic9379.rideplan.resources.whats_new_869_maintenance_card
import io.github.nanunic9379.rideplan.resources.whats_new_870_quick_trips
import io.github.nanunic9379.rideplan.resources.whats_new_871_road_reports
import io.github.nanunic9379.rideplan.resources.whats_new_873_report_files
import io.github.nanunic9379.rideplan.resources.whats_new_876_sunset_cold
import io.github.nanunic9379.rideplan.resources.whats_new_878_fuel_tank
import io.github.nanunic9379.rideplan.resources.whats_new_880_world_places
import io.github.nanunic9379.rideplan.resources.whats_new_882_bike_history
import io.github.nanunic9379.rideplan.resources.whats_new_884_bike_history_pdf
import io.github.nanunic9379.rideplan.resources.whats_new_886_ride_plan
import io.github.nanunic9379.rideplan.resources.whats_new_887_ride_plan_days
import io.github.nanunic9379.rideplan.resources.whats_new_888_music_bubble
import io.github.nanunic9379.rideplan.resources.whats_new_889_groups
import io.github.nanunic9379.rideplan.resources.whats_new_891_groups_leave
import io.github.nanunic9379.rideplan.resources.whats_new_892_member_card
import io.github.nanunic9379.rideplan.resources.whats_new_893_zone_area
import io.github.nanunic9379.rideplan.resources.whats_new_1301_ride_details
import io.github.nanunic9379.rideplan.resources.whats_new_1302_shorter_variant
import io.github.nanunic9379.rideplan.resources.whats_new_1298_location_off
import io.github.nanunic9379.rideplan.resources.whats_new_1299_duplicate_many
import io.github.nanunic9379.rideplan.resources.whats_new_1300_rides_filters
import io.github.nanunic9379.rideplan.resources.whats_new_1304_day_by_day
import io.github.nanunic9379.rideplan.resources.whats_new_1306_tour_update
import io.github.nanunic9379.rideplan.resources.whats_new_1426_place_input
import io.github.nanunic9379.rideplan.resources.whats_new_1464_channel_in_auto
import io.github.nanunic9379.rideplan.resources.whats_new_1483_elevation
import io.github.nanunic9379.rideplan.resources.whats_new_1535_settings_pages
import io.github.nanunic9379.rideplan.resources.whats_new_1545_riding_to_you
import io.github.nanunic9379.rideplan.resources.whats_new_1546_keep_sharing
import io.github.nanunic9379.rideplan.resources.whats_new_1547_go_there_shares
import io.github.nanunic9379.rideplan.resources.whats_new_1548_existing_groups
import io.github.nanunic9379.rideplan.resources.whats_new_1575_near_stop
import io.github.nanunic9379.rideplan.resources.whats_new_1575_stop_or_through
import io.github.nanunic9379.rideplan.resources.whats_new_1305_share_many
import io.github.nanunic9379.rideplan.resources.whats_new_1752_service
import io.github.nanunic9379.rideplan.resources.whats_new_1771_add_bike
import io.github.nanunic9379.rideplan.resources.whats_new_1776_bike_models
import io.github.nanunic9379.rideplan.resources.whats_new_890_live_pill
import io.github.nanunic9379.rideplan.resources.whats_new_1303_old_route
import io.github.nanunic9379.rideplan.resources.whats_new_881_world_passes_regions
import io.github.nanunic9379.rideplan.resources.whats_new_883_maintenance_by_date
import io.github.nanunic9379.rideplan.resources.whats_new_877_group_link
import io.github.nanunic9379.rideplan.resources.whats_new_879_update_channels
import io.github.nanunic9379.rideplan.resources.whats_new_875_places_widget
import io.github.nanunic9379.rideplan.resources.whats_new_848_instagram_photos
import io.github.nanunic9379.rideplan.resources.whats_new_780_ride_display
import io.github.nanunic9379.rideplan.resources.whats_new_793_opening
import io.github.nanunic9379.rideplan.resources.whats_new_797_room_share
import io.github.nanunic9379.rideplan.resources.whats_new_804_photo_spots
import io.github.nanunic9379.rideplan.resources.whats_new_ride_feedback
import io.github.nanunic9379.rideplan.resources.whats_new_831_default_nav
import io.github.nanunic9379.rideplan.resources.whats_new_841_moderation
import io.github.nanunic9379.rideplan.resources.whats_new_850_track_closures
import io.github.nanunic9379.rideplan.resources.whats_new_838_widgets
import io.github.nanunic9379.rideplan.resources.whats_new_851_ride_day_routing
import io.github.nanunic9379.rideplan.resources.whats_new_852_followed_rides
import io.github.nanunic9379.rideplan.resources.whats_new_842_areas
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.StringResource

/** One line of a release's highlights. */
class Highlight(val icon: ImageVector, val text: StringResource)

/** The highlights of one release; [offersTour] adds "Take the tour" to the dialog. */
class WhatsNewRelease(val code: Int, val items: List<Highlight>, val offersTour: Boolean = false)

/**
 * Every release with highlights, keyed by its official version code (v0.M.<code>), oldest first.
 * What's New opens after an update only when a release here is newer than the one last seen (see
 * [WhatsNewCatalog]); an update with no entry here opens nothing.
 * The one table to touch when a release brings a change riders notice (a new feature, a visible
 * redesign, changed behaviour): add a release here and its strings in every language. Fixes get no
 * entry (see docs/handbook/maintainers.md, Releases).
 *
 * HOW TO PICK THE CODE OF A NEW ENTRY (do not use the issue or PR number, that is what broke #874):
 * a rider sees an entry only when last-seen < code <= installed version code, and the version code is
 * `git rev-list --count HEAD` + 100. So the code must be (1) above the last published release and
 * (2) not above the version of the build that ships it. Use the commit count of main plus 100 at the
 * time you write the entry (`git rev-list --count origin/main`, plus 100, plus 1 or 2 for the commits
 * your own PR adds), append the release at the END of the list and keep the list sorted and unique.
 * Several highlights of one release can share a code. [MIN_NEW_CODE] is the floor the tests enforce
 * for every entry above [LEGACY_MAX_CODE]; when a release ships, raise BOTH together: set
 * [LEGACY_MAX_CODE] to the highest code now in the list and [MIN_NEW_CODE] to the last published
 * version code + 1 (they only ever go up). The tests also fail when a code is above the version
 * code of the current build (a rider would not see it yet), see WhatsNewCodesTest.
 */
object WhatsNewHighlights {
    /** Entries up to this code are not checked against [MIN_NEW_CODE]. */
    const val LEGACY_MAX_CODE = 1426

    /** Lowest code a newer entry may use: just above the last release published when it was set. */
    const val MIN_NEW_CODE = 1464

    val releases: List<WhatsNewRelease> = listOf(
        WhatsNewRelease(
            240,
            listOf(
                Highlight(AppIcons.Pin, Res.string.whats_new_201_map_markers),
                Highlight(AppIcons.Info, Res.string.whats_new_202_first_launch),
            ),
        ),
        // Riding telemetry (#296) and the new guided tour (#295).
        WhatsNewRelease(
            418,
            listOf(
                Highlight(AppIcons.Document, Res.string.whats_new_418_report),
                Highlight(AppIcons.Play, Res.string.whats_new_418_replay),
                Highlight(AppIcons.Route, Res.string.whats_new_418_compare),
                Highlight(AppIcons.Chart, Res.string.whats_new_418_stats),
                Highlight(AppIcons.Moto, Res.string.whats_new_418_surface),
                Highlight(AppIcons.Upload, Res.string.whats_new_418_csv),
                Highlight(AppIcons.Explore, Res.string.whats_new_418_tour),
            ),
            offersTour = true,
        ),
        // Group menu and detours (#444, #449), floating next turn (#448), daily prices (#446),
        // Balkans and Turkey (#447), clustered fuel stations (#441), lean and crash report (#442, #443).
        // The tour gained a group ride step.
        WhatsNewRelease(
            493,
            listOf(
                Highlight(AppIcons.Group, Res.string.whats_new_493_group),
                Highlight(AppIcons.Route, Res.string.whats_new_493_pip),
                Highlight(AppIcons.Fuel, Res.string.whats_new_493_prices),
                Highlight(AppIcons.Map, Res.string.whats_new_493_coverage),
                Highlight(AppIcons.Pin, Res.string.whats_new_493_fuel),
                Highlight(AppIcons.Shield, Res.string.whats_new_493_fixes),
            ),
            offersTour = true,
        ),
        // Riding trends over weeks and months (#296).
        WhatsNewRelease(
            496,
            listOf(Highlight(AppIcons.Chart, Res.string.whats_new_496_trends)),
        ),
        // Follow a group ride from home with a link (#453), sunset warnings (#231).
        WhatsNewRelease(
            500,
            listOf(
                Highlight(AppIcons.Group, Res.string.whats_new_500_follow),
                Highlight(AppIcons.Moon, Res.string.whats_new_500_sunset),
            ),
        ),
        // Loop rides of about N km or N hours from here (#168).
        WhatsNewRelease(
            503,
            listOf(Highlight(AppIcons.Loop, Res.string.whats_new_503_loops)),
        ),
        // Smooth, calm transitions and a Reduce motion switch (#463).
        WhatsNewRelease(
            504,
            listOf(Highlight(AppIcons.Tune, Res.string.whats_new_504_motion)),
        ),
        // Saved places and one-tap "Go to" from Explore (#170).
        WhatsNewRelease(
            505,
            listOf(Highlight(AppIcons.Pin, Res.string.whats_new_505_places)),
        ),
        // Weather along the ride and the cold warning (#167, #231).
        WhatsNewRelease(
            507,
            listOf(Highlight(AppIcons.Cloud, Res.string.whats_new_507_weather)),
        ),
        // Group warnings with their own switches, riders on the ride map with age and distance (#200).
        WhatsNewRelease(
            508,
            listOf(Highlight(AppIcons.Group, Res.string.whats_new_508_group_warnings)),
        ),
        // Home-screen shortcut for a saved ride (#170).
        WhatsNewRelease(
            509,
            listOf(Highlight(AppIcons.Phone, Res.string.whats_new_509_shortcut)),
        ),
        // Group positions between nearby bikes over Bluetooth, without signal (#201).
        WhatsNewRelease(
            510,
            listOf(Highlight(AppIcons.Group, Res.string.whats_new_510_nearby)),
        ),
        // Always-on ride recording and crash detection outside navigation, as settings (#391).
        WhatsNewRelease(
            511,
            listOf(Highlight(AppIcons.Shield, Res.string.whats_new_511_always_on)),
        ),
        // An optional profile picture shown to the ride group, encrypted like the positions.
        WhatsNewRelease(
            512,
            listOf(Highlight(AppIcons.Person, Res.string.whats_new_512_picture)),
        ),
        // New license: PolyForm Noncommercial 1.0.0, commercial licenses on request.
        WhatsNewRelease(
            514,
            listOf(Highlight(AppIcons.Document, Res.string.whats_new_514_license)),
        ),
        // Track mode (#476): laps split at the start/finish line of a circuit, off by default.
        WhatsNewRelease(
            516,
            listOf(Highlight(AppIcons.Timer, Res.string.whats_new_516_track_mode)),
        ),
        // Riding mode per ride (#101): shown in the ride header, the default changes only on request.
        WhatsNewRelease(
            518,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_518_ride_mode)),
        ),
        // "Recompute on roads" from the warning on an imported track with banned roads (#76).
        WhatsNewRelease(
            520,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_520_recompute)),
        ),
        // The ride day and the avoided roads stay with the ride and travel in links and GPX (#79).
        WhatsNewRelease(
            521,
            listOf(Highlight(AppIcons.Calendar, Res.string.whats_new_521_ride_day)),
        ),
        // Satnav-safe GPX (#93): shaping points keep a Zūmo or TomTom on the RidePlan roads.
        WhatsNewRelease(
            524,
            listOf(Highlight(AppIcons.Share, Res.string.whats_new_524_satnav_gpx)),
        ),
        // Offline place search while planning (#90): towns, passes and peaks from the road data.
        WhatsNewRelease(
            525,
            listOf(Highlight(AppIcons.Search, Res.string.whats_new_525_place_search)),
        ),
        // Settings as one-line rows, with the explanation and the options in a sheet (#499).
        WhatsNewRelease(
            526,
            listOf(Highlight(AppIcons.Tune, Res.string.whats_new_526_settings)),
        ),
        // A calmer Explore map (#500, #501): "Where to?" on top, saved places as pins with icons, one Map layers sheet.
        WhatsNewRelease(
            527,
            listOf(Highlight(AppIcons.Layers, Res.string.whats_new_527_map_layers)),
        ),
        // The ride sheet shows only the summary; options, things to know, days, fuel and tolls are one tap deeper (#498).
        WhatsNewRelease(
            528,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_528_simpler_sheet)),
        ),
        // Settings as a list of groups, each on its own screen; every setting in one place (#516, #517, #518).
        WhatsNewRelease(
            529,
            listOf(Highlight(AppIcons.Settings, Res.string.whats_new_529_settings_screens)),
        ),
        // Calmer statistics and outing pages: the essentials first, the rest one tap deeper (#519).
        WhatsNewRelease(
            530,
            listOf(Highlight(AppIcons.Chart, Res.string.whats_new_530_calmer_stats)),
        ),
        // The forecast along the route loads and refreshes by itself, no button (#520).
        WhatsNewRelease(
            531,
            listOf(Highlight(AppIcons.Cloud, Res.string.whats_new_531_auto_weather)),
        ),
        // The rides list in three groups with a ⋮ per ride, a calmer ride page, recorded rides with their figures (#526).
        WhatsNewRelease(
            532,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_532_rides_list)),
        ),
        // Road data and map along the road fetched by themselves while navigating, deleted at the end; no manual download (#521).
        WhatsNewRelease(
            533,
            listOf(Highlight(AppIcons.Map, Res.string.whats_new_533_background_data)),
        ),
        // Calmer curve sheet, riding trends, technique trend, track mode and ride report (#522).
        WhatsNewRelease(
            534,
            listOf(Highlight(AppIcons.Chart, Res.string.whats_new_534_calmer_trends)),
        ),
        // The bike in three parts, crash alert, data and privacy, live sharing, Nostr and You calmer (#522).
        WhatsNewRelease(
            535,
            listOf(Highlight(AppIcons.Tune, Res.string.whats_new_535_calmer_screens)),
        ),
        // One warning at a time on the map, "Things to know" on the ride sheet, calmer map data (#522).
        WhatsNewRelease(
            536,
            listOf(Highlight(AppIcons.Tune, Res.string.whats_new_536_calmer_navigation)),
        ),
        // Corners in town are tagged in the curve list and can be left out of the counts (#508).
        WhatsNewRelease(
            539,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_539_town_corners)),
        ),
        // Fuel prices and toll rates really refresh by themselves every day (#436).
        WhatsNewRelease(
            541,
            listOf(Highlight(AppIcons.Fuel, Res.string.whats_new_541_auto_prices)),
        ),
        // Background-detected rides keep the figures but not the road, unless asked (#505, #504).
        WhatsNewRelease(
            542,
            listOf(Highlight(AppIcons.Shield, Res.string.whats_new_542_background_figures)),
        ),
        // The colour you pick in your profile is now the colour of the app (#539).
        WhatsNewRelease(
            543,
            listOf(Highlight(AppIcons.Tune, Res.string.whats_new_543_accent_colour)),
        ),
        // Weather in its own section on the ride sheet, loaded right away (#544).
        WhatsNewRelease(
            544,
            listOf(Highlight(AppIcons.Cloud, Res.string.whats_new_544_ride_weather)),
        ),
        // The guided tour has a second chapter, More features, with a step on how sharing over Nostr works.
        WhatsNewRelease(
            545,
            listOf(Highlight(AppIcons.Explore, Res.string.whats_new_545_tour_more)),
            offersTour = true,
        ),
        // A service logbook for each bike: what was done, when, at what km and by whom; reminders follow it.
        WhatsNewRelease(
            627,
            listOf(Highlight(AppIcons.Document, Res.string.whats_new_627_logbook)),
        ),
        // A Nostr profile with nickname, bike and optional social links; followed rides show their author (#193).
        WhatsNewRelease(
            628,
            listOf(Highlight(AppIcons.Person, Res.string.whats_new_628_profile)),
        ),
        // The place sheet of a photo spot or viewpoint (OpenStreetMap details, Commons photo); calmer planning (#589).
        WhatsNewRelease(
            629,
            listOf(Highlight(AppIcons.Map, Res.string.whats_new_629_place_sheet)),
        ),
        // The Nostr identity can be saved with a password and restored on another phone (#96).
        WhatsNewRelease(
            730,
            listOf(Highlight(AppIcons.Lock, Res.string.whats_new_730_key_backup)),
        ),
        // The odometer counts on its own switch, also when detected rides are not saved; "Odometer only" is gone (#610).
        WhatsNewRelease(
            767,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_767_odometer)),
        ),
        // The Ride Display: a calm navigation layout with Essential, Touring, Sport and Group profiles (#638).
        WhatsNewRelease(
            780,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_780_ride_display)),
            offersTour = true,
        ),
        // A short opening animation of the logo on a cold start from the launcher, with a switch in Settings.
        WhatsNewRelease(
            793,
            listOf(Highlight(AppIcons.Play, Res.string.whats_new_793_opening)),
        ),
        // Share your live position with a ride group outside a ride: time-limited, opt-in, with a visible notification (#617).
        WhatsNewRelease(
            797,
            listOf(Highlight(AppIcons.Group, Res.string.whats_new_797_room_share)),
        ),
        // Photographer spots and photo places are two kinds with their own pins and sheets (#606, #607).
        WhatsNewRelease(
            804,
            listOf(Highlight(AppIcons.Pin, Res.string.whats_new_804_photo_spots)),
        ),
        // A maintenance list for each bike with a notice after a ride or when the app opens, off until turned on (#611).
        WhatsNewRelease(
            814,
            listOf(Highlight(AppIcons.Garage, Res.string.whats_new_814_maintenance)),
        ),
        // RidePlan can be the default navigation app: geo and navigation links, shared map links open in it (#699).
        WhatsNewRelease(
            831,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_831_default_nav)),
        ),
        // Entries first written with codes 838-850, below the version that shipped them: shown from here on.
        // One configurable launcher widget with presets and slots, off until the rider allows its summary (#643).
        // Rate shared rides after riding them and comment on them; each has its own switch (#194, #195).
        // Report, mute and hide on shared rides: a public NIP-56 report, a local muted list, and a switch for hiding what 3 people you follow reported (#196).
        // Rides across several areas of road data: the areas and their sizes shown before the download, space checked (#664).
        // Instagram links show their picture; the viewpoint details switch lives in Settings; details load in busy cities.
        // A track over a pass closed on the ride day is flagged in the track warnings, like a computed ride (#145).
        WhatsNewRelease(
            1289,
            listOf(
                Highlight(AppIcons.Moto, Res.string.whats_new_838_widgets),
                Highlight(AppIcons.Star, Res.string.whats_new_ride_feedback),
                Highlight(AppIcons.Flag, Res.string.whats_new_841_moderation),
                Highlight(AppIcons.Download, Res.string.whats_new_842_areas),
                Highlight(AppIcons.Pin, Res.string.whats_new_848_instagram_photos),
                Highlight(AppIcons.Snowflake, Res.string.whats_new_850_track_closures),
            ),
        ),
        // Entries first written with codes 851-861, below the version that shipped them: shown from here on.
        // Routes honour timed zones and closures of the ride day, with a switch in the route settings (#150), and curves go down to Some on gravel (#141).
        // An opt-in daily check of followed rides on Wi-Fi, and an optional SOCKS proxy for relays (#160, #161).
        // Choose the data of each Ride Display screen: four slots with a size, edited only when stopped (#641).
        // A bike under 150 cc avoids motorways only in the countries that forbid them for it; a switch in the route settings (#148).
        // Comments and ratings follow the moderation: placeholder with "Show anyway", and a moderation menu on every comment (#196).
        // The author of a ride hides a comment under their own ride with a signed NIP-51 list; readers see the placeholder (#196).
        WhatsNewRelease(
            1290,
            listOf(
                Highlight(AppIcons.Route, Res.string.whats_new_851_ride_day_routing),
                Highlight(AppIcons.Explore, Res.string.whats_new_852_followed_rides),
                Highlight(AppIcons.Tune, Res.string.whats_new_857_ride_layouts),
                Highlight(AppIcons.Map, Res.string.whats_new_858_motorway_countries),
                Highlight(AppIcons.Flag, Res.string.whats_new_860_comment_moderation),
                Highlight(AppIcons.VisibilityOff, Res.string.whats_new_861_author_hides),
            ),
        ),
        // Entries first written with codes 863-868, below the version that shipped them: shown from here on.
        // Room sharing follow-ups: a map button, a reminder 5 minutes before the end and a dashed circle for approximate members (#617).
        // Road data of saved rides is fetched in the background (Wi-Fi, or mobile data up to the limit), with a status card and a Navigate prompt (#418).
        // Touring riding mode for two-up or loaded bikes (#152).
        // Average-speed (Tutor) sections in Italy: warnings at the start and end, the stretch on the map (#155).
        // Home screen widget redesign: header, icons, larger labels, a Fuel preset, a better Custom and a slot picker with a live preview (#695).
        // Cheapest fuel stops in Italy: the price of each station on the route, a stop suggested when it saves at least 1 EUR (#743).
        WhatsNewRelease(
            1291,
            listOf(
                Highlight(AppIcons.Group, Res.string.whats_new_863_room_share_followups),
                Highlight(AppIcons.Download, Res.string.whats_new_864_background_road_data),
                Highlight(AppIcons.Route, Res.string.whats_new_865_touring_mode),
                Highlight(AppIcons.Warning, Res.string.whats_new_866_average_speed),
                Highlight(AppIcons.Fuel, Res.string.whats_new_867_widget_redesign),
                Highlight(AppIcons.Fuel, Res.string.whats_new_868_cheap_fuel),
            ),
        ),
        // Entries first written with codes 869-874, below the version that shipped them: shown from here on.
        // Maintenance on the Garage card, one-tap Done today with Undo, suggested values for valves, plugs and air filter, odometer count for new bikes (#611).
        // "Go to" a saved place from the Rides page: straight to the Ride Display when the road data is ready, otherwise it fetches it and starts by itself (#170).
        // Road condition reports: Report button, map markers, ride sheet list, warnings and switches (#623).
        // Export and import of road condition reports from Settings, Riding: no rider id, imported ones at 40% confidence, undo (#739).
        // Ride reports: GPX and ZIP next to the PDF in the chosen folder, folder error, cloud guidance (#761).
        // Restricted zones (ZTL): soft fill and outline on the map, checked city rules, avoid switch, calmer Ride Display alert, low-emission zones, moped bikes (#287).
        WhatsNewRelease(
            1292,
            listOf(
                Highlight(AppIcons.Moto, Res.string.whats_new_869_maintenance_card),
                Highlight(AppIcons.Pin, Res.string.whats_new_870_quick_trips),
                Highlight(AppIcons.Warning, Res.string.whats_new_871_road_reports),
                Highlight(AppIcons.Document, Res.string.whats_new_872_road_report_data),
                Highlight(AppIcons.Document, Res.string.whats_new_873_report_files),
                Highlight(AppIcons.Warning, Res.string.whats_new_874_ztl),
            ),
        ),
        // Entries first written with codes 875-880, below the version that shipped them: shown from here on.
        // Saved places on the home screen: the Places widget, "Go to" tiles in Custom widgets, launcher shortcuts and a 4-second Cancel strip (#755).
        // Sunset and cold warnings per day: one card with Fix it, the timeline, per-day verdicts, presets and the cold hint on the Ride Display (#231).
        // Group link: "Make new link" for the organiser, and read-only follow links.
        // Fuel left on the widget: the estimate from the last fill-up, Filled up with Undo, the reserve state and the cheapest station nearby (#878).
        // Stable and Beta update channels (#183): Stable is a tested beta, promoted; existing installs stay on Beta.
        // Place search finds cities and towns of the whole world, with no online offer (#90).
        WhatsNewRelease(
            1293,
            listOf(
                Highlight(AppIcons.Pin, Res.string.whats_new_875_places_widget),
                Highlight(AppIcons.Snowflake, Res.string.whats_new_876_sunset_cold),
                Highlight(AppIcons.Group, Res.string.whats_new_877_group_link),
                Highlight(AppIcons.Fuel, Res.string.whats_new_878_fuel_tank),
                Highlight(AppIcons.Download, Res.string.whats_new_879_update_channels),
                Highlight(AppIcons.Search, Res.string.whats_new_880_world_places),
            ),
        ),
        // Entries first written with codes 881-887, below the version that shipped them: shown from here on.
        // Passes, peaks, countries, regions and small villages in the world file (#90).
        // Bike history: logbook and official checks in one timeline, with where each line comes from.
        // Insurance and road tax by date; the widget and the Ride Display say how many days or km are left (overdue: how late).
        // Bike history as an A4 PDF made on the phone, shared through the share sheet; the rider chooses costs, shop names, notes, full plate.
        // Ride plan: one card on the route preview with the days and the fuel stops a long ride needs, each with its reason (885 is reserved).
        // The Ride plan's days: reasons, Move the end, towns, arrival and sunset, Mark day as done.
        WhatsNewRelease(
            1294,
            listOf(
                Highlight(AppIcons.Search, Res.string.whats_new_881_world_passes_regions),
                Highlight(AppIcons.History, Res.string.whats_new_882_bike_history),
                Highlight(AppIcons.Wrench, Res.string.whats_new_883_maintenance_by_date),
                Highlight(AppIcons.Document, Res.string.whats_new_884_bike_history_pdf),
                Highlight(AppIcons.Fuel, Res.string.whats_new_886_ride_plan),
                Highlight(AppIcons.Calendar, Res.string.whats_new_887_ride_plan_days),
            ),
        ),
        // Entries first written with codes 888-893, below the version that shipped them: shown from here on.
        // Music bubble on the Ride Display: drag it to a safe spot, it opens into a slim bar (#836).
        // Groups on their own: create one and invite friends by QR or link with no ride planned, share the position with it for a time, see its members on the map (#835; 885 is reserved).
        // Live sharing indicator: a small pill with the time left under the status bar, a card to prolong or stop (replaces the wide bar).
        // Leave several groups together with Undo; the Groups row of You counts them.
        // Tap a group member or a ride friend on the map: who they are, how fresh and how far, Go there and Open group (#863).
        // Inside a private zone live sharing sends the approximate area instead of nothing; a setting turns it back to nothing (#866).
        WhatsNewRelease(
            1295,
            listOf(
                Highlight(AppIcons.Play, Res.string.whats_new_888_music_bubble),
                Highlight(AppIcons.Group, Res.string.whats_new_889_groups),
                Highlight(AppIcons.Group, Res.string.whats_new_890_live_pill),
                Highlight(AppIcons.Group, Res.string.whats_new_891_groups_leave),
                Highlight(AppIcons.Group, Res.string.whats_new_892_member_card),
                Highlight(AppIcons.Pin, Res.string.whats_new_893_zone_area),
            ),
        ),
        // The location button explains and opens the phone's location settings when location is off (#846).
        WhatsNewRelease(
            1298,
            listOf(Highlight(AppIcons.MyLocation, Res.string.whats_new_1298_location_off)),
        ),
        // Duplicate several rides at once from the selection bar of the Rides list, with Undo (#849).
        WhatsNewRelease(
            1299,
            listOf(Highlight(AppIcons.Copy, Res.string.whats_new_1299_duplicate_many)),
        ),
        // Rides list: the magnifier shows only when the list is long; one sheet sorts and filters by length, duration, dates, bike; active filters are chips (#845).
        WhatsNewRelease(
            1300,
            listOf(Highlight(AppIcons.Search, Res.string.whats_new_1300_rides_filters)),
        ),
        // Ride details: Created by and Received from on the ride page, the nickname that travels with a shared ride and its switch (#847).
        WhatsNewRelease(
            1301,
            listOf(Highlight(AppIcons.Person, Res.string.whats_new_1301_ride_details)),
        ),
        // Fix it also offers the shorter variant of the ride when it gets there in the light: distance, arrival and what it fixes shown first, Undo after (#768).
        WhatsNewRelease(
            1302,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_1302_shorter_variant)),
        ),
        // After a route update the map shows the old road in grey under the new one, with a banner, and the card says the km change (#159).
        WhatsNewRelease(
            1303,
            listOf(Highlight(AppIcons.Route, Res.string.whats_new_1303_old_route)),
        ),
        // Day by day: "Day N of M done" on the Ride Display at a day's end, only the next day of the Ride plan has Go day N (#821).
        WhatsNewRelease(
            1304,
            listOf(Highlight(AppIcons.Calendar, Res.string.whats_new_1304_day_by_day)),
        ),
        // Share several rides at once from the selection in Rides: one link and QR when they fit, one file when they do not (#850).
        WhatsNewRelease(
            1305,
            listOf(Highlight(AppIcons.Share, Res.string.whats_new_1305_share_many)),
        ),
        // A richer guided tour: steps for groups, Ride plan, Fix it, own pace, rides search and widgets, and the functions each More features step covers (#885).
        WhatsNewRelease(
            1306,
            listOf(Highlight(AppIcons.Explore, Res.string.whats_new_1306_tour_update)),
            offersTour = true,
        ),
        // Private zones and saved places share one place input: search, Where I am now, a saved place, coordinates folded; no more ride start/finish guesses (#897).
        WhatsNewRelease(
            1426,
            listOf(Highlight(AppIcons.Pin, Res.string.whats_new_1426_place_input)),
        ),
        // The Stable / Stable + Beta choice moved into the sheet of Automatic updates, which shows the current channel (#929).
        WhatsNewRelease(
            1464,
            listOf(Highlight(AppIcons.Download, Res.string.whats_new_1464_channel_in_auto)),
        ),
        // Elevation gain and max altitude on the ride page and in the shared text, from terrain data fetched in the background during navigation, with three switches (#84).
        WhatsNewRelease(
            1483,
            listOf(Highlight(AppIcons.Landscape, Res.string.whats_new_1483_elevation)),
        ),
        // Settings reorganised into seven pages with titled sections and a collapsed Advanced group; every row is searchable (#896).
        WhatsNewRelease(
            1535,
            listOf(Highlight(AppIcons.Settings, Res.string.whats_new_1535_settings_pages)),
        ),
        // A group member who navigates to you is announced: a notification and a chip with name and time, two switches (#967).
        WhatsNewRelease(
            1545,
            listOf(Highlight(AppIcons.Person, Res.string.whats_new_1545_riding_to_you)),
        ),
        // Sharing with the group goes on for a set time when navigation ends, with a switch (#972).
        WhatsNewRelease(
            1546,
            listOf(Highlight(AppIcons.Person, Res.string.whats_new_1546_keep_sharing)),
        ),
        // "Go there" on a member's card on the map shares with their group and follows them, behind a switch (#974).
        WhatsNewRelease(
            1547,
            listOf(Highlight(AppIcons.Person, Res.string.whats_new_1547_go_there_shares)),
        ),
        // "Ride together" lists the groups you already have next to New group, and a ride's group can be changed, behind a switch (#973).
        WhatsNewRelease(
            1548,
            listOf(Highlight(AppIcons.Group, Res.string.whats_new_1548_existing_groups)),
        ),
        // By a stop but not on its point, a countdown goes on to the next one (#1001); "Stop here" or "Ride through" on the tapped stop (#1002).
        WhatsNewRelease(
            1575,
            listOf(
                Highlight(AppIcons.Pin, Res.string.whats_new_1575_near_stop),
                Highlight(AppIcons.Route, Res.string.whats_new_1575_stop_or_through),
            ),
        ),
        // The jobs of the service chosen by the rider, limits with minus and plus, and a shorter bike page (#1043).
        WhatsNewRelease(
            1752,
            listOf(Highlight(AppIcons.Wrench, Res.string.whats_new_1752_service)),
        ),
        // A bike is added in three steps, with make, model and year to choose (#1043).
        WhatsNewRelease(
            1771,
            listOf(Highlight(AppIcons.Add, Res.string.whats_new_1771_add_bike)),
        ),
        // The models come from a data file that grows on its own (#1043).
        WhatsNewRelease(
            1776,
            listOf(Highlight(AppIcons.Moto, Res.string.whats_new_1776_bike_models)),
        ),
    )

    val codes: Set<Int> get() = releases.mapTo(mutableSetOf()) { it.code }

    fun release(code: Int): WhatsNewRelease? = releases.firstOrNull { it.code == code }
}
