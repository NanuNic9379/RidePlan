package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.floor

/**
 * The price of petrol at one station (#743): the self-service Euro-super 95 price a station
 * reported to the Italian ministry (MIMIT, IODL 2.0), from the published tiles of data/PRICES.md.
 */
data class StationPrice(
    val id: Int,
    val point: LatLon,
    /** EUR per litre. */
    val perLitre: Double,
    /** The day the station reported the price (YYYY-MM-DD). */
    val date: String,
    /**
     * The flag in the registry ("Q8", "Agip Eni", "Pompe Bianche"), used only to tell two close
     * stations apart. Empty = unknown (France publishes none): no name is shown for it.
     */
    val brand: String,
    /** The country of the tile ("IT", "FR", "ES", "PT"). */
    val country: String = "IT",
)

/** The tiles of the station prices that exist, and the day of the extraction (stations/it/index.json). */
data class StationPriceIndex(val extracted: String, val tiles: Map<String, Int>, val country: String = "IT")

/** What the phone knows about per-station prices for a ride. */
sealed interface StationPriceResult {
    /** The prices of the stations in the tiles the ride crosses. */
    data class Ready(val stations: List<StationPrice>, val extracted: String) : StationPriceResult

    /** The ride is outside the countries with station prices: the national average is used. */
    data object NoCoverage : StationPriceResult

    /** No tile on the phone and none could be downloaded (offline, or "Update prices" is off). */
    data object NotDownloaded : StationPriceResult
}

/** How old a price is on the day of the ride: normal, a warning, or too old to be used. */
enum class PriceAge { FRESH, WARN, STALE }

object StationPrices {
    /** Version of the tiles this app reads; another version is ignored (data/PRICES.md). */
    const val SCHEMA = 1

    const val INDEX_MAX_BYTES = 64 * 1024
    const val TILE_MAX_BYTES = 512 * 1024

    /** A price older than this is not used: the national average takes its place. */
    const val STALE_DAYS = 14

    /** From this age on the price is shown with "check at the pump". */
    const val WARN_DAYS = 4

    /** An OpenStreetMap station and a priced one are the same place when this close (metres). */
    const val MATCH_M = 150.0

    /** Two priced stations closer than this to an OSM station: the brand decides (metres). */
    const val TIE_M = 50.0

    /** Same range as [PriceBooks.PETROL_RANGE]. */
    val PETROL_RANGE = PriceBooks.PETROL_RANGE

    private const val E5 = 100_000.0
    private const val SPAIN_ID_SHIFT = 1_000_000_000
    private const val PORTUGAL_ID_SHIFT = 2_000_000_000
    private val json = Json { ignoreUnknownKeys = true }

    /** The countries with station tiles, as their folder under stations/ on the prices-data branch (lower case). */
    val COUNTRIES = listOf("it", "fr", "es", "pt")

    /** Who to credit for the prices of [countries] (data/PRICES.md). */
    fun sourceNames(countries: Collection<String>): String = COUNTRIES.map { it.uppercase() }.filter { it in countries }.joinToString(", ") {
        when (it) {
            "FR" -> "data.gouv.fr, prix des carburants (Licence Ouverte 2.0)"
            "ES" -> "MITECO, Geoportal de gasolineras (reutilizacion de informacion publica)"
            "PT" -> "DGEG, Precos dos Combustiveis"
            else -> "MIMIT (IODL 2.0)"
        }
    }

    /** The index of the tiles of [country] ("IT", "FR", "ES"), checked; null when it is not ours or has no tile. */
    fun parseIndex(text: String, country: String = "IT"): StationPriceIndex? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        if (root["schema"]?.jsonPrimitive?.intOrNull != SCHEMA) return null
        if (root.string("country") != country || root.int("tileDeg") != 1) return null
        val extracted = root.string("extracted")?.takeIf { IsoDay.parse(it) != null } ?: return null
        val tiles = (root["tiles"] as? JsonObject).orEmpty().mapNotNull { (key, v) ->
            val n = (v as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return@mapNotNull null
            if (tileLatLon(key) == null || n < 1) null else key to n
        }.toMap()
        return if (tiles.isEmpty()) null else StationPriceIndex(extracted, tiles, country)
    }

