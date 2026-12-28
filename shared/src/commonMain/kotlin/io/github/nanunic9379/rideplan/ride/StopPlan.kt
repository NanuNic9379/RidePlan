package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.ValhallaRoute
import kotlin.math.roundToInt

/**
 * What the group does at a stop (#10): a meeting point at 08:30, fuel, coffee, lunch.
 * [time]: planned time at the stop, minutes after midnight (0..1439); null = whenever we get there.
 * [pauseMinutes]: how long the group stays; it moves every later arrival.
 * [note]: a short line for the group ("bar on the square, park behind").
 */
data class StopPlan(
    val purpose: Purpose? = null,
    val time: Int? = null,
    val pauseMinutes: Int = 0,
    val note: String = "",
) {
    enum class Purpose(
        /** Stable code for links and files: never rename. */
        val code: String,
    ) {
        MEETING("meeting"),
        FUEL("fuel"),
        COFFEE("coffee"),
        LUNCH("lunch"),
        PHOTO("photo"),
        ;

        companion object {
            fun of(code: String?): Purpose? = entries.firstOrNull { it.code == code?.trim()?.lowercase() }
        }
    }

    /** Nothing planned: the stop carries no plan at all. */
    val isEmpty: Boolean get() = purpose == null && time == null && pauseMinutes == 0 && note.isBlank()

    /** Within limits: valid time, pause up to a day, note short enough for a QR. */
    fun normalized(): StopPlan? = StopPlan(
        purpose = purpose,
        time = time?.takeIf { it in 0 until MINUTES_PER_DAY },
        pauseMinutes = pauseMinutes.coerceIn(0, MAX_PAUSE),
        note = note.replace('\n', ' ').trim().take(MAX_NOTE),
    ).takeUnless { it.isEmpty }

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
        const val MAX_PAUSE = 12 * 60
        const val MAX_NOTE = 120

        /** The pauses offered in the editor, in minutes. */
        val PAUSES = listOf(0, 10, 15, 30, 45, 60, 90)

        /** "08:30" or "8.30" or "830" → minutes after midnight; null if it is not a time. */
        fun parseTime(text: String): Int? {
            val t = text.trim()
            if (t.isEmpty()) return null
            val m = Regex("""^(\d{1,2})(?:[:.h]?(\d{2}))?$""").matchEntire(t) ?: return null
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].ifEmpty { "0" }.toInt()
            if (h > 23 || min > 59) return null
            return h * 60 + min
        }

        /**
         * "08:30" on a 24-hour clock, "8:30 AM" on a 12-hour one ([h24] = false, #82), as the
         * phone is set. Wraps past midnight.
         */
        fun timeText(minutes: Int, h24: Boolean = true): String {
            val m = ((minutes % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
            val h = m / 60
            val mm = (m % 60).toString().padStart(2, '0')
            if (h24) return "${h.toString().padStart(2, '0')}:$mm"
            val h12 = if (h % 12 == 0) 12 else h % 12
            return "$h12:$mm ${if (h < 12) "AM" else "PM"}"
        }
    }
}

/**
 * The timetable of a ride (#10): when the group gets to each stop and leaves it.
 * Riding time comes from the engine's own time of each leg when the route was computed on the
 * phone (#83): a motorway leg and a mountain pass of the same length take different times. A
 * GPX track, or a ride saved before #83, spreads the riding time along the ride by distance.
 * Either way the times are estimates ([Row.estimated]); a planned time ([StopPlan.time]) is
 * taken as it is.
 */
