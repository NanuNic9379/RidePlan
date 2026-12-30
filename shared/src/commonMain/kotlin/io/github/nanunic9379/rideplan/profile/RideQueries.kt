package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.ride.ShareScrub
import io.github.nanunic9379.rideplan.ride.ShareIdentity
import io.github.nanunic9379.rideplan.ride.stampedFor
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.ride.GpxExport

/** The quick filters above the ride list (#21). */
enum class RideChip { ALL, TODO, DONE, FAVOURITES, RECEIVED }

enum class RideSort { LAST_OPENED, LAST_DONE, DONE, NOT_DONE, LONGEST, NAME, LONGEST_TIME, NEWEST }

/**
 * A length range in km (#597): one of the quick bands (up to 50, 50 to 100, over 100) or a custom
 * one from the "Custom…" sheet. [maxKm] is exclusive for the bands, so a ride of exactly 50 km sits
 * in one band only, and inclusive for a custom range, so "30 to 80" shows an 80 km ride.
 */
data class LengthFilter(
    val minKm: Double = 0.0,
    val maxKm: Double = Double.MAX_VALUE,
    val custom: Boolean = false,
) {
    val isAny: Boolean get() = this == ANY

    fun matches(km: Double): Boolean = km >= minKm && (if (custom) km <= maxKm else km < maxKm)

    companion object {
        val ANY = LengthFilter()
        val UP_TO_50 = LengthFilter(0.0, 50.0)
        val FROM_50_TO_100 = LengthFilter(50.0, 100.0)
        val OVER_100 = LengthFilter(100.0, Double.MAX_VALUE)

        /** The bands of the menu and of "Sort and filter", in order. */
        val bands: List<LengthFilter> = listOf(UP_TO_50, FROM_50_TO_100, OVER_100)

        /** A range typed by the rider: [toKm] null = no upper limit. Null when it can match nothing. */
        fun custom(fromKm: Double, toKm: Double?): LengthFilter? {
            val from = fromKm.coerceAtLeast(0.0)
            val to = toKm ?: Double.MAX_VALUE
            return if (to < from) null else LengthFilter(from, to, custom = true)
        }
    }
}

/** How far back a date filter looks (#845): "created" or "last ridden" within the last week, month or year. */
enum class RideAge(val days: Int?) { ANY(null), WEEK(7), MONTH(30), YEAR(365) }

/**
 * A duration range in minutes (#845), both ends inclusive; [maxMin] null = no upper limit. A ride
 * with no known duration (a GPX track, an older save) never matches a range, only "any".
 */
data class DurationFilter(val minMin: Int = 0, val maxMin: Int? = null) {
    val isAny: Boolean get() = this == ANY

    fun matches(seconds: Long?): Boolean {
        if (isAny) return true
        if (seconds == null) return false
        val minutes = seconds / 60.0
        return minutes >= minMin && (maxMin == null || minutes <= maxMin)
    }

    companion object {
        val ANY = DurationFilter()
    }
}

/** The kinds of filter that show as a removable chip under the Rides header (#845). */
enum class RideFilterKind { SHOW, FAVOURITES, BIKE, LENGTH, DURATION, CREATED, RIDDEN }

/** When the magnifier of the Rides header shows (#845). */
object RideSearch {
    /** With this many rides the search is offered even when the list happens to fit the screen. */
    const val FROM_RIDES = 6

    /**
     * The magnifier shows when the list scrolls ([canScroll], measured with the list at rest) or has
     * at least [FROM_RIDES] rides; it never goes away while a query is on, so it can be edited.
     */
    fun visible(rideCount: Int, canScroll: Boolean, queryText: String): Boolean =
        queryText.isNotEmpty() || canScroll || rideCount >= FROM_RIDES
}