    /**
     * One tile, checked: null when it is not ours, is for another tile, has another extraction day
     * or has no valid station. A single bad row (out of range, too old, a duplicate) is dropped.
     */
    fun parseTile(text: String, key: String, extracted: String? = null, country: String = "IT"): List<StationPrice>? {
        val (tileLat, tileLon) = tileLatLon(key) ?: return null
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        if (root["schema"]?.jsonPrimitive?.intOrNull != SCHEMA) return null
        if (root.string("country") != country || root.string("tile") != key) return null
        if ((root["self"] as? JsonPrimitive)?.booleanOrNull != true || root.string("fuel") != "petrol") return null
        val day = root.string("extracted")?.let(IsoDay::parse) ?: return null
        if (extracted != null && root.string("extracted") != extracted) return null
        val brands = (root["brands"] as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content ?: return null }
            ?: return null
        val seen = HashSet<Int>()
        val out = ArrayList<StationPrice>()
        for (row in (root["stations"] as? JsonArray).orEmpty()) {
            val f = (row as? JsonArray)?.takeIf { it.size == 6 }?.map { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.intOrNull } ?: continue
            if (f.any { it == null }) continue
            val (id, latOff, lonOff, milli, age, brand) = f.map { it!! }
            if (id <= 0 || latOff !in 0..100_000 || lonOff !in 0..100_000) continue
            val price = milli / 1000.0
            if (price !in PETROL_RANGE || age !in 0..STALE_DAYS || brand !in brands.indices) continue
            if (!seen.add(id)) continue
            out += StationPrice(
                // French ids are negated and Spanish and Portuguese ones too, shifted past the French range (8 digits) and each other:
                // the same number can be an Italian station in the same ride.
                when (country) { "FR" -> -id; "ES" -> -(id + SPAIN_ID_SHIFT); "PT" -> -(id + PORTUGAL_ID_SHIFT); else -> id }, LatLon(tileLat + latOff / E5, tileLon + lonOff / E5), price,
                IsoDay.format(day - age), brands[brand], country,
            )
        }
        return out.takeIf { it.isNotEmpty() }
    }

    private operator fun <T> List<T>.component6(): T = this[5]

    /** The south-west corner of a tile named "<lat>_<lon>", null for a name that is not one. */
    fun tileLatLon(key: String): Pair<Int, Int>? {
        val parts = key.split('_')
        if (parts.size != 2) return null
        val lat = parts[0].toIntOrNull() ?: return null
        val lon = parts[1].toIntOrNull() ?: return null
        return if (lat in -90..90 && lon in -180..180) lat to lon else null
    }

    fun tileKey(p: LatLon): String = "${floor(p.lat).toInt()}_${floor(p.lon).toInt()}"

    /**
     * The tiles of [index] a ride along [line] needs: those holding a point of the line, or
     * within about 2 km of one. Computed on the phone, so no position leaves it. Empty when the
     * ride is outside every tile.
     */
    fun tilesAlong(index: StationPriceIndex, line: List<LatLon>): List<String> {
        val margin = 0.02
        val wanted = LinkedHashSet<String>()
        fun add(p: LatLon) {
            for (dLat in listOf(-margin, 0.0, margin)) for (dLon in listOf(-margin, 0.0, margin)) {
                val key = tileKey(LatLon(p.lat + dLat, p.lon + dLon))
                if (key in index.tiles) wanted += key
            }
        }
        for (i in line.indices) {
            add(line[i])
            // A long straight segment (a gap in a track) may cross tiles without a point in them.
            val next = line.getOrNull(i + 1) ?: continue
            val steps = (maxOf(abs(next.lat - line[i].lat), abs(next.lon - line[i].lon)) / 0.25).toInt()
            for (s in 1..steps) {
                val t = s / (steps + 1.0)
                add(LatLon(line[i].lat + (next.lat - line[i].lat) * t, line[i].lon + (next.lon - line[i].lon) * t))
            }
        }
        return wanted.sorted()
    }

    /** Age of a price on [today] (an ISO day) in whole days; null when a date cannot be read. */
    fun ageDays(priceDate: String, today: String): Int? {
        val p = IsoDay.parse(priceDate) ?: return null
        val t = IsoDay.parse(today) ?: return null
        return (t - p).toInt().coerceAtLeast(0)
    }

    fun age(days: Int): PriceAge = when {
        days > STALE_DAYS -> PriceAge.STALE
        days >= WARN_DAYS -> PriceAge.WARN
        else -> PriceAge.FRESH
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
}

/** A station of the ride with its price and how old it is on the day of the ride. */
data class PricedStation(val station: StationOnRide, val price: StationPrice, val ageDays: Int) {
    val km: Double get() = station.km

    /** Distance from the road to the station and back, in km: what the detour costs the rider. */
    val detourKm: Double get() = 2 * station.offKm

