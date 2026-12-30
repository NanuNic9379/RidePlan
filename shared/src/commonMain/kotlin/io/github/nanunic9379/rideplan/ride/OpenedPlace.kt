package io.github.nanunic9379.rideplan.ride

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import io.github.nanunic9379.rideplan.ui.TakenEffect
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select

/** Where the rider is and the place they are now going to, for the map to show. */
data class OpenedAt(val here: LatLon, val point: LatLon)

/**
 * The rider's position for a caller that may run while the map is asking for its own. The phone keeps
 * one location listener: a second request takes it, and the first one only fails after its wait. So
 * whichever comes first is used, the map's position or [request].
 */
suspend fun RideScreenState.positionWithMap(lastKnown: () -> LatLon?, request: suspend () -> LatLon?): LatLon? {
    lastKnown()?.let { return it }
    mapPosition?.let { return it }
    // A map that has only just opened starts asking within a frame or two.
    repeat(2) { withFrameNanos {} }
    val mapDone = snapshotFlow { mapPosition != null || !mapLocating }
    mapDone.first { it }
    mapPosition?.let { return it }
    return coroutineScope {
        val own = async { request() }
        val map = async { snapshotFlow { mapPosition }.filterNotNull().first() }
        val first = select<LatLon?> {
            own.onAwait { it }
            map.onAwait { it }
        }
        // Our request failed because the map asked after it: the map's answer is still to come.
        if (first == null) mapDone.first { it }
        coroutineContext.cancelChildren()
        first ?: mapPosition
    }
}

/**
 * A place another app opened in RidePlan (#699): the way to it from here, planned like "Take me
 * there" (#401). The rider then taps "Done" and "Navigate" as for any other plan: no new screen.
 *
 * It lives above the screens: finding an address and the position takes time, and a change of
 * screen must not lose the link. When the rider did something else meanwhile, the place is dropped
 * and [onBusy] says so.
 *
 * [search] is null when the rider does not allow the online search.
 */
@Composable
fun OpenedPlaceEffect(
    rides: RideScreenState,
    ready: Boolean,
    search: (suspend (String) -> List<PlaceResult>)?,
    offline: suspend () -> Boolean,
    position: suspend () -> LatLon?,
    onPlanned: (Ride) -> Unit,
    onBusy: suspend () -> Unit,
) {
    TakenEffect(rides.incoming.takeIf { ready && !rides.navigating }, take = { rides.incoming = null }) { destination ->
        fun fail(error: ImportError) {
            rides.error = ImportException(error)
        }
        if (rides.ride == null) rides.page = Page.MAP
        // A plan with several stops is work in progress: it is never replaced by a link from outside.
        if ((rides.plan?.points?.size ?: 0) > 1) return@TakenEffect fail(ImportError.DESTINATION_BUSY)
        val before = rides.riderActions
        var error: ImportError? = null
        var target: Pair<LatLon, String?>? = null
        when (destination) {
            is ExternalDestination.Place -> target = destination.point to destination.label
            is ExternalDestination.Address -> {
                // An address needs the phone's online place search, only when the rider allows it and there is signal.
                if (search == null || offline()) {
                    error = ImportError.DESTINATION_NEEDS_NETWORK
                } else {
                    val found = search(destination.query).firstOrNull()
                    if (found == null) error = ImportError.DESTINATION_NOT_FOUND else target = found.point to found.name
                }
            }
            // Short links are opened by the phone before they reach the map.
            is ExternalDestination.ShortLink -> return@TakenEffect
        }
        val here = if (target == null) null else position()
        if (target != null && here == null) error = ImportError.DESTINATION_NO_POSITION
        if (rides.riderActions != before) return@TakenEffect onBusy()
        error?.let { return@TakenEffect fail(it) }
        if (target == null || here == null) return@TakenEffect
        rides.error = null
        rides.startPlan(here)
        val draft = rides.plan?.withPlace(target.second.orEmpty(), target.first) ?: return@TakenEffect
        rides.plan = draft
        onPlanned(draft.ride())
        rides.openedAt = OpenedAt(here, target.first)
    }
}
