package io.github.nanunic9379.rideplan.widget

import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ServiceLimit
import io.github.nanunic9379.rideplan.profile.nextServiceLeft
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.FuelUnknownReason
import io.github.nanunic9379.rideplan.profile.REFUEL_UNDO_MS
import io.github.nanunic9379.rideplan.profile.fuelUnknownReason
import io.github.nanunic9379.rideplan.profile.kmSinceRefuel
import io.github.nanunic9379.rideplan.profile.localDay
import io.github.nanunic9379.rideplan.profile.reserveShown
import io.github.nanunic9379.rideplan.profile.tankEstimate
import io.github.nanunic9379.rideplan.ride.FuelEstimate
import io.github.nanunic9379.rideplan.route.Countries
import io.github.nanunic9379.rideplan.route.FuelRange
import io.github.nanunic9379.rideplan.route.PriceBook
import io.github.nanunic9379.rideplan.route.PriceBooks
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Kilometres ridden on one calendar day (days since 1970-01-01, on the phone's clock). */
@Serializable
data class WidgetDay(val day: Int, val km: Double)

@Serializable
data class WidgetLastRide(val day: Int, val km: Double, val seconds: Int? = null)

/**
 * The default bike: the odometer is typed or counted by the app, so always an estimate. [name] is
 * the rider's own label for the bike. The fuel numbers (#695) come from the Garage: [safeRangeKm]
 * is tank × km per litre × 0.85, [kmSinceRefuel] counts from the last "Refuelled" tap.
 */
@Serializable
data class WidgetBike(
    val odometerKm: Int,
    /** The next service (one source: Bike.nextServiceLeft): [serviceTask] with the limit that comes first, in km or in days; both null with a task = nothing to count. */
    val serviceKmLeft: Int? = null,
    val serviceDaysLeft: Int? = null,
    val serviceTask: MaintenanceTask? = null,
    val name: String? = null,
    val safeRangeKm: Int? = null,
    val tankLitres: Double? = null,
    val kmSinceRefuel: Int? = null,
    /** The fuel estimate (#878): litres and km left, how full the tank is (0..1). Null = it cannot be worked out: "–". */
    val fuelLitres: Double? = null,
    val fuelKm: Int? = null,
    val fuelFraction: Double? = null,
    /** At the reserve level, and the rider wants it on the widget: "Reserve" and the station button. */
    val reserve: Boolean = false,
    /** When the last fill-up was saved, for "Filled up 4 days ago". */
    val refuelAt: Long? = null,
    /** The fill-up can be undone until this time; null when there is nothing to undo. */
    val undoUntil: Long? = null,
    /** Why [fuelKm] is unknown (#920), so the fuel widget can say it and offer the fix; null when known, off, or hints are off. */
    val fuelUnknown: FuelUnknownReason? = null,
)

/**
 * The next planned ride. [name] is null when it could point to a place (see [WidgetSummaries]).
 * [litres] and [cost] are worked out in the app (#405, #436): the widget never gets a country or a place.
 */
@Serializable
data class WidgetNextRide(
    val rideId: String,
    val km: Double,
    val day: Int,
    val name: String? = null,
    val litres: Double? = null,
    val cost: Double? = null,
)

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
    /** When the summary was written (epoch millis): the widget shows the time. 0 = unknown (the set-up example). */
    val updatedAt: Long = 0,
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

    /** Milliseconds from [now] to the next midnight on the phone's clock, at least one: the days the widgets tell are then others. */
    fun untilNextDay(now: Long, offsetMinutes: (Long) -> Int): Long =
        DAY_MS - (now + offsetMinutes(now) * 60_000L).mod(DAY_MS)

    /** How many days of rides the summary keeps: enough for "this year" in any month. */
    private const val KEEP_DAYS = 366

    /**
     * [now]: epoch millis. [offsetMinutes]: minutes the phone's time zone is ahead of UTC at an instant.
     * [miles]: the app's units for this rider.
     */
    fun from(
        data: ProfileData,
        now: Long,
        offsetMinutes: (Long) -> Int,
        miles: Boolean,
        prices: PriceBook = PriceBooks.BUILT_IN,
    ): WidgetSummary {
        // A ride marked as done on a day picked in the calendar is a UTC midnight: that day everywhere.
        fun dayOf(ms: Long): Int = (localDay(ms, offsetMinutes) / DAY_MS).toInt()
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
        val last = outings.maxWithOrNull(compareBy<Outing> { dayOf(it.at) }.thenBy { it.at })
        return WidgetSummary(
            miles = miles,
            hideAll = data.settings.widgetHideSensitive,
            rideCount = outings.size,
            days = perDay,
            lastRide = last?.let { WidgetLastRide(dayOf(it.at), it.km, it.seconds) },
            updatedAt = now,
            bike = data.defaultBike?.let { bike ->
                // 0 = odometer never entered: no service count and no odometer, not "0 km".
                val next = bike.nextServiceLeft(now)
                WidgetBike(
                    odometerKm = bike.odometerKm,
                    serviceKmLeft = (next?.limit as? ServiceLimit.Km)?.left,
                    serviceDaysLeft = (next?.limit as? ServiceLimit.Days)?.left,
                    serviceTask = next?.status?.rule?.task,
                    name = bikeName(bike),
                    safeRangeKm = safeRange(bike),
                    tankLitres = bike.tankLitres?.takeIf { bike.engine != Engine.ELECTRIC && it > 0 },
                    kmSinceRefuel = bike.kmSinceRefuel,
                    fuelLitres = bike.tankEstimate?.litresLeft,
                    fuelKm = bike.tankEstimate?.kmLeft,
                    fuelFraction = bike.tankEstimate?.fraction,
                    reserve = bike.reserveShown,
                    refuelAt = bike.lastRefuelAt,
                    undoUntil = bike.lastRefuelAt?.takeIf { bike.previousRefuel != null }?.plus(REFUEL_UNDO_MS),
                    fuelUnknown = bike.fuelUnknownReason.takeIf { data.settings.widgetFuelHints },
                )
            },
            nextRide = nextRide(data, today, prices),
        )
    }

    private class Outing(val at: Long, val km: Double, val seconds: Int?)

    private fun bikeName(bike: Bike): String? = bike.name.trim().takeIf { it.isNotEmpty() }?.take(MAX_NAME)

    /** The usable share of the range on a full tank (#109): the one figure of [FuelRange.usableKm], shared with the sheet and navigation. */
    private fun safeRange(bike: Bike): Int? = FuelRange.usableKm(bike)?.roundToInt()

    /** The planned ride with the nearest day from today on, with the fuel and cost it needs (#405, #436). */
    private fun nextRide(data: ProfileData, today: Int, prices: PriceBook): WidgetNextRide? {
        val ride = data.rides.filter { (it.date ?: Int.MIN_VALUE) >= today }.minByOrNull { it.date!! } ?: return null
        val bike = data.bikeFor(ride)
        // The typed price wins; else the average of the countries crossed, from the prices on the phone.
        val typed = data.settings.fuelPricePerLitre
        val average = PriceBooks.averageFor(typed, prices) { Countries.kmByCountry(ride.shape) }
        val estimate = FuelEstimate.forBike(ride.km, bike, typed, average)
        return WidgetNextRide(ride.id, ride.km, ride.date!!, safeName(ride, data), estimate?.litres, estimate?.cost)
    }

    /**
     * The ride's name only when it cannot give a place away: it is the rider's own text, not made
     * of a town of the ride, and none of its stops is in a private zone. Otherwise the
     * widget says "Planned ride".
     */
    internal fun safeName(ride: SavedRide, data: ProfileData): String? {
        val name = ride.name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val lower = name.lowercase()
        val places = listOfNotNull(ride.startPlace, ride.endPlace).map { it.lowercase() }.filter { it.isNotBlank() }
        if (places.any { it in lower }) return null
        if (ride.stops.any { io.github.nanunic9379.rideplan.ride.ShareScrub.inside(it.lat, it.lon, data.privateZones) }) return null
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

    /** The moment of the last fill-up (#887), in epoch millis: the text turns it into a day in the phone's zone. */
    data class Refueled(val atMillis: Long) : WidgetValue
    data class Count(val n: Int) : WidgetValue
    data class Text(val text: String) : WidgetValue

    /** Fuel in litres (#695); [estimate] when it is worked out, not typed. */
    data class Litres(val litres: Double, val estimate: Boolean = true) : WidgetValue

    /** The fuel left (#878): [reserve] is the state "Reserve", [fraction] fills the bar. Always an estimate. */
    data class FuelLeft(val litres: Double, val fraction: Double, val reserve: Boolean) : WidgetValue

    /** The next service (#611): the item and how long is left, in km or in days, whichever comes first. */
    data class Service(val task: MaintenanceTask, val limit: ServiceLimit) : WidgetValue {
        val overdue: Boolean get() = limit.overdue
    }

    /** An estimated cost in euros (#436), always an estimate. */
    data class Cost(val eur: Double) : WidgetValue

    /** Whether the next ride needs a refuel stop, from its length against the safe range. */
    data class RefuelStop(val needed: Boolean) : WidgetValue

    /** A planned ride with no name that is safe to show (see [WidgetSummaries]): the widget says "Planned ride". */
    data object PlannedRide : WidgetValue

    /** Honest empty state: never a zero styled as data. */
    data class Empty(val reason: WidgetEmpty) : WidgetValue
}

enum class WidgetEmpty {
    NO_RIDES, NOTHING_PLANNED, NO_BIKE, NO_SERVICE, UNKNOWN_SLOT,

    /** The tank or the consumption is missing in the Garage (#695). */
    NO_FUEL_DATA,

    /** Litres are known but there is no price (#436). */
    NO_PRICE,

    /** No next ride to work out fuel for. */
    NO_NEXT_RIDE,

    /** No "Refuelled" tap saved yet, or no odometer to count from. */
    NO_REFUEL,

    /** The fuel left cannot be worked out (no tank, consumption, fill-up or odometer from rides): shown as "–", never a guess (#878). */
    NO_ESTIMATE,
}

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
                summary.bike?.takeIf { it.odometerKm > 0 }?.let { WidgetValue.Distance(it.odometerKm.toDouble(), estimate = true) } ?: WidgetValue.Empty(WidgetEmpty.NO_BIKE)
            WidgetSlot.FUEL_LEFT -> summary.bike?.let { b ->
                val litres = b.fuelLitres
                val fraction = b.fuelFraction
                if (litres == null || fraction == null) WidgetValue.Empty(noEstimate(b)) else WidgetValue.FuelLeft(litres, fraction, b.reserve)
            } ?: WidgetValue.Empty(WidgetEmpty.NO_BIKE)
            WidgetSlot.KM_LEFT -> summary.bike?.let { b -> b.fuelKm?.let { WidgetValue.Distance(it.toDouble(), estimate = true) } ?: WidgetValue.Empty(noEstimate(b)) }
                ?: WidgetValue.Empty(WidgetEmpty.NO_BIKE)
            WidgetSlot.LAST_REFUEL -> summary.bike?.let { b -> b.refuelAt?.let(WidgetValue::Refueled) ?: WidgetValue.Empty(WidgetEmpty.NO_ESTIMATE) }
                ?: WidgetValue.Empty(WidgetEmpty.NO_BIKE)
            WidgetSlot.SAFE_RANGE -> summary.bike?.safeRangeKm?.let { WidgetValue.Distance(it.toDouble(), estimate = true) } ?: WidgetValue.Empty(WidgetEmpty.NO_FUEL_DATA)
            WidgetSlot.TANK_SIZE -> summary.bike?.tankLitres?.let { WidgetValue.Litres(it, estimate = false) } ?: WidgetValue.Empty(WidgetEmpty.NO_FUEL_DATA)
            WidgetSlot.FUEL_NEXT_RIDE -> summary.nextRide?.let { ride -> ride.litres?.let { WidgetValue.Litres(it) } ?: WidgetValue.Empty(WidgetEmpty.NO_FUEL_DATA) }
                ?: WidgetValue.Empty(WidgetEmpty.NO_NEXT_RIDE)
            WidgetSlot.COST_NEXT_RIDE -> summary.nextRide?.let { ride ->
                when {
                    ride.litres == null -> WidgetValue.Empty(WidgetEmpty.NO_FUEL_DATA)
                    ride.cost == null -> WidgetValue.Empty(WidgetEmpty.NO_PRICE)
                    else -> WidgetValue.Cost(ride.cost)
                }
            } ?: WidgetValue.Empty(WidgetEmpty.NO_NEXT_RIDE)
            WidgetSlot.REFUEL_STOP -> {
                val ride = summary.nextRide
                val range = summary.bike?.safeRangeKm
                when {
                    ride == null -> WidgetValue.Empty(WidgetEmpty.NO_NEXT_RIDE)
                    range == null -> WidgetValue.Empty(WidgetEmpty.NO_FUEL_DATA)
                    else -> WidgetValue.RefuelStop(ride.km > range.toDouble())
                }
            }
            WidgetSlot.KM_SINCE_REFUEL -> when {
                summary.bike == null -> WidgetValue.Empty(WidgetEmpty.NO_BIKE)
                summary.bike.kmSinceRefuel == null -> WidgetValue.Empty(WidgetEmpty.NO_REFUEL)
                else -> WidgetValue.Distance(summary.bike.kmSinceRefuel.toDouble(), estimate = true)
            }
            WidgetSlot.NEXT_SERVICE -> {
                val bike = summary.bike
                val limit = bike?.serviceKmLeft?.let { ServiceLimit.Km(it) } ?: bike?.serviceDaysLeft?.let { ServiceLimit.Days(it) }
                when {
                    bike == null -> WidgetValue.Empty(WidgetEmpty.NO_BIKE)
                    bike.serviceTask != null && limit != null -> WidgetValue.Service(bike.serviceTask, limit)
                    // Without an odometer reading a km item has nothing to count; "No service plan" is only for a bike with no items.
                    bike.odometerKm <= 0 -> WidgetValue.Empty(WidgetEmpty.NO_BIKE)
                    else -> WidgetValue.Empty(WidgetEmpty.NO_SERVICE)
                }
            }
            WidgetSlot.NEXT_RIDE_NAME ->
                summary.nextRide?.let { it.name?.let(WidgetValue::Text) ?: WidgetValue.PlannedRide } ?: WidgetValue.Empty(WidgetEmpty.NOTHING_PLANNED)
            WidgetSlot.NEXT_RIDE_DISTANCE -> summary.nextRide?.let { WidgetValue.Distance(it.km) } ?: WidgetValue.Empty(WidgetEmpty.NOTHING_PLANNED)
            WidgetSlot.NEXT_RIDE_DAY -> summary.nextRide?.let { WidgetValue.Day(it.day) } ?: WidgetValue.Empty(WidgetEmpty.NOTHING_PLANNED)
            // A "Go to" slot has no number: it is drawn from the saved places (#755).
            WidgetSlot.PLACE_NEXT -> WidgetValue.Empty(WidgetEmpty.UNKNOWN_SLOT)
        }
    }

    /** No tank or consumption in the Garage says so (it can be fixed there); anything else missing is "–". */
    private fun noEstimate(bike: WidgetBike): WidgetEmpty = if (bike.safeRangeKm == null) WidgetEmpty.NO_FUEL_DATA else WidgetEmpty.NO_ESTIMATE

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
