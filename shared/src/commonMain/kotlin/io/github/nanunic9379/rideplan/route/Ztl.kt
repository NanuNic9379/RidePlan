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

    /** No readable rule (no access tags, holidays, sunrise, free text): may be restricted. */
    UNKNOWN,
}

/** Month (1..12), weekday (1 = Monday .. 7 = Sunday) and minute of the day, on the clock of the place. */
data class ZtlTime(val month: Int, val dayOfWeek: Int, val minute: Int) {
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
            return ZtlTime(monthOf(days), dow, minute.coerceIn(0, 1439))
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

        private fun monthOf(epochDay: Long): Int {
            val z = epochDay + 719_468
            val era = z.floorDiv(146_097L)
            val doe = z - era * 146_097
            val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            return (if (mp < 10) mp + 3 else mp - 9).toInt()
        }
    }
}

/**
 * Mapped opening-hours-like schedule of a restriction: month ranges, weekdays and hour spans.
 * Anything else (public holidays, sunrise, weeks, years, days of the month) is not understood and
 * [parse] returns null: the app then says "unknown" instead of guessing.
 */
class ZtlSchedule private constructor(private val rules: List<Rule>) {
    private class Rule(val months: Set<Int>, val days: Set<Int>, val spans: List<IntRange>)

    fun matches(at: ZtlTime): Boolean = rules.any { r ->
        if (r.months.isNotEmpty() && at.month !in r.months) return@any false
        val today = r.days.isEmpty() || at.dayOfWeek in r.days
        if (r.spans.isEmpty()) return@any today
        r.spans.any { s ->
            // A span that crosses midnight (22:00-06:00) also covers the early hours of the next day.
            if (s.first <= s.last) today && at.minute in s.first until s.last
            else (today && at.minute >= s.first) || ((r.days.isEmpty() || at.previousDay in r.days) && at.minute < s.last)
        }
    }

    companion object {
        private val ALWAYS = ZtlSchedule(listOf(Rule(emptySet(), emptySet(), emptyList())))

        private const val MONTH = "(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)"
        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
        private val MONTH_RANGE = Regex("^$MONTH(?:\\s*-\\s*$MONTH)?")
        private val DAY_OF_MONTH = Regex("^$MONTH\\s+\\d{1,2}(?![\\d:])")
        private val WEEKDAYS = Regex("^(Mo|Tu|We|Th|Fr|Sa|Su)(?:\\s*-\\s*(Mo|Tu|We|Th|Fr|Sa|Su))?")
        private val SPAN = Regex("^(\\d{1,2}):(\\d{2})\\s*-\\s*(\\d{1,2}):(\\d{2})")

        /** "Mo-Fr 07:30-19:30; Sa 07:30-13:00" → schedule; null when any part is not understood. */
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
            fun flush() {
                if (days.isNotEmpty() || spans.isNotEmpty()) out += Rule(months, days, spans)
                days = HashSet()
                spans = ArrayList()
            }
            while (rest.isNotEmpty()) {
                rest = rest.trimStart(' ', ',')
                if (rest.isEmpty()) break
                val w = WEEKDAYS.find(rest)
                val s = SPAN.find(rest)
                when {
                    w != null -> {
                        // "Mo-Fr 07:00-10:00, Sa 08:00-12:00": a weekday after hours starts a new rule.
                        if (spans.isNotEmpty()) flush()
                        val from = DAYS.indexOf(w.groupValues[1]) + 1
                        val to = w.groupValues[2].takeIf { it.isNotEmpty() }?.let { DAYS.indexOf(it) + 1 } ?: from
                        var i = from
                        while (true) {
                            days += i
                            if (i == to) break
                            i = i % 7 + 1
                        }
                        rest = rest.substring(w.value.length)
                    }
                    s != null -> {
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
            if (months.isNotEmpty() && days.isEmpty() && spans.isEmpty()) return listOf(Rule(months, emptySet(), emptyList()))
            flush()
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
