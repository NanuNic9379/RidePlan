package io.github.nanunic9379.rideplan.route

import kotlin.math.min

/** One refuel of a plan: [litres] bought at [at] for [costEur]. */
data class PlannedStop(val at: PricedStation, val litres: Double, val costEur: Double)

/** The refuel stops of a ride and what they cost in fuel. */
data class FuelPlan(val stops: List<PlannedStop>) {
    val costEur: Double get() = stops.sumOf { it.costEur }
}

/**
 * The cheapest plan, to show only when it is worth it (#743): [plan] against the [baseline] stop
 * the rider would otherwise make, [savingEur] being the difference.
 */
data class FuelSuggestion(val plan: FuelPlan, val baseline: FuelPlan, val savingEur: Double) {
    /** The first station of the naive plan: the one "you would stop at otherwise". */
    val baselineFirst: PricedStation get() = baseline.stops.first().at
}

/**
 * The cheapest refuel stops along a ride (#743), by dynamic programming over the stations sorted
 * by km (the classic gas station problem).
 *
 * Rules, all hard limits:
 * - No stretch is ever longer than the safe range ([FuelRange.USABLE] of the tank range). A plan
 *   that would need one does not exist: the result is null and no saving is claimed.
 * - Only stations with a real, not stale price are candidates, and only if the detour (to the
 *   station and back) is at most [MAX_DETOUR_KM]. A station without a price is never guessed.
 * - A stop buys what is needed to reach the next stop, or fills the tank when the next stop is
 *   dearer; the detour burns fuel too, and that is bought as well.
 */
object FuelPlanner {
    /** Longest detour (to the station and back) of a suggested stop: fixed, not a setting. */
    const val MAX_DETOUR_KM = 3.0

    /** A suggestion is shown only when it saves at least this much (EUR). */
    const val MIN_SAVING_EUR = 1.0

    /**
     * Tie-break only: a stop is worth a little time, so a plan never adds one for cents (EUR). The station chosen around
     * a point ([FuelNearby]) uses it as the saving per litre that is not worth a longer ride.
     */
    const val STOP_NUISANCE_EUR = 0.02

    private const val EPS = 1e-9

    /** The stations the planner may use: priced, fresh and close enough to the road. */
    fun candidates(stations: List<PricedStation>): List<PricedStation> =
        stations.filter { it.age != PriceAge.STALE && it.detourKm <= MAX_DETOUR_KM + EPS }.sortedBy { it.km }

    /**
     * The cheapest plan to ride from [fromKm], with [rangeKm] of fuel left, to [totalKm]; null when
     * no plan keeps every stretch within [safeRangeKm] (the range of a full tank). An empty plan
     * means the fuel left is enough. [kmPerLitre] turns km of range into litres.
     */
    fun plan(
        stations: List<PricedStation>,
        totalKm: Double,
        fromKm: Double,
        rangeKm: Double,
        safeRangeKm: Double,
        kmPerLitre: Double,
    ): FuelPlan? {
        if (!(safeRangeKm > 0) || !(kmPerLitre > 0) || totalKm <= fromKm) return null
        if (rangeKm >= totalKm - fromKm - EPS) return FuelPlan(emptyList())
        val st = candidates(stations).filter { it.km > fromKm && it.km < totalKm }
        val n = st.size
        if (n == 0) return null
        // The tank levels worth trying after buying at stop j: full, or exactly what reaches
        // another stop (or the finish) with nothing left. Any cheaper plan is made of these.
        val fills = Array(n) { j ->
            val out = mutableSetOf<Double>()
            out += safeRangeKm
            val off = st[j].station.offKm
            for (k in j + 1 until n) {
                val f = off + (st[k].km - st[j].km) + st[k].station.offKm
                if (f <= safeRangeKm + EPS) out += f.coerceAtMost(safeRangeKm) else break
            }
            val toFinish = off + (totalKm - st[j].km)
            if (toFinish <= safeRangeKm + EPS) out += toFinish.coerceAtMost(safeRangeKm)
            out.filter { it > off }.sorted().toDoubleArray()
        }
        // best[j][l]: the least cost (with the small nuisance of each stop) with the tank at fills[j][l] after buying at stop j.
        val best = Array(n) { DoubleArray(fills[it].size) { Double.POSITIVE_INFINITY } }
        val fromStop = Array(n) { IntArray(fills[it].size) { -1 } }
        val fromLevel = Array(n) { IntArray(fills[it].size) { -1 } }
        val cost = Array(n) { DoubleArray(fills[it].size) }

        fun relax(j: Int, arrival: Double, base: Double, srcStop: Int, srcLevel: Int) {
            val p = st[j].price.perLitre
            for ((l, f) in fills[j].withIndex()) {
                if (f <= arrival + EPS) continue
                val real = (f - arrival) / kmPerLitre * p
                val total = base + real
                if (total < best[j][l] - EPS) {
                    best[j][l] = total
                    cost[j][l] = real
                    fromStop[j][l] = srcStop
                    fromLevel[j][l] = srcLevel
                }
            }
        }

        // The stops are scanned by km: a stop is reached from the start or from an earlier stop.
        for (j in 0 until n) {
            val toPump = st[j].km - fromKm + st[j].station.offKm
            val arrivalFromStart = rangeKm - toPump
            if (arrivalFromStart >= -EPS) relax(j, arrivalFromStart.coerceAtLeast(0.0), STOP_NUISANCE_EUR, -1, -1)
            for (i in 0 until j) {
                val gap = st[j].km - st[i].km
                if (gap > safeRangeKm) continue
                for ((l, f) in fills[i].withIndex()) {
                    val b = best[i][l]
                    if (b == Double.POSITIVE_INFINITY) continue
                    val arrival = f - st[i].station.offKm - gap - st[j].station.offKm
                    if (arrival < -EPS) continue
                    relax(j, arrival.coerceAtLeast(0.0), b + STOP_NUISANCE_EUR, i, l)
                }
            }
        }
        // Finish: from a stop with enough fuel left on the road. Each stop carries a small
        // nuisance cost, so that of two plans of the same price the one with fewer stops wins.
        var bestJ = -1
        var bestL = -1
        var bestTotal = Double.POSITIVE_INFINITY
        for (j in 0 until n) for (l in fills[j].indices) {
            val b = best[j][l]
            if (b == Double.POSITIVE_INFINITY) continue
            if (fills[j][l] - st[j].station.offKm < totalKm - st[j].km - EPS) continue
            if (b < bestTotal) {
                bestTotal = b
                bestJ = j
                bestL = l
            }
        }
        if (bestJ < 0) return null
        val stops = ArrayList<PlannedStop>()
        var j = bestJ
        var l = bestL
        while (j >= 0) {
            val srcStop = fromStop[j][l]
            val srcLevel = fromLevel[j][l]
            val p = st[j].price.perLitre
            stops += PlannedStop(st[j], cost[j][l] / p, cost[j][l])
            j = srcStop
            l = srcLevel
        }
        return FuelPlan(stops.reversed())
    }

