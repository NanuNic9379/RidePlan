package io.github.nanunic9379.rideplan.cockpit

import io.github.nanunic9379.rideplan.ride.StopTag
import io.github.nanunic9379.rideplan.live.FriendView
import io.github.nanunic9379.rideplan.live.FriendsConfig
import io.github.nanunic9379.rideplan.nav.BatteryLevel
import io.github.nanunic9379.rideplan.nav.NavUpdate
import io.github.nanunic9379.rideplan.nav.NavigationSession
import io.github.nanunic9379.rideplan.profile.nextServiceLeft
import io.github.nanunic9379.rideplan.profile.Bike

/**
 * What the navigation knows right now, copied out of [NavigationSession] so the snapshot can be
 * built (and tested) without it. [fixAgeMs]: time since the last GPS fix, null before the first.
 */
data class NavInput(
    val update: NavUpdate?,
    val fixAgeMs: Long?,
    val nextStop: io.github.nanunic9379.rideplan.nav.StopMark?,
    val nextStopSeconds: Double?,
    val pauseMinutes: Int,
    /** Today's end on a multi-day ride: the Arrival shows the ETA there, not at the end of the trip. */
    val dayEnd: io.github.nanunic9379.rideplan.nav.DayEnd? = null,
    val rangeLeftKm: Double?,
    val paused: Boolean,
    /** What [nextStop] is called when it has no name. */
    val nextStopTag: StopTag? = null,
)

/**
 * Everything the snapshot is built from (#637). Null = that part does not exist now: no navigation
 * running, no bike chosen, no ride group. [nowMs]: the wall clock the friends' ages are measured on.
 */
data class CockpitInput(
    val nowMs: Long,
    val nav: NavInput? = null,
    val bike: Bike? = null,
    val friends: List<FriendView>? = null,
    val phoneBattery: BatteryLevel? = null,
    val phoneBatteryAtMs: Long? = null,
)

/** Reads the state the navigation already holds. Starts nothing: no GPS, no sensor, no network. */
fun NavigationSession.cockpitNav(): NavInput {
    val u = update
    val mark = navigator.nextStop
    return NavInput(
        update = u,
        fixAgeMs = fixAgeMs(),
        nextStop = mark,
        nextStopTag = mark?.let(navigator::tagOf),
        nextStopSeconds = if (u != null && mark != null) navigator.secondsBetween(u.alongM, mark.along) else null,
        pauseMinutes = navigator.pauseMinutesAhead(),
        dayEnd = u?.let { navigator.dayEnd(it.alongM) },
        rangeLeftKm = rangeLeftKm,
        paused = paused,
    )
}

/**
 * Builds a [CockpitSnapshot] by reading state the app already computes (#637). Pure: given the
 * same [CockpitInput] it returns the same snapshot, and it never starts location, sensors or network.
 * Freshness is applied here with [aged], so a value older than its max age is never current.
 */
object CockpitSnapshotProvider {
    fun build(input: CockpitInput): CockpitSnapshot {
        val now = input.nowMs
        val out = LinkedHashMap<WidgetId, CockpitValue<Any>>()
        fun put(id: WidgetId, v: CockpitValue<Any>) {
            val def = CockpitRegistry.definition(id)
            out[id] = if (def == null) v else v.aged(now, def)
        }
        input.nav?.let { navigation(it, now, ::put) }
        input.bike?.let { garage(it, now, input.nav, ::put) }
        input.friends?.let { group(it, now, ::put) }
        battery(input, ::put)
        return CockpitSnapshot(now, out)
    }

    /**
     * The Arrival (#940): time and distance for the same place, tonight's stop on a multi-day ride
     * or the finish. Before, the time was to the stop and the distance to the finish.
     */
    internal fun etaInfo(u: NavUpdate, nav: NavInput): EtaInfo? {
        val end = nav.dayEnd
        if (end != null) return EtaInfo(end.seconds, end.pauseMinutes, (end.stop.along - u.alongM).coerceAtLeast(0.0))
        return u.remainingSeconds?.let { EtaInfo(it, nav.pauseMinutes, u.remainingM) }
    }

