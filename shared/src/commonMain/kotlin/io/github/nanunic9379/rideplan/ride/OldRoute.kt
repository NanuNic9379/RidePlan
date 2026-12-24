package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.log.TrackCodec
import kotlin.math.abs

/**
 * The old road after a route update (#159): kept grey under the new one so the rider sees what
 * the leader changed ("landslide on the SP12"). Pure logic; the drawing is in OldRouteUi.
 */
object OldRoute {
    /** Enough to see the shape; a recorded track of 20 000 points is thinned to this. */
    const val MAX_POINTS = 1500

    /** Changes of less than this many km are not worth a "was" on the card. */
    const val MIN_KM_CHANGE = 0.5

    /** What the banner says, by what is known. */
    enum class Wording { BY_AND_REASON, BY, REASON, PLAIN }

    /** What the map shows for an update. */
    data class View(val by: String, val reason: String, val oldShape: List<LatLon>, val showOld: Boolean) {
        val wording: Wording
            get() = when {
                by.isNotBlank() && reason.isNotBlank() -> Wording.BY_AND_REASON
                by.isNotBlank() -> Wording.BY
                reason.isNotBlank() -> Wording.REASON
                else -> Wording.PLAIN
            }
    }

    /**
     * The old road to keep from [oldShape] when [fresh] replaces it: encoded and thinned, or null
     * when the old ride had no real road ([oldIsRoad] false: stops joined by straight lines) or
     * the road did not change.
     */
    fun keep(oldIsRoad: Boolean, oldShape: List<LatLon>, fresh: List<LatLon>): String? {
        if (!oldIsRoad || oldShape.size < 2) return null
        val old = TrackCodec.encodeLatLon(thin(oldShape))
        return old.takeIf { it != TrackCodec.encodeLatLon(thin(fresh)) }
    }

    /** At most [MAX_POINTS] points, first and last kept. */
    fun thin(points: List<LatLon>): List<LatLon> {
        if (points.size <= MAX_POINTS) return points
        val step = (points.size - 1).toDouble() / (MAX_POINTS - 1)
        return List(MAX_POINTS) { i -> points[(i * step).toInt().coerceAtMost(points.lastIndex)] }
    }

    /**
     * What to draw for [update]; null = nothing: no update, the rider turned it off, closed the
     * banner, or the road did not change (only times or names did).
     */
    fun view(update: RideUpdate?, enabled: Boolean): View? {
        if (update == null || !enabled || update.mapDismissed) return null
        val shape = update.oldShape?.let(TrackCodec::decodeLatLon).orEmpty()
        if (shape.size < 2 && !update.routeChanged) return null
        return View(update.by.trim(), update.note.trim(), shape, showOld = shape.size >= 2)
    }

    /** The new and the old length when they differ enough to say so, else null. */
    fun distanceChange(update: RideUpdate?): Pair<Double, Double>? {
        val old = update?.oldKm ?: return null
        val new = update.newKm ?: return null
        return (new to old).takeIf { abs(new - old) >= MIN_KM_CHANGE }
    }
}
