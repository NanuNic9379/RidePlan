package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

/** A toll stretch of the route (#404): [fromM] to [toM] metres from the start. */
data class TollStretch(val fromM: Double, val toM: Double) {
    val lengthM: Double get() = toM - fromM
}

/**
 * The toll stretches along a route computed on the phone (#404), from the `toll` flag of each
 * edge in the `trace_attributes` walk that already gives speed limits and surfaces. Not saved:
 * like those, they come back when the ride is routed again.
 */
data class RoadTolls(val stretches: List<TollStretch>) {
    val isEmpty: Boolean get() = stretches.isEmpty()

    /** All toll metres. */
    val tollM: Double get() = stretches.sumOf { it.lengthM }

    companion object {
        val NONE = RoadTolls(emptyList())

        /** Joins touching stretches; sorts and drops empty or overlapping parts. */
        fun of(stretches: List<TollStretch>): RoadTolls {
            val out = ArrayList<TollStretch>()
            for (s in stretches.filter { it.toM > it.fromM }.sortedBy { it.fromM }) {
                val last = out.lastOrNull()
                if (last != null && s.fromM - last.toM <= JOIN_M) {
                    out[out.lastIndex] = last.copy(toM = maxOf(last.toM, s.toM))
                } else {
                    out += s
                }
            }
            return RoadTolls(out)
        }

        private const val JOIN_M = 1.0
    }
}