    private fun navigation(nav: NavInput, now: Long, put: (WidgetId, CockpitValue<Any>) -> Unit) {
        val u = nav.update ?: return
        // The time of the figures: when the last fix arrived. No fix time, no figure.
        val at = nav.fixAgeMs?.let { now - it } ?: return
        if (nav.paused) return
        put(CockpitWidgets.Speed, CockpitValue.of(u.speedMps?.takeIf { it >= 0 && it.isFinite() }, CockpitSource.GPS, at))
        put(CockpitWidgets.SpeedLimit, CockpitValue.of(u.speedLimitKmh?.takeIf { it > 0 }, CockpitSource.ROUTE, at))
        val next = u.next
        val toNext = u.distanceToNextM
        if (next != null && toNext != null) {
            put(
                CockpitWidgets.NextTurn,
                CockpitValue.of(
                    NextTurnInfo(next.maneuver.sign, toNext, next.maneuver.streets.firstOrNull(), next.maneuver.instruction),
                    CockpitSource.ROUTE, at,
                ),
            )
        }
        put(CockpitWidgets.RemainingDistance, CockpitValue.of(u.remainingM, CockpitSource.ROUTE, at))
        // The time is an estimate from the road data; a GPX track has none.
        put(CockpitWidgets.RemainingTime, CockpitValue.of(u.remainingSeconds, CockpitSource.ROUTE, at, estimated = true))
        put(
            CockpitWidgets.Eta,
            CockpitValue.of(etaInfo(u, nav), CockpitSource.ROUTE, at, estimated = true),
        )
        nav.nextStop?.let { mark ->
            put(
                CockpitWidgets.NextStop,
                CockpitValue.of(
                    NextStopInfo(mark.stop.name, nav.nextStopTag ?: StopTag(mark.index + 1, null), (mark.along - u.alongM).coerceAtLeast(0.0), nav.nextStopSeconds, mark.stop.plan?.time),
                    CockpitSource.ROUTE, at, estimated = nav.nextStopSeconds != null,
                ),
            )
        }
        // Counted from the km ridden since the tank was full: always an estimate.
        put(CockpitWidgets.RangeLeft, CockpitValue.of(nav.rangeLeftKm, CockpitSource.GARAGE, at, estimated = true))
    }

    private fun garage(bike: Bike, now: Long, nav: NavInput?, put: (WidgetId, CockpitValue<Any>) -> Unit) {
        // Typed by the rider or counted from rides, so never "measured". 0 = never entered.
        put(
            CockpitWidgets.Odometer,
            CockpitValue.of(bike.odometerKm.takeIf { it > 0 }, CockpitSource.GARAGE, atMs = null, estimated = true),
        )
        // Km items need an odometer reading; a date item does not.
        val due = bike.nextServiceLeft(now)?.let { n ->
            val s = n.status
            MaintenanceInfo(s.rule.task, s.kmLeft.takeIf { bike.odometerKm > 0 }, s.daysLeft, s.level, n.limit)
        }
        put(CockpitWidgets.NextMaintenance, CockpitValue.of(due, CockpitSource.GARAGE, atMs = null, estimated = true))
    }

    private fun group(friends: List<FriendView>, now: Long, put: (WidgetId, CockpitValue<Any>) -> Unit) {
        if (friends.isEmpty()) return
        val riders = friends.map { f ->
            GroupRiderInfo(
                id = f.id, nickname = f.nickname, gapM = f.gapM, ageMs = f.ageMs, stale = f.stale,
                // A rider with no news is stale, not stopped: the last "stopped" is old.
                stopped = f.stopped && !f.stale,
            )
        }
        val info = GroupInfo(riders, FriendsConfig().behindGapM)
        // The group is as fresh as its freshest rider; when everybody is old the whole value is.
        val newest = friends.minOf { it.ageMs }
        put(CockpitWidgets.GroupRiders, CockpitValue.of(info, CockpitSource.GROUP, now - newest))
    }

    private fun battery(input: CockpitInput, put: (WidgetId, CockpitValue<Any>) -> Unit) {
        val level = input.phoneBattery ?: return
        put(CockpitWidgets.Battery, CockpitValue.of(level.percent, CockpitSource.DEVICE, input.phoneBatteryAtMs ?: input.nowMs))
    }
}

/**
 * How often a surface should rebuild the snapshot (#637), in milliseconds; null = not at all.
 * Only while a surface is visible; slower with the battery saver. This never wakes the screen and
 * never changes the GPS rate: [io.github.nanunic9379.rideplan.nav.BatterySaver] stays in charge.
 */
object CockpitUpdatePolicy {
    const val NORMAL_MS = 1_000L
    const val SAVER_MS = 5_000L

    fun intervalMs(surfaceVisible: Boolean, batterySaving: Boolean): Long? = when {
        !surfaceVisible -> null
        batterySaving -> SAVER_MS
        else -> NORMAL_MS
    }
}