    val age: PriceAge get() = StationPrices.age(ageDays)
}

object StationMatching {
    /**
     * The OpenStreetMap stations of the ride that have a price: each is matched to the nearest
     * priced station within [StationPrices.MATCH_M]; when a brand agrees with the OSM name or
     * brand, it wins over a non-agreeing one up to [StationPrices.TIE_M] further. A priced
     * station is used once, by the closest. No match means no price: nothing is ever invented.
     * Prices older than the cut-off on [today] are left out.
     */
    fun match(stations: List<StationOnRide>, priced: List<StationPrice>, today: String): List<PricedStation> {
        if (stations.isEmpty() || priced.isEmpty()) return emptyList()
        data class Pair(val s: Int, val p: Int, val rank: Double)
        val pairs = ArrayList<Pair>()
        // About 0.0015 degrees of latitude are 150 m: skip the far ones before the haversine.
        val dLat = StationPrices.MATCH_M / 1000 / FuelData.KM_PER_DEG_LAT
        for ((si, s) in stations.withIndex()) {
            val dLon = StationPrices.MATCH_M / 1000 / (FuelData.KM_PER_DEG_LON * kotlin.math.cos(s.station.point.lat * kotlin.math.PI / 180))
            for ((pi, p) in priced.withIndex()) {
                if (abs(p.point.lat - s.station.point.lat) > dLat || abs(p.point.lon - s.station.point.lon) > dLon) continue
                val m = distanceKm(s.station.point, p.point) * 1000
                if (m > StationPrices.MATCH_M) continue
                pairs += Pair(si, pi, if (brandAgrees(s.station, p.brand)) m - StationPrices.TIE_M else m)
            }
        }
        val usedStation = HashSet<Int>()
        val usedPrice = HashSet<Int>()
        val out = ArrayList<PricedStation>()
        for (pair in pairs.sortedBy { it.rank }) {
            if (pair.s in usedStation || pair.p in usedPrice) continue
            val price = priced[pair.p]
            val age = StationPrices.ageDays(price.date, today) ?: continue
            usedStation += pair.s
            usedPrice += pair.p
            if (age > StationPrices.STALE_DAYS) continue
            out += PricedStation(stations[pair.s], price, age)
        }
        return out.sortedBy { it.km }
    }

    /** True when the registry's [brand] shows in the OSM station's brand or name, or the other way round. */
    internal fun brandAgrees(station: FuelStation, brand: String): Boolean {
        val b = normal(brand)
        if (b.isEmpty()) return false
        val text = normal(station.brand.orEmpty() + " " + station.name.orEmpty())
        if (text.isBlank()) return false
        if (text.replace(" ", "").contains(b.replace(" ", ""))) return true
        return b.split(' ').any { it.length >= 3 && text.split(' ').any { w -> w == it } }
    }

    private fun normal(s: String) = buildString {
        for (c in s.lowercase()) append(if (c.isLetterOrDigit()) c else ' ')
    }.trim().replace(Regex(" +"), " ")
}

/** The day (YYYY-MM-DD, UTC) of a time in ms since the epoch: prices are counted in whole days. */
fun todayIso(epochMillis: Long): String = IsoDay.ofMillis(epochMillis)

/** Days since 1970-01-01 of an ISO day, without a date library. */
internal object IsoDay {
    /** YYYY-MM-DD to days since the epoch; null when it is not a real day. */
    fun parse(s: String): Long? {
        if (s.length != 10 || s[4] != '-' || s[7] != '-') return null
        val y = s.substring(0, 4).toIntOrNull() ?: return null
        val m = s.substring(5, 7).toIntOrNull() ?: return null
        val d = s.substring(8, 10).toIntOrNull() ?: return null
        if (y !in 2000..2999 || m !in 1..12 || d !in 1..daysIn(y, m)) return null
        return days(y, m, d)
    }

    fun format(days: Long): String {
        // Inverse of the civil-days algorithm of Howard Hinnant.
        val z = days + 719_468
        val era = floorDiv(z, 146_097)
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        val y = yoe + era * 400 + if (m <= 2) 1 else 0
        return "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
    }

    /** The ISO day of a time in ms since the epoch (UTC; the day of a price is only needed to the day). */
    fun ofMillis(ms: Long): String = format(floorDiv(ms, 86_400_000L))

    private fun days(y0: Int, m: Int, d: Int): Long {
        val y = if (m <= 2) y0 - 1 else y0
        val era = floorDiv(y.toLong(), 400)
        val yoe = y - era * 400
        val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146_097 + doe - 719_468
    }

    private fun floorDiv(a: Long, b: Long) = a.floorDiv(b)

    private fun daysIn(y: Int, m: Int) = when (m) {
        2 -> if (y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
}
