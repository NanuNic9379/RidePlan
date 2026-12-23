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
    /**
     * The hand-checked rule for motorcycles (and for 50 cc mopeds), from the data build (#287):
     * optional, older files lack it. It overrides what the OpenStreetMap tags say about who may
     * enter: a zone the check says is open to the vehicle is never warned about.
     */
    val motorcycleRule: ZtlExemption? = null,
    val mopedRule: ZtlExemption? = null,
    /** A short note on the rule, where it was read ("Tridente needs a permit"), and its source and date. */
    val ruleNote: String? = null,
    val ruleSource: String? = null,
    val ruleChecked: String? = null,
) {
    val isArea: Boolean get() = ring.size >= 4

    /** What the checked rule says for [vehicle]; null when no rule was checked. */
    fun exemption(vehicle: ZtlVehicle): ZtlExemption? = when (vehicle) {
        ZtlVehicle.MOTORCYCLE -> motorcycleRule
        ZtlVehicle.MOPED -> mopedRule
    }

    /** True when the checked rule lets [vehicle] in: the zone is not warned about. */
    fun isExempt(vehicle: ZtlVehicle): Boolean = exemption(vehicle) == ZtlExemption.ALLOWED

    /** The name in [language] ("it", "de"...), otherwise the local name, otherwise the road number. */
    fun name(language: String?): String? =
        language?.let { names["name:${it.lowercase().take(2)}"] } ?: names["name"] ?: names["ref"]

    /** The access tags as written, to show where the app's answer comes from. */
    val raw: String
        get() = ZtlRule.ACCESS_KEYS.filter { tags.containsKey(it) }.joinToString("; ") { "$it=${tags[it]}" }

    fun check(vehicle: ZtlVehicle, at: ZtlTime): ZtlVerdict =
        if (isExempt(vehicle)) ZtlVerdict.ALLOWED else ZtlRule.check(tags, vehicle, at)
}

/** What the checked city rule says about a vehicle class: open, closed, or only in part of the zone. */
enum class ZtlExemption {
    ALLOWED, NOT_ALLOWED, PARTIAL;

    companion object {
        /** "allowed" | "not_allowed" | "partial"; anything else (or missing) is no rule at all. */
        fun parse(text: String?): ZtlExemption? = when (text?.trim()?.lowercase()) {
            "allowed" -> ALLOWED
            "not_allowed" -> NOT_ALLOWED
            "partial" -> PARTIAL
            else -> null
        }
    }
}

/**
 * A low-emission zone (ZBE) as mapped on OpenStreetMap (#287): information only, never a warning
 * and never avoided, because motorcycle rules depend on the Euro class, which the app cannot check.
 * [tags] are the raw OSM tags, shown as written.
 */
