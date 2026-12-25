package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.Serializable
import kotlin.math.round

/** Where the price of a fill-up came from (#933). */
@Serializable
enum class FillUpPriceTier {
    /** The station's own published price. */
    STATION,

    /** The price the rider typed for that station on an earlier fill-up. */
    RIDER_STATION,

    /** The fuel price the rider set in the settings. */
    RIDER_OWN,

    /** The country or region average (to be labelled "average"). */
    AVERAGE,
}

/** A price the rider typed for one station (the real amount paid / litres), kept on the phone. */
@Serializable
data class RiderStationPrice(val stationId: Int, val perLitre: Double, /** YYYY-MM-DD. */ val date: String)

/**
 * The estimate saved on a fill-up (#933). Every field is optional and defaulted so older saved data still reads.
 * [stationId] and [stationName] are null when no station was near (the price then came from a non-station tier).
 */
@Serializable
data class FillUpEstimate(
    val stationId: Int? = null,
    val stationName: String? = null,
    val perLitre: Double? = null,
    val tier: FillUpPriceTier? = null,
    val litres: Double? = null,
    val cost: Double? = null,
)

/** What the estimator needs: all values already on the phone. Nothing here is ever sent anywhere. */
data class FillUpInput(
    /** The current position, null when there is no fix. */
    val fix: LatLon?,
    /** The stations with a price loaded on the phone. */
    val stations: List<StationPrice>,
    val tankLitres: Double?,
    /** The estimated litres in the tank before the fill, null when unknown. */
    val litresBefore: Double?,
    /** The litres the rider typed (partial fill); null = a full tank. */
    val typedLitres: Double? = null,
    /** The rider's own fuel price (settings), null when unset. */
    val riderOwnPrice: Double? = null,
    /** The country or region average, null when unavailable. */
    val averagePrice: Double? = null,
    val riderStationPrices: List<RiderStationPrice> = emptyList(),
    /** Today as YYYY-MM-DD, to drop a station price that is too old. */
    val today: String,
)

object FillUpCost {
    /** A station counts as "the one the rider filled at" when this close to the fix (metres). */
    const val RADIUS_M = 150.0

    /**
     * Estimates the cost of a fill-up; null with no fix, with unknown litres or with no price at all (the fill-up
     * is then saved as before, silently).
     *
     * Litres: the typed ones (partial fill), else the tank minus the litres left before (full tank), never negative;
     * with neither known there is nothing to multiply, so null: litres are never guessed.
     *
     * Tier order follows the wording of #933: the station's own (fresh) price; else the rider's own fuel price when
     * set (it comes before an average); else the country/region average; else the price the rider typed for that
     * station before (needs a station within [RADIUS_M]). The last tier is deliberately last, as the issue lists it,
     * even though it is more local than an average: the rider's price is only a fallback "so the next fill-up there
     * is right even in countries with no open data", where no average is expected either.
     * The station (id, name = brand, null when unknown) is the nearest within [RADIUS_M]; the own/average tiers
     * work without one.
     */
    fun estimate(i: FillUpInput): FillUpEstimate? {
        val fix = i.fix ?: return null
        val litres = litresAdded(i) ?: return null
        val station = i.stations.map { it to distanceKm(fix, it.point) * 1000 }
            .filter { it.second <= RADIUS_M }.minByOrNull { it.second }?.first
        val stationFresh = station?.takeIf { s ->
            StationPrices.ageDays(s.date, i.today)?.let { it <= StationPrices.STALE_DAYS } == true
        }
        val typed = station?.let { s -> i.riderStationPrices.firstOrNull { it.stationId == s.id } }
        val (price, tier) = when {
            stationFresh != null -> stationFresh.perLitre to FillUpPriceTier.STATION
            i.riderOwnPrice != null && i.riderOwnPrice > 0 -> i.riderOwnPrice to FillUpPriceTier.RIDER_OWN
            i.averagePrice != null && i.averagePrice > 0 -> i.averagePrice to FillUpPriceTier.AVERAGE
            typed != null -> typed.perLitre to FillUpPriceTier.RIDER_STATION
            else -> return null
        }
        return FillUpEstimate(
            stationId = station?.id, stationName = station?.brand?.takeIf { it.isNotBlank() },
            perLitre = price, tier = tier, litres = litres, cost = round(price * litres * 100) / 100,
        )
    }

    /** Litres added, or null when unknown or not positive. */
    fun litresAdded(i: FillUpInput): Double? {
        val l = i.typedLitres ?: run {
            val tank = i.tankLitres ?: return null
            val before = i.litresBefore ?: return null
            tank - before
        }
        return l.takeIf { it > 0 && it.isFinite() }
    }

    /**
     * The rider typed what they really paid: [amountPaid] / [litres] becomes the price of [stationId] (replacing an
     * older one). Unchanged for a non-positive amount or litres, or a price outside [PriceBooks.PETROL_RANGE].
     */
    fun recordRiderPrice(
        prices: List<RiderStationPrice>, stationId: Int, amountPaid: Double, litres: Double, today: String,
    ): List<RiderStationPrice> {
        if (amountPaid <= 0 || litres <= 0 || !amountPaid.isFinite() || !litres.isFinite()) return prices
        val perLitre = amountPaid / litres
        if (perLitre !in PriceBooks.PETROL_RANGE) return prices
        return prices.filter { it.stationId != stationId } + RiderStationPrice(stationId, perLitre, today)
    }
}