/** What the ride list shows: search text, chip, order, bike, length, duration and dates. */
data class RideQuery(
    val text: String = "",
    val chip: RideChip = RideChip.ALL,
    val sort: RideSort = RideSort.LAST_OPENED,
    /** Only rides done with this bike (by its current name, see [SavedRide.bikeName]); null = any. */
    val bike: String? = null,
    val length: LengthFilter = LengthFilter.ANY,
    /** Only favourites (#845); the old [RideChip.FAVOURITES] chip still works the same. */
    val favourites: Boolean = false,
    val duration: DurationFilter = DurationFilter.ANY,
    /** Saved within this time before now. */
    val created: RideAge = RideAge.ANY,
    /** Last ridden within this time before now; a ride never ridden does not match. */
    val lastRidden: RideAge = RideAge.ANY,
) {
    /** The filters that are on, in the order their chips show. The search text and the order are not filters. */
    val activeFilters: List<RideFilterKind>
        get() = buildList {
            if (chip != RideChip.ALL && chip != RideChip.FAVOURITES) add(RideFilterKind.SHOW)
            if (favourites || chip == RideChip.FAVOURITES) add(RideFilterKind.FAVOURITES)
            if (bike != null) add(RideFilterKind.BIKE)
            if (!length.isAny) add(RideFilterKind.LENGTH)
            if (!duration.isAny) add(RideFilterKind.DURATION)
            if (created != RideAge.ANY) add(RideFilterKind.CREATED)
            if (lastRidden != RideAge.ANY) add(RideFilterKind.RIDDEN)
        }

    /** This query without one filter (its chip's ✕). */
    fun without(kind: RideFilterKind): RideQuery = when (kind) {
        RideFilterKind.SHOW -> copy(chip = RideChip.ALL)
        RideFilterKind.FAVOURITES -> copy(favourites = false, chip = if (chip == RideChip.FAVOURITES) RideChip.ALL else chip)
        RideFilterKind.BIKE -> copy(bike = null)
        RideFilterKind.LENGTH -> copy(length = LengthFilter.ANY)
        RideFilterKind.DURATION -> copy(duration = DurationFilter.ANY)
        RideFilterKind.CREATED -> copy(created = RideAge.ANY)
        RideFilterKind.RIDDEN -> copy(lastRidden = RideAge.ANY)
    }

    /** "Clear": every filter off; the search text and the order stay. */
    fun clearedFilters(): RideQuery = activeFilters.fold(this) { q, kind -> q.without(kind) }
}

object RideFilter {
    /**
     * Whether the row of [r] shows the "Updated" badge (#87): the switch is on and a newer version
     * left a note ([SavedRide.update]) that the rider has not dismissed with "Got it" yet.
     */
    fun showsUpdatedBadge(r: SavedRide, enabled: Boolean): Boolean = enabled && r.update != null

    fun matchesChip(r: SavedRide, chip: RideChip): Boolean = when (chip) {
        RideChip.ALL -> true
        RideChip.TODO -> r.ridden.isEmpty()
        RideChip.DONE -> r.ridden.isNotEmpty()
        RideChip.FAVOURITES -> r.favourite
        RideChip.RECEIVED -> r.received != null
    }

    /** How many rides each chip would show. */
    fun counts(rides: List<SavedRide>): Map<RideChip, Int> =
        RideChip.entries.associateWith { chip -> rides.count { matchesChip(it, chip) } }

    /**
     * The rides to show, in order. [title] gives the name shown for a ride (also for unnamed
     * ones), used by search and by the alphabetical order. [bikes]: the garage, so an outing
     * linked to a renamed bike matches its new name (#296 D2).
     */
    fun apply(
        rides: List<SavedRide>,
        q: RideQuery,
        bikes: List<Bike> = emptyList(),
        title: (SavedRide) -> String = { it.name.orEmpty() },
        /** Now in milliseconds, for the date filters (#845). */
        now: Long = 0L,
    ): List<SavedRide> {
        val dayMs = 86_400_000L
        fun within(age: RideAge, at: Long?): Boolean = age.days == null || (at != null && at >= now - age.days * dayMs)
        val words = foldForSearch(q.text.trim()).split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val shown = rides.filter { r ->
            matchesChip(r, q.chip) &&
                (!q.favourites || r.favourite) &&
                q.length.matches(r.km) &&
                q.duration.matches(r.seconds) &&
                within(q.created, r.created) &&
                within(q.lastRidden, r.lastRidden) &&
                (q.bike == null || r.ridden.any { r.bikeName(it, bikes)?.trim().equals(q.bike.trim(), ignoreCase = true) }) &&
                (words.isEmpty() || searchText(r, title(r)).let { t -> words.all { it in t } })
        }
        return when (q.sort) {
            RideSort.LAST_OPENED -> shown.sortedByDescending { it.lastOpened }
            RideSort.LAST_DONE -> shown.sortedWith(compareByDescending<SavedRide> { it.lastRidden?.let(::localDay) ?: Long.MIN_VALUE }.thenByDescending { it.lastRidden ?: Long.MIN_VALUE }.thenByDescending { it.lastOpened })
            // Ridden at least once first (latest outing first), then the never ridden by last opened; and the other way round.
            RideSort.DONE -> shown.sortedWith(compareByDescending<SavedRide> { it.ridden.isNotEmpty() }.thenByDescending { it.lastRidden ?: Long.MIN_VALUE }.thenByDescending { it.lastOpened })
            RideSort.NOT_DONE -> shown.sortedWith(compareBy<SavedRide> { it.ridden.isNotEmpty() }.thenByDescending { it.lastRidden ?: Long.MIN_VALUE }.thenByDescending { it.lastOpened })
            RideSort.LONGEST -> shown.sortedByDescending { it.km }
            RideSort.NAME -> shown.sortedBy { title(it).lowercase() }
            // Rides with no known duration go last.
            RideSort.LONGEST_TIME -> shown.sortedByDescending { it.seconds ?: Long.MIN_VALUE }
            RideSort.NEWEST -> shown.sortedByDescending { it.created }
        }
    }