    /**
     * What the rider would do without the plan: ride to the last station before the fuel runs
     * out, buy only what is needed to reach the finish or, if it is not enough, fill up, and repeat.
     * Same candidates and same price rules as [plan]. Null when even that is not possible.
     */
    fun baseline(
        stations: List<PricedStation>,
        totalKm: Double,
        fromKm: Double,
        rangeKm: Double,
        safeRangeKm: Double,
        kmPerLitre: Double,
    ): FuelPlan? {
        if (!(safeRangeKm > 0) || !(kmPerLitre > 0) || totalKm <= fromKm) return null
        val st = candidates(stations).filter { it.km > fromKm && it.km < totalKm }
        var at = fromKm
        var fuel = rangeKm
        val stops = ArrayList<PlannedStop>()
        while (fuel < totalKm - at - EPS) {
            val next = st.filter { it.km > at + EPS && fuel - (it.km - at) - it.station.offKm >= -EPS }.maxByOrNull { it.km }
                ?: return null
            val arrival = (fuel - (next.km - at) - next.station.offKm).coerceAtLeast(0.0)
            val needed = (totalKm - next.km) + next.station.offKm
            val target = min(safeRangeKm, needed)
            if (target <= arrival + EPS) {
                // Nothing to buy here: it cannot help, and the next try would pick it again.
                return null
            }
            val litres = (target - arrival) / kmPerLitre
            stops += PlannedStop(next, litres, litres * next.price.perLitre)
            at = next.km
            fuel = target - next.station.offKm
        }
        return FuelPlan(stops)
    }

    /**
     * The suggestion to show: the cheapest plan when it saves at least [MIN_SAVING_EUR] against
     * the [baseline] and has at least one stop; null otherwise (never pushed).
     */
    fun suggest(
        stations: List<PricedStation>,
        totalKm: Double,
        fromKm: Double,
        rangeKm: Double,
        safeRangeKm: Double,
        kmPerLitre: Double,
    ): FuelSuggestion? {
        val plan = plan(stations, totalKm, fromKm, rangeKm, safeRangeKm, kmPerLitre)?.takeIf { it.stops.isNotEmpty() } ?: return null
        val baseline = baseline(stations, totalKm, fromKm, rangeKm, safeRangeKm, kmPerLitre)?.takeIf { it.stops.isNotEmpty() } ?: return null
        val saving = baseline.costEur - plan.costEur
        return if (saving >= MIN_SAVING_EUR) FuelSuggestion(plan, baseline, saving) else null
    }

    /** The safe range of a full tank: [FuelRange.USABLE] of the bike's range. */
    fun safeRangeKm(fullRangeKm: Double): Double = fullRangeKm * FuelRange.USABLE
}