data class Timetable(
    val rows: List<Row>,
    /** Riding time, without pauses. */
    val ridingSeconds: Double,
    val pauseMinutes: Int,
    /** True when the riding time comes from an average speed, not from a computed route. */
    val roughSpeed: Boolean,
    /** True when each leg has the engine's own time (#83), false when split by distance. */
    val legTimes: Boolean = false,
) {
    /**
     * [arrival] and [departure]: minutes after midnight of the first day (may exceed 1440);
     * null while no time is known yet (no planned time earlier in the ride).
     * [late]: the estimated arrival is after the planned time.
     */
    data class Row(
        val index: Int,
        val arrival: Int?,
        val departure: Int?,
        val estimated: Boolean,
        val late: Boolean,
    )

    val totalSeconds: Double get() = ridingSeconds + pauseMinutes * 60.0

    /** Estimated arrival at the finish, when a time is known. */
    val finish: Int? get() = rows.lastOrNull()?.arrival

    val hasTimes: Boolean get() = rows.any { it.arrival != null }

    companion object {
        /** Average speed when no route was computed (a GPX track): a calm ride on country roads. */
        const val ROUGH_KMH = 50.0

        /** When the group leaves after a night at an overnight stop: 09:00 of the next day. */
        const val DAY_START_MIN = 9 * 60

        /**
         * [km] and [seconds]: the length and riding time of the whole ride (from the route);
         * without [seconds] the time comes from [ROUGH_KMH].
         * [legs]: the riding time from each stop to the next ([RouteInfo.legSeconds], #83); used
         * when there is one per pair of stops, otherwise the time is split by distance.
         * [dayStartMinutes]: when the group leaves the morning after an overnight stop.
         */
        fun of(
            ride: Ride,
            km: Double = ride.lengthKm,
            seconds: Double? = ride.route?.seconds,
            legs: List<Double>? = ride.route?.legSeconds,
            dayStartMinutes: Int = DAY_START_MIN,
            /** The rider's pace against the map's (#819); 1 = the map's time. */
            paceFactor: Double = 1.0,
        ): Timetable {
            val stops = ride.stops
            val timed = legs?.takeIf { l -> l.size == stops.size - 1 && l.all { it >= 0 && it.isFinite() } && l.sum() > 0 }
            val riding = seconds ?: timed?.sum() ?: (km / ROUGH_KMH * 3600)
            val shares = timed ?: legKm(ride)
            val pace = paceFactor.takeIf { it.isFinite() && it > 0 } ?: 1.0
            val sum = shares.sum()
            // The legs always add up to the riding time shown in the totals.
            val legSeconds = shares.map { if (sum > 0) riding * it / sum else 0.0 }
            val model = planModel(ride, legSeconds, shares, dayStartMinutes, paceFactor)
            val rows = ArrayList<Row>(stops.size)
            var clock: Double? = null
            stops.forEachIndexed { i, stop ->
                if (i > 0 && clock != null) clock = clock!! + model.ridingSeconds(model.stops[i - 1].alongM, model.stops[i].alongM) / 60
                val plan = stop.plan
                val estimate = clock
                val planned = plan?.time?.let { t -> anchor(t, estimate) }
                val arrival = planned ?: estimate
                val late = planned != null && estimate != null && estimate > planned + 1
                // A meeting time is when the group leaves, too: nobody waits if we arrive late.
                val leave = arrival?.let { maxOf(it, estimate ?: it) + (plan?.pauseMinutes ?: 0) }
                rows += Row(
                    index = i,
                    arrival = arrival?.roundToInt(),
                    departure = leave?.roundToInt(),
                    estimated = planned == null,
                    late = late,
                )
                // After a night the clock restarts at the next morning's departure, it does not run through the dark.
                clock = if (leave != null && stop.overnight && i > 0 && i < stops.lastIndex) TimeModel.nextMorning(leave, dayStartMinutes) else leave
            }
            return Timetable(
                rows = rows,
                ridingSeconds = riding * pace,
                pauseMinutes = stops.sumOf { s -> s.plan?.pauseMinutes ?: 0 }.let { total ->
                    // The pause at the finish is not part of the ride.
                    total - (stops.lastOrNull()?.plan?.pauseMinutes ?: 0)
                },
                roughSpeed = seconds == null && timed == null,
                legTimes = timed != null,
            )
        }

        /**
         * The planning side of [TimeModel]: one point per stop of [ride], [legSeconds] of riding between
         * them and [shares] (leg lengths) as the metres along. The finish is a point too, and the
         * model's own [TimeModel.stops] are all the stops, so index i is stop i.
         */
        fun planModel(ride: Ride, legSeconds: List<Double>, shares: List<Double>, dayStartMinutes: Int = DAY_START_MIN, paceFactor: Double = 1.0): TimeModel {
            val stops = ride.stops
            val along = ArrayList<Double>(stops.size).apply { add(0.0) }
            for (i in 1 until stops.size) along += along.last() + maxOf(1.0, shares.getOrElse(i - 1) { 0.0 } * 1000.0)
            var cumulative = 0.0
            val knots = ArrayList<TimeModel.Knot>(stops.size).apply { add(TimeModel.Knot(0.0, 0.0)) }
            for (i in 1 until stops.size) {
                cumulative += legSeconds.getOrElse(i - 1) { 0.0 }
                knots += TimeModel.Knot(along[i], cumulative)
            }
            val points = stops.mapIndexed { i, s ->
                TimeModel.StopPoint(along[i], s.plan?.pauseMinutes ?: 0, s.overnight && i > 0 && i < stops.lastIndex)
            }
            return TimeModel(knots, points, dayStartMinutes, paceFactor)
        }

        /**
         * The riding time from each stop of [stops] to the next (#83), from the engine's time of
         * each of its legs ([routerLegs], see [ValhallaRoute.breaks]): a leg that passes through
         * points that are not stops for the engine is shared among them by distance along
         * [track]. Null when the legs do not match the stops (an older response, a re-route).
         */
        fun stopLegSeconds(stops: List<Stop>, track: List<LatLon>, routerLegs: List<Double>): List<Double>? {
            if (stops.size < 2) return null
            val breaks = ValhallaRoute.breaks(stops)
            if (routerLegs.size != breaks.size - 1) return null
            if (routerLegs.any { it < 0 || !it.isFinite() }) return null
            val km = legKm(stops.map { it.point }, track)
            val out = DoubleArray(stops.size - 1)
            breaks.zipWithNext().forEachIndexed { j, (a, b) ->
                val part = (a until b).sumOf { km[it] }
                for (i in a until b) out[i] = if (part > 0) routerLegs[j] * km[i] / part else routerLegs[j] / (b - a)
            }
            return out.toList()
        }

        /**
         * A planned time on the day of the estimate: "09:00" after an estimate of 23:40 the day
         * before is the next morning (multi-day rides).
         */
        private fun anchor(time: Int, estimate: Double?): Double {
            if (estimate == null) return time.toDouble()
            var t = time.toDouble()
            val day = StopPlan.MINUTES_PER_DAY
            while (t < estimate - day / 2) t += day
            return t
        }

        /**
         * Distance of each leg (stop i to stop i+1): along the track when there is one, as the
         * crow flies otherwise. Only the proportions matter.
         */
        internal fun legKm(ride: Ride): List<Double> = legKm(ride.stops.map { it.point }, ride.track)

        private fun legKm(stops: List<LatLon>, track: List<LatLon>): List<Double> {
            if (stops.size < 2) return emptyList()
            if (track.size < 2) return stops.zipWithNext { a, b -> distanceKm(a, b) }
            val along = DoubleArray(track.size)
            for (i in 1 until track.size) along[i] = along[i - 1] + distanceKm(track[i - 1], track[i])
            // Each stop on the nearest track point, never going back.
            var from = 0
            val at = stops.map { p ->
                var best = from
                var bestD = Double.MAX_VALUE
                for (i in from until track.size) {
                    val d = distanceKm(track[i], p)
                    if (d < bestD) { bestD = d; best = i }
                }
                from = best
                along[best]
            }
            return at.zipWithNext { a, b -> (b - a).coerceAtLeast(0.0) }
        }
    }
}

