package io.github.nanunic9379.rideplan.profile

/** Why the fuel widget has no fuel left figure for a bike (#920): what is missing, so the widget can say it and offer the fix. */
enum class FuelUnknownReason {
    /** No usable tank size is set. */
    NO_TANK_CAPACITY,

    /** No fill-up with its litres was logged yet. */
    NO_FILL_UP,

    /** Neither a tank size nor a fill-up. */
    NO_TANK_CAPACITY_AND_FILL_UP,

    /** The tank and the fill-up are there but the consumption (km per litre) is not set; it is never guessed. */
    NO_CONSUMPTION,

    /** The odometer is not counted from the rides, so it would not move after the fill-up. */
    ODOMETER_NOT_FROM_RIDES,

    /** The odometer was not set at the fill-up or is not set now, or it went backwards: the km since the fill-up are unknown. */
    ODOMETER_UNKNOWN,
}

/**
 * Why [tankEstimate] is null for this bike, or null when there is nothing to explain: the estimate is known, it is
 * switched off ([Bike.fuelEstimate]; the widget then counts from a full tank) or the bike is electric (no litres).
 * The first cause that applies wins, in the order of the [FuelUnknownReason] fixes the rider can make.
 */
val Bike.fuelUnknownReason: FuelUnknownReason?
    get() {
        if (engine == Engine.ELECTRIC || !fuelEstimate || tankEstimate != null) return null
        val noTank = tankLitres?.takeIf { it > 0 } == null
        val noFill = litresAfterRefuel == null || lastRefuelAt == null
        return when {
            noTank && noFill -> FuelUnknownReason.NO_TANK_CAPACITY_AND_FILL_UP
            noTank -> FuelUnknownReason.NO_TANK_CAPACITY
            noFill -> FuelUnknownReason.NO_FILL_UP
            kmPerLitre?.takeIf { it > 0 } == null -> FuelUnknownReason.NO_CONSUMPTION
            !odometerFromRides -> FuelUnknownReason.ODOMETER_NOT_FROM_RIDES
            else -> FuelUnknownReason.ODOMETER_UNKNOWN
        }
    }