/** Toll stretches in one `trace_attributes` response (#404). */
object ValhallaRoadToll {
    /**
     * The edges flagged `toll`. Shape indices of the edges refer to the matched shape in the
     * response; [offsetM] is where the piece starts on the whole route.
     */
    fun parse(json: String, offsetM: Double): List<TollStretch> {
        val root = Json.parseToJsonElement(json).jsonObject
        val shape = Polyline.decode(root.getValue("shape").jsonPrimitive.content, 6)
        val along = DoubleArray(shape.size)
        for (i in 1 until shape.size) along[i] = along[i - 1] + distanceKm(shape[i - 1], shape[i]) * 1000
        val edges = root["edges"] as? JsonArray ?: return emptyList()
        return edges.mapNotNull { e ->
            val edge = e.jsonObject
            if (edge["toll"]?.jsonPrimitive?.booleanOrNull != true) return@mapNotNull null
            val begin = edge["begin_shape_index"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val end = edge["end_shape_index"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            if (begin !in along.indices || end !in along.indices || end <= begin) return@mapNotNull null
            TollStretch(offsetM + along[begin], offsetM + along[end])
        }
    }
}

/**
 * What a motorcycle pays per kilometre of toll motorway, by country (#404). Honest averages, not
 * a tariff: each operator prices by section and class. These are the built-in values; the app
 * also downloads them, with their date, from the published prices file (#436, [PriceBooks]):
 * edit data/toll-rates.json and keep [rates] in step with it.
 *
 * Values are approximate, indicative euro costs per km for class A / motorcycles on the main
 * national networks, rounded and NOT verified against the operators ([REFERENCE] is only the date of the figures). Countries with a vignette or flat charges (AT, CH, SI, ...) are
 * not here: a per-km price would be wrong, and the country notes already name the vignette.
 */
object TollRates {
    /** Date of the figures. They are approximate and not verified against the operators' tariffs. */
    const val REFERENCE = "2026-12"

    /** [date] is when the rate was set (YYYY-MM or YYYY-MM-DD); [source] an id of the prices file. */
    data class Rate(val perKm: Double, val currency: String = "EUR", val date: String = REFERENCE, val source: String = "approximate")

    val rates: Map<String, Rate> = mapOf(
        // Autostrade per l'Italia and others, class A (motorcycles share it with cars): about 0.08.
        "IT" to Rate(0.08),
        // Class 5 (motorcycles) on the concessions: close to class 1 cars.
        "FR" to Rate(0.10),
        // Toll motorways (AP-), class 1 light vehicles and motorcycles.
        "ES" to Rate(0.10),
        // Class 1 (motorcycles, light vehicles).
        "PT" to Rate(0.08),
        // HAC/ARZ class IA (motorcycles): about half of a car.
        "HR" to Rate(0.04),
    )
}

/** The estimate for the ride sheet (#404). */
data class TollEstimate(
    /** Toll km of the ride. */
    val tollKm: Double,
    /** Part of [tollKm] in countries with a rate: what [cost] is computed on. */
    val pricedKm: Double,
    /** Estimated cost of [pricedKm]. */
    val cost: Double,
    val currency: String,
    /** Toll km and cost by country, only those with a rate. */
    val byCountry: List<CountryToll>,
) {
    /** Toll km without a price: in countries without a rate (the estimate says nothing about them). */
    val unpricedKm: Double get() = (tollKm - pricedKm).coerceAtLeast(0.0)

    /** Whole currency units, rounded: the estimate does not claim cents. */
    val roundedCost: Int get() = cost.roundToInt()
}

data class CountryToll(val country: String, val km: Double, val cost: Double)

object TollEstimator {
    /** Below this much priced toll the sheet says nothing (a bridge ramp is not a motorway). */
    const val MIN_PRICED_KM = 1.0

    /**
     * Cost of the [tolls] along [track] (the line the stretches were measured on): toll km per
     * country times the country's rate in [rates]. Null when nothing is priced: no tolls, or only
     * in countries without a rate. [kmByCountry] says how many km of a piece of line fall in each
     * country (offline, from [Countries]).
     */
    fun estimate(
        tolls: RoadTolls,
        track: List<LatLon>,
        rates: Map<String, TollRates.Rate> = TollRates.rates,
        kmByCountry: (List<LatLon>) -> Map<String, Double> = Countries::kmByCountry,
    ): TollEstimate? {
        if (tolls.isEmpty || track.size < 2) return null
        val along = DoubleArray(track.size)
        for (i in 1 until track.size) along[i] = along[i - 1] + distanceKm(track[i - 1], track[i]) * 1000
        val km = LinkedHashMap<String, Double>()
        for (s in tolls.stretches) {
            for ((country, k) in kmByCountry(slice(track, along, s.fromM, s.toM))) km[country] = (km[country] ?: 0.0) + k
        }
        val priced = km.filterKeys { it in rates }.filterValues { it > 0.0 }
        // Mixed currencies cannot be added up honestly: the cost is left to the biggest one.
        val currency = priced.keys.map { rates.getValue(it).currency }.distinct()
            .maxByOrNull { c -> priced.filterKeys { rates.getValue(it).currency == c }.values.sum() } ?: return null
        val byCountry = priced.filterKeys { rates.getValue(it).currency == currency }
            .map { (country, k) -> CountryToll(country, k, k * rates.getValue(country).perKm) }
        val pricedKm = byCountry.sumOf { it.km }
        if (pricedKm < MIN_PRICED_KM) return null
        return TollEstimate(tolls.tollM / 1000, pricedKm, byCountry.sumOf { it.cost }, currency, byCountry)
    }

    /** The part of [track] between [fromM] and [toM] metres, cut at those distances. */
    internal fun slice(track: List<LatLon>, along: DoubleArray, fromM: Double, toM: Double): List<LatLon> {
        val from = fromM.coerceIn(0.0, along.last())
        val to = toM.coerceIn(0.0, along.last())
        if (to <= from) return emptyList()
        val out = ArrayList<LatLon>()
        out += pointAt(track, along, from)
        for (i in track.indices) if (along[i] > from && along[i] < to) out += track[i]
        out += pointAt(track, along, to)
        return out
    }

    private fun pointAt(track: List<LatLon>, along: DoubleArray, m: Double): LatLon {
        val i = along.indexOfFirst { it >= m }
        if (i < 0) return track.last()
        if (i == 0) return track.first()
        val span = along[i] - along[i - 1]
        if (span <= 0) return track[i]
        val f = (m - along[i - 1]) / span
        val a = track[i - 1]
        val b = track[i]
        return LatLon(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
    }
}