/**
 * The ride sheet (#10): a plain text to send in the group chat or print. No coordinates:
 * stops inside a private zone (#6) lose their name.
 */
object RideSheet {
    /** The translated words of the sheet; the UI fills them. */
    data class Labels(
        val title: (version: Int?) -> String,
        val distance: (km: Double) -> String,
        val duration: (seconds: Double) -> String,
        /** "Riding 3 h 10 min, with stops 4 h 25 min". */
        val totals: (riding: String, total: String) -> String,
        val purpose: (StopPlan.Purpose) -> String,
        val pause: (minutes: Int) -> String,
        val stop: (number: Int) -> String,
        val privatePlace: String,
        val start: String,
        val finish: String,
        val approx: String,
        val late: String,
        val updated: (note: String) -> String,
        /** A clock time as the phone shows it (#82). */
        val clock: (minutes: Int) -> String = { StopPlan.timeText(it) },
        /** "Toll roads 34 km" (#85), the distance already written; null leaves the line out. */
        val toll: ((distance: String) -> String)? = null,
        /** "Unpaved 3 km (3%)" (#85), the distance and the share already written. */
        val unpaved: ((distance: String, percent: String) -> String)? = null,
        /** "The route avoids Passo X." (#79), the road's name or [unnamedRoad]; null leaves the lines out. */
        val avoiding: ((road: String) -> String)? = null,
        val unnamedRoad: String = "",
        /** "Elevation gain +1,240 m · Max altitude 2,757 m" (#84), the figures already written; null leaves the line out. */
        val elevation: ((ElevationStats) -> String)? = null,
    )

