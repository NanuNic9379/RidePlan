package io.github.nanunic9379.rideplan.route

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Average petrol (Euro-super 95) price in a country, in EUR per litre, on [date] (#436). */
data class FuelPrice(val petrol: Double, val date: String, val source: String)

/**
 * Fuel prices and motorcycle toll rates by country (#436): the values built into the app, or the
 * prices file published by the "Prices" workflow (data/prices.py), downloaded at most once a day.
 */
data class PriceBook(
    /** Day the file was built (YYYY-MM-DD). */
    val generated: String,
    val fuel: Map<String, FuelPrice>,
    val tolls: Map<String, TollRates.Rate>,
)

/** The petrol price of a ride (#436): a km-weighted average of the countries it crosses. */
data class RideFuelPrice(
    val perLitre: Double,
    /** Oldest date of the prices used: what the sheet shows next to the estimate. */
    val date: String,
)

object PriceBooks {
    /** Version of the published file this app reads; another version is ignored. */
    const val SCHEMA = 1

    /** Largest prices file accepted: the real one is a few kB. */
    const val MAX_BYTES = 256 * 1024

    /** The file is asked for at most this often (#436). */
    const val REFRESH_MS = 24L * 60 * 60 * 1000

    /** After a failed download, the next try waits at least this long. */
    const val RETRY_MS = 60L * 60 * 1000

    /** Same ranges as data/prices.py: outside them a value is a unit or parsing error. */
    val PETROL_RANGE = 0.3..5.0
    val TOLL_RANGE = 0.005..0.5

    /**
     * The built-in values: the prices file of 8 Dec 2026 (data/prices.py) and [TollRates]. Used
     * when the automatic update is off, before the first download and for countries the downloaded
     * file lacks.
     */
    val BUILT_IN = PriceBook(
        generated = "2026-12-08",
        fuel = mapOf(
            "AT" to FuelPrice(1.531, "2026-11-30", "eu-oil-bulletin"),
            "BE" to FuelPrice(1.681, "2026-11-30", "eu-oil-bulletin"),
            "BG" to FuelPrice(1.589, "2026-11-30", "eu-oil-bulletin"),
            "CY" to FuelPrice(1.552, "2026-11-30", "eu-oil-bulletin"),
            "CZ" to FuelPrice(1.523, "2026-11-30", "eu-oil-bulletin"),
            "DE" to FuelPrice(1.927, "2026-11-30", "eu-oil-bulletin"),
            "DK" to FuelPrice(2.324, "2026-11-30", "eu-oil-bulletin"),
            "EE" to FuelPrice(1.645, "2026-11-30", "eu-oil-bulletin"),
            "ES" to FuelPrice(1.497, "2026-11-30", "eu-oil-bulletin"),
            "FI" to FuelPrice(1.967, "2026-11-30", "eu-oil-bulletin"),
            "FR" to FuelPrice(1.959, "2026-11-30", "eu-oil-bulletin"),
            "GR" to FuelPrice(1.885, "2026-11-30", "eu-oil-bulletin"),
            "HR" to FuelPrice(1.585, "2026-11-30", "eu-oil-bulletin"),
            "HU" to FuelPrice(1.544, "2026-11-30", "eu-oil-bulletin"),
            "IE" to FuelPrice(1.827, "2026-11-30", "eu-oil-bulletin"),
            "IT" to FuelPrice(1.893, "2026-12-06", "mimit"),
            "LT" to FuelPrice(1.684, "2026-11-30", "eu-oil-bulletin"),
            "LU" to FuelPrice(1.559, "2026-11-30", "eu-oil-bulletin"),
            "LV" to FuelPrice(1.673, "2026-11-30", "eu-oil-bulletin"),
            "MT" to FuelPrice(1.34, "2026-11-30", "eu-oil-bulletin"),
            "NL" to FuelPrice(2.104, "2026-11-30", "eu-oil-bulletin"),
            "PL" to FuelPrice(1.276, "2026-11-30", "eu-oil-bulletin"),
            "PT" to FuelPrice(1.823, "2026-11-30", "eu-oil-bulletin"),
            "RO" to FuelPrice(1.674, "2026-11-30", "eu-oil-bulletin"),
            "SE" to FuelPrice(1.324, "2026-11-30", "eu-oil-bulletin"),
            "SI" to FuelPrice(1.435, "2026-11-30", "eu-oil-bulletin"),
            "SK" to FuelPrice(1.535, "2026-11-30", "eu-oil-bulletin"),
        ),
        tolls = TollRates.rates,
    )

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The prices file, checked: null when it is not JSON, has another [SCHEMA] or has no valid
     * price at all. Single entries out of range, with a bad country code or date are dropped.
     */
    fun parse(text: String): PriceBook? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        if (root["schema"]?.jsonPrimitive?.intOrNull != SCHEMA) return null
        val generated = root.string("generated")?.takeIf(::isDate) ?: return null
        val fuel = (root["fuel"] as? JsonObject).orEmpty().mapNotNull { (code, v) ->
            val e = v as? JsonObject ?: return@mapNotNull null
            val petrol = e["petrol"]?.jsonPrimitive?.doubleOrNull?.takeIf { it in PETROL_RANGE } ?: return@mapNotNull null
            val date = e.string("date")?.takeIf(::isDate) ?: return@mapNotNull null
            if (!isCountry(code)) return@mapNotNull null
            code to FuelPrice(petrol, date, e.string("source").orEmpty())
        }.toMap()
        val tolls = (root["tolls"] as? JsonObject).orEmpty().mapNotNull { (code, v) ->
            val e = v as? JsonObject ?: return@mapNotNull null
            val perKm = e["perKm"]?.jsonPrimitive?.doubleOrNull?.takeIf { it in TOLL_RANGE } ?: return@mapNotNull null
            val currency = e.string("currency")?.takeIf { it.length == 3 && it.all(Char::isUpperCase) } ?: return@mapNotNull null
            val date = e.string("date")?.takeIf(::isDate) ?: return@mapNotNull null
            if (!isCountry(code)) return@mapNotNull null
            code to TollRates.Rate(perKm, currency, date, e.string("source").orEmpty())
        }.toMap()
        if (fuel.isEmpty() && tolls.isEmpty()) return null
        return PriceBook(generated, fuel, tolls)
    }

    /**
     * What the estimates use: the built-in values, overridden country by country by the
     * [downloaded] file when the automatic update is [auto] on (#436).
     */
    fun effective(auto: Boolean, downloaded: PriceBook?): PriceBook {
        if (!auto || downloaded == null) return BUILT_IN
        return PriceBook(
            generated = downloaded.generated,
            fuel = BUILT_IN.fuel + downloaded.fuel,
            tolls = BUILT_IN.tolls + downloaded.tolls,
        )
    }

    /** Whether the file should be asked for again, given the last good download and the last try. */
    fun isDue(now: Long, lastSuccess: Long?, lastAttempt: Long?): Boolean =
        (lastSuccess == null || now - lastSuccess >= REFRESH_MS || now < lastSuccess) &&
            (lastAttempt == null || now - lastAttempt >= RETRY_MS || now < lastAttempt)

    /**
     * The petrol price of a ride from the km it rides in each country ([kmByCountry]): the
     * km-weighted average of the countries with a price. Null when less than half of the ride
     * has one: a price from a few km would say little about the rest.
     */
    fun rideFuelPrice(book: PriceBook, kmByCountry: Map<String, Double>): RideFuelPrice? {
        val total = kmByCountry.values.filter { it > 0 }.sum()
        if (total <= 0) return null
        val priced = kmByCountry.filter { (c, km) -> km > 0 && c in book.fuel }
        val pricedKm = priced.values.sum()
        if (pricedKm < total / 2) return null
        val perLitre = priced.entries.sumOf { (c, km) -> book.fuel.getValue(c).petrol * km } / pricedKm
        return RideFuelPrice(perLitre, priced.keys.minOf { book.fuel.getValue(it).date })
    }

    /**
     * The average price to fall back on for a ride: [rideFuelPrice] of [kmByCountry], but only when the rider typed no
     * price ([typed] null or not positive); a failure reading the countries is no average. The glue every fuel cost shares.
     */
    fun averageFor(typed: Double?, book: PriceBook, kmByCountry: () -> Map<String, Double>): RideFuelPrice? {
        if (typed != null && typed.isFinite() && typed > 0) return null
        return runCatching { rideFuelPrice(book, kmByCountry()) }.getOrNull()
    }

    /** The price the fuel estimate uses: the rider's own [typed] price always wins over the average. */
    fun pricePerLitre(typed: Double?, average: RideFuelPrice?): Double? =
        typed?.takeIf { it.isFinite() && it > 0 } ?: average?.perLitre

    private fun JsonObject.string(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content

    private fun isCountry(code: String) = code.length == 2 && code.all { it in 'A'..'Z' }

    /** YYYY-MM-DD or YYYY-MM. */
    internal fun isDate(s: String): Boolean {
        if (s.length != 7 && s.length != 10) return false
        val parts = s.split('-')
        val y = parts.getOrNull(0)?.takeIf { it.length == 4 }?.toIntOrNull() ?: return false
        val m = parts.getOrNull(1)?.takeIf { it.length == 2 }?.toIntOrNull() ?: return false
        if (y !in 2000..2999 || m !in 1..12) return false
        if (parts.size == 2) return true
        val d = parts.getOrNull(2)?.takeIf { it.length == 2 }?.toIntOrNull() ?: return false
        return parts.size == 3 && d in 1..31
    }
}

/**
 * The prices file on this phone (#436): [downloaded] is the last good copy, null before the first
 * download. [refresh] asks for a new copy when one is due; it never throws.
 */
class PriceUpdates(private val refreshNow: suspend () -> Unit) {
    var downloaded by mutableStateOf<PriceBook?>(null)

    suspend fun refresh() = refreshNow()
}
