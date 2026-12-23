package io.github.nanunic9379.rideplan.nav.hints

import io.github.nanunic9379.rideplan.nav.NavWarning

/** How much a hint matters: the arbiter shows the lowest ordinal first. */
enum class HintPriority {
    /** Cameras, average speed: never hidden, always spoken. */
    CRITICAL,
    /** Low range: never hidden behind a lesser hint, never cycled away. */
    SAFETY,
    /** Trip hints (sunset, cold, break, group, detour, ZTL, road condition): the rider may cycle through them. */
    TRIP,
    /** Information (cheap fuel): only while the bike is stopped or slow. */
    INFO,
}

/**
 * One card that wants the rider's attention. [id] is stable across re-routes: the kind plus the
 * id of what it is about (station, zone, destination), never a list index.
 */
data class Hint(
    val id: String,
    val kind: NavWarning,
    val priority: HintPriority = kind.priority,
)
