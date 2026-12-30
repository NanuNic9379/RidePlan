package io.github.nanunic9379.rideplan.ride

/**
 * What the sunset and cold checks say about one day of the ride (#231): the verdict the ride sheet
 * shows, one per day of a multi-day trip so the rider sees which day to change.
 *
 * [dateDay]: the day's date (days since 1970-01-01). [sunsetMillis]: the sunset that day at the
 * end of the day (UTC epoch millis). [dark]: the first stop reached in the dark, [darkMinutes]:
 * how long the ride is in the dark at the end of the day, negative when the arrival is only
 * inside the "count as dark" lead before sunset. [lightLeftMinutes]: daylight left on arrival.
 * [leaveEarlierMinutes]: the shift that fixes the sunset warning, null when none is needed or it
 * would be too long. [cold]: the coldest stop at or below the cold threshold.
 */
class DayVerdict(
    val day: Int,
    val dateDay: Int,
    val plan: DayPlan,
    val sunsetMillis: Long?,
    val arriveMillis: Long?,
    val dark: SunsetWatch.SheetWarning?,
    val darkMinutes: Int?,
    val lightLeftMinutes: Int?,
    val leaveEarlierMinutes: Int?,
    val cold: RideWeather.Cold?,
    val lowestC: Double?,
) {
    val isDark: Boolean get() = dark != null
    val isCold: Boolean get() = cold != null

    /** Something to fix on this day. */
    val needsFix: Boolean get() = isDark || isCold
}

object DayVerdicts {
    private const val MINUTE_MILLIS = 60_000L
    private const val DAY_MILLIS = 86_400_000L

    /**
     * The verdict of every day of [plans]. [firstDayMidnight]: the phone's midnight (UTC epoch
     * millis) of the ride's first day; [firstDate]: that day as days since 1970-01-01; [offsetMinutes]:
     * the phone's UTC offset. [forecast]: the stops of a forecast that matches the ride (empty when
     * there is none), which is split among the days by the stops each day reaches.
     */
    fun of(
        plans: List<DayPlan>,
        stops: List<Stop>,
        firstDayMidnight: Long,
        firstDate: Int,
        offsetMinutes: Int,
        forecast: List<StopWeather>,
        thresholds: WarnThresholds = WarnThresholds(),
    ): List<DayVerdict> = plans.mapIndexed { d, plan ->
        val dayMidnight = firstDayMidnight + d * DAY_MILLIS
        val lead = thresholds.darkLeadMinutes
        val arriveMillis = plan.arriveMinutes?.let { dayMidnight + it * MINUTE_MILLIS }.takeIf { plan.hasTimes }
        // The sunset that day at the end of the day: the evening after the solar noon there.
        // Far from the phone's zone the day runs on the clock of the place.
        val shift = stops.firstOrNull()?.let { SolarTimes.clockShiftMinutes(plan.end, it.point, offsetMinutes) } ?: 0
        val sunset = SolarTimes.sunsetOnClock(dayMidnight + DAY_MILLIS / 2, plan.end, shift)
        val atStop = if (plan.hasTimes) SunsetWatch.forArrivals(plan.arrivals, stops, firstDayMidnight, lead, from = 1, offsetMinutes = offsetMinutes) else null
        val atEnd = if (atStop == null && arriveMillis != null) {
            SolarTimes.sunsetOfNightOnClock(arriveMillis + lead * MINUTE_MILLIS, plan.end, shift)?.let { SunsetWatch.SheetWarning(plan.endIndex ?: -1, it) }
        } else null
        val dark = atStop ?: atEnd
        val darkMinutes = if (dark != null && arriveMillis != null) {
            ((arriveMillis - dark.sunsetMillis) / MINUTE_MILLIS).toInt()
        } else null
        val left = if (dark == null && sunset != null && arriveMillis != null) ((sunset - arriveMillis) / MINUTE_MILLIS).toInt().coerceAtLeast(0) else null
        val fix = if (dark != null && arriveMillis != null) LeaveEarlier.minutes(arriveMillis, dark.sunsetMillis, lead) else null
        val mine = forecast.filter { it.stop in plan.minutes.keys }
        DayVerdict(
            day = plan.day,
            dateDay = firstDate + d,
            plan = plan,
            sunsetMillis = dark?.sunsetMillis ?: sunset,
            arriveMillis = arriveMillis,
            dark = dark,
            darkMinutes = darkMinutes,
            lightLeftMinutes = left,
            leaveEarlierMinutes = fix,
            cold = RideWeather.cold(mine, thresholds.coldC.toDouble()),
            lowestC = mine.minOfOrNull { RideWeather.tempAt(it) },
        )
    }

