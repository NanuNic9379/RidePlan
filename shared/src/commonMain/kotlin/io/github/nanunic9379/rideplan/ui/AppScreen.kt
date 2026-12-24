package io.github.nanunic9379.rideplan.ui

import androidx.compose.animation.ContentTransform

/**
 * The screens the app switches between at the top (#463), and how one gives way to another.
 * The personal area animates its own pages (see [Motion.page]).
 */
enum class AppScreen(val map: Boolean) {
    /** Turn-by-turn navigation. */
    NAVIGATION(map = true),
    /** A ride open on the map: planning, preview, a saved ride. */
    RIDE_MAP(map = true),
    WELCOME(map = false),
    /** Community rides (#98): their own map with a list of rides other riders published. */
    EXPLORE_RIDES(map = true),
    /** The Map tab, with the bottom bar. */
    EXPLORE(map = true),
    /** The Rides and You tabs and the pages opened on them. */
    PERSONAL(map = false);

    companion object {
        /**
         * From one map screen to another the change is instant: two maps never draw at the same
         * time, and the map itself is never animated. Any other change is a fade ([Motion.screen]):
         * there is no "forward" between home and the map, and a fade never moves the map.
         */
        fun transition(from: AppScreen, to: AppScreen): ContentTransform =
            if (from.map && to.map) Motion.instant else Motion.screen
    }
}
