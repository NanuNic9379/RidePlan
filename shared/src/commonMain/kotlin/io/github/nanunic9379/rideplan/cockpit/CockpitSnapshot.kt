package io.github.nanunic9379.rideplan.cockpit

import io.github.nanunic9379.rideplan.ride.StopTag
import io.github.nanunic9379.rideplan.route.TurnSign

/** The next maneuver as a cockpit value: the arrow, how far, and the road to take. */
data class NextTurnInfo(val sign: TurnSign, val distanceM: Double, val street: String?, val instruction: String)

/** The next stop of the ride. [seconds]: riding time to it, null when the route has no time. */
/** [plannedMinutes]: the time of day planned for the stop (minutes since midnight), null without a plan. */
data class NextStopInfo(val name: String?, val tag: StopTag, val distanceM: Double, val seconds: Double?, val plannedMinutes: Int? = null)

/**
 * Time to where the Arrival points (the finish, or tonight's stop on a multi-day ride): [remainingSeconds] of
 * riding plus the pauses still planned, and [distanceM] to that same place (null: the screen uses the distance
 * to the finish). The clock is worked out by the screen.
 */
data class EtaInfo(val remainingSeconds: Double, val pauseMinutes: Int, val distanceM: Double? = null) {
    /** Riding plus pauses: the figure the ride sheet calls "with stops" (#940). */
    val totalSeconds: Double get() = remainingSeconds + pauseMinutes * 60.0
}

/**
 * The next maintenance to do (one source: Bike.nextService). [kmLeft] and [daysLeft] are negative once overdue and null when
 * the item has no limit of that kind; [limit] is the one that comes first, the one to show. [level] is the Garage's own level.
 */
data class MaintenanceInfo(
    val task: io.github.nanunic9379.rideplan.profile.MaintenanceTask,
    val kmLeft: Int?,
    val daysLeft: Int? = null,
    val level: io.github.nanunic9379.rideplan.profile.ReminderLevel = io.github.nanunic9379.rideplan.profile.ReminderLevel.OK,
    val limit: io.github.nanunic9379.rideplan.profile.ServiceLimit? = null,
)

/**
 * One friend of the group as the cockpit shows them. A friend with no recent news is [stale]: the
 * last known [gapM] is shown with the age, never "stopped" ([stopped] is false for a stale rider).
 */
data class GroupRiderInfo(
    val id: String,
    val nickname: String,
    /** Metres along the route, positive when ahead of you; null when unknown. */
    val gapM: Double?,
    val ageMs: Long,
    val stale: Boolean,
    val stopped: Boolean,
)

/** The group as a value: everybody who shares, and how many are far behind. */
data class GroupInfo(val riders: List<GroupRiderInfo>, val behindM: Double) {
    /** Riders more than [behindM] behind you along the route, counting only riders with fresh news. */
    val behind: Int get() = riders.count { !it.stale && it.gapM != null && it.gapM < -behindM }
    val total: Int get() = riders.size
}

/**
 * A timestamped set of cockpit values by [WidgetId] (#636). A widget that is not in the map is
 * unavailable. Values are typed by the widget: see the accessors.
 */
class CockpitSnapshot(val atMs: Long, private val values: Map<WidgetId, CockpitValue<Any>>) {
    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> get(id: WidgetId): CockpitValue<T> = (values[id] ?: CockpitValue.unavailable<Nothing>()) as CockpitValue<T>

    fun value(id: WidgetId): CockpitValue<Any> = get(id)

    /** Metres per second. */
    val speedMps: CockpitValue<Double> get() = get(CockpitWidgets.Speed)
    val speedLimitKmh: CockpitValue<Int> get() = get(CockpitWidgets.SpeedLimit)
    val nextTurn: CockpitValue<NextTurnInfo> get() = get(CockpitWidgets.NextTurn)
    val remainingM: CockpitValue<Double> get() = get(CockpitWidgets.RemainingDistance)
    val remainingSeconds: CockpitValue<Double> get() = get(CockpitWidgets.RemainingTime)
    val eta: CockpitValue<EtaInfo> get() = get(CockpitWidgets.Eta)
    val nextStop: CockpitValue<NextStopInfo> get() = get(CockpitWidgets.NextStop)
    val rangeLeftKm: CockpitValue<Double> get() = get(CockpitWidgets.RangeLeft)
    val batteryPercent: CockpitValue<Int> get() = get(CockpitWidgets.Battery)
    val group: CockpitValue<GroupInfo> get() = get(CockpitWidgets.GroupRiders)
    val odometerKm: CockpitValue<Int> get() = get(CockpitWidgets.Odometer)
    val nextMaintenance: CockpitValue<MaintenanceInfo> get() = get(CockpitWidgets.NextMaintenance)

    companion object {
        val Empty = CockpitSnapshot(0L, emptyMap())
    }
}