    /** The day to change first: the one with the most to fix, the earlier one on a tie; null when none needs it. */
    fun worst(verdicts: List<DayVerdict>): DayVerdict? =
        verdicts.filter { it.needsFix }.maxByOrNull { (if (it.isDark) 1 else 0) + (if (it.isCold) 1 else 0) }
}

/**
 * The cold hint of navigation (#231): speaks and shows when the cold stop of the forecast is within
 * [AHEAD_KM] of the rider, once the rider has not passed it.
 */
object ColdAhead {
    /** The hint shows this far ahead of the cold point, in kilometres. */
    const val AHEAD_KM = 25.0

    /** The cold stop ahead: its index in the ride and the road kilometres to it. */
    class Hint(val stop: Int, val km: Double, val tempC: Double, val ice: Boolean)

    /**
     * The nearest cold stop of [forecast] that is ahead of the rider and within [AHEAD_KM] of the
     * road. [alongKm]: where the rider is on the route; [stopAlongKm]: where a ride stop sits on
     * it, by ride stop index (null = unknown, left out). Cold is judged at [coldC].
     */
    fun pick(forecast: List<StopWeather>, alongKm: Double, stopAlongKm: (Int) -> Double?, coldC: Double): Hint? =
        forecast.mapNotNull { w ->
            val temp = RideWeather.tempAt(w)
            if (temp > coldC) return@mapNotNull null
            val at = stopAlongKm(w.stop) ?: return@mapNotNull null
            val ahead = at - alongKm
            if (ahead < 0 || ahead > AHEAD_KM) null else Hint(w.stop, ahead, temp, temp <= RideWeather.ICE_C)
        }.minByOrNull { it.km }

    /**
     * The coldest place within [AHEAD_KM] ahead of the rider on the weather along the route:
     * judged at the time the rider gets there ([etaAt]: when the rider is at a distance along
     * the route, from the time model), so a late rider reads a later forecast hour and the
     * pass between two stops counts. [stopAt] names the ride stop nearest to a distance along
     * the route (the hint says "on <stop>"); its index is [Hint.stop].
     */
    fun pickRoute(model: WeatherModel, alongM: Double, etaAt: (Double) -> Long, stopAt: (Double) -> Int?, coldC: Double): Hint? {
        val cold = model.coldestAhead(alongM, coldC, etaAt, AHEAD_KM * 1000.0) ?: return null
        val stop = stopAt(cold.alongM) ?: return null
        return Hint(stop, (cold.alongM - alongM) / 1000.0, cold.tempC, cold.tempC <= RideWeather.ICE_C)
    }
}

/** Why the cold check says what it says on the ride sheet (#231); the edge cases of the canvas. */
enum class ColdStatus {
    /** "Cold warnings" is off: nothing about the cold shows. */
    OFF,

    /** "Weather along the ride" is off, or the phone cannot fetch: the forecast is the one input. */
    WEATHER_OFF,

    /** The ride day is past the forecast's horizon: it can be checked later. */
    TOO_FAR,

    /** Asking for the forecast (or about to). */
    LOADING,

    /** No forecast for this ride and none could be fetched (offline, never loaded). */
    UNAVAILABLE,

    /** A forecast for this ride is there; it is the freshly fetched one. */
    CHECKED,

    /** A forecast for this ride is there, but it could not be refreshed (offline or too old): its age shows. */
    KEPT,
    ;

    companion object {
        /**
         * The status. [rideDay]: the first day of the ride (days since 1970-01-01), [today] the
         * phone's day. [forecastCurrent]: a forecast kept for exactly this ride, day and times.
         * [failed]: the last attempt to fetch failed; [stale]: the kept forecast is due a refresh.
         */
        fun of(
            coldOn: Boolean,
            weatherOn: Boolean,
            canFetch: Boolean,
            rideDay: Int,
            today: Int,
            forecastCurrent: Boolean,
            loading: Boolean,
            failed: Boolean,
            stale: Boolean,
        ): ColdStatus = when {
            !coldOn -> OFF
            !weatherOn || !canFetch -> WEATHER_OFF
            rideDay >= today + RideWeather.HORIZON_DAYS -> TOO_FAR
            forecastCurrent && (failed || (stale && !loading)) -> KEPT
            forecastCurrent -> CHECKED
            failed -> UNAVAILABLE
            else -> LOADING
        }

        /** The first day a ride on [rideDay] can be checked: the forecast reaches [RideWeather.HORIZON_DAYS] ahead. */
        fun checkableFrom(rideDay: Int): Int = rideDay - (RideWeather.HORIZON_DAYS - 1)
    }
}