    /** The bikes you can filter by: the garage, then any other bike found in the history. */
    fun bikes(data: ProfileData): List<String> =
        (data.bikes.map { it.name } + data.rides.flatMap { r -> r.ridden.mapNotNull { r.bikeName(it, data.bikes) } }).map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

    private fun searchText(r: SavedRide, title: String): String =
        foldForSearch((listOf(title, r.name.orEmpty(), r.notes) + r.stops.mapNotNull { it.name }).joinToString(" "))

    /**
     * Lower case without accents, so "Passo dello Stelvio" is found by "pàsso" and "Café" by "cafe" (#615).
     * Covers the Latin letters of the supported languages; no platform text API, so it works everywhere.
     */
    fun foldForSearch(text: String): String = buildString(text.length) {
        for (c in text.lowercase()) append(ACCENTS[c] ?: c)
    }

    private val ACCENTS: Map<Char, Char> = buildMap {
        for ((plain, accented) in listOf(
            'a' to "àáâãäåāăą", 'c' to "çćčĉċ", 'd' to "ďđ", 'e' to "èéêëēĕėęě", 'g' to "ĝğġģ",
            'i' to "ìíîïĩīĭįı", 'l' to "ĺļľłŀ", 'n' to "ñńņňŉ", 'o' to "òóôõöøōŏő", 'r' to "ŕŗř",
            's' to "śŝşšș", 't' to "ţťŧț", 'u' to "ùúûüũūŭůűų", 'y' to "ýÿŷ", 'z' to "źżž",
        )) for (ch in accented) put(ch, plain)
    }
}

enum class Period { THIS_YEAR, LAST_YEAR, ALL }

/** One outing: a ride done on a day, maybe with a bike (its current name), a short note and the road surface. */
data class Outing(
    val day: Long,
    val ride: SavedRide,
    val bike: String?,
    val note: String? = null,
    /** The road really ridden (#299), when navigation recorded it. */
    val track: OutingTrack? = null,
    /** As the rider set it (#296 D1); null = not specified. */
    val surface: RoadSurface? = null,
) {
    /** The recorded distance when there is one, otherwise the planned one. */
    val km: Double get() = track?.summary?.km ?: ride.km
}

/** A bar of the chart: a month (1–12) of the period, or a year for "all time". */
data class Bar(val label: Int, val km: Double)

/** A ride done at least twice in the period: how many times, and its own length. */
data class Repeated(val ride: SavedRide, val times: Int)

/** The bike ridden most often, shown only when the period has more than one. */
data class BikeUse(val name: String, val outings: Int)

/**
 * The same period one year earlier, to set the numbers against: up to the same date for the
 * current year, the whole year for last year. [year] is the earlier year.
 */
data class Comparison(val year: Int, val km: Double, val outings: Int, val toDate: Boolean) {
    fun deltaKm(current: Double): Double = current - km
}

/** Statistics computed on the phone from your outings (#21). */
data class PeriodStats(
    val outings: Int,
    val km: Double,
    /** The longest outing of the period, to open it. */
    val longest: Outing?,
    /** The usual length of an outing: the median, so one long trip does not pull it up. */
    val typicalKm: Double?,
    /** Time with the bike moving, from the outings navigation recorded; null when none was. */
    val ridingSeconds: Long?,
    /** How many outings [ridingSeconds] comes from. */
    val recordedOutings: Int,
    /** Months of the year, or years for [Period.ALL]. */
    val bars: List<Bar>,
    val barsAreYears: Boolean,
    /** Whether the chart says something: outings in at least two months (or years). */
    val showChart: Boolean,
    /** The month (or year) with the most km. */
    val best: Bar?,
    /** Rides done at least twice, most repeated first. */
    val repeated: List<Repeated>,
    /** The bike used most, when outings were done on more than one. */
    val topBike: BikeUse?,
    /** The year before, when it has outings to compare with; never for [Period.ALL]. */
    val comparison: Comparison?,
) {
    val longestKm: Double? get() = longest?.km
}

