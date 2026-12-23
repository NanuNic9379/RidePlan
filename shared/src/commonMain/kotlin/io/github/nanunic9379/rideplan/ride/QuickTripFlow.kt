package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.DataDownload
import io.github.nanunic9379.rideplan.route.MissingCoverage
import io.github.nanunic9379.rideplan.route.RoadDataStatus
import io.github.nanunic9379.rideplan.route.RouteError
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.lacksSpace
import io.github.nanunic9379.rideplan.route.neededSpace

/**
 * What a quick trip to a saved place (#170) is doing and whether it needs the confirm sheet.
 * The quick trip always starts in [MODE] (Fast); with the road data on the phone and that mode it
 * goes straight to the Ride Display, and the sheet opens only when there is something to choose
 * (another mode) or to wait for (road data to fetch, no position, no road).
 */
object QuickTripFlow {
    /** The riding mode a quick trip starts in. */
    val MODE: RidingMode = RidingMode.FAST

    /** How long a trip asked from outside the app waits behind the Cancel strip (#755): enough for a tap in a pocket to be undone. */
    const val GUARD_MS = 4_000L

    /**
     * True when the Cancel strip comes before a trip that starts at once (#755): the trip was asked from a widget
     * or a shortcut ([external]) and the rider has not been through a sheet that made them wait ([waited]).
     */
    fun guards(external: Boolean, waited: Boolean): Boolean = external && !waited

    /** True for a step that makes the rider wait on the sheet for the road data (the rider is looking at the phone). */
    fun waits(step: Step): Boolean = when (step) {
        is Step.Downloading, is Step.WaitWifi, is Step.Manual, is Step.NoSpace -> true
        else -> false
    }

    /** Where the quick trip stands, from the state of its route. */
    sealed interface Step {
        /** The road is being looked for or computed. */
        data object Working : Step

        /** The road is ready: [km] long, [seconds] of riding. */
        data class Ready(val km: Double, val seconds: Double) : Step

        /** The road data is being fetched in the background; the trip starts by itself when it is in. */
        data class Downloading(val done: Long, val total: Long) : Step {
            val percent: Int get() = if (total <= 0) 0 else (done * 100 / total).toInt().coerceIn(0, 100)
        }

        /** "Get road data automatically" is off: the rider presses the button. */
        data class Manual(val download: DataDownload) : Step

        /** Over the mobile-data limit: waits for Wi-Fi, "download anyway" is one tap ([ask]: confirm on mobile data). */
        data class WaitWifi(val download: DataDownload, val ask: Boolean) : Step

        /** The phone has no room for the road data. */
        data class NoSpace(val needed: Long, val free: Long) : Step

        /** No road data exists for the places involved. */
        data class NotCovered(val state: RouteState.NotCovered) : Step {
            val missing: MissingCoverage? get() = state.missing
        }

        /** The road could not be computed. */
        data class Failed(val state: RouteState.Failed) : Step {
            val error: RouteError get() = state.error
        }
    }

    /** The step for [route], the state of the quick trip's ride [ride]. */
    fun step(route: RouteState, ride: Ride?): Step = when (route) {
        RouteState.Checking, RouteState.Computing -> Step.Working
        RouteState.Idle -> {
            val info = ride?.route
            if (ride != null && !ride.straightLines && info != null) Step.Ready(info.km, info.seconds) else Step.Working
        }
        is RouteState.NeedsData -> when {
            lacksSpace(route.download, route.freeBytes) -> Step.NoSpace(neededSpace(route.download), route.freeBytes ?: 0L)
            route.waitingForWifi -> Step.WaitWifi(route.download, ask = false)
            route.onMobile -> Step.WaitWifi(route.download, ask = true)
            else -> Step.Manual(route.download)
        }
        is RouteState.Downloading -> Step.Downloading(route.done, route.download.bytes)
        is RouteState.NotCovered -> Step.NotCovered(route)
        is RouteState.Failed -> Step.Failed(route)
    }

    /** The mode of the options on screen; null for a custom set of switches. */
    fun modeOf(options: RouteOptions): RidingMode? = options.mode

    /**
     * True when the trip goes straight to the Ride Display: the road is ready and the mode is the
     * default. [chose]: the rider already touched the mode in the sheet, so "Start" is theirs to press.
     */
    fun startsAtOnce(step: Step, mode: RidingMode?, chose: Boolean = false): Boolean = step is Step.Ready && mode == MODE && !chose

    /**
     * True when the confirm sheet is on screen. Nothing shows while the road is just being
     * computed (that is quick); a ready road with another mode asks first; every state that
     * needs the rider (data to get, no road) shows its message.
     */
    fun showsSheet(step: Step, mode: RidingMode?, chose: Boolean = false): Boolean = when (step) {
        Step.Working -> false
        is Step.Ready -> mode != MODE || chose
        else -> true
    }

    /** What the road data line of the sheet says, as the route card of a saved ride would (#723). */
    fun roadData(step: Step): RoadDataStatus? = when (step) {
        is Step.Ready -> RoadDataStatus.Ready
        is Step.Downloading -> RoadDataStatus.Downloading(step.done, step.total)
        is Step.WaitWifi -> RoadDataStatus.WaitingForWifi(step.download.bytes)
        is Step.NoSpace -> RoadDataStatus.NoSpace(step.needed, step.free)
        is Step.Manual -> RoadDataStatus.Manual
        else -> null
    }
}
