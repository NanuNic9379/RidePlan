package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.resources.*
import org.jetbrains.compose.resources.StringResource

/**
 * The functions each step of the "More features" chapter covers (#885), as data: every entry is one
 * string `tour_fn_<step key>_<n>` written "Function|Where to find it or its switch", shown in the
 * collapsed "Included functions" row of the step card. The basics have none. A test checks that
 * every "More features" step has at least one and that every string exists in every language.
 */
object TourFunctions {
    /** The function strings of [step], in the order shown; empty for a step of the basics. */
    fun of(step: TourStep): List<StringResource> = byStep[step].orEmpty()

    /** One entry split into the function and where it is, or the whole text when it has no place. */
    fun split(entry: String): Pair<String, String?> {
        val cut = entry.indexOf(SEPARATOR)
        return if (cut < 0) entry.trim() to null else entry.substring(0, cut).trim() to entry.substring(cut + 1).trim().ifEmpty { null }
    }

    /** Separates the function from its place in a function string. */
    const val SEPARATOR = '|'

    private val byStep: Map<TourStep, List<StringResource>> = mapOf(
        TourStep.LAYERS to listOf(
            Res.string.tour_fn_layers_1,
            Res.string.tour_fn_layers_2,
            Res.string.tour_fn_layers_3,
            Res.string.tour_fn_layers_4,
        ),
        TourStep.PHOTO_SPOTS to listOf(
            Res.string.tour_fn_photo_spots_1,
            Res.string.tour_fn_photo_spots_2,
            Res.string.tour_fn_photo_spots_3,
        ),
        TourStep.ROUTE_OPTIONS to listOf(
            Res.string.tour_fn_route_options_1,
            Res.string.tour_fn_route_options_2,
            Res.string.tour_fn_route_options_3,
            Res.string.tour_fn_route_options_4,
            Res.string.tour_fn_route_options_5,
        ),
        TourStep.KNOW to listOf(
            Res.string.tour_fn_know_1,
            Res.string.tour_fn_know_2,
            Res.string.tour_fn_know_3,
            Res.string.tour_fn_know_4,
            Res.string.tour_fn_know_5,
        ),
        TourStep.WARNINGS to listOf(
            Res.string.tour_fn_warnings_1,
            Res.string.tour_fn_warnings_2,
            Res.string.tour_fn_warnings_3,
            Res.string.tour_fn_warnings_4,
            Res.string.tour_fn_warnings_5,
            Res.string.tour_fn_warnings_6,
        ),
        TourStep.FIX_IT to listOf(
            Res.string.tour_fn_fix_it_1,
            Res.string.tour_fn_fix_it_2,
            Res.string.tour_fn_fix_it_3,
            Res.string.tour_fn_fix_it_4,
            Res.string.tour_fn_fix_it_5,
            Res.string.tour_fn_fix_it_6,
        ),
        TourStep.FUEL to listOf(
            Res.string.tour_fn_fuel_1,
            Res.string.tour_fn_fuel_2,
            Res.string.tour_fn_fuel_3,
            Res.string.tour_fn_fuel_4,
            Res.string.tour_fn_fuel_5,
            Res.string.tour_fn_fuel_6,
        ),
        TourStep.WEATHER to listOf(
            Res.string.tour_fn_weather_1,
            Res.string.tour_fn_weather_2,
            Res.string.tour_fn_weather_3,
            Res.string.tour_fn_weather_4,
        ),
        TourStep.RIDE_PLAN to listOf(
            Res.string.tour_fn_ride_plan_1,
            Res.string.tour_fn_ride_plan_2,
            Res.string.tour_fn_ride_plan_3,
            Res.string.tour_fn_ride_plan_4,
            Res.string.tour_fn_ride_plan_5,
            Res.string.tour_fn_ride_plan_6,
            Res.string.tour_fn_ride_plan_7,
        ),
        TourStep.RIDER_PACE to listOf(
            Res.string.tour_fn_rider_pace_1,
            Res.string.tour_fn_rider_pace_2,
        ),
        TourStep.RIDES_SEARCH to listOf(
            Res.string.tour_fn_rides_search_1,
            Res.string.tour_fn_rides_search_2,
            Res.string.tour_fn_rides_search_3,
            Res.string.tour_fn_rides_search_4,
            Res.string.tour_fn_rides_search_5,
        ),
        TourStep.OFFLINE to listOf(
            Res.string.tour_fn_offline_1,
            Res.string.tour_fn_offline_2,
            Res.string.tour_fn_offline_3,
            Res.string.tour_fn_offline_4,
            Res.string.tour_fn_offline_5,
            Res.string.tour_fn_offline_6,
        ),
        TourStep.VOICE to listOf(
            Res.string.tour_fn_voice_1,
            Res.string.tour_fn_voice_2,
        ),
        TourStep.RIDE_DISPLAY to listOf(
            Res.string.tour_fn_ride_display_1,
            Res.string.tour_fn_ride_display_2,
            Res.string.tour_fn_ride_display_3,
            Res.string.tour_fn_ride_display_4,
            Res.string.tour_fn_ride_display_5,
        ),
        TourStep.WIDGETS to listOf(
            Res.string.tour_fn_widgets_1,
            Res.string.tour_fn_widgets_2,
            Res.string.tour_fn_widgets_3,
            Res.string.tour_fn_widgets_4,
            Res.string.tour_fn_widgets_5,
            Res.string.tour_fn_widgets_6,
        ),
        TourStep.NOSTR_WHAT to listOf(
            Res.string.tour_fn_nostr_what_1,
            Res.string.tour_fn_nostr_what_2,
        ),
        TourStep.LIVE_SHARE to listOf(
            Res.string.tour_fn_live_share_1,
            Res.string.tour_fn_live_share_2,
            Res.string.tour_fn_live_share_3,
            Res.string.tour_fn_live_share_4,
            Res.string.tour_fn_live_share_5,
            Res.string.tour_fn_live_share_6,
        ),
        TourStep.NOSTR_KEY to listOf(
            Res.string.tour_fn_nostr_key_1,
            Res.string.tour_fn_nostr_key_2,
            Res.string.tour_fn_nostr_key_3,
        ),
        TourStep.NOSTR_RELAYS to listOf(
            Res.string.tour_fn_nostr_relays_1,
            Res.string.tour_fn_nostr_relays_2,
            Res.string.tour_fn_nostr_relays_3,
            Res.string.tour_fn_nostr_relays_4,
        ),
        TourStep.NOSTR_MODERATION to listOf(
            Res.string.tour_fn_nostr_moderation_1,
            Res.string.tour_fn_nostr_moderation_2,
            Res.string.tour_fn_nostr_moderation_3,
        ),
        TourStep.RIDE_FEEDBACK to listOf(
            Res.string.tour_fn_ride_feedback_1,
            Res.string.tour_fn_ride_feedback_2,
            Res.string.tour_fn_ride_feedback_3,
        ),
    )
}
