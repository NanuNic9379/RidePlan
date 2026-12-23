package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.math.roundToInt

/**
 * The fuel left on the bike while navigating (#109): a full tank gives [fullKm], the km ridden
 * since the start or since "Refueled" are taken off. The estimate is cautious: only
 * [FuelRange.USABLE] of the range counts, because consumption varies with speed, load and wind.
 *
 * [startLeftKm] (#878) is what the tank holds when the trip starts, the same figure the widget shows
 * ([io.github.nanunic9379.rideplan.profile.tankEstimate]); null = a full tank, as before the bike kept its fill-ups.
 */
class RangeLeft(private val fullKm: Double, startLeftKm: Double? = null) {
    private val fullLeftKm: Double get() = fullKm * FuelRange.USABLE
    private var startLeft: Double = (startLeftKm ?: fullLeftKm).coerceIn(0.0, fullLeftKm)

    var riddenKm: Double = 0.0
        private set

    /** Km the bike can still be ridden, never below zero. */
    val leftKm: Double get() = (startLeft - riddenKm).coerceAtLeast(0.0)

    fun add(km: Double) {
        if (km > 0) riddenKm += km
    }

    /** The tank is full again. */
    fun refuel() {
        riddenKm = 0.0
        startLeft = fullLeftKm
    }
}

/**
 * Warning before the last station that can be reached: [station] is [toStationKm] ahead, and
 * after it the next fuel is [gapKm] away ([toFinish]: no more stations, it is the finish).
 */
data class LowRangeWarning(
    val station: StationOnRide,
    val toStationKm: Double,
    val gapKm: Double,
    val toFinish: Boolean,
)

/**
 * The fuel left in the tank, worked out (#878): [litresLeft] and what it is worth in km ([kmLeft], the cautious
 * [FuelRange.USABLE] share). The one result the widget, the Garage and the Ride Display all read.
 */
data class TankEstimate(val litresLeft: Double, val kmLeft: Int, val tankLitres: Double, val reserveLitres: Double) {
    /** How full the tank is, 0..1. */
    val fraction: Double get() = (litresLeft / tankLitres).coerceIn(0.0, 1.0)
    val inReserve: Boolean get() = litresLeft <= reserveLitres
}

object FuelRange {
    /** Share of the nominal range that is counted as usable. */
    const val USABLE = 0.85

    /**
     * The litres left after [kmSince] km on a tank that held [litresAfter] at the fill-up, at [kmPerLitre], between 0 and
     * the [tankLitres]; and the km they take the bike with the [USABLE] margin. The single place where this is worked
     * out: null for any figure that is missing or not positive, so a consumption is never guessed.
     */
    fun tankLeft(tankLitres: Double?, kmPerLitre: Double?, litresAfter: Double?, kmSince: Int?, reserveLitres: Double?): TankEstimate? {
        if (tankLitres == null || tankLitres <= 0 || kmPerLitre == null || kmPerLitre <= 0) return null
        if (litresAfter == null || kmSince == null || reserveLitres == null) return null
        val left = (litresAfter - kmSince / kmPerLitre).coerceIn(0.0, tankLitres)
        return TankEstimate(left, (left * kmPerLitre * USABLE).roundToInt(), tankLitres, reserveLitres)
    }

    /** The warning starts when the station is this close, in km. */
    const val WARN_AHEAD_KM = 10.0

    /** Stations closer than this are already passed (or being passed). */
    private const val PASSED_KM = 0.1

    /**
     * The warning for a rider [alongKm] from the start with [leftKm] of range, or null when the
     * finish is in reach, there is no station ahead, or the last reachable station is still far.
     * When no station can be reached the nearest one is offered anyway.
     */
    fun warning(stations: List<StationOnRide>, totalKm: Double, alongKm: Double, leftKm: Double): LowRangeWarning? {
        if (totalKm - alongKm <= leftKm) return null
        val ahead = stations.filter { it.km > alongKm + PASSED_KM }.sortedBy { it.km }
        if (ahead.isEmpty()) return null
        var i = ahead.indexOfLast { it.km - alongKm <= leftKm }
        if (i < 0) i = 0
        val station = ahead[i]
        val toStation = station.km - alongKm
        if (toStation > WARN_AHEAD_KM) return null
        val next = ahead.getOrNull(i + 1)
        val gap = (next?.km ?: totalKm) - station.km
        return LowRangeWarning(station, toStation, gap.coerceAtLeast(0.0), next == null)
    }

    /**
     * The [remaining] stops (finish last) with [station] added where it falls along the road:
     * [alongM] is each stop's distance, [stationM] the station's. Never after the finish.
     */
    fun withStation(remaining: List<Stop>, alongM: List<Double>, station: Stop, stationM: Double): List<Stop> {
        if (remaining.isEmpty()) return listOf(station)
        val index = (0 until remaining.lastIndex).count { alongM.getOrElse(it) { 0.0 } <= stationM }
        return remaining.toMutableList().also { it.add(index, station) }
    }
}
