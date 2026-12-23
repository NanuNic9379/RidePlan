package io.github.nanunic9379.rideplan.ride

/**
 * The rider's thresholds for the sunset and cold warnings (#231), picked from presets in Settings
 * instead of typed as free numbers. The defaults are what the warnings did before the presets
 * existed: cold at 5 degrees, dark at sunset. Ice stays fixed at [RideWeather.ICE_C].
 */
data class WarnThresholds(
    /** Cold at or below this, in degrees Celsius: one of [COLD_PRESETS]. */
    val coldC: Int = DEFAULT_COLD_C,
    /** The ride counts as dark this many minutes before sunset: one of [DARK_PRESETS]. */
    val darkLeadMinutes: Int = 0,
) {
    companion object {
        val COLD_PRESETS = listOf(3, 5, 8)
        val DARK_PRESETS = listOf(0, 15, 30)
        const val DEFAULT_COLD_C = 5

        /** Thresholds from stored values; a value that is not a preset (an odd file) falls back to the default. */
        fun of(coldC: Int, darkLeadMinutes: Int) = WarnThresholds(
            coldC.takeIf { it in COLD_PRESETS } ?: DEFAULT_COLD_C,
            darkLeadMinutes.takeIf { it in DARK_PRESETS } ?: 0,
        )
    }
}
