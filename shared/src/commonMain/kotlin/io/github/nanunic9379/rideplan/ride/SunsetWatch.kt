package io.github.nanunic9379.rideplan.ride

/**
 * "You arrive after sunset" (#231), on the ride sheet and during navigation. Pure arithmetic on
 * [SolarTimes]: the phone's UTC offset and the current time are passed in.
 *
 * Rides have no date: the planned times of the sheet are on the phone's clock today, as the
 * road notes read them.
 */
object SunsetWatch {
    private const val MINUTE_MILLIS = 60_000L
    private const val DAY_MILLIS = 86_400_000L

    /** While the warning shows in navigation, the ETA gets this much slack before it is withdrawn. */
    const val HYSTERESIS_MINUTES = 5

    /** The first stop reached after dark, and the sunset that began that night. */
    data class SheetWarning(val stopIndex: Int, val sunsetMillis: Long)

    /** UTC epoch millis of the phone's midnight that starts the day of [nowMillis]. */
    fun localMidnight(nowMillis: Long, offsetMinutes: Int): Long {
        val shift = offsetMinutes * MINUTE_MILLIS
        return (nowMillis + shift).floorDiv(DAY_MILLIS) * DAY_MILLIS - shift
    }

    /** The clock reading of [epochMillis] on a phone [offsetMinutes] ahead of UTC, as minutes after midnight. */
    fun clockMinutes(epochMillis: Long, offsetMinutes: Int): Int =
        (epochMillis.floorDiv(MINUTE_MILLIS) + offsetMinutes).mod(StopPlan.MINUTES_PER_DAY.toLong()).toInt()

    /**
     * The first stop after the start whose arrival in [table] falls after sunset at that stop,
     * or null when every arrival is in daylight or no time is known. [midnightMillis] is the
     * phone's midnight of the first day ([localMidnight]).
     * Arrivals of later days are minutes past that midnight, so each day is judged on its own date.
     */
    fun forSheet(table: Timetable, stops: List<Stop>, midnightMillis: Long): SheetWarning? {
        for (row in table.rows) {
            if (row.index == 0) continue
            val arrival = row.arrival ?: continue
            val stop = stops.getOrNull(row.index) ?: continue
            val at = midnightMillis + arrival * MINUTE_MILLIS
            val sunset = SolarTimes.sunsetOfNight(at, stop.point) ?: continue
            return SheetWarning(row.index, sunset)
        }
        return null
    }

    /**
     * The sunset to warn about during navigation: the sun is still up for the rider now but will
     * be down at [destination] when the ride gets there ([etaMillis]). Null when it is already
     * dark (nothing to warn about) or the arrival is in daylight. [shown]: the warning is on
     * screen, so the ETA is read a few minutes later to stop it flickering around the sunset.
     */
    fun forNavigation(nowMillis: Long, etaMillis: Long, position: LatLon, destination: LatLon, shown: Boolean = false): Long? {
        if (SolarTimes.isDark(nowMillis, position)) return null
        val eta = etaMillis + if (shown) HYSTERESIS_MINUTES * MINUTE_MILLIS else 0L
        val sunset = SolarTimes.sunsetOfNight(eta, destination) ?: return null
        return sunset.takeIf { it > nowMillis }
    }
}
