package io.github.nanunic9379.rideplan.nav

/**
 * Tells when enough of a ride was ridden to call it begun (#988): [BEGUN_M] along its road, or a quarter
 * of a shorter ride. A few streets to the fuel station are not enough: the ride still starts from its beginning.
 */
class BegunMeter {
    private var ridden = 0.0
    private var last: Double? = null
    private var from = 0.0
    private var told = false

    /** The road was computed again: metres along it start over. Those before [fromM] lead to the start of the ride and do not count. */
    fun newRoad(fromM: Double = 0.0) {
        last = null
        from = fromM
    }

    /** [alongM]: metres along a road of [lengthM], null off it or on a detour. True once, when the ride is begun. */
    fun onUpdate(alongM: Double?, lengthM: Double): Boolean {
        val before = last
        last = alongM
        if (told || alongM == null || before == null || before < from) return false
        // A jump (a GPS gap, another pass of the same road) is not ridden road.
        val step = alongM - before
        if (step > 0 && step < MAX_STEP_M) ridden += step
        told = ridden >= minOf(BEGUN_M, (lengthM - from) / 4)
        return told
    }

    companion object {
        const val BEGUN_M = 5_000.0
        private const val MAX_STEP_M = 1_000.0
    }
}