data class Lez(
    val id: String,
    val ring: List<LatLon> = emptyList(),
    val line: List<LatLon> = emptyList(),
    val tags: Map<String, String> = emptyMap(),
    val names: Map<String, String> = emptyMap(),
) {
    val isArea: Boolean get() = ring.size >= 4

    fun name(language: String?): String? =
        language?.let { names["name:${it.lowercase().take(2)}"] } ?: names["name"] ?: names["ref"]

    /** The OpenStreetMap tags as written. */
    val raw: String get() = tags.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

/** The kind of vehicle whose access tags are read: the most specific key first. */
enum class ZtlVehicle(val keys: List<String>) {
    MOTORCYCLE(listOf("motorcycle", "motor_vehicle", "vehicle", "access")),

    /** Mopeds (up to 50 cc) have their own tag; a bike marked "50 cc moped" in the garage uses it (#287). */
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
    /** The day after / two days before is a public holiday: for "PH +1 day" and "PH -1 day". */
    val nextHoliday: Boolean = false,
    val holidayTwoBefore: Boolean = false,
    /** The date falls where school holidays may be (they differ by region and year, so only "maybe"). */
    val schoolHolidayMaybe: Boolean = false,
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
                nextHoliday = ItalianHolidays.isHoliday(days + 1),
                holidayTwoBefore = ItalianHolidays.isHoliday(days - 2),
                schoolHolidayMaybe = ItalianHolidays.mayBeSchoolHoliday(days),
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

    /**
     * True on dates where Italian school holidays may fall (summer, Christmas, Easter): they differ
     * by region and year, so "SH" rules are read as "maybe" there and as "no" everywhere else.
     */
    fun mayBeSchoolHoliday(epochDay: Long): Boolean {
        val (y, m, d) = ZtlTime.civil(epochDay)
        val md = m * 100 + d
        if (md in 606..917 || md >= 1222 || md <= 107) return true
        val easter = easter(y)
        return epochDay in (easter - 5)..(easter + 2)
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
 * holidays ("PH", also "PH +1 day" and "PH -1 day"), school holidays ("SH"), hour spans, and "off"
 * for days (or hours) without the restriction. Anything else (sunrise, weeks, years, days of the
 * month, other day offsets) is not understood and [parse] returns null: the app then says
 * "unknown" instead of guessing.
 *
 * Rules for ordinary days add up (two rules for Monday both count: the safer reading of a common
 * mapping mistake); an "off" rule, or a "PH" / "SH" rule on such a day, replaces what earlier rules
 * said about that day, as in OpenStreetMap's opening_hours. "Mo-Fr 08:00-20:00; Mo-Fr 12:00-14:00 off"
 * cuts the lunch break out.
 *
 * School holidays differ by region and year and are not known: on dates where they may fall
 * ([ItalianHolidays.mayBeSchoolHoliday]) a schedule whose answer depends on them says [Match.MAYBE],
 * which the zone check reads as "unknown, may be restricted".
 */
class ZtlSchedule private constructor(private val rules: List<Rule>) {
    /** Whether a schedule covers a time: for sure, not at all, or it depends on school holidays. */
    enum class Match { NO, YES, MAYBE }

    private class Rule(
        val months: Set<Int>,
        val days: Set<Int>,
        val spans: List<IntRange>,
        /** Day offsets of "PH" (0), "PH +1 day" (1), "PH -1 day" (-1); empty = no PH selector. */
        val phOffsets: Set<Int> = emptySet(),
        val sh: Boolean = false,
        val off: Boolean = false,
    ) {
        fun selects(month: Int, dow: Int, holiday: (Int) -> Boolean, schoolHoliday: Boolean): Boolean {
            if (months.isNotEmpty() && month !in months) return false
            if (days.isEmpty() && phOffsets.isEmpty() && !sh) return true
            // "SH Mo-Fr" is both: school holidays on those weekdays.
            if (sh && days.isNotEmpty() && phOffsets.isEmpty()) return schoolHoliday && dow in days
            return dow in days || phOffsets.any(holiday) || (sh && schoolHoliday)
        }

        fun replaces(holiday: (Int) -> Boolean, schoolHoliday: Boolean): Boolean =
            off || phOffsets.any(holiday) || (sh && schoolHoliday)
    }

    /** The restricted spans of one day; a span whose end is before its start goes past midnight. */
    private fun daySpans(month: Int, dow: Int, holiday: (Int) -> Boolean, schoolHoliday: Boolean): List<IntRange> {
        var out = ArrayList<IntRange>()
        for (r in rules) {
            if (!r.selects(month, dow, holiday, schoolHoliday)) continue
            when {
                // "off" for the whole day clears it; "off" with hours cuts those hours out.
                r.off && r.spans.isEmpty() -> out.clear()
                r.off -> out = ArrayList(cut(out, r.spans))
                else -> {
                    if (r.replaces(holiday, schoolHoliday)) out.clear()
                    out += r.spans.ifEmpty { listOf(0..1440) }
                }
            }
        }
        return out
    }

    private fun covers(at: ZtlTime, schoolHoliday: Boolean): Boolean {
        val today = daySpans(at.month, at.dayOfWeek, { k -> holidayToday(at, k) }, schoolHoliday).any { s ->
            if (s.first <= s.last) at.minute in s.first until s.last else at.minute >= s.first
        }
        // A span that crosses midnight (22:00-06:00) also covers the early hours of the next day.
        return today || daySpans(at.month, at.previousDay, { k -> holidayYesterday(at, k) }, schoolHoliday).any { s -> s.first > s.last && at.minute < s.last }
    }

    private val usesSchoolHolidays = rules.any { it.sh }

    /** Whether the schedule covers [at]: for sure, not at all, or only if it is a school holiday. */
    fun state(at: ZtlTime): Match {
        val plain = covers(at, false)
        if (!usesSchoolHolidays || !at.schoolHolidayMaybe) return if (plain) Match.YES else Match.NO
        val holiday = covers(at, true)
        return when {
            plain && holiday -> Match.YES
            !plain && !holiday -> Match.NO
            else -> Match.MAYBE
        }
    }

    /** True only when the schedule surely covers [at]. */
    fun matches(at: ZtlTime): Boolean = state(at) == Match.YES

    companion object {
        private val ALWAYS = ZtlSchedule(listOf(Rule(emptySet(), emptySet(), emptyList())))

        private const val MONTH = "(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)"
        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
        private val MONTH_RANGE = Regex("^$MONTH(?:\\s*-\\s*$MONTH)?")
        private val DAY_OF_MONTH = Regex("^$MONTH\\s+\\d{1,2}(?![\\d:])")
        private val WEEKDAYS = Regex("^(Mo|Tu|We|Th|Fr|Sa|Su)(?:\\s*-\\s*(Mo|Tu|We|Th|Fr|Sa|Su))?")
        private val PH_OFFSET = Regex("^PH\\s*([+-])\\s*(\\d+)\\s*days?(?![A-Za-z0-9])")
        private val PH = Regex("^PH(?![A-Za-z0-9])")
        private val SH = Regex("^SH(?![A-Za-z0-9])")
        private val OFF = Regex("^(off|closed)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
        private val SPAN = Regex("^(\\d{1,2}):(\\d{2})\\s*-\\s*(\\d{1,2}):(\\d{2})")

        /** Is the day [k] days before the checked day (negative: after) a holiday, on the checked day. */
        private fun holidayToday(at: ZtlTime, k: Int): Boolean = when (k) {
            0 -> at.holiday
            1 -> at.previousHoliday
            -1 -> at.nextHoliday
            else -> false
        }

        /** The same for the day before the checked day (a span past midnight started then). */
        private fun holidayYesterday(at: ZtlTime, k: Int): Boolean = when (k) {
            0 -> at.previousHoliday
            1 -> at.holidayTwoBefore
            -1 -> at.holiday
            else -> false
        }

        /** [spans] with the minutes of [cuts] taken out; a span past midnight keeps its early hours of the next day. */
        private fun cut(spans: List<IntRange>, cuts: List<IntRange>): List<IntRange> {
            val out = ArrayList<IntRange>()
            for (s in spans) {
                val crossing = s.first > s.last
                var pieces = listOf(s.first to (if (crossing) 1440 else s.last))
                for (c in cuts) {
                    val cf = c.first
                    val cl = if (c.first > c.last) 1440 else c.last
                    pieces = pieces.flatMap { (f, l) ->
                        if (cl <= f || cf >= l) listOf(f to l)
                        else buildList {
                            if (cf > f) add(f to cf)
                            if (cl < l) add(cl to l)
                        }
                    }
                }
                pieces.forEach { out += it.first..it.second }
                if (crossing) out += 1440..s.last
            }
            return out
        }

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
            var phOffsets = HashSet<Int>()
            var sh = false
            var off = false
            // False when the rule cannot be read: a bare "off" with no day, month or hours.
            fun flush(): Boolean {
                if (off && spans.isEmpty() && days.isEmpty() && phOffsets.isEmpty() && !sh && months.isEmpty()) return false
                if (days.isNotEmpty() || spans.isNotEmpty() || phOffsets.isNotEmpty() || sh || off) out += Rule(months, days, spans, phOffsets, sh, off)
                days = HashSet()
                spans = ArrayList()
                phOffsets = HashSet()
                sh = false
                off = false
                return true
            }
            while (rest.isNotEmpty()) {
                rest = rest.trimStart(' ', ',')
                if (rest.isEmpty()) break
                val w = WEEKDAYS.find(rest)
                val po = PH_OFFSET.find(rest)
                val p = PH.find(rest)
                val h = SH.find(rest)
                val o = OFF.find(rest)
                val s = SPAN.find(rest)
                when {
                    w != null || po != null || p != null || h != null -> {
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
                        } else if (po != null) {
                            // Only the day before, the day itself or the day after are known.
                            val n = po.groupValues[2].toIntOrNull() ?: return null
                            if (n > 1) return null
                            phOffsets += if (po.groupValues[1] == "+") n else -n
                            rest = rest.substring(po.value.length)
                        } else if (p != null) {
                            phOffsets += 0
                            rest = rest.substring(p.value.length)
                        } else if (h != null) {
                            sh = true
                            rest = rest.substring(h.value.length)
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
            if (months.isNotEmpty() && days.isEmpty() && spans.isEmpty() && phOffsets.isEmpty() && !sh) return listOf(Rule(months, emptySet(), emptyList(), off = off))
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
            // Unreadable, or depends on school holidays (not known): may be restricted.
            if (parts.any { it.schedule == null || it.schedule.state(at) == ZtlSchedule.Match.MAYBE }) return ZtlVerdict.UNKNOWN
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
