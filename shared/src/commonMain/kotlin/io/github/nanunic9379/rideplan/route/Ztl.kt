package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon

/**
 * A "Zona a Traffico Limitato" as mapped on OpenStreetMap (#287): a road ([line]) or the boundary
 * of an area ([ring]), with the access tags kept by data/road_notes.py. OSM coverage is partial
 * and hours or permits change: everything the app says about a ZTL is "may be restricted, check
 * the signs", never a promise that access is legal or free.
 */
data class Ztl(
    val id: String,
    val line: List<LatLon> = emptyList(),
    val ring: List<LatLon> = emptyList(),
    val tags: Map<String, String> = emptyMap(),
    val names: Map<String, String> = emptyMap(),
    val highway: String? = null,
) {
    val isArea: Boolean get() = ring.size >= 4

    /** The name in [language] ("it", "de"...), otherwise the local name, otherwise the road number. */
    fun name(language: String?): String? =
        language?.let { names["name:${it.lowercase().take(2)}"] } ?: names["name"] ?: names["ref"]

    /** The access tags as written, to show where the app's answer comes from. */
    val raw: String
        get() = ZtlRule.ACCESS_KEYS.filter { tags.containsKey(it) }.joinToString("; ") { "$it=${tags[it]}" }

    fun check(vehicle: ZtlVehicle, at: ZtlTime): ZtlVerdict = ZtlRule.check(tags, vehicle, at)
}

/** The kind of vehicle whose access tags are read: the most specific key first. */
enum class ZtlVehicle(val keys: List<String>) {
    MOTORCYCLE(listOf("motorcycle", "motor_vehicle", "vehicle", "access")),

    /** Mopeds (up to 50 cc) have their own tag; the garage does not tell them from a 125 yet. */
    MOPED(listOf("moped", "motorcycle", "motor_vehicle", "vehicle", "access")),
}

/** What the map data says about one ZTL at one time. Never a guarantee either way. */
enum class ZtlVerdict {
    /** The mapped rules restrict access at this time (or always). */
    ACTIVE,

    /** The mapped schedule does not restrict at this time. Hours may be incomplete. */
    OUTSIDE_HOURS,

    /** The mapped tags let this vehicle in (a motorcycle exemption, an "open" schedule). */
    ALLOWED,

    /** No readable rule (no access tags, school holidays, sunrise, free text): may be restricted. */
    UNKNOWN,
}

/**
 * Month (1..12), weekday (1 = Monday .. 7 = Sunday) and minute of the day, on the clock of the place.
 * [holiday] / [previousHoliday]: the day (or the day before) is an Italian national public
 * holiday ([ItalianHolidays]); local feasts such as a town's patron saint are not known.
 */
