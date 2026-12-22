package io.github.nanunic9379.rideplan.route

/** What the route card says about the road data of a ride (see [AutoData.Plan]). */
sealed interface RoadDataStatus {
    /** Everything the ride needs is on the phone. */
    data object Ready : RoadDataStatus

    /** Being fetched in the background; [done] of [total] bytes. */
    data class Downloading(val done: Long, val total: Long) : RoadDataStatus {
        val percent: Int get() = if (total <= 0) 0 else (done * 100 / total).toInt().coerceIn(0, 100)
    }

    /** Too big for mobile data: it starts on Wi-Fi. */
    data class WaitingForWifi(val bytes: Long) : RoadDataStatus

    /** The phone has no room for [needed] bytes. */
    data class NoSpace(val needed: Long, val free: Long) : RoadDataStatus

    /** "Get road data automatically" is off: the manual card applies. */
    data object Manual : RoadDataStatus
}
