package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.route.PriceBooks
import io.github.nanunic9379.rideplan.route.RideFuelPrice

/**
 * How much fuel a ride needs and what it costs (#405). Pure: litres from the distance and the
 * bike's consumption, cost from a price per litre the rider typed.
 */
data class FuelEstimate(val litres: Double, val cost: Double?) {
    companion object {
        /**
         * Null when the bike's consumption or the distance is unknown, so nothing is invented.
         * [pricePerLitre] null or not positive: litres only, no cost.
         */
        fun of(km: Double, kmPerLitre: Double?, pricePerLitre: Double?): FuelEstimate? {
            if (!km.isFinite() || km <= 0) return null
            if (kmPerLitre == null || !kmPerLitre.isFinite() || kmPerLitre <= 0) return null
            val litres = km / kmPerLitre
            val price = pricePerLitre?.takeIf { it.isFinite() && it > 0 }
            return FuelEstimate(litres, price?.let { it * litres })
        }

        /**
         * The estimate of a ride of [km] on [bike]: none for an electric bike, and the price is the [typed] one or else the
         * [average] of the countries ([PriceBooks.averageFor]). The one place the sheet and the widget work this out.
         */
        fun forBike(km: Double, bike: Bike?, typed: Double?, average: RideFuelPrice?): FuelEstimate? =
            of(km, bike?.kmPerLitre?.takeIf { bike.engine != Engine.ELECTRIC }, PriceBooks.pricePerLitre(typed, average))
    }
}