data class ZtlTime(
    val month: Int,
    val dayOfWeek: Int,
    val minute: Int,
    val holiday: Boolean = false,
    val previousHoliday: Boolean = false,
) {
    val previousDay: Int get() = if (dayOfWeek == 1) 7 else dayOfWeek - 1

    companion object {
        /**
         * [dayMillis]: midnight UTC of the calendar day (as the date picker counts), [minute]:
         * minutes after midnight on the local clock.
         */
        fun of(dayMillis: Long, minute: Int): ZtlTime {
            val days = dayMillis.floorDiv(86_400_000L)
            // 1970-01-01 was a Thursday (4).
            val dow = (((days + 3) % 7 + 7) % 7).toInt() + 1
            return ZtlTime(
                civil(days).second,
                dow,
                minute.coerceIn(0, 1439),
                holiday = ItalianHolidays.isHoliday(days),
                previousHoliday = ItalianHolidays.isHoliday(days - 1),
            )
        }

        /**
         * The phone's local time from the instant and the local minute of the day: the UTC offset
         * is the difference of the two clocks (no timezone library in common code).
         */
        fun now(nowMillis: Long, localMinute: Int): ZtlTime {
            val utcMinute = (((nowMillis % 86_400_000L) + 86_400_000L) % 86_400_000L / 60_000L).toInt()
            var offset = ((localMinute - utcMinute) % 1440 + 1440) % 1440
            if (offset > 14 * 60) offset -= 1440
            val local = nowMillis + offset * 60_000L
            return of(local.floorDiv(86_400_000L) * 86_400_000L, localMinute)
        }

        /** Year, month (1..12) and day of the month of a day counted from 1970-01-01. */
        internal fun civil(epochDay: Long): Triple<Int, Int, Int> {
            val z = epochDay + 719_468
            val era = z.floorDiv(146_097L)
            val doe = z - era * 146_097
            val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = if (mp < 10) mp + 3 else mp - 9
            val y = yoe + era * 400 + if (m <= 2) 1 else 0
            return Triple(y.toInt(), m.toInt(), d.toInt())
        }

        /** Days from 1970-01-01 to [year]-[month]-[day]. */
        internal fun epochDay(year: Int, month: Int, day: Int): Long {
            val y = (if (month <= 2) year - 1 else year).toLong()
            val era = y.floorDiv(400L)
            val yoe = y - era * 400
            val mp = (month + 9) % 12
            val doy = (153 * mp + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era * 146_097 + doe - 719_468
        }
    }
}

/**
 * Italian national public holidays ("PH" in OpenStreetMap hours), counted on the phone: the fixed
 * dates and Easter Sunday and Monday. A town's own feast (its patron saint) is not known: on that
 * day a "PH off" rule still reads as restricted (a warning too many, never one too few).
 */
object ItalianHolidays {
    /** Month and day of the fixed holidays. */
    private val FIXED = setOf(
        1 to 1, 1 to 6, 4 to 25, 5 to 1, 6 to 2, 8 to 15, 11 to 1, 12 to 8, 12 to 25, 12 to 26,
    )

    fun isHoliday(epochDay: Long): Boolean {
        val (y, m, d) = ZtlTime.civil(epochDay)
        if ((m to d) in FIXED) return true
        val easter = easter(y)
        return epochDay == easter || epochDay == easter + 1
    }

    /** Easter Sunday of [year] (Gregorian calendar, anonymous algorithm), as an epoch day. */
    internal fun easter(year: Int): Long {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return ZtlTime.epochDay(year, month, day)
    }
}

/**
 * Mapped opening-hours-like schedule of a restriction: month ranges, weekdays, national public
 * holidays ("PH") and hour spans, and "off" for days without the restriction. Anything else
 * (school holidays, sunrise, weeks, years, days of the month, "PH +1 day") is not understood and
 * [parse] returns null: the app then says "unknown" instead of guessing.
 *
 * Rules for ordinary days add up (two rules for Monday both count: the safer reading of a common
 * mapping mistake); an "off" rule, or a "PH" rule on a holiday, replaces what earlier rules said
 * about that day, as in OpenStreetMap's opening_hours.
 */
class ZtlSchedule private constructor(private val rules: List<Rule>) {
    private class Rule(
        val months: Set<Int>,
        val days: Set<Int>,
        val spans: List<IntRange>,
        val ph: Boolean = false,
        val off: Boolean = false,
    ) {
        fun selects(month: Int, dow: Int, holiday: Boolean): Boolean {
            if (months.isNotEmpty() && month !in months) return false
            if (days.isEmpty() && !ph) return true
            return dow in days || (ph && holiday)
        }
    }

    /** The restricted spans of one day; a span whose end is before its start goes past midnight. */
    private fun daySpans(month: Int, dow: Int, holiday: Boolean): List<IntRange> {
        val out = ArrayList<IntRange>()
        for (r in rules) {
            if (!r.selects(month, dow, holiday)) continue
            if (r.off || (r.ph && holiday)) out.clear()
            if (!r.off) out += r.spans.ifEmpty { listOf(0..1440) }
        }
        return out
    }

    fun matches(at: ZtlTime): Boolean {
        val today = daySpans(at.month, at.dayOfWeek, at.holiday).any { s ->
            if (s.first <= s.last) at.minute in s.first until s.last else at.minute >= s.first
        }
        // A span that crosses midnight (22:00-06:00) also covers the early hours of the next day.
        return today || daySpans(at.month, at.previousDay, at.previousHoliday).any { s -> s.first > s.last && at.minute < s.last }
    }

    companion object {
        private val ALWAYS = ZtlSchedule(listOf(Rule(emptySet(), emptySet(), emptyList())))

        private const val MONTH = "(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)"
        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
        private val MONTH_RANGE = Regex("^$MONTH(?:\\s*-\\s*$MONTH)?")
        private val DAY_OF_MONTH = Regex("^$MONTH\\s+\\d{1,2}(?![\\d:])")
        private val WEEKDAYS = Regex("^(Mo|Tu|We|Th|Fr|Sa|Su)(?:\\s*-\\s*(Mo|Tu|We|Th|Fr|Sa|Su))?")
        private val PH = Regex("^PH(?![A-Za-z0-9])")
        private val OFF = Regex("^(off|closed)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
        private val SPAN = Regex("^(\\d{1,2}):(\\d{2})\\s*-\\s*(\\d{1,2}):(\\d{2})")

        /** "Mo-Fr 07:30-19:30; Sa 07:30-13:00; PH off" → schedule; null when any part is not understood. */
        fun parse(text: String): ZtlSchedule? {
            val t = text.trim()
            if (t == "24/7") return ALWAYS
            val rules = ArrayList<Rule>()
            for (part in t.split(';').map { it.trim() }.filter { it.isNotEmpty() }) rules += parseRule(part) ?: return null
            return rules.takeIf { it.isNotEmpty() }?.let(::ZtlSchedule)
        }

        private fun parseRule(text: String): List<Rule>? {
            var rest = text.trim()
            if (DAY_OF_MONTH.containsMatchIn(rest)) return null
            val months = HashSet<Int>()
            while (true) {
                val m = MONTH_RANGE.find(rest) ?: break
                val from = MONTHS.indexOf(m.groupValues[1]) + 1
                val to = m.groupValues[2].takeIf { it.isNotEmpty() }?.let { MONTHS.indexOf(it) + 1 } ?: from
                var i = from
                while (true) {
                    months += i
                    if (i == to) break
                    i = i % 12 + 1
                }
                rest = rest.substring(m.value.length).trim()
                if (rest.startsWith(",") && MONTH_RANGE.containsMatchIn(rest.drop(1).trim())) rest = rest.drop(1).trim() else break
            }
            val out = ArrayList<Rule>()
            var days = HashSet<Int>()
            var spans = ArrayList<IntRange>()
            var ph = false
            var off = false
            // False when the rule cannot be read: "off" with hours, or "off" for no day at all.
            fun flush(): Boolean {
                if (off && (spans.isNotEmpty() || (days.isEmpty() && !ph && months.isEmpty()))) return false
                if (days.isNotEmpty() || spans.isNotEmpty() || ph || off) out += Rule(months, days, spans, ph, off)
                days = HashSet()
                spans = ArrayList()
                ph = false
                off = false
                return true
            }
            while (rest.isNotEmpty()) {
                rest = rest.trimStart(' ', ',')
                if (rest.isEmpty()) break
                val w = WEEKDAYS.find(rest)
                val p = PH.find(rest)
                val o = OFF.find(rest)
                val s = SPAN.find(rest)
                when {
                    w != null || p != null -> {
                        // "Mo-Fr 07:00-10:00, Sa 08:00-12:00": a weekday after hours starts a new rule.
                        if ((spans.isNotEmpty() || off) && !flush()) return null
                        if (w != null) {
                            val from = DAYS.indexOf(w.groupValues[1]) + 1
                            val to = w.groupValues[2].takeIf { it.isNotEmpty() }?.let { DAYS.indexOf(it) + 1 } ?: from
                            var i = from
                            while (true) {
                                days += i
                                if (i == to) break
                                i = i % 7 + 1
                            }
                            rest = rest.substring(w.value.length)
                        } else if (p != null) {
                            ph = true
                            rest = rest.substring(p.value.length)
                        }
                    }
                    o != null -> {
                        off = true
                        rest = rest.substring(o.value.length)
                    }
                    s != null -> {
                        if (off) return null
                        val (h1, m1, h2, m2) = s.destructured
                        val a = h1.toInt() * 60 + m1.toInt()
                        val b = h2.toInt() * 60 + m2.toInt()
                        if (h1.toInt() > 24 || h2.toInt() > 24 || m1.toInt() > 59 || m2.toInt() > 59 || a > 1440 || b > 1440) return null
                        // 00:00-24:00 is the whole day; an end before the start crosses midnight.
                        spans += a..(if (b == 0 && a > 0) 1440 else b)
                        rest = rest.substring(s.value.length)
                    }
                    else -> return null
                }
            }
            if (months.isNotEmpty() && days.isEmpty() && spans.isEmpty() && !ph) return listOf(Rule(months, emptySet(), emptyList(), off = off))
            if (!flush()) return null
            return out.takeIf { it.isNotEmpty() }
        }
    }
}

/** Reads the access tags of a ZTL for a vehicle and a time (#287). */
object ZtlRule {
    /** Every access tag the file keeps, to show them as written. */
    val ACCESS_KEYS = listOf("access", "vehicle", "motor_vehicle", "motorcycle", "moped")
        .flatMap { listOf(it, "$it:conditional") }

    private val ALLOWED = setOf("yes", "designated", "permissive", "official")
    private val COMPOUND = Regex("\\b(AND|OR)\\b")

    /** One `value @ (condition)` of a `:conditional` tag; [schedule] null = cannot be read. */
    internal class Conditional(val value: String, val schedule: ZtlSchedule?) {
        val restricts: Boolean get() = value !in ALLOWED
    }

    /** "no @ (Mo-Fr 07:30-19:30); yes @ (Su)" → parts. A part with no '@' cannot be read. */
    internal fun conditionals(text: String): List<Conditional> = splitTopLevel(text).map { part ->
        val at = part.indexOf('@')
        if (at < 0) return@map Conditional(part.trim().lowercase(), null)
        val condition = part.substring(at + 1).trim().removeSurrounding("(", ")").trim()
        // "A AND B", "<3.5t", "wet": more than a schedule.
        val simple = condition.none { it == '<' || it == '>' } && !COMPOUND.containsMatchIn(condition)
        Conditional(part.substring(0, at).trim().lowercase(), if (simple) ZtlSchedule.parse(condition) else null)
    }

    private fun splitTopLevel(value: String): List<String> {
        val out = ArrayList<String>()
        var depth = 0
        val cur = StringBuilder()
        for (c in value) {
            when {
                c == '(' -> { depth++; cur.append(c) }
                c == ')' -> { depth--; cur.append(c) }
                c == ';' && depth <= 0 -> { out += cur.toString(); cur.clear() }
                else -> cur.append(c)
            }
        }
        out += cur.toString()
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun check(tags: Map<String, String>, vehicle: ZtlVehicle, at: ZtlTime): ZtlVerdict {
        var outsideSchedule = false
        for (key in vehicle.keys) {
            val base = tags[key]?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            val parts = tags["$key:conditional"]?.let(::conditionals).orEmpty()
            if (base == null && parts.isEmpty()) continue
            val matched = parts.filter { it.schedule?.matches(at) == true }
            if (matched.isNotEmpty()) {
                // A restriction that applies now wins over an allowance that applies now.
                return if (matched.any { it.restricts }) ZtlVerdict.ACTIVE else ZtlVerdict.ALLOWED
            }
            if (parts.any { it.schedule == null }) return ZtlVerdict.UNKNOWN
            val scheduledBan = parts.any { it.restricts }
            if (base != null) {
                if (base !in ALLOWED) return ZtlVerdict.ACTIVE
                return if (scheduledBan || outsideSchedule) ZtlVerdict.OUTSIDE_HOURS else ZtlVerdict.ALLOWED
            }
            // Only a schedule, no base value for this vehicle: ask the more general tags.
            if (scheduledBan) outsideSchedule = true
        }
        return if (outsideSchedule) ZtlVerdict.OUTSIDE_HOURS else ZtlVerdict.UNKNOWN
    }
}
