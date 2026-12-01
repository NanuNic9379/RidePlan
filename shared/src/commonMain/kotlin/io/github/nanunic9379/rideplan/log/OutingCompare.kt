package io.github.nanunic9379.rideplan.log

/**
 * The headline figures of one outing, for putting two outings side by side (#296 E3). A figure
 * the recording does not have is null, never 0: "not available" and "none" are different things.
 */
data class HeadlineFacts(
    /** Seconds from the first to the last point. */
    val durationS: Int?,
    /** Average speed while moving, km/h. */
    val averageMovingKmh: Double?,
    /** Greatest lean of the outing, degrees, either side. */
    val maxLean: Int?,
    /** Curves found; null when lean was not recorded (0 means it was, and there were none). */
    val curveCount: Int?,
)

/** One passage through a curve on one outing (#296 E4). */
data class CurvePassage(
    /** The outing ([OutingTrack.day]). */
    val day: Long,
    /** True for the outing the curve sheet is open on. */
    val current: Boolean,
    val maxLean: Int,
    /** The slowest speed in the curve, km/h. */
    val minKmh: Int,
    /** Strongest deceleration into the curve, m/s² (see [CurveStat.brake]). */
    val decel: Double,
)

/**
 * Comparing outings of the same saved ride (#296 E3, E4), without UI. Descriptive only: it lines
 * figures up, it never scores them or says which is better.
 */
object OutingCompare {
    /** Passages of a curve needed before they are listed: one alone is just the curve sheet. */
    const val MIN_PASSAGES_LIST = 2
    /** Passages needed before a trend chart is drawn: two points only make a line between them. */
    const val MIN_PASSAGES_CHART = 3

    /**
     * The other outings of ride [rideId] that can be drawn next to outing [day]: with a recorded
     * road of at least two points, newest first.
     */
    fun candidates(tracks: List<OutingTrack>, rideId: String, day: Long): List<OutingTrack> =
        tracks.filter { it.rideId == rideId && it.day != day && it.points.isNotEmpty() && it.decoded().size >= 2 }
            .sortedByDescending { it.day }

    /** The headline figures of [track], with null for anything the recording cannot tell. */
    fun facts(track: OutingTrack): HeadlineFacts {
        val s = track.summary
        val lean = track.lean?.takeIf { it.status == LeanStatus.OK }
        return HeadlineFacts(
            durationS = s.totalS.takeIf { it > 0 },
            averageMovingKmh = if (s.movingS > 0 && s.km > 0) s.averageKmh else null,
            maxLean = lean?.curves?.maxOfOrNull { it.absLean },
            curveCount = lean?.curves?.size,
        )
    }

    /**
     * Every passage through [curve] of outing [current] on the recorded outings of its ride in
     * [tracks] (the current one included or not): the same curve as [OutingFacts.sameCurve] finds
     * it, oldest first. The current outing contributes [curve] itself.
     */
    fun passages(curve: CurveStat, current: OutingTrack, tracks: List<OutingTrack>): List<CurvePassage> {
        val others = tracks.filter { it.rideId == current.rideId && it.day != current.day }
        val found = OutingFacts.sameCurve(curve, others).map { (day, c) -> passage(day, c, false) }
        return (found + passage(current.day, curve, true)).sortedBy { it.day }
    }

    /** Enough passages to list them. */
    fun listable(passages: List<CurvePassage>): Boolean = passages.size >= MIN_PASSAGES_LIST

    /** Enough passages to draw them as a line over time. */
    fun chartable(passages: List<CurvePassage>): Boolean = passages.size >= MIN_PASSAGES_CHART

    private fun passage(day: Long, c: CurveStat, current: Boolean) =
        CurvePassage(day, current, c.absLean, c.apexKmh, c.brake)
}
