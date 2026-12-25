package io.github.nanunic9379.rideplan.route

/** What the route card says about the road data of a ride (see [AutoData.Plan]). */
sealed interface RoadDataStatus {
    /** Everything the ride needs is on the phone. */
    data object Ready : RoadDataStatus

    /** Being fetched in the background; [done] of [total] bytes. */
    data class Downloading(val done: Long, val total: Long) : RoadDataStatus {
        val percent: Int get() = if (total <= 0) 0 else (done * 100 / total).toInt().coerceIn(0, 100)
    }

    /** The route and the stops' surroundings are on the phone; the navigation details (#898) load in the background. */
    data class Details(val done: Long, val total: Long) : RoadDataStatus {
        val percent: Int get() = if (total <= 0) 0 else (done * 100 / total).toInt().coerceIn(0, 100)
    }

    /** Route, surroundings and navigation details (#898, [bytes] of details) are all on the phone. */
    data class DetailsReady(val bytes: Long) : RoadDataStatus

    /** Too big for mobile data: it starts on Wi-Fi. */
    data class WaitingForWifi(val bytes: Long) : RoadDataStatus

    /** The phone has no room for [needed] bytes. */
    data class NoSpace(val needed: Long, val free: Long) : RoadDataStatus

    /** "Get road data automatically" is off: the manual card applies. */
    data object Manual : RoadDataStatus
}
