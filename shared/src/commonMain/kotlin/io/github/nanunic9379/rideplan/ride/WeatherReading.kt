package io.github.nanunic9379.rideplan.ride

/** What the sky does, in the few groups the ride sheet draws an icon for. Ordered by how much it matters on a bike. */
enum class WeatherGroup { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, RAIN, SNOW, STORM }

/** A warning chip of the weather card. */
enum class WeatherChip { ICE, COLD, GUSTS, RAIN }

/** The one short piece of advice of a stop's details. */
enum class WeatherAdvice { COLD_LAYER, ICE, RAIN_GEAR }

/**
 * The summary lines of the weather card: [tempMinC]..[tempMaxC] over the stops, the stop with the
 * best chance of rain ([rainStop], null when dry), the strongest wind and where it blows ([windStop]),
 * and the [group] of the sky for the icon (null when the forecast has no weather codes).
 */
data class WeatherSummary(
    val tempMinC: Double,
    val tempMaxC: Double,
    val rainStop: Int?,
    val windKmh: Double,
    val windStop: Int?,
    val group: WeatherGroup?,
)

/** Pure reading of a forecast for the ride sheet's weather card. */
object WeatherReading {
    /** A place name longer than this is not spelled out in the wind line. */
    const val SHORT_NAME = 16

    /** Groups the WMO weather codes of Open-Meteo; null for a missing or unknown code. */
    fun group(code: Int?): WeatherGroup? = when (code) {
        0, 1 -> WeatherGroup.CLEAR
        2 -> WeatherGroup.PARTLY_CLOUDY
        3 -> WeatherGroup.CLOUDY
        45, 48 -> WeatherGroup.FOG
        in 51..67, in 80..82 -> WeatherGroup.RAIN
        in 71..77, 85, 86 -> WeatherGroup.SNOW
        95, 96, 99 -> WeatherGroup.STORM
        else -> null
    }

    /** The summary of [stops], or null when there are none. */
    fun summary(stops: List<StopWeather>): WeatherSummary? {
        if (stops.isEmpty()) return null
        val rainy = stops.filter { RideWeather.isRainy(it) }
        val rainStop = rainy.maxByOrNull { it.rainChance ?: 0 }?.stop
        val windiest = stops.maxByOrNull { it.windKmh }
        var group = stops.mapNotNull { group(it.code) }.maxOrNull()
        // A dry ride is not drawn under rain, and a wet one not under a clear sky.
        if (rainStop == null && group == WeatherGroup.RAIN) group = WeatherGroup.CLOUDY
        if (rainStop != null && (group == null || group < WeatherGroup.RAIN) && stops.any { it.code != null }) group = WeatherGroup.RAIN
        return WeatherSummary(
            tempMinC = stops.minOf { RideWeather.tempAt(it) },
            tempMaxC = stops.maxOf { RideWeather.tempAt(it) },
            rainStop = rainStop,
            windKmh = windiest?.windKmh ?: 0.0,
            windStop = windiest?.stop,
            group = group,
        )
    }

    /** The warnings to show, in order: ice or cold, strong gusts, rain. */
    fun chips(stops: List<StopWeather>, coldC: Double = RideWeather.COLD_C): List<WeatherChip> = buildList {
        RideWeather.cold(stops, coldC)?.let { add(if (it.ice) WeatherChip.ICE else WeatherChip.COLD) }
        if (stops.any { RideWeather.isWindy(it) }) add(WeatherChip.GUSTS)
        if (stops.any { (it.rainChance ?: 0) >= RideWeather.RAIN_CHANCE }) add(WeatherChip.RAIN)
    }

    /** The advice for one stop, or null when nothing is needed. */
    fun advice(w: StopWeather, coldC: Double = RideWeather.COLD_C): WeatherAdvice? = when {
        RideWeather.tempAt(w) <= RideWeather.ICE_C -> WeatherAdvice.ICE
        RideWeather.tempAt(w) <= coldC -> WeatherAdvice.COLD_LAYER
        RideWeather.isRainy(w) -> WeatherAdvice.RAIN_GEAR
        else -> null
    }

    /** The age of a forecast as minutes, never negative (the clock may have moved back). */
    fun ageMinutes(fetchedAt: Long, now: Long): Long = ((now - fetchedAt) / 60_000L).coerceAtLeast(0)
}