object RideStats {
    fun outings(data: ProfileData): List<Outing> =
        data.rides.flatMap { r -> r.ridden.map { Outing(it, r, r.bikeName(it, data.bikes), r.riddenNotes[it], data.track(r.id, it), r.surface(it)) } }
            .sortedWith(compareByDescending(PhoneDayOrder) { it.day })

    fun of(data: ProfileData, period: Period, now: Long): PeriodStats {
        val year = yearOf(now)
        val all = outings(data)
        val inPeriod = inPeriod(all, period, now)
        val km = inPeriod.sumOf { it.km }
        val bars = if (period == Period.ALL) {
            val years = inPeriod.map { yearOf(it.day) }
            val first = years.minOrNull() ?: year
            (first..year).map { y -> Bar(y, inPeriod.filter { yearOf(it.day) == y }.sumOf { it.km }) }
        } else {
            (1..12).map { m -> Bar(m, inPeriod.filter { monthOf(it.day) == m }.sumOf { it.km }) }
        }
        val repeated = inPeriod.groupBy { it.ride.id }.values
            .filter { it.size >= 2 }
            .map { Repeated(it.first().ride, it.size) }
            .sortedWith(compareByDescending<Repeated> { it.times }.thenByDescending { it.ride.km })
        val recorded = inPeriod.mapNotNull { it.track?.summary }
        return PeriodStats(
            outings = inPeriod.size,
            km = km,
            longest = inPeriod.maxByOrNull { it.km },
            typicalKm = median(inPeriod.map { it.km }),
            ridingSeconds = if (recorded.isEmpty()) null else recorded.sumOf { it.movingS.toLong() },
            recordedOutings = recorded.size,
            bars = bars,
            barsAreYears = period == Period.ALL,
            showChart = bars.count { it.km > 0 } >= 2,
            best = bars.filter { it.km > 0 }.maxByOrNull { it.km },
            repeated = repeated,
            topBike = topBike(inPeriod),
            comparison = comparison(all, period, now),
        )
    }

    /** The outings of [all] that fall in [period], seen from [now]. */
    fun inPeriod(all: List<Outing>, period: Period, now: Long): List<Outing> {
        val year = yearOf(now)
        return when (period) {
            Period.THIS_YEAR -> all.filter { yearOf(it.day) == year }
            Period.LAST_YEAR -> all.filter { yearOf(it.day) == year - 1 }
            Period.ALL -> all
        }
    }

    /** The middle value (the mean of the two middle ones for an even count); null when empty. */
    fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    /** The bike used most often, only when the outings name at least two different bikes. */
    fun topBike(outings: List<Outing>): BikeUse? {
        val byBike = outings.mapNotNull { it.bike?.trim()?.takeIf(String::isNotEmpty) }.groupingBy { it }.eachCount()
        if (byBike.size < 2) return null
        val (name, count) = byBike.entries.maxWith(compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key })
        return BikeUse(name, count)
    }

    /**
     * The year before [period]: for this year, the outings of last year up to the same date (29
     * February becomes the 28th); for last year, the whole year before it. Null for all time, or
     * when the earlier year has no outings at all, so there is nothing fair to compare with.
     */
    fun comparison(all: List<Outing>, period: Period, now: Long): Comparison? {
        val year = yearOf(now)
        val earlier = when (period) {
            Period.THIS_YEAR -> year - 1
            Period.LAST_YEAR -> year - 2
            Period.ALL -> return null
        }
        val wholeYear = all.filter { yearOf(it.day) == earlier }
        if (wholeYear.isEmpty()) return null
        val counted = if (period == Period.THIS_YEAR) {
            val cutoff = sameDateYearBefore(now)
            wholeYear.filter { localDay(it.day) <= cutoff }
        } else wholeYear
        return Comparison(earlier, counted.sumOf { it.km }, counted.size, toDate = period == Period.THIS_YEAR)
    }

    /** The day of [now] on the phone's calendar (see [localDay]) one year earlier, 29 February falling back to the 28th. */
    fun sameDateYearBefore(now: Long, offsetMinutes: (Long) -> Int = ::localUtcOffsetMinutes): Long {
        val (d, m, y) = localDate(now, offsetMinutes)
        val day = if (m == 2 && d == 29) 28 else d
        return epochDay(y - 1, m, day) * DAY_MILLIS
    }

    /** The ride log (#21): outings grouped by month, newest first. Key: year * 100 + month. */
    fun log(data: ProfileData): List<Pair<Int, List<Outing>>> =
        outings(data).groupBy { yearOf(it.day) * 100 + monthOf(it.day) }.toList()

    fun yearOf(millis: Long): Int = localDate(millis).third
    fun monthOf(millis: Long): Int = localDate(millis).second
}

