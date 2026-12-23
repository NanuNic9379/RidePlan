package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.civilDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The forecast at one stop of the ride (#167), read at [at] (UTC epoch millis), the time the
 * ride sheet expects the group there. [elevationM]: the height the forecast is for (that of the
 * rounded point sent, not of the stop).
 */
@Serializable
data class StopWeather(
    val stop: Int,
    val at: Long,
    val tempC: Double,
    val rainChance: Int? = null,
    val rainMm: Double = 0.0,
    val windKmh: Double = 0.0,
    val gustKmh: Double? = null,
    val elevationM: Double? = null,
    /**
     * The height of the stop itself (#231), when known, to correct the forecast of the grid point
     * to the road ([RideWeather.tempAt]); null = use the forecast as it is.
     */
    val pointElevationM: Double? = null,
    /** Open-Meteo's WMO `weather_code` of the hour, for the condition icon; null in older kept forecasts. */
    val code: Int? = null,
)

/**
 * The last forecast fetched for a ride (#167), kept with it so it can be read again without
 * signal. [date]: the ride day it is for ([RideWeather.localDay]); [key]: the stops, rounded
 * points and hours it was asked for, to tell when the ride or its times changed since.
 */
@Serializable
data class RideForecast(
    val fetchedAt: Long,
    val date: Int,
    val key: String,
    val stops: List<StopWeather>,
    /**
     * The same forecast along the route, one short hourly run per point (stops and points between
     * them, [RoutePointWeather]); empty in forecasts kept before it. Read through [WeatherModel].
     */
    val route: List<RoutePointWeather> = emptyList(),
) {
    /** The weather along the route, or null when this forecast was kept without it. */
    fun model(): WeatherModel? = route.takeIf { it.isNotEmpty() }?.let { WeatherModel(it) }
}

/**
 * Weather along the ride (#167) and the cold warning (#231), from Open-Meteo's free forecast
 * (CC BY 4.0, no key, no account). Fetched by itself when the ride sheet shows (#520), and only
 * coarse points: each stop of
 * the sheet is rounded to a grid ([FINE_STEP], the start and finish to [COARSE_STEP]) so the
 * request never carries the exact place someone leaves from or goes to. Nothing else is sent:
 * no name, no ride, no identifier. Pure functions: the platform only does the GET.
 */
object RideWeather {
    private const val MINUTE_MILLIS = 60_000L
    private const val HOUR_MILLIS = 3_600_000L
    private const val DAY_MILLIS = 86_400_000L

    const val BASE_URL = "https://api.open-meteo.com/v1/forecast"

    /** Days of forecast Open-Meteo gives, today included. */
    const val HORIZON_DAYS = 16

    /** Grid of the start and finish, in degrees (about 11 km north-south). */
    const val COARSE_STEP = 0.1

    /** Grid of the stops in between, in degrees (about 5.5 km north-south). */
    const val FINE_STEP = 0.05

    /** At most this many stops are asked for; the rest are skipped evenly. */
    const val MAX_POINTS = 12

    /** The rider's start when no stop has a time: 09:00 on the ride day. */
    const val DEFAULT_START_MINUTES = 9 * 60

    /** A forecast hour farther than this from the arrival is not used. */
    private const val MAX_GAP_MILLIS = 90 * MINUTE_MILLIS

    /** At or below: "cold" (#231). */
    const val COLD_C = 5.0

    /** At or below: "risk of ice". */
    const val ICE_C = 1.0

    /** Rain is likely from this chance, in percent... */
    const val RAIN_CHANCE = 50

    /** ...or this much in the hour, in mm. */
    const val RAIN_MM = 0.5

    /** Gusts from this speed, in km/h, are worth a warning on a motorcycle. */
    const val GUST_KMH = 50.0

    /** Air cools by about this much per 1000 m of height (the standard lapse rate, #231). */
    const val LAPSE_C_PER_KM = 6.5

    /** One point to ask about: its index in the ride ([RouteWeather.ROUTE_ONLY] for a point between stops), the rounded point, the arrival time, its own height and its place along the route when known. */
    data class Sample(val stop: Int, val lat: Double, val lon: Double, val at: Long, val pointElevationM: Double? = null, val alongM: Double? = null)

    /** The hourly series of one point, as Open-Meteo returns it. Missing values are NaN. */
    class Series(
        val times: LongArray,
        val temp: DoubleArray,
        val rainChance: DoubleArray,
        val rainMm: DoubleArray,
        val wind: DoubleArray,
        val gust: DoubleArray,
        val elevation: Double?,
        val code: DoubleArray = DoubleArray(0),
    )

    /** The cold warning: the coldest stop at or below [COLD_C]. */
    data class Cold(val stop: Int, val tempC: Double, val at: Long, val ice: Boolean)

    /** The phone's calendar day of [millis], as days since 1970-01-01. */
    fun localDay(millis: Long, offsetMinutes: Int): Int =
        (millis + offsetMinutes * MINUTE_MILLIS).floorDiv(DAY_MILLIS).toInt()

    /** UTC epoch millis of the phone's midnight starting [day]. */
    fun midnightOf(day: Int, offsetMinutes: Int): Long = day * DAY_MILLIS - offsetMinutes * MINUTE_MILLIS

    /** The day the forecast is for: the ride's date when it is within reach, else today. */
    fun rideDay(saved: Int?, today: Int): Int =
        saved?.takeIf { it in today until today + HORIZON_DAYS } ?: today

    /** "2026-12-08" for [day] (days since 1970-01-01). */
    fun isoDate(day: Int): String {
        val (d, m, y) = civilDate(day * DAY_MILLIS)
        return "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
    }

    /** [x] on a grid of [step] degrees, kept in hundredths so the text has no float noise. */
    fun round(x: Double, step: Double): Double {
        val hundredths = (step * 100).roundToLong()
        val snapped = ((x * 100) / hundredths).roundToLong() * hundredths
        return snapped / 100.0
    }

    /** The stops the sheet shows: start, finish and planned or real stops (not map vias). */
    fun shownOnSheet(index: Int, count: Int, stop: Stop): Boolean =
        index == 0 || index == count - 1 || stop.plan != null || stop.kind == Stop.Kind.STOP

    /**
     * The points to ask about: one per stop of the sheet with a time, at its arrival (the start
     * at its departure), rounded. [midnightMillis]: the phone's midnight of the ride day; times
     * past midnight belong to the next days. At most [MAX_POINTS], start and finish always kept.
     *
     * A stop inside a private zone of [zones] is not asked about: even rounded to the grid, the
     * point would tell Open-Meteo where the rider lives. Its row simply has no forecast.
     */
    fun samples(table: Timetable, stops: List<Stop>, midnightMillis: Long, zones: List<PrivateZone>, elevations: (Int) -> Double? = { null }): List<Sample> =
        samplesAt(table.rows.associate { row -> row.index to (if (row.index == 0) row.departure ?: row.arrival else row.arrival) }, stops, midnightMillis, zones, elevations)

    /**
     * [samples] from the minutes after the first day's midnight at which the group is at each stop
     * (a multi-day trip has its own clock each day, [DayPlan]); a stop without minutes is left out.
     * [elevations]: the height of a stop by index, when known (#231).
     */
    fun samplesAt(minutesAt: Map<Int, Int?>, stops: List<Stop>, midnightMillis: Long, zones: List<PrivateZone> = emptyList(), elevations: (Int) -> Double? = { null }, alongs: (Int) -> Double? = { null }): List<Sample> {
        val all = minutesAt.entries.sortedBy { it.key }.mapNotNull { (index, minutes) ->
            val stop = stops.getOrNull(index) ?: return@mapNotNull null
            if (zones.any { it.contains(stop.point) }) return@mapNotNull null
            if (!shownOnSheet(index, stops.size, stop)) return@mapNotNull null
            if (minutes == null) return@mapNotNull null
            val ends = index == 0 || index == stops.lastIndex
            val step = if (ends) COARSE_STEP else FINE_STEP
            Sample(index, round(stop.point.lat, step), round(stop.point.lon, step), midnightMillis + minutes * MINUTE_MILLIS, elevations(index), alongs(index))
        }
        if (all.size <= MAX_POINTS) return all
        // Evenly spread, the first and last included.
        return (0 until MAX_POINTS).map { k -> all[(k * (all.size - 1).toDouble() / (MAX_POINTS - 1)).roundToLong().toInt()] }.distinct()
    }

    /** The samples Open-Meteo can answer: from the start of [today] to the end of its horizon. */
    fun reachable(samples: List<Sample>, todayMidnight: Long): List<Sample> {
        val end = todayMidnight + HORIZON_DAYS * DAY_MILLIS
        return samples.filter { it.at in todayMidnight until end }
    }

    /** The distinct points of [samples], in order: one forecast each. */
    fun points(samples: List<Sample>): List<Pair<Double, Double>> = samples.map { it.lat to it.lon }.distinct()

    /** What the forecast was asked for, to see later whether the ride still matches it. */
    fun key(day: Int, samples: List<Sample>): String =
        "$day|" + samples.joinToString(";") { "${it.stop}:${coord(it.lat)},${coord(it.lon)}@${it.at / HOUR_MILLIS}" }

    /**
     * A kept forecast older than this is fetched again (#520): forecasts change through the day,
     * and three hours keeps the ride sheet fresh without asking every time it is opened.
     */
    const val REFRESH_AFTER_MILLIS = 3 * HOUR_MILLIS

    /**
     * Whether the ride sheet should ask for the forecast by itself (#520): there is something to
     * ask ([hasSamples]) and the kept forecast is missing, was asked for another ride, day or
     * times ([key]), is at least [REFRESH_AFTER_MILLIS] old, or is dated after [now] (the clock
     * moved back).
     */
    fun shouldFetch(kept: RideForecast?, key: String, now: Long, hasSamples: Boolean): Boolean {
        if (!hasSamples) return false
        if (kept == null || kept.key != key) return true
        val age = now - kept.fetchedAt
        return age < 0 || age >= REFRESH_AFTER_MILLIS
    }

    /**
     * The one GET for [samples]: rounded points, the hourly values used and the UTC days
     * covering the arrivals. Null when there is nothing to ask.
     */
    fun url(samples: List<Sample>): String? {
        if (samples.isEmpty()) return null
        val pts = points(samples)
        val from = samples.minOf { it.at }.floorDiv(DAY_MILLIS).toInt()
        val to = samples.maxOf { it.at }.floorDiv(DAY_MILLIS).toInt()
        return BASE_URL +
            "?latitude=" + pts.joinToString(",") { coord(it.first) } +
            "&longitude=" + pts.joinToString(",") { coord(it.second) } +
            "&hourly=temperature_2m,precipitation_probability,precipitation,wind_speed_10m,wind_gusts_10m,weather_code" +
            "&timezone=GMT&timeformat=unixtime" +
            "&start_date=" + isoDate(from) + "&end_date=" + isoDate(to)
    }

    /** "46.55", "-0.1": a rounded coordinate without float noise or locale. */
    private fun coord(x: Double): String {
        val h = (x * 100).roundToLong()
        val sign = if (h < 0) "-" else ""
        val a = abs(h)
        val frac = (a % 100).toString().padStart(2, '0').trimEnd('0')
        return sign + (a / 100) + if (frac.isEmpty()) "" else ".$frac"
    }

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The series of an Open-Meteo answer, one per point in the order asked: an object for one
     * point, an array for several. Null when the text is not such an answer.
     */
    fun parse(text: String): List<Series>? {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return null
        val items = when (root) {
            is JsonArray -> root.toList()
            is JsonObject -> listOf(root)
            else -> return null
        }
        val out = items.map { item -> series(item as? JsonObject ?: return null) ?: return null }
        return out.takeIf { it.isNotEmpty() }
    }

    private fun series(o: JsonObject): Series? {
        val hourly = o["hourly"] as? JsonObject ?: return null
        val times = (hourly["time"] as? JsonArray)?.map { (it as? JsonPrimitive)?.longOrNull ?: return null } ?: return null
        fun values(name: String): DoubleArray {
            val arr = hourly[name] as? JsonArray
            return DoubleArray(times.size) { i -> number(arr?.getOrNull(i)) ?: Double.NaN }
        }
        return Series(
            times = LongArray(times.size) { times[it] * 1000 },
            temp = values("temperature_2m"),
            rainChance = values("precipitation_probability"),
            rainMm = values("precipitation"),
            wind = values("wind_speed_10m"),
            gust = values("wind_gusts_10m"),
            elevation = number(o["elevation"]),
            code = values("weather_code"),
        )
    }

    private fun number(e: JsonElement?): Double? = (e as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }

    /**
     * The weather at each sample: the forecast hour nearest its arrival, from the series of its
     * point. A stop without a temperature within [MAX_GAP_MILLIS] is left out.
     */
    fun pick(samples: List<Sample>, series: List<Series>): List<StopWeather> {
        val pts = points(samples)
        if (series.size != pts.size) return emptyList()
        return samples.mapNotNull { s ->
            if (s.stop < 0) return@mapNotNull null
            val sr = series[pts.indexOf(s.lat to s.lon)]
            var best = -1
            for (i in sr.times.indices) {
                if (best < 0 || abs(sr.times[i] - s.at) < abs(sr.times[best] - s.at)) best = i
            }
            if (best < 0 || abs(sr.times[best] - s.at) > MAX_GAP_MILLIS) return@mapNotNull null
            val t = sr.temp[best].takeIf { !it.isNaN() } ?: return@mapNotNull null
            StopWeather(
                stop = s.stop,
                at = s.at,
                tempC = t,
                rainChance = sr.rainChance[best].takeIf { !it.isNaN() }?.roundToLong()?.toInt(),
                rainMm = sr.rainMm[best].takeIf { !it.isNaN() } ?: 0.0,
                windKmh = sr.wind[best].takeIf { !it.isNaN() } ?: 0.0,
                gustKmh = sr.gust[best].takeIf { !it.isNaN() },
                elevationM = sr.elevation,
                pointElevationM = s.pointElevationM,
                code = sr.code.getOrNull(best)?.takeIf { !it.isNaN() }?.roundToLong()?.toInt(),
            )
        }
    }

    /**
     * The hourly runs along the route: one per sample with a place on it (stops and the points
     * between them), for [WeatherModel]. A point whose series has nothing near its time is left out.
     */
    fun pickRoute(samples: List<Sample>, series: List<Series>): List<RoutePointWeather> {
        val pts = points(samples)
        if (series.size != pts.size) return emptyList()
        return samples.mapNotNull { s ->
            val along = s.alongM ?: return@mapNotNull null
            RouteWeather.window(series[pts.indexOf(s.lat to s.lon)], s.at, along)
        }.sortedBy { it.alongM }
    }

    fun isRainy(w: StopWeather): Boolean = (w.rainChance ?: 0) >= RAIN_CHANCE || w.rainMm >= RAIN_MM

    fun isWindy(w: StopWeather): Boolean = maxOf(w.gustKmh ?: 0.0, w.windKmh) >= GUST_KMH

    /**
     * The temperature at the stop itself (#231): the forecast of the grid point corrected by about
     * [LAPSE_C_PER_KM] per kilometre between the grid point's height and the stop's. Without both
     * heights the forecast is used as it is.
     */
    fun tempAt(w: StopWeather): Double = correct(w.tempC, w.elevationM, w.pointElevationM)

    /** [tempC] of a grid point at [gridM] moved to a point at [pointM]; unchanged when either height is unknown. */
    fun correct(tempC: Double, gridM: Double?, pointM: Double?): Double =
        if (gridM == null || pointM == null) tempC else tempC - (pointM - gridM) / 1000.0 * LAPSE_C_PER_KM

    /** Whether [tempAt] moved the figure: the value is then shown as "about". */
    fun corrected(w: StopWeather): Boolean = w.elevationM != null && w.pointElevationM != null

    /** The coldest stop at or below [coldC] (#231), or null when the ride stays warmer. */
    fun cold(stops: List<StopWeather>, coldC: Double = COLD_C): Cold? =
        stops.filter { tempAt(it) <= coldC }.minByOrNull { tempAt(it) }
            ?.let { Cold(it.stop, tempAt(it), it.at, tempAt(it) <= ICE_C) }
}
