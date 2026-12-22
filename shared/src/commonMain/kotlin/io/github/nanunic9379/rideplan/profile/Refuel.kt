package io.github.nanunic9379.rideplan.profile

/**
 * The rider filled the tank (#695): the odometer and the time are saved on the bike, so "km since
 * refuel" survives outside navigation. [bikeId] null or unknown = the default bike. The odometer is
 * only kept when it was set: a 0 would turn the next km count into the whole odometer.
 */
fun ProfileData.markRefuelled(bikeId: String?, now: Long): ProfileData {
    val bike = bikes.firstOrNull { it.id == bikeId } ?: defaultBike ?: return this
    return copy(
        bikes = bikes.map {
            if (it.id == bike.id) it.copy(lastRefuelKm = it.odometerKm.takeIf { km -> km > 0 }, lastRefuelAt = now) else it
        },
    )
}

/** Km ridden since the last "Refuelled" tap; null when none was saved, the odometer is unknown or it went backwards. */
val Bike.kmSinceRefuel: Int?
    get() {
        val at = lastRefuelKm ?: return null
        return (odometerKm - at).takeIf { odometerKm > 0 && it >= 0 }
    }
