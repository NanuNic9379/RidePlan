package io.github.nanunic9379.rideplan.profile

/**
 * The road surface of an outing, as the rider remembers it (#296 D1). Only ever chosen by the
 * rider, never inferred; no value means "not specified". Stored by [name] so the file stays
 * readable, and an unknown value from a newer version reads as "not specified".
 */
enum class RoadSurface {
    DRY, DAMP, WET, MIXED;

    companion object {
        fun of(code: String?): RoadSurface? = entries.firstOrNull { it.name == code }
    }
}
