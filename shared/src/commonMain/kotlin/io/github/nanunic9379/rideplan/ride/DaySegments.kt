package io.github.nanunic9379.rideplan.ride

/**
 * One stretch of a day between two stops of the ride sheet (#231), for the timeline "Along the
 * route": when and where, how far, the temperature at its two ends (when there is a forecast) and
 * whether it is dark there. Times are UTC epoch millis.
 */
class DaySegment(
    val from: Int,
    val to: Int,
    val startMillis: Long,
    val endMillis: Long,
    val km: Double,
    val tempFromC: Double?,
    val tempToC: Double?,
    /** From this instant the stretch counts as dark; null = all in daylight. */
    val darkFromMillis: Long?,
) {
    val minC: Double? get() = listOfNotNull(tempFromC, tempToC).minOrNull()
}

object DaySegments {
    private const val MINUTE_MILLIS = 60_000L

    /**
     * The segments of [plan]'s day between the stops of the sheet. [firstDayMidnight]: the phone's
     * midnight of the ride's first day; [legKm]: the distance of each leg from a stop to the next
     * (any scale, rescaled to [totalKm]); [forecast]: the stops of a forecast for the ride.
     */
    fun of(
        plan: DayPlan,
        stops: List<Stop>,
        firstDayMidnight: Long,
        sunsetMillis: Long?,
        legKm: List<Double>,
        totalKm: Double,
        forecast: List<StopWeather>,
        leadMinutes: Int,
    ): List<DaySegment> {
        val ids = (listOfNotNull(plan.startIndex) + plan.minutes.keys)
            .distinct()
            .filter { RideWeather.shownOnSheet(it, stops.size, stops.getOrNull(it) ?: return emptyList()) }
            .sorted()
        val at = { i: Int -> plan.minutes[i] ?: plan.startMinutes?.takeIf { i == plan.startIndex }?.let { (plan.day - 1) * StopPlan.MINUTES_PER_DAY + it } }
        val sum = legKm.sum()
        val scale = if (sum > 0) totalKm / sum else 1.0
        val temp = { i: Int -> forecast.firstOrNull { it.stop == i }?.let { RideWeather.tempAt(it) } }
        return ids.zipWithNext().mapNotNull { (a, b) ->
            val start = at(a) ?: return@mapNotNull null
            val end = at(b) ?: return@mapNotNull null
            val km = (a until b).sumOf { legKm.getOrElse(it) { 0.0 } } * scale
            val startMillis = firstDayMidnight + start * MINUTE_MILLIS
            val endMillis = firstDayMidnight + end * MINUTE_MILLIS
            val darkAt = sunsetMillis?.let { it - leadMinutes * MINUTE_MILLIS }?.takeIf { endMillis > it }?.let { maxOf(it, startMillis) }
            DaySegment(a, b, startMillis, endMillis, km, temp(a), temp(b), darkAt)
        }
    }
}