/** What "delete everything" removes (#21), counted to show it before confirming. */
data class WipeSummary(val rides: Int, val notes: Int, val outings: Int, val bikes: Int, val zones: Int) {
    companion object {
        fun of(data: ProfileData) = WipeSummary(
            rides = data.rides.size,
            notes = data.rides.count { it.notes.isNotBlank() },
            outings = data.rides.sumOf { it.ridden.size },
            bikes = data.bikes.size,
            zones = data.privateZones.size,
        )
    }
}

/**
 * "Export all rides" (#21): one GPX per ride, with unique file names, for a .zip.
 * Only the ride itself goes in: never notes, history or bikes.
 */
object RideExport {
    /**
     * The GPX files are a share, not the backup (the backup is its own file): the private [zones]
     * are cut out of each ride ([ShareScrub]), and a ride entirely inside a zone has no file.
     */
    fun files(rides: List<SavedRide>, zones: List<PrivateZone>, identity: ShareIdentity?, fallbackName: (SavedRide) -> String): List<Pair<String, String>> {
        val used = mutableSetOf<String>()
        return rides.mapNotNull { saved ->
            val ride = ShareScrub.ride(saved.toRide().stampedFor(identity), zones) ?: return@mapNotNull null
            val fallback = fallbackName(saved)
            val base = GpxExport.fileName(ride, fallback).removeSuffix(".gpx")
            var name = "$base.gpx"
            var n = 2
            while (!used.add(name.lowercase())) name = "$base ($n).gpx".also { n++ }
            name to GpxExport.write(ride, fallback)
        }
    }
}

/** Days since 1 Jan 1970 of a date (proleptic Gregorian): the inverse of [civilDate]. */
fun epochDay(year: Int, month: Int, day: Int): Long {
    val y = (if (month <= 2) year - 1 else year).toLong()
    val era = y.floorDiv(400L)
    val yoe = y - era * 400
    val mp = (month + 9) % 12
    val doy = (153 * mp + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146_097 + doe - 719_468
}

/**
 * The day of [millis] on the phone's calendar, as its midnight in UTC. A moment is moved to the phone's time zone: in
 * America an evening is already the next day in UTC, in Europe the first hour of a day is still the day before. A day
 * picked in a calendar is a UTC midnight already and stays as it is.
 */
fun localDay(millis: Long, offsetMinutes: (Long) -> Int = ::localUtcOffsetMinutes): Long =
    if (millis.mod(DAY_MILLIS) == 0L) millis else (millis + offsetMinutes(millis) * 60_000L).floorDiv(DAY_MILLIS) * DAY_MILLIS

/** Day, month and year of [millis] on the phone's calendar, see [localDay]. */
fun localDate(millis: Long, offsetMinutes: (Long) -> Int = ::localUtcOffsetMinutes): Triple<Int, Int, Int> =
    civilDate(localDay(millis, offsetMinutes))

/**
 * Oldest first by the day on the phone's calendar, then by the moment. A day picked in a calendar is a UTC midnight: by
 * the moment alone it would come before the evening of the day before in America.
 */
val PhoneDayOrder: Comparator<Long> = Comparator { a, b -> compareValues(localDay(a), localDay(b)).takeIf { it != 0 } ?: a.compareTo(b) }

private const val DAY_MILLIS = 86_400_000L

/** Day, month and year (UTC) of an instant: no libraries for three numbers. For what the rider did, see [localDate]. */
fun civilDate(millis: Long): Triple<Int, Int, Int> {
    val days = millis.floorDiv(86_400_000L)
    val z = days + 719_468
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    val y = yoe + era * 400 + if (m <= 2) 1 else 0
    return Triple(d.toInt(), m.toInt(), y.toInt())
}
