package io.github.nanunic9379.rideplan.widget

import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Kilometres ridden on one calendar day (days since 1970-01-01, on the phone's clock). */
@Serializable
data class WidgetDay(val day: Int, val km: Double)

@Serializable
data class WidgetLastRide(val day: Int, val km: Double, val seconds: Int? = null)

/** The default bike: the odometer is typed or counted by the app, so always an estimate. */
@Serializable
data class WidgetBike(val odometerKm: Int, val serviceKmLeft: Int? = null)

/** The next planned ride. [name] is null when it could point to a place (see [WidgetSummaries]). */
@Serializable
data class WidgetNextRide(val rideId: String, val km: Double, val day: Int, val name: String? = null)

/**
 * The small summary the app saves for the launcher widgets (#643): a widget cannot read the app's
 * memory, and it never asks for GPS, location or network. Numbers, dates and counts only: no
 * positions, no route, no place name. Written only when the rider turned it on in Settings.
 */
@Serializable
data class WidgetSummary(
    val version: Int = 1,
    /** "km" or "mi" as the app shows them. */
    val miles: Boolean = false,
    /** Blank every widget (Settings: hide sensitive data on home screen widgets). */
    val hideAll: Boolean = false,
    val rideCount: Int = 0,
    /** The rides of the last 366 days, summed by day: week, month and year are worked out when drawn. */
    val days: List<WidgetDay> = emptyList(),
    val lastRide: WidgetLastRide? = null,
    val bike: WidgetBike? = null,
    val nextRide: WidgetNextRide? = null,
) {
    /** Kilometres ridden on [fromDay] and after it. */
    fun kmSince(fromDay: Int): Double = days.filter { it.day >= fromDay }.sumOf { it.km }

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
        fun decode(text: String?): WidgetSummary? {
            if (text.isNullOrBlank()) return null
            return runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
        }
    }
}

/** Builds the [WidgetSummary] from the profile. Pure: the phone's clock offset comes in as a function. */
object WidgetSummaries {
    private const val DAY_MS = 86_400_000L

    /** How many days of rides the summary keeps: enough for "this year" in any month. */
    private const val KEEP_DAYS = 366

    /**
     * [now]: epoch millis. [offsetMinutes]: minutes the phone's time zone is ahead of UTC at an instant.
     * [miles]: the app's units for this rider.
     */
    fun from(data: ProfileData, now: Long, offsetMinutes: (Long) -> Int, miles: Boolean): WidgetSummary {
        fun dayOf(ms: Long): Int = ((ms + offsetMinutes(ms) * 60_000L).floorDiv(DAY_MS)).toInt()
        val today = dayOf(now)
        val outings = data.rides.flatMap { ride ->
            ride.ridden.map { at ->
                val summary = data.track(ride.id, at)?.summary
                Outing(at, summary?.km ?: ride.km, summary?.totalS?.takeIf { it > 0 })
            }
        }
        val perDay = outings.groupBy { dayOf(it.at) }
            .filterKeys { it > today - KEEP_DAYS && it <= today }
            .map { (day, list) -> WidgetDay(day, list.sumOf { it.km }) }
            .sortedBy { it.day }
        val last = outings.maxByOrNull { it.at }
        return WidgetSummary(
            miles = miles,
            hideAll = data.settings.widgetHideSensitive,
            rideCount = outings.size,
            days = perDay,
            lastRide = last?.let { WidgetLastRide(dayOf(it.at), it.km, it.seconds) },
            bike = data.defaultBike?.let { bike ->
                val left = bike.maintenance.mapNotNull { rule ->
                    val every = rule.everyKm ?: return@mapNotNull null
                    (rule.lastKm ?: 0) + every - bike.odometerKm
                }.minOrNull()
                // 0 = never entered: nothing to show, not "0 km".
                bike.odometerKm.takeIf { it > 0 }?.let { WidgetBike(it, left) }
            },
            nextRide = nextRide(data, today),
        )
    }

    private class Outing(val at: Long, val km: Double, val seconds: Int?)

    /** The planned ride with the nearest day from today on. */
    private fun nextRide(data: ProfileData, today: Int): WidgetNextRide? {
        val ride = data.rides.filter { (it.date ?: Int.MIN_VALUE) >= today }.minByOrNull { it.date!! } ?: return null
        return WidgetNextRide(ride.id, ride.km, ride.date!!, safeName(ride, data))
    }

    /**
     * The ride's name only when it cannot give a place away: it is the rider's own text, not made
     * of a town of the ride, and the ride does not start or end in a private zone. Otherwise the
     * widget says "Planned ride".
     */
    internal fun safeName(ride: SavedRide, data: ProfileData): String? {
        val name = ride.name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val lower = name.lowercase()
        val places = listOfNotNull(ride.startPlace, ride.endPlace).map { it.lowercase() }.filter { it.isNotBlank() }
        if (places.any { it in lower }) return null
        if (ride.stops.isNotEmpty() && listOf(ride.stops.first(), ride.stops.last()).any { stop ->
                data.privateZones.any { it.contains(io.github.nanunic9379.rideplan.ride.LatLon(stop.lat, stop.lon)) }
            }
        ) return null
        // Names made by the app from the two ends ("Milano - Como") are never shown.
        if (name.contains(" - ") || name.contains("→")) return null
        return name.take(MAX_NAME)
    }