    /**
     * "Toll roads 34 km · Unpaved 3 km (3%)" (#85), or null when the road was not walked edge by
     * edge (a GPX track, a ride saved before #85) or no label is given.
     */
    fun roadsLine(labels: Labels, km: Double, tollKm: Double?, unpavedKm: Double?): String? = listOfNotNull(
        tollKm?.let { t -> labels.toll?.invoke(labels.distance(t)) },
        unpavedKm?.let { u -> labels.unpaved?.invoke(labels.distance(u), RoadMix.percentText(u, km)) },
    ).takeIf { it.isNotEmpty() }?.joinToString(" · ")

    fun text(
        ride: Ride,
        name: String,
        labels: Labels,
        km: Double = ride.lengthKm,
        seconds: Double? = ride.route?.seconds,
        zones: List<PrivateZone> = emptyList(),
        link: String? = null,
        legs: List<Double>? = ride.route?.legSeconds,
        tollKm: Double? = ride.route?.tollKm,
        unpavedKm: Double? = ride.route?.unpavedKm,
        /** The ride day already written ("Sunday, Nov 30, 2026", #79); null when it has none. */
        day: String? = null,
        /** The elevation gain and highest point (#84); null (not known, or the rider turned it off) leaves the line out. */
        elevation: ElevationStats? = null,
    ): String {
        val table = Timetable.of(ride, km, seconds, legs)
        val sb = StringBuilder()
        val version = ride.version
        sb.append(name)
        labels.title(version?.number).takeIf { it.isNotEmpty() }?.let { sb.append(" · ").append(it) }
        sb.append('\n')
        day?.takeIf { it.isNotBlank() }?.let { sb.append(it).append('\n') }
        version?.note?.takeIf { it.isNotBlank() }?.let { sb.append(labels.updated(it)).append('\n') }
        sb.append(labels.distance(km)).append(" · ")
            .append(labels.totals(labels.duration(table.ridingSeconds), labels.duration(table.totalSeconds)))
            .append('\n')
        roadsLine(labels, km, tollKm, unpavedKm)?.let { sb.append(it).append('\n') }
        elevation?.let { e -> labels.elevation?.invoke(e) }?.let { sb.append(it).append('\n') }
        // Like a stop's name, a road avoided inside a private zone (#6) is not written.
        val avoided = ride.avoid.filterNot { a -> a.area.any { p -> zones.any { it.contains(p) } } }
        labels.avoiding?.let { line -> avoided.forEach { sb.append(line(it.name ?: labels.unnamedRoad)).append('\n') } }
        sb.append('\n')
        val tags = stopTags(ride.stops)
        ride.stops.forEachIndexed { i, stop ->
            val row = table.rows[i]
            val plan = stop.plan
            // Only what matters to the group: start, finish and the stops where we stop.
            if (i != 0 && i != ride.stops.lastIndex && plan == null && stop.kind != Stop.Kind.STOP) return@forEachIndexed
            val hidden = zones.any { it.contains(stop.point) }
            val place = when {
                hidden -> labels.privatePlace
                stop.name != null -> stop.name.substringBefore(',').trim()
                i == 0 -> labels.start
                i == ride.stops.lastIndex -> labels.finish
                else -> tags[i].number?.let(labels.stop)
            }
            val time = row.arrival?.let { (if (row.estimated) labels.approx else "") + labels.clock(it) }
            sb.append(time ?: "--:--").append("  ")
            plan?.purpose?.let { sb.append(labels.purpose(it)).append(" · ") }
            sb.append(place ?: tags[i].text)
            if (plan != null && plan.pauseMinutes > 0 && i != ride.stops.lastIndex) sb.append(" (").append(labels.pause(plan.pauseMinutes)).append(')')
            if (row.late) sb.append(" ").append(labels.late)
            sb.append('\n')
            if (plan != null && plan.note.isNotBlank()) sb.append("        ").append(plan.note).append('\n')
        }
        if (link != null) sb.append('\n').append(link).append('\n')
        if (OsmCredit.applies(ride)) sb.append('\n').append(OsmCredit.TEXT).append('\n')
        return sb.toString().trimEnd() + "\n"
    }
}

/** Toll and unpaved road on the ride sheet (#85). */
object RoadMix {
    /**
     * The share of [partKm] in a ride [km] long, in whole percent: "3"; "<1" for a little that
     * would round to nothing, so a few hundred metres of gravel are not shown as 0%.
     */
    fun percentText(partKm: Double, km: Double): String {
        if (km <= 0 || partKm <= 0) return "0"
        val p = partKm / km * 100
        return if (p < 0.5) "<1" else p.roundToInt().coerceAtMost(100).toString()
    }
}
