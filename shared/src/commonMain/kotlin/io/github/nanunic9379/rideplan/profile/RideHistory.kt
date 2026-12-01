package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.LeanScale
import io.github.nanunic9379.rideplan.log.LeanStatus

/** The road surface filter of the personal history (#296 E5, D1). */
enum class SurfaceFilter {
    ANY, DRY, DAMP, WET, MIXED,
    /** Outings the rider did not set a surface for. */
    UNSPECIFIED;

    fun matches(surface: RoadSurface?): Boolean = when (this) {
        ANY -> true
        UNSPECIFIED -> surface == null
        else -> surface?.name == name
    }

    /** The one surface this filter keeps (null for "not specified"); [ANY] keeps them all. */
    val surface: RoadSurface? get() = RoadSurface.of(name)
}

/** Which outings the history and the technique trend look at: a bike (its current name) and a road surface. */
data class HistoryFilter(val bike: String? = null, val surface: SurfaceFilter = SurfaceFilter.ANY) {
    fun matches(o: Outing): Boolean =
        (bike == null || o.bike?.trim().equals(bike.trim(), ignoreCase = true)) && surface.matches(o.surface)
}

/**
 * The figures of a set of outings (#296 E5). What the recordings cannot tell is null, never 0:
 * an outing without a recorded track has no riding time, one without lean data has no curves.
 */
data class HistoryFigures(
    val outings: Int,
    /** Recorded distance where there is one, the planned one otherwise ([Outing.km]). */
    val km: Double,
    /** Seconds with the bike moving, from the recorded outings; null when none was recorded. */
    val ridingS: Long?,
    /** How many outings [ridingS] comes from. */
    val timedOutings: Int,
    /** Curves found, from the outings with lean data; null when none had any. */
    val curves: Int?,
    /** How many outings [curves] and [leanBands] come from. */
    val leanOutings: Int,
    /** Curves whose greatest lean falls in each band of [LeanScale]; null when no outing had lean data. */
    val leanBands: List<Int>?,
)

/** One month of the history: [year] and [month] (1–12). */
data class MonthHistory(val year: Int, val month: Int, val figures: HistoryFigures)

/** The personal history (#296 E5): totals and distributions per month, filtered by bike and surface. */
object RideHistory {
    /** The months with at least one outing in [outings] that pass [filter], newest first. */
    fun months(outings: List<Outing>, filter: HistoryFilter): List<MonthHistory> =
        outings.filter(filter::matches)
            .groupBy { RideStats.yearOf(it.day) * 100 + RideStats.monthOf(it.day) }
            .toList()
            .sortedByDescending { it.first }
            .map { (key, list) -> MonthHistory(key / 100, key % 100, figures(list)) }

    /** The figures of [outings], all of them (filter first). */
    fun figures(outings: List<Outing>): HistoryFigures {
        val timed = outings.mapNotNull { it.track?.summary }
        val lean = outings.mapNotNull { o -> o.track?.lean?.takeIf { it.status == LeanStatus.OK } }
        val bands = if (lean.isEmpty()) null else IntArray(LeanScale.bands).also { b ->
            lean.forEach { l -> l.curves.forEach { b[LeanScale.band(it.absLean)]++ } }
        }.toList()
        return HistoryFigures(
            outings = outings.size,
            km = outings.sumOf { it.km },
            ridingS = if (timed.isEmpty()) null else timed.sumOf { it.movingS.toLong() },
            timedOutings = timed.size,
            curves = if (lean.isEmpty()) null else lean.sumOf { it.curves.size },
            leanOutings = lean.size,
            leanBands = bands,
        )
    }
}
