package io.github.nanunic9379.rideplan.ride

import kotlin.math.roundToLong

/**
 * The shorter variant offered in "Make this ride work" (#768): what taking it would give, worked
 * out before anything changes. [currentKm], [newKm]: the whole ride before and after (the variant's
 * road is estimated, see [ShorterVariant]); [arriveMillis]: the new arrival at the end of the day;
 * [marginMinutes]: minutes of light left on arriving; [coldStays]: the day still has a cold warning,
 * which the variant is not known to fix.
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
    private const val MINUTE_MILLIS = 60_000L

    /** A road is at most this much longer than the crow flies when a variant's road is estimated. */
    private const val MAX_DETOUR = 1.4

    /** Variants are only offered when they save at least this many kilometres. */
    private const val MIN_SAVED_KM = 1.0

    /**
     * The variant of [ride] that fixes the late arrival of [verdict] while keeping the most of the
     * ride, or null when there is none (no times, not dark, no variant that ends earlier or that
     * arrives in the light). [legKm]: the kilometres of each leg of the main line; [totalKm]: of the
     * whole ride; [ridingMinutes]: its riding time, which gives the pace. A variant's road is never
     * saved, so its length is the crow-flies length of its stops times the detour of the main stretch
     * it replaces (at most [MAX_DETOUR]).
     */
    fun offer(
        ride: Ride,
        verdict: DayVerdict,
        legKm: List<Double>,
        totalKm: Double,
        ridingMinutes: Double,
        leadMinutes: Int,
    ): ShorterOffer? {
        val dark = verdict.dark ?: return null
        val arrive = verdict.arriveMillis ?: return null
        if (ride.variants.isEmpty() || totalKm <= 0.0 || ridingMinutes <= 0.0 || legKm.size != ride.stops.size - 1) return null
        val legTotal = legKm.sum()
        if (legTotal <= 0.0) return null
        val scale = totalKm / legTotal
        val first = verdict.plan.startIndex ?: 0
        val last = verdict.plan.endIndex ?: ride.stops.lastIndex
        val minutesPerKm = ridingMinutes / totalKm
        return ride.variants.mapNotNull { v ->
            if (v.fromStop < first || v.toStop > last || v.toStop > ride.stops.lastIndex || v.stops.isEmpty()) return@mapNotNull null
            // The group sleeps on the main line: a variant that skips an overnight would lose it.
            if ((v.fromStop + 1 until v.toStop).any { ride.stops[it].overnight }) return@mapNotNull null
            val mainKm = (v.fromStop until v.toStop).sumOf { legKm[it] } * scale
            val mainCrow = (v.fromStop until v.toStop).sumOf { distanceKm(ride.stops[it].point, ride.stops[it + 1].point) }
            val points = listOf(ride.stops[v.fromStop].point) + v.stops.map { it.point } + ride.stops[v.toStop].point
            val crow = points.zipWithNext { a, b -> distanceKm(a, b) }.sum()
            val detour = if (mainCrow > 1e-6) (mainKm / mainCrow).coerceIn(1.0, MAX_DETOUR) else 1.0
            val variantKm = crow * detour
            val saved = mainKm - variantKm
            if (saved < MIN_SAVED_KM) return@mapNotNull null
            val newArrive = arrive - (saved * minutesPerKm * MINUTE_MILLIS).roundToLong()
            // It must really fix the sunset, the same way the other actions do.
            if (newArrive + leadMinutes * MINUTE_MILLIS > dark.sunsetMillis) return@mapNotNull null
            ShorterOffer(
                variant = v,
                currentKm = totalKm,
                newKm = totalKm - saved,
                arriveMillis = newArrive,
                marginMinutes = ((dark.sunsetMillis - newArrive) / MINUTE_MILLIS).toInt(),
                coldStays = verdict.isCold,
            ) to saved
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
