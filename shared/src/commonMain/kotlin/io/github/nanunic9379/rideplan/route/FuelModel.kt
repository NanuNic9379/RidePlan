package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.reserveLevel

/**
 * Where on a ride the fuel reaches the reserve, from the one range of [FuelRange] and the bike's [reserveLevel]. Pure, so
 * the map preview and later navigation features read the same figures. Distances are km along the route, the same km as
 * [StationOnRide.km] (measured by [FuelAlong]'s projector).
 */
object FuelModel {
    /** The km of the usable range that the reserve takes up: the reserve's share of the tank, 0 for a bike without a tank. */
    fun reserveKm(bike: Bike?): Double {
        val usable = FuelRange.usableKm(bike) ?: return 0.0
        val tank = bike?.tankLitres?.takeIf { it > 0 } ?: return 0.0
        val reserve = bike.reserveLevel ?: return 0.0
        return usable * (reserve / tank).coerceIn(0.0, 1.0)
    }

    /** The km from a full tank to the reserve; null for a bike without a fuel range. */
    fun fullLegKm(bike: Bike?): Double? {
        if (FuelRange.fuelKm(bike) == null) return null
        return (FuelRange.usableKm(bike)!! - reserveKm(bike)).takeIf { it > 0 }
    }

    /** The km from the start of a trip to the first reserve point (the tank estimate when the bike keeps one). */
    fun firstLegKm(bike: Bike?): Double? {
        val full = fullLegKm(bike) ?: return null
        val left = FuelRange.startLeft(bike) ?: return null
        return (left - reserveKm(bike)).coerceIn(0.0, full)
    }

    /**
     * The km along the route where the reserve begins for a rider at [alongKm] with [leftKm] of usable range left (the
     * count of [RangeLeft], reserve included). Already behind the rider (< [alongKm]) when the reserve is crossed.
     */
    fun reserveAlongKm(bike: Bike?, alongKm: Double, leftKm: Double): Double = alongKm + leftKm - reserveKm(bike)
}
