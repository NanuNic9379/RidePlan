package io.github.nanunic9379.rideplan.ride

/**
 * The shorter variant offered in "Make this ride work" (#768): what taking it would give, worked
 * out before anything changes. [currentKm], [newKm]: the whole ride before and after (the variant's
 * road is estimated, see [ShorterVariant]); [arriveMillis]: the new arrival at the end of the day,
 * from the timetable the sheet will show once the variant is taken; [marginMinutes]: minutes of
 * light left on arriving; [coldStays]: the day still has a cold warning, which the variant is not
 * known to fix.
 */
class ShorterOffer(
    val variant: Variant,
    val currentKm: Double,
    val newKm: Double,
    val arriveMillis: Long,
    val marginMinutes: Int,
    val coldStays: Boolean,
)

/** Finds and applies the shorter variant of a ride (#768, built on the variants of #88). */
object ShorterVariant {
    /** A road is at most this much longer than the crow flies when a variant's road is estimated. */
    private const val MAX_DETOUR = 1.25

    /** Variants are only offered when they save at least this many kilometres. */
    private const val MIN_SAVED_KM = 1.0

    /** What is known of the whole ride: its kilometres, riding seconds and the seconds of each leg (all as saved). */
    class Basis(val km: Double, val seconds: Double?, val legSeconds: List<Double>?)

    /**
     * The ride after taking a variant: its [stops] and [variants], and the estimated [km], riding
     * [seconds] and per-leg [legSeconds] (null when the ride had no time of its own, the sheet then
     * works from the kilometres). The offer and the stored ride both come from here, so the arrival
     * shown before is the one the sheet shows after.
     */
    class Result(
        val stops: List<Stop>,
        val variants: List<Variant>,
        val km: Double,
        val seconds: Double?,
        val legSeconds: List<Double>?,
    )

    /**
     * [ride] with variant [v] taken, or null when it is not shorter. A variant's road is never saved,
     * so its length is the crow-flies length of its stops times the detour of the main stretch it
     * replaces (at most [MAX_DETOUR]); it is ridden at the pace of that stretch.
     */
    fun result(ride: Ride, v: Variant, basis: Basis): Result? {
        val n = ride.stops.size
        if (v.fromStop < 0 || v.toStop <= v.fromStop || v.toStop >= n || v.stops.isEmpty() || basis.km <= 0.0) return null
        val legKm = Timetable.legKm(ride)
        if (legKm.size != n - 1) return null
        val legTotal = legKm.sum()
        if (legTotal <= 0.0) return null
        val scale = basis.km / legTotal
        val mainKm = (v.fromStop until v.toStop).sumOf { legKm[it] } * scale
        if (mainKm <= 0.0) return null
        val mainCrow = (v.fromStop until v.toStop).sumOf { distanceKm(ride.stops[it].point, ride.stops[it + 1].point) }
        val points = listOf(ride.stops[v.fromStop].point) + v.stops.map { it.point } + ride.stops[v.toStop].point
        val crowLegs = points.zipWithNext { a, b -> distanceKm(a, b) }
        val crow = crowLegs.sum()
        val detour = if (mainCrow > 1e-6) (mainKm / mainCrow).coerceIn(1.0, MAX_DETOUR) else 1.0
        val variantKm = crow * detour
        if (mainKm - variantKm < MIN_SAVED_KM) return null
        val oldLegs = legsOf(basis, legKm, n)
        var newLegs: List<Double>? = null
        if (oldLegs != null) {
            val variantSeconds = (v.fromStop until v.toStop).sumOf { oldLegs[it] } * variantKm / mainKm
            val shares = crowLegs.map { if (crow > 0.0) variantSeconds * it / crow else variantSeconds / crowLegs.size }
            newLegs = oldLegs.take(v.fromStop) + shares + oldLegs.drop(v.toStop)
        }
        val (stops, variants) = applied(ride.stops, ride.variants, v)
        return Result(stops, variants, basis.km - mainKm + variantKm, newLegs?.sum(), newLegs)
    }

    /** The seconds of each leg of the ride: the saved ones, else the riding time split by distance; null with no time. */
    private fun legsOf(basis: Basis, legKm: List<Double>, stopCount: Int): List<Double>? {
        val own = basis.legSeconds?.takeIf { l -> l.size == stopCount - 1 && l.all { it >= 0 && it.isFinite() } && l.sum() > 0 }
        val riding = basis.seconds?.takeIf { it > 0 && it.isFinite() }
        return when {
            own != null -> if (riding != null) own.map { it * riding / own.sum() } else own
            riding != null -> legKm.sum().takeIf { it > 0 }?.let { total -> legKm.map { riding * it / total } }
            else -> null
        }
    }

    /**
     * The variant of [ride] that fixes the late arrival of [verdict] while keeping the most of the
     * ride, or null when there is none (not dark, no variant that arrives in the light). Each
     * candidate is applied to a copy of the ride and timed like the sheet will time it:
     * [verdictsOf] gives the verdicts of the days of a ride and its timetable, and [paceFactor] the
     * rider's pace. A time planned at a later stop absorbs what the variant saves, so only the
     * arrival of that timetable counts.
     */
    fun offer(
        ride: Ride,
        verdict: DayVerdict,
        basis: Basis,
        paceFactor: Double,
        verdictsOf: (Ride, Timetable) -> List<DayVerdict>,
    ): ShorterOffer? {
        if (verdict.dark == null || verdict.arriveMillis == null || ride.variants.isEmpty()) return null
        val first = verdict.plan.startIndex ?: 0
        val last = verdict.plan.endIndex ?: ride.stops.lastIndex
        return ride.variants.mapNotNull { v ->
            if (v.fromStop < first || v.toStop > last || v.toStop > ride.stops.lastIndex) return@mapNotNull null
            // The group sleeps on the main line: a variant that skips an overnight would lose it.
            if ((v.fromStop + 1 until v.toStop).any { ride.stops[it].overnight }) return@mapNotNull null
            val r = result(ride, v, basis) ?: return@mapNotNull null
            val after = ride.copy(stops = r.stops, variants = r.variants)
            val table = Timetable.of(after, r.km, r.seconds, r.legSeconds, paceFactor = paceFactor)
            val fresh = verdictsOf(after, table).firstOrNull { it.day == verdict.day } ?: return@mapNotNull null
            val arrive = fresh.arriveMillis ?: return@mapNotNull null
            // It must really fix the sunset, the same way the other actions do.
            if (fresh.dark != null) return@mapNotNull null
            val margin = fresh.lightLeftMinutes ?: return@mapNotNull null
            ShorterOffer(v, basis.km, r.km, arrive, margin, verdict.isCold) to (basis.km - r.km)
        }.minByOrNull { it.second }?.first
    }

    /**
     * The stops and variants of the ride after taking [v]: its stops replace the main stretch
     * between its anchors. Other variants keep their place when they lie before the stretch, move
     * with the stops after it, and are dropped when they overlap it (the road they described is gone).
     */
    fun applied(stops: List<Stop>, variants: List<Variant>, v: Variant): Pair<List<Stop>, List<Variant>> {
        val newStops = stops.take(v.fromStop + 1) + v.stops + stops.drop(v.toStop)
        val delta = v.stops.size - (v.toStop - v.fromStop - 1)
        val rest = variants.filter { it.id != v.id }.mapNotNull {
            when {
                it.toStop <= v.fromStop -> it
                it.fromStop >= v.toStop -> it.copy(fromStop = it.fromStop + delta, toStop = it.toStop + delta)
                else -> null
            }
        }
        return newStops to Variant.sanitize(rest, newStops.size)
    }
}