    const val MAX_NAME = 28
}

/** What a slot has to show: values, not text, so the app formats them in the rider's language and units. */
sealed interface WidgetValue {
    data class Distance(val km: Double, val estimate: Boolean = false) : WidgetValue
    data class Duration(val seconds: Int) : WidgetValue
    data class Day(val epochDay: Int) : WidgetValue
    data class Count(val n: Int) : WidgetValue
    data class Text(val text: String) : WidgetValue

    /** A planned ride with no name that is safe to show (see [WidgetSummaries]): the widget says "Planned ride". */
    data object PlannedRide : WidgetValue

    /** Honest empty state: never a zero styled as data. */
    data class Empty(val reason: WidgetEmpty) : WidgetValue
}

enum class WidgetEmpty { NO_RIDES, NOTHING_PLANNED, NO_BIKE, NO_SERVICE, UNKNOWN_SLOT }

/** Which value each slot shows, from the summary and the day it is drawn. */
object WidgetValues {
    /** Monday of the week of [today] (1970-01-01 was a Thursday). */
    fun weekStart(today: Int): Int = today - (today + 3).mod(7)

    /** First day of the month of [today]. */
    fun monthStart(today: Int): Int {
        return today - (civil(today).third - 1)
    }

    fun yearStart(today: Int): Int {
        return io.github.nanunic9379.rideplan.profile.epochDay(civil(today).first, 1, 1).toInt()
    }

    fun valueOf(slot: WidgetSlot?, summary: WidgetSummary, today: Int): WidgetValue {
        if (slot == null) return WidgetValue.Empty(WidgetEmpty.UNKNOWN_SLOT)
        val last = summary.lastRide
        return when (slot) {
            WidgetSlot.LAST_RIDE_DISTANCE -> last?.let { WidgetValue.Distance(it.km) } ?: WidgetValue.Empty(WidgetEmpty.NO_RIDES)
            WidgetSlot.LAST_RIDE_DURATION ->
                last?.seconds?.let { WidgetValue.Duration(it) } ?: WidgetValue.Empty(WidgetEmpty.NO_RIDES)
            WidgetSlot.LAST_RIDE_DATE -> last?.let { WidgetValue.Day(it.day) } ?: WidgetValue.Empty(WidgetEmpty.NO_RIDES)
            WidgetSlot.KM_WEEK -> total(summary, weekStart(today))
            WidgetSlot.KM_MONTH -> total(summary, monthStart(today))
            WidgetSlot.KM_YEAR -> total(summary, yearStart(today))
            WidgetSlot.TOTAL_RIDES -> if (summary.rideCount > 0) WidgetValue.Count(summary.rideCount) else WidgetValue.Empty(WidgetEmpty.NO_RIDES)
            WidgetSlot.BIKE_ODOMETER ->
                summary.bike?.let { WidgetValue.Distance(it.odometerKm.toDouble(), estimate = true) } ?: WidgetValue.Empty(WidgetEmpty.NO_BIKE)
            WidgetSlot.NEXT_SERVICE -> when {
                summary.bike == null -> WidgetValue.Empty(WidgetEmpty.NO_BIKE)
                summary.bike.serviceKmLeft == null -> WidgetValue.Empty(WidgetEmpty.NO_SERVICE)
                else -> WidgetValue.Distance(summary.bike.serviceKmLeft.toDouble(), estimate = true)
            }
            WidgetSlot.NEXT_RIDE_NAME ->
                summary.nextRide?.let { it.name?.let(WidgetValue::Text) ?: WidgetValue.PlannedRide } ?: WidgetValue.Empty(WidgetEmpty.NOTHING_PLANNED)
            WidgetSlot.NEXT_RIDE_DISTANCE -> summary.nextRide?.let { WidgetValue.Distance(it.km) } ?: WidgetValue.Empty(WidgetEmpty.NOTHING_PLANNED)
            WidgetSlot.NEXT_RIDE_DAY -> summary.nextRide?.let { WidgetValue.Day(it.day) } ?: WidgetValue.Empty(WidgetEmpty.NOTHING_PLANNED)
        }
    }

    /** A total of 0 km is "no rides yet", not a number styled as data. */
    private fun total(summary: WidgetSummary, from: Int): WidgetValue {
        if (summary.rideCount == 0) return WidgetValue.Empty(WidgetEmpty.NO_RIDES)
        return WidgetValue.Distance(summary.kmSince(from))
    }

    /** Year, month and day-of-month of an epoch day (proleptic Gregorian). */
    internal fun civil(epochDay: Int): Triple<Int, Int, Int> {
        val z = epochDay + 719_468L
        val era = z.floorDiv(146_097L)
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
        val y = (yoe + era * 400 + if (m <= 2) 1 else 0).toInt()
        return Triple(y, m, d)
    }

    private fun dayOfYear(epochDay: Int, year: Int): Int =
        epochDay - io.github.nanunic9379.rideplan.profile.epochDay(year, 1, 1).toInt() + 1
}
