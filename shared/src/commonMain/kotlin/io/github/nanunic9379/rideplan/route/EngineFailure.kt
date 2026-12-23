package io.github.nanunic9379.rideplan.route

/**
 * What the rider is told when the routing engine refuses a request (#843). The engine's own text
 * (`ValhallaError(code=150, Exceeded max locations: 50)`) is for logs and diagnostics only: it is
 * never shown, only mapped to one of these.
 */
enum class EngineFailure {
    /** 150: more locations in one request than the engine takes. */
    TOO_MANY_STOPS,

    /** 151, 154: the ride is longer than the engine computes in one go. */
    TOO_LONG,

    /** 155, 156: too many or too large areas to avoid. */
    TOO_MANY_AVOIDS,

    /** 17x (stop far from any road, unconnected area) and 44x (no path): there is no road. */
    NO_ROAD,

    /** Anything else, or no code at all. */
    GENERIC;

    companion object {
        private val CODE = Regex("""code=(\d{3})\b""")

        /** The failure for the engine's raw [detail] (the `code=NNN` of its error), [GENERIC] if unknown. */
        fun of(detail: String?): EngineFailure {
            val code = detail?.let { CODE.find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: return GENERIC
            return when (code) {
                150 -> TOO_MANY_STOPS
                151, 154 -> TOO_LONG
                155, 156 -> TOO_MANY_AVOIDS
                in 170..179, in 440..449 -> NO_ROAD
                else -> GENERIC
            }
        }
    }
}
