package io.github.nanunic9379.rideplan.ride

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import io.github.nanunic9379.rideplan.route.AverageSpeedAlong
import io.github.nanunic9379.rideplan.route.RoadNotes
import io.github.nanunic9379.rideplan.route.RoadNotesAlong
import io.github.nanunic9379.rideplan.route.RouteIndex
import io.github.nanunic9379.rideplan.route.ZtlAlong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The road notes along [route] (unscaled metres, like the rider's position), computed off the main
 * thread; null while loading and when the phone has no road-notes file. Navigation's twin of
 * [rememberNotesOnRide].
 */
@Composable
internal fun rememberNotesOnRoute(route: RouteIndex, load: (suspend () -> RoadNotes?)?): NotesOnRide? {
    val notes by produceState<NotesOnRide?>(null, route, load) {
        value = null
        if (load == null || route.line.size < 2) return@produceState
        value = try {
            val file = load() ?: return@produceState
            withContext(Dispatchers.Default) {
                NotesOnRide(
                    RoadNotesAlong.closures(route, file.closures),
                    RoadNotesAlong.allowed(RoadNotesAlong.cameras(route, file.cameras)),
                    file.ztl?.let { ZtlAlong.onRide(route, it) }.orEmpty(),
                    file.averageSpeed?.let { AverageSpeedAlong.onRide(route.line, it, route.scaledToKm) }.orEmpty(),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    return notes
}
