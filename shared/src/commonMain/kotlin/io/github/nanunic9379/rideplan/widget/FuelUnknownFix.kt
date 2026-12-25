package io.github.nanunic9379.rideplan.widget

import io.github.nanunic9379.rideplan.profile.FuelUnknownReason

/** What the fuel widget offers to fix a [FuelUnknownReason] (#920): one tap each. */
enum class FuelUnknownFix {
    /** Log a fill-up: the tank is full now. Done on the widget itself. */
    LOG_FILL_UP,

    /** Set the tank size, in a small sheet in the app. */
    SET_TANK,

    /** Open the Garage, where the other missing facts (consumption, odometer) are set. */
    OPEN_GARAGE,
}

/**
 * The buttons of the fuel widget for this reason, first is the main one. With neither a tank nor a fill-up only the tank is
 * offered: a fill-up cannot be logged without a tank size, and the widget then asks for the fill-up.
 */
val FuelUnknownReason.fixes: List<FuelUnknownFix>
    get() = when (this) {
        FuelUnknownReason.NO_TANK_CAPACITY, FuelUnknownReason.NO_TANK_CAPACITY_AND_FILL_UP -> listOf(FuelUnknownFix.SET_TANK)
        FuelUnknownReason.NO_FILL_UP -> listOf(FuelUnknownFix.LOG_FILL_UP)
        FuelUnknownReason.NO_CONSUMPTION, FuelUnknownReason.ODOMETER_NOT_FROM_RIDES, FuelUnknownReason.ODOMETER_UNKNOWN ->
            listOf(FuelUnknownFix.OPEN_GARAGE)
    }
