package io.github.nanunic9379.rideplan.ride

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import io.github.nanunic9379.rideplan.ui.TakenEffect
import kotlinx.coroutines.CancellationException

/** Whether a position wait of the map that ends now must leave the location listener on. */
fun mapListenerInUse(navigating: Boolean, locating: Boolean, planLocating: Boolean, firstFix: Boolean): Boolean =
    navigating || locating || planLocating || firstFix

/**
 * A place another app opened in RidePlan (#699): the way to it from here, planned like "Take me
 * there" (#401). The rider then taps "Done" and "Navigate" as for any other plan: no new screen.
 *
 * It belongs to the map screen and ends with it. Finding an address and the position takes time:
 * when the rider did something else meanwhile (see [RideScreenState.riderActions]), the place is
 * dropped with a message.
 *
 * [search] is null when the rider does not allow the online search.
 */
@Composable
fun OpenedPlaceEffect(
    rides: RideScreenState,
    enabled: Boolean,
    search: (suspend (String) -> List<PlaceResult>)?,
    offline: suspend () -> Boolean,
    position: suspend () -> LatLon?,
    onPlanned: (Ride) -> Unit,
    onShown: suspend (here: LatLon, point: LatLon) -> Unit,
) {
    // The place still being looked up, and what the rider had done when it arrived.
    val open = remember {
        object {
            var looking: ExternalDestination? = null
            var riderActions = 0
        }
    }
    DisposableEffect(rides) {
        onDispose {
            val lost = open.looking
            // Nothing to say when a newer link is waiting, or while navigating: the message could not be seen.
            if (lost == null || rides.incoming != null || rides.navigating) return@onDispose
            if (rides.riderActions != open.riderActions) {
                rides.error = ImportException(ImportError.DESTINATION_BUSY)
            } else {
                // The screen changed with nothing done by the rider: the next map looks the place up again.
                rides.incoming = lost
            }
        }
    }
    TakenEffect(rides.incoming, take = { rides.incoming = null }) { destination ->
        // The newer link: the one before is no longer being looked up, whatever happens to this one.
        open.looking = null
        if (!enabled) return@TakenEffect
        fun fail(error: ImportError) {
            rides.error = ImportException(error)
        }
        // A plan with several stops is work in progress: it is never replaced by a link from outside.
        if ((rides.plan?.points?.size ?: 0) > 1) return@TakenEffect fail(ImportError.DESTINATION_BUSY)
        val before = rides.riderActions
        val errorBefore = rides.error
        open.looking = destination
        open.riderActions = before
        var error: ImportError? = null
        var target: Pair<LatLon, String?>? = null
        when (destination) {
            is ExternalDestination.Place -> target = destination.point to destination.label
            is ExternalDestination.Address -> {
                // An address needs the phone's online place search, only when the rider allows it and there is signal.
                if (search == null || offline()) {
                    error = ImportError.DESTINATION_NEEDS_NETWORK
                } else {
                    try {
                        val found = search(destination.query).firstOrNull()
                        if (found == null) error = ImportError.DESTINATION_NOT_FOUND else target = found.point to found.name
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // The search failed or took too long (#1070): as with no signal.
                        error = ImportError.DESTINATION_NEEDS_NETWORK
                    }
                }
            }
            // Short links are opened by the phone before they reach the map.
            is ExternalDestination.ShortLink -> Unit
        }
        val here = if (target == null) null else position()
        if (target != null && here == null) error = ImportError.DESTINATION_NO_POSITION
        // Found or not: from here the screen may change, as when the plan below opens the ride map.
        open.looking = null
        if (rides.riderActions != before) return@TakenEffect fail(ImportError.DESTINATION_BUSY)
        error?.let { return@TakenEffect fail(it) }
        if (target == null || here == null) return@TakenEffect
        // An error that arrived meanwhile (a broken link or file) is still to be read.
        val meanwhile = rides.error.takeIf { it !== errorBefore }
        rides.startPlan(here)
        val draft = rides.plan?.withPlace(target.second.orEmpty(), target.first) ?: return@TakenEffect
        rides.plan = draft
        onPlanned(draft.ride())
        rides.error = meanwhile
        onShown(here, target.first)
    }
}
